"""GitLab platform adapter for sdlc/run: merge requests and pipelines through GitLab's REST API (v4), signed in as the
human with a personal or project access token in GITLAB_TOKEN (scope `api`). The same functions as
adapters/github/platform.py, so `sdlc/run.yaml → adapters.platform: adapters/gitlab/platform.py` is the only switch.

Run from inside the repository: the GitLab host and the project path come from the `origin` remote (gitlab.com or a
self-managed host; SDLC_GITLAB_URL overrides the host, SDLC_GITLAB_PROJECT the project path).

How GitLab maps onto the core's words:
- change request = merge request; its `number` is the merge request's iid.
- checks = the jobs of every pipeline on the merge request's head commit (a branch pipeline and a merge request
  pipeline can both run for one push), the newest job of each name, as GitHub's check runs are; plus the merge request's
  head pipeline, which for merged-results pipelines runs on a merge commit instead of the head. Non-blocking manual
  jobs count as skipped, blocking ones as `action_required` (not passed), failed jobs with `allow_failure` as neutral.
- workflow (run.yaml → acceptance.workflows) = a pipeline name (`workflow: name:` in .gitlab-ci.yml); `*` = any pipeline.
- test-result artifacts = the artifacts of jobs whose names match the patterns (name the jobs `test-results-…`); the
  failing cases come from the pipeline's test report (`artifacts: reports: junit:`).
"""
import datetime, fnmatch, io, json, os, re, subprocess, sys, time, urllib.error, urllib.parse, urllib.request, zipfile

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'sdlc', 'tools'))
from failing_cases import listing  # noqa: E402

ANSI = re.compile(r'\x1b\[[0-9;?]*[ -/]*[@-~]')
SECTION = re.compile(r'section_(?:start|end):\d+:[^\r\n]*?\r')     # GitLab's collapsible log section markers
RUNNING = {'created', 'waiting_for_resource', 'preparing', 'pending', 'running', 'scheduled', 'waiting_for_callback'}
UNFINISHED = RUNNING | {'manual'}           # a pipeline waiting on a blocking manual job has not finished
RESULT = {'success': 'success', 'failed': 'failure', 'canceled': 'cancelled', 'canceling': 'cancelled',
          'skipped': 'skipped', 'manual': 'skipped'}

_project = None


def _remote():
    """(base URL, project path) from SDLC_GITLAB_URL / SDLC_GITLAB_PROJECT or the origin remote."""
    url = subprocess.run(['git', 'remote', 'get-url', 'origin'], capture_output=True, text=True).stdout.strip()
    m = (re.match(r'^(?:ssh://)?git@([^:/]+)[:/](?:\d+/)?(.+?)(?:\.git)?/?$', url)
         or re.match(r'^https?://(?:[^@/]+@)?([^/]+)/(.+?)(?:\.git)?/?$', url))
    host, path = (m.group(1), m.group(2)) if m else (None, None)
    base = os.environ.get('SDLC_GITLAB_URL') or (f'https://{host}' if host else None)
    path = os.environ.get('SDLC_GITLAB_PROJECT') or path
    if not base or not path:
        raise RuntimeError(f"can't tell the GitLab project from the origin remote ({url or 'none'}): "
                           'set SDLC_GITLAB_URL and SDLC_GITLAB_PROJECT')
    return base.rstrip('/'), path


def _retry_after(e):
    """Seconds from a Retry-After header given in seconds (capped at 60), or 0 (absent, or an HTTP date)."""
    v = ((getattr(e, 'headers', None) or {}).get('Retry-After') or '').strip()
    return min(int(v), 60) if v.isdigit() else 0


def _request(method, path, data=None, raw=False):
    base, _ = _remote()
    token = os.environ.get('GITLAB_TOKEN')
    if not token:
        raise RuntimeError('GITLAB_TOKEN is not set: create a personal access token with the `api` scope')
    body = json.dumps(data).encode() if data is not None else None
    req = urllib.request.Request(f'{base}/api/v4/{path}', data=body, method=method,
                                 headers={'PRIVATE-TOKEN': token, 'Content-Type': 'application/json'})
    # Reads (GET) are retried on 429, 5xx and network errors, with backoff. A write is retried only on 429, which GitLab
    # answers before doing anything: after a 5xx or a timeout the write may have happened (a note posted, a merge
    # request opened or merged), and sending it again would post twice or fail on what the first attempt did.
    retry_all = method == 'GET'
    for attempt in range(4):
        try:
            with urllib.request.urlopen(req, timeout=120) as r:
                out = r.read()
            break
        except urllib.error.HTTPError as e:
            if (e.code == 429 or (retry_all and e.code >= 500)) and attempt < 3:
                time.sleep(_retry_after(e) or 2 ** (attempt + 1))
                continue
            raise RuntimeError(f'GitLab {method} {path}: {e.code} {e.read().decode(errors="replace")[:300]}') from None
        except (urllib.error.URLError, TimeoutError, ConnectionError) as e:
            if retry_all and attempt < 3:
                time.sleep(2 ** (attempt + 1))
                continue
            raise RuntimeError(f'GitLab {method} {path}: {getattr(e, "reason", e)}') from None
    if raw:
        return out
    return json.loads(out or b'null')


def _api(path, method='GET', data=None, raw=False):
    """A call on this project: path is relative to /projects/:id/."""
    global _project
    if _project is None:
        _project = urllib.parse.quote(_remote()[1], safe='')
    return _request(method, f'projects/{_project}/{path}', data, raw)


def _read(body_file):
    with open(body_file, encoding='utf-8') as f:
        return f.read()


def _merge_sha(m):
    """The commit the merge put on the target branch: the merge commit, or the squash commit when there is none
    (fast-forward merge with squash)."""
    return m.get('merge_commit_sha') or m.get('squash_commit_sha')


def _cr(m):
    return {'number': m['iid'], 'title': m['title'], 'url': m['web_url'], 'branch': m['source_branch'], 'sha': m['sha']}


def list_change_requests():
    """All open change requests: [{'number', 'title', 'url', 'branch', 'sha'}]."""
    return [_cr(m) for m in _api('merge_requests?state=opened&per_page=100')]


def find_change_request(branch):
    """The open change request for this branch, or None."""
    return next((c for c in list_change_requests() if c['branch'] == branch), None)


def list_merged_change_requests(limit=100):
    """The most recently merged change requests, newest first:
    [{'number', 'title', 'url', 'branch', 'sha', 'merge_sha', 'merged_at'}]."""
    mrs = _api(f'merge_requests?state=merged&order_by=updated_at&sort=desc&per_page={min(limit, 100)}')
    return [{**_cr(m), 'merge_sha': _merge_sha(m),
             'merged_at': m.get('merged_at')} for m in mrs]


def open_change_request(branch, base, title, body_file):
    """Open a change request and return it."""
    return _cr(_api('merge_requests', 'POST', {'source_branch': branch, 'target_branch': base, 'title': title,
                                               'description': _read(body_file)}))


def update_change_request(number, body_file):
    """Replace the change request's description with the file's text."""
    _api(f'merge_requests/{number}', 'PUT', {'description': _read(body_file)})


def comment(number, body_file):
    _api(f'merge_requests/{number}/notes', 'POST', {'body': _read(body_file)})


def _pipelines(number):
    """The pipelines whose jobs are the merge request's checks: every pipeline on its head commit, and its head
    pipeline (a merged-results pipeline runs on a merge commit, not on the head)."""
    m = _api(f'merge_requests/{number}')
    found = {p['id']: p for p in _api(f"pipelines?sha={m['sha']}&per_page=100")}
    head = m.get('head_pipeline')
    if head and head.get('id') not in found:
        found[head['id']] = head
    return sorted(found.values(), key=lambda p: p['id'])


def _jobs(pipeline_id):
    """The jobs of a pipeline, retried ones left out (the newest attempt of each job)."""
    return _api(f'pipelines/{pipeline_id}/jobs?per_page=100')


def _checks(number):
    """The newest job of each name across the merge request's pipelines, each with its 'pipeline_id'."""
    latest = {}
    for p in _pipelines(number):
        for j in _jobs(p['id']):
            if j['name'] not in latest or j['id'] > latest[j['name']]['id']:
                latest[j['name']] = {**j, 'pipeline_id': p['id']}
    return list(latest.values())


def _result(job):
    if job['status'] == 'failed' and job.get('allow_failure'):
        return 'neutral'
    if job['status'] == 'manual' and not job.get('allow_failure'):
        return 'action_required'            # a blocking manual job: the pipeline waits for someone to start it
    return RESULT.get(job['status'], job['status'])


def _failed(job):
    """A job that fails the checks (failed or cancelled, without allow_failure)."""
    return job['status'] in ('failed', 'canceled') and not job.get('allow_failure')


def has_conflict(number):
    """True when the merge request can't be merged because it conflicts with its target branch."""
    m = _api(f'merge_requests/{number}')
    return m.get('state') == 'opened' and bool(m.get('has_conflicts'))


def wait_for_checks(number, appear_timeout_s=180, timeout_s=3600, interval_s=None):
    """Wait until every job of the head commit's newest pipeline has finished. `interval_s`: seconds between two looks
    (default: 5 for the first two minutes, then 10).
    Returns (passed, [(name, result, link)]); result is success, failure, skipped, ... or the job status on timeout.
    A merge request without a pipeline that conflicts with its target branch gives one row: ('merge conflict', 'conflict', link)."""
    start, jobs = time.time(), []
    while True:
        jobs = _checks(number)
        waited = time.time() - start
        if jobs and not any(j['status'] in RUNNING for j in jobs):
            break
        if (not jobs and waited > appear_timeout_s) or waited > timeout_s:
            break
        time.sleep(interval_s or (5 if waited < 120 else 10))
    if not jobs and has_conflict(number):
        return False, [('merge conflict', 'conflict', get_change_request(number)['url'])]
    rows = [(j['name'], _result(j), j['web_url']) for j in jobs] or [('(no checks reported)', 'missing', '')]
    return all(r[1] in ('success', 'skipped', 'neutral') for r in rows), rows


def _ts(v):
    return datetime.datetime.fromisoformat(v.replace('Z', '+00:00')) if v else None


def check_timings(number):
    """Each job of the head commit's newest pipeline, with when it started and how long it ran (L-030):
    [{'name', 'result', 'started' (aware datetime or None), 'run_s' (seconds or None)}]."""
    return [{'name': j['name'], 'result': _result(j), 'started': _ts(j.get('started_at')),
             'run_s': j.get('duration')} for j in _checks(number)]


def get_change_request(number):
    """{'number', 'title', 'url', 'branch', 'sha', 'body', 'state', 'merged', 'merge_sha'}"""
    m = _api(f'merge_requests/{number}')
    merged = m['state'] == 'merged'
    return {**_cr(m), 'body': m.get('description') or '', 'state': 'open' if m['state'] == 'opened' else 'closed',
            'merged': merged, 'merge_sha': _merge_sha(m) if merged else None}


def list_comments(number):
    """Comments on the change request, oldest first: [{'author', 'body', 'at'}]. GitLab's system notes are left out."""
    notes = _api(f'merge_requests/{number}/notes?sort=asc&order_by=created_at&per_page=100')
    return [{'author': n['author']['username'], 'body': n.get('body') or '', 'at': n['created_at']}
            for n in notes if not n.get('system')]


def _job_log(job_id):
    """A job's log as plain text, without colour codes and section markers."""
    try:
        text = _api(f'jobs/{job_id}/trace', raw=True).decode(errors='replace')
    except RuntimeError as e:
        return f'(could not fetch the log of job {job_id}: {str(e)[:300]})'
    return SECTION.sub('', ANSI.sub('', text))


def failed_check_logs(number, max_lines=150, order=None):
    """Log tails of the failed jobs on the merge request's head commit, then the failing test cases with their
    messages from those pipelines' test reports (JUnit reports the jobs declare), sorted by
    `order(name)`, lowest first."""
    jobs = [j for j in _checks(number) if _failed(j)]
    out = [f"### {j['name']} ({_result(j)})\n" + '\n'.join(_job_log(j['id']).splitlines()[-max_lines:]) for j in jobs]
    cases = _failed_test_cases(_pipelines_of(jobs), order)
    if cases:
        out.append('### Failing test cases (the pipelines\' JUnit test reports)\n' + cases)
    return '\n\n'.join(out)


def failed_tests(number):
    """The failing tests of the merge request's head pipelines: [{'class', 'name', 'kind', 'message', 'stack'}]; empty when they
    have no test report or it can't be read."""
    return _read_failed_tests(_pipelines_of([j for j in _checks(number) if _failed(j)]))[0]


def _pipelines_of(jobs):
    return list(dict.fromkeys(j['pipeline_id'] for j in jobs))


def _failed_test_cases(pipelines, order=None):
    tests, notes = _read_failed_tests(pipelines)
    return '\n'.join(x for x in (listing(tests, order), *notes) if x)


def _read_failed_tests(pipelines):
    """([test], [note]) from the test reports of these pipelines. GitLab has no message of its own: it is the first line."""
    tests, notes = [], []
    for pipeline_id in pipelines:
        try:
            report = _api(f'pipelines/{pipeline_id}/test_report')
        except RuntimeError as e:
            notes.append(f'(could not read the test report of pipeline {pipeline_id}: {str(e)[:200]})')
            continue
        for suite in (report or {}).get('test_suites') or []:
            for tc in suite.get('test_cases') or []:
                if tc.get('status') in ('failed', 'error'):
                    said = [l for l in (tc.get('stack_trace') or tc.get('system_output') or '').strip().splitlines() if l.strip()]
                    tests.append({'class': tc.get('classname', '?'), 'name': tc.get('name', '?'), 'kind': tc['status'],
                                  'message': said[0].strip() if said else '', 'stack': said[1:]})
    return tests, notes


def _run(p):
    status = 'completed' if p['status'] not in UNFINISHED else p['status']
    conclusion = RESULT.get(p['status']) if status == 'completed' else None
    return {'id': str(p['id']), 'name': p.get('name') or p.get('source'), 'url': p.get('web_url'), 'status': status,
            'conclusion': conclusion, 'head_sha': p.get('sha'), 'head_branch': p.get('ref'), 'event': p.get('source')}


def run_info(run_id):
    """One pipeline run: {'id', 'name', 'url', 'status', 'conclusion', 'head_sha', 'head_branch', 'event'}.
    `status` is 'completed' once it has finished."""
    return _run(_api(f'pipelines/{run_id}'))


def recent_runs(workflow, branch, limit=10):
    """The newest finished pipelines named `workflow` (`*`: any) on `branch`, newest first, at most `limit`."""
    q = {'ref': branch, 'scope': 'finished', 'order_by': 'id', 'sort': 'desc', 'per_page': min(limit, 100)}
    if workflow and workflow != '*':
        q['name'] = workflow
    return [run_info(p['id']) for p in _api('pipelines?' + urllib.parse.urlencode(q))]


def latest_run(workflow, branch):
    """The newest finished pipeline named `workflow` (`*`: any) on `branch`, as run_info gives it, or None."""
    runs = recent_runs(workflow, branch, limit=1)
    return runs[0] if runs else None


def download_test_results(run_id, dest, patterns=('*results*',)):
    """Download the artifacts of the pipeline's jobs whose names match `patterns` into dest/<job name>/. Returns None,
    or a short note when nothing could be downloaded."""
    got, notes = 0, []
    for j in _jobs(run_id):
        if not any(fnmatch.fnmatch(j['name'], pat) for pat in patterns) or not j.get('artifacts_file'):
            continue
        try:
            data = _api(f"jobs/{j['id']}/artifacts", raw=True)
            target = os.path.join(dest, re.sub(r'[^\w.-]+', '_', j['name']))
            os.makedirs(target, exist_ok=True)
            zipfile.ZipFile(io.BytesIO(data)).extractall(target)
            got += 1
        except (RuntimeError, zipfile.BadZipFile) as e:
            notes.append(f"{j['name']}: {str(e)[:150]}")
    if got:
        return None
    return '; '.join(notes) or f'no job of pipeline {run_id} matching {", ".join(patterns)} has artifacts'


def merge_change_request(number, title, sha, method='squash'):
    """Merge the change request, only if its head is still `sha`: squashed, or with a merge commit (`method='merge'`), which keeps
    its commits and their titles. Returns the merge commit's sha."""
    how = {'squash': False, 'merge_commit_message': title} if method == 'merge' else {'squash': True, 'squash_commit_message': title}
    m = _api(f'merge_requests/{number}/merge', 'PUT', {**how, 'sha': sha})
    for _ in range(30):                     # the merge can finish a moment after the call returns
        if m.get('state') == 'merged' and _merge_sha(m):
            return _merge_sha(m)
        time.sleep(2)
        m = _api(f'merge_requests/{number}')
    raise RuntimeError(f"merge request !{number} did not report a merge commit (state: {m.get('state')})")


def rerun_failed_jobs(number):
    """Retry the failed or cancelled jobs on the merge request's head commit (pipeline retry, only for the pipelines with
    a job that fails the checks). Returns the number of pipelines retried (0 if nothing had failed)."""
    pipelines = sorted({j['pipeline_id'] for j in _checks(number) if _failed(j)})
    for pid in pipelines:
        _api(f'pipelines/{pid}/retry', 'POST')
    return len(pipelines)


# ---------------------------------------------------------------- the protected branch's own runs (hands-off run mode)
def close_change_request(number):
    """Close the merge request without merging it."""
    _api(f'merge_requests/{number}', 'PUT', {'state_event': 'close'})


def commit_runs(sha):
    """Every pipeline on a commit of the protected branch, finished or not, newest first, as run_info gives them."""
    return [run_info(p['id']) for p in sorted(_api(f'pipelines?sha={sha}&per_page=100'), key=lambda p: -p['id'])]


def rerun_run(run_id):
    """Retry the failed or cancelled jobs of one pipeline."""
    _api(f'pipelines/{run_id}/retry', 'POST')


def run_logs(run_id, max_lines=150):
    """Log tails of one pipeline's failed jobs, then its failing test cases, as failed_check_logs gives them."""
    out = [f"### {j['name']} ({_result(j)})\n" + '\n'.join(_job_log(j['id']).splitlines()[-max_lines:])
           for j in _jobs(run_id) if _failed(j)]
    cases = _failed_test_cases([run_id])
    return '\n\n'.join(out + (["### Failing test cases (the pipeline's JUnit test reports)\n" + cases] if cases else []))


def start_run(workflow, branch, inputs=None, timeout_s=120):
    """Start a pipeline on `branch` with `inputs` as its variables; returns it as run_info gives it. GitLab has one pipeline
    definition, so `workflow` reaches it as the variable SDLC_WORKFLOW, for its `rules` to choose the jobs."""
    variables = [{'key': k, 'value': str(v)} for k, v in {'SDLC_WORKFLOW': workflow, **(inputs or {})}.items()]
    return _run(_api('pipeline', 'POST', {'ref': branch, 'variables': variables}))
