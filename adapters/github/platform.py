"""GitHub platform adapter for sdlc/run: change requests and pipeline checks through the GitHub CLI's REST calls
(`gh api`), signed in as the human. Run from inside the repository ({owner}/{repo} come from its remote).
Another git platform provides a module with the same functions (e.g. adapters/gitlab/platform.py)."""
import json, os, re, subprocess, sys, time

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'sdlc', 'tools'))
from failing_cases import listing  # noqa: E402

REPO = 'repos/{owner}/{repo}'


def _api(path, *args, method=None):
    cmd = ['gh', 'api', path, *args] + (['-X', method] if method else [])
    p = subprocess.run(cmd, capture_output=True, text=True)
    if p.returncode != 0:
        raise RuntimeError(f"gh api {path}: {p.stderr.strip() or p.stdout.strip()}")
    return json.loads(p.stdout or 'null')


def _cr(p):
    return {'number': p['number'], 'title': p['title'], 'url': p['html_url'], 'branch': p['head']['ref'],
            'sha': p['head']['sha']}


def list_change_requests():
    """All open change requests: [{'number', 'title', 'url', 'branch', 'sha'}]."""
    return [_cr(p) for p in _api(f'{REPO}/pulls?state=open&per_page=100')]


def find_change_request(branch):
    """The open change request for this branch, or None."""
    return next((c for c in list_change_requests() if c['branch'] == branch), None)


def list_merged_change_requests(limit=100):
    """The most recently closed change requests that were merged, newest first:
    [{'number', 'title', 'url', 'branch', 'sha', 'merge_sha', 'merged_at'}]."""
    pulls = _api(f'{REPO}/pulls?state=closed&sort=updated&direction=desc&per_page={min(limit, 100)}')
    return [{**_cr(p), 'merge_sha': p.get('merge_commit_sha'), 'merged_at': p.get('merged_at')}
            for p in pulls if p.get('merged_at')]


def open_change_request(branch, base, title, body_file):
    """Open a change request and return it."""
    return _cr(_api(f'{REPO}/pulls', '-f', f'title={title}', '-f', f'head={branch}', '-f', f'base={base}',
                    '-F', f'body=@{body_file}', method='POST'))


def update_change_request(number, body_file):
    """Replace the change request's description with the file's text."""
    _api(f'{REPO}/pulls/{number}', '-F', f'body=@{body_file}', method='PATCH')


def comment(number, body_file):
    _api(f'{REPO}/issues/{number}/comments', '-F', f'body=@{body_file}', method='POST')


def _latest_check_runs(sha):
    """The newest check run of each check name on a commit. A commit keeps the check runs of every pipeline run on it:
    when a fix adds no commit (the agent changed nothing) and the pipeline runs again, for example after the change
    request is reopened, the earlier, failed runs stay listed next to the new ones (PLAN-001/TASK-18)."""
    latest = {}
    for r in _api(f'{REPO}/commits/{sha}/check-runs?per_page=100')['check_runs']:
        key = r['name']
        if key not in latest or r['id'] > latest[key]['id']:
            latest[key] = r
    return list(latest.values())


# Seconds between two looks at a pipeline: a bookkeeping change's pipeline takes about 35 s, so look often at first. An hour
# of waiting costs about 370 requests of the 5,000 an hour GitHub allows a signed-in user.
POLL_FIRST_S, POLL_S, POLL_FIRST_FOR_S = 5, 10, 120
POLL_ERRORS = 5        # calls in a row that may fail (a lost connection) before the wait gives up
CONFLICT_SETTLE_S = 20  # how long a conflict has to last: right after a push GitHub can still report the old head's
RUN_SETTLE_S = 60      # how long to believe a workflow run that isn't completed though all its checks are


def _workflows_finished(sha):
    """True when every workflow run on the commit has completed, or when that can't be read. A job that `needs` others gets
    its check run only after they end (on fitness-tracker, 20 s later), so in between every check listed has finished."""
    try:
        runs = _api(f'{REPO}/actions/runs?head_sha={sha}&per_page=100')
    except RuntimeError:
        return True
    return all(r.get('status') == 'completed' for r in (runs or {}).get('workflow_runs') or [])


def has_conflict(number):
    """True when the change request can't be merged because it conflicts with its target branch. GitHub works this out in the
    background: until it has, the answer is False."""
    p = _api(f'{REPO}/pulls/{number}')
    return p.get('state') == 'open' and p.get('mergeable') is False


def wait_for_checks(number, appear_timeout_s=180, timeout_s=3600, interval_s=None):
    """Wait until every check run on the change request's head commit has finished, and no job is still to come.
    `interval_s`: seconds between two looks (default: POLL_FIRST_S, later POLL_S).
    GitHub starts no pull request workflow while the change request conflicts with its target branch: then the only row is
    ('merge conflict', 'conflict', link).
    Returns (passed, [(name, result, link)]); result is success, failure, skipped, ... or pending on timeout."""
    cr = _cr(_api(f'{REPO}/pulls/{number}'))
    sha = cr['sha']
    start, errors, settled, conflict = time.time(), 0, None, None
    runs = []
    while True:
        waited = time.time() - start
        pause = interval_s or (POLL_FIRST_S if waited < POLL_FIRST_FOR_S else POLL_S)
        try:
            runs = _latest_check_runs(sha)
            conflict = None if runs or not has_conflict(number) else waited if conflict is None else conflict
            errors = 0
        except RuntimeError:
            errors += 1
            if errors > POLL_ERRORS:
                raise
            time.sleep(pause)
            continue
        # A run with a conclusion has finished, even when GitHub still reports its status as in_progress
        # (seen on a short job of pr-pipeline: conclusion success and completed_at set, status stuck at in_progress).
        if runs and all(r['status'] == 'completed' or r.get('conclusion') for r in runs):
            settled = settled if settled is not None else waited
            if _workflows_finished(sha) or waited - settled >= RUN_SETTLE_S:
                break
        else:
            settled = None
        if conflict is not None and waited - conflict >= CONFLICT_SETTLE_S:
            return False, [('merge conflict', 'conflict', cr['url'])]
        if (not runs and conflict is None and waited > appear_timeout_s) or waited > timeout_s:
            break
        time.sleep(pause)
    rows = [(r['name'], r['conclusion'] or r['status'], r['html_url']) for r in runs] or [('(no checks reported)', 'missing', '')]
    return all(r[1] in ('success', 'skipped', 'neutral') for r in rows), rows


def _ts(v):
    import datetime
    return datetime.datetime.fromisoformat(v.replace('Z', '+00:00')) if v else None


def check_timings(number):
    """Each check run on the change request's head commit (the newest per name), with when it started and how long it
    ran: [{'name', 'result', 'started' (aware datetime or None), 'run_s' (seconds or None)}]. For measuring only
    (sdlc/run's Timings lines, L-030); an adapter without it gives sdlc/run the wall-clock wait alone."""
    sha = _cr(_api(f'{REPO}/pulls/{number}'))['sha']
    rows = []
    for r in _latest_check_runs(sha):
        start, end = _ts(r.get('started_at')), _ts(r.get('completed_at'))
        rows.append({'name': r['name'], 'result': r.get('conclusion') or r.get('status'), 'started': start,
                     'run_s': (end - start).total_seconds() if start and end else None})
    return rows


def get_change_request(number):
    """{'number', 'title', 'url', 'branch', 'sha', 'body', 'state', 'merged', 'merge_sha'}"""
    p = _api(f'{REPO}/pulls/{number}')
    return {**_cr(p), 'body': p.get('body') or '', 'state': p['state'], 'merged': bool(p.get('merged')),
            'merge_sha': p.get('merge_commit_sha') if p.get('merged') else None}


def list_comments(number):
    """Comments on the change request, oldest first: [{'author', 'body', 'at'}]."""
    return [{'author': c['user']['login'], 'body': c['body'] or '', 'at': c['created_at']}
            for c in _api(f'{REPO}/issues/{number}/comments?per_page=100')]


ANSI = re.compile(r'\x1b\[[0-9;?]*[ -/]*[@-~]')
LOG_TIME = re.compile(r'^\ufeff?\d{4}-\d\d-\d\dT\S+Z ?')   # each line of a job log starts with its time


def _job_log(job_id):
    """A job's log as plain text. GitHub's job logs carry ANSI colour codes, and newer gh versions refuse to print a
    response with escape sequences unless given --allow-escape-sequences (older ones don't know that flag). Colour codes
    are stripped either way, so the agents and the comments get plain text."""
    url = f"{REPO}/actions/jobs/{job_id}/logs"
    p = subprocess.run(['gh', 'api', '--allow-escape-sequences', url], capture_output=True, text=True)
    if p.returncode != 0 and 'allow-escape-sequences' in (p.stderr or '') and 'unknown flag' in (p.stderr or ''):
        p = subprocess.run(['gh', 'api', url], capture_output=True, text=True)
    if p.returncode != 0:
        return f"(could not fetch the log of job {job_id}: {(p.stderr or '').strip()[:300]})"
    return ANSI.sub('', p.stdout)


def _failed_runs(number):
    """(the failed check runs on the change request's head commit, the ids of their workflow runs)"""
    checks, runs = [], []
    for r in _latest_check_runs(_cr(_api(f'{REPO}/pulls/{number}'))['sha']):
        if r.get('conclusion') in ('failure', 'timed_out', 'cancelled'):
            checks.append(r)
            m = re.search(r'/actions/runs/(\d+)', r.get('details_url') or '')
            if m and m.group(1) not in runs:
                runs.append(m.group(1))
    return checks, runs


def failed_check_logs(number, max_lines=150, order=None):
    """Log tails of the failed checks on the change request's head commit (GitHub Actions jobs), then the failing test
    cases with their messages from the runs' JUnit XML artifacts (`test-results-*`), sorted by
    `order(name)`, lowest first. A job log names a failed test but not why it failed, so without the XML an agent can only guess
    (PLAN-001/TASK-46 guessed twice at TC-8.4.1)."""
    checks, runs = _failed_runs(number)
    out = []
    for r in checks:
        lines = [LOG_TIME.sub('', l) for l in _job_log(r['id']).splitlines()]
        out.append(f"### {r['name']} ({r['conclusion']})\n" + '\n'.join(lines[-max_lines:]))
    cases = _failed_test_cases(runs, order)
    if cases:
        out.append('### Failing test cases (JUnit XML from the test-results artifacts)\n' + cases)
    return '\n\n'.join(out)


def failed_tests(number):
    """The failing tests of the failed checks on the change request's head commit: [{'class', 'name', 'kind', 'message',
    'stack'}]; empty when the runs have no test results or they can't be read."""
    return _read_failed_tests(_failed_runs(number)[1])[0]


def _failed_test_cases(runs, order=None):
    """The failing tests of these workflow runs as text (failing_cases.listing), and a one-line note for a run whose results
    can't be downloaded; an empty string when the runs have none."""
    tests, notes = _read_failed_tests(runs)
    return '\n'.join(x for x in (listing(tests, order), *notes) if x)


def _read_failed_tests(runs):
    """([test], [note]) from the `test-results-*` artifacts (JUnit XML) of these workflow runs."""
    import glob, shutil, tempfile
    import xml.etree.ElementTree as ET
    tests, notes = [], []
    for run in runs:
        tmp = tempfile.mkdtemp(prefix=f'sdlc-run-{run}-')
        try:
            p = subprocess.run(['gh', 'run', 'download', run, '-p', 'test-results-*', '-D', tmp],
                               capture_output=True, text=True)
            if p.returncode != 0:
                err = (p.stderr or p.stdout or '').strip()
                if 'no artifact' not in err.lower() and 'no valid artifacts' not in err.lower():
                    notes.append(f"(could not download the test results of run {run}: {err[:200]})")
                continue
            for f in sorted(glob.glob(os.path.join(tmp, '**', '*.xml'), recursive=True)):
                try:
                    root = ET.parse(f).getroot()
                except ET.ParseError:
                    continue
                for tc in root.iter('testcase'):
                    for bad in [*tc.findall('failure'), *tc.findall('error')]:
                        tests.append({'class': tc.get('classname', '?'), 'name': tc.get('name', '?'), 'kind': bad.tag,
                                      'message': (bad.get('message') or '').strip(),
                                      'stack': [l for l in (bad.text or '').strip().splitlines() if l.strip()]})
                        break
        finally:
            shutil.rmtree(tmp, ignore_errors=True)
    return tests, notes


def run_info(run_id):
    """One pipeline run (a GitHub Actions workflow run): {'id', 'name', 'url', 'status', 'conclusion', 'head_sha',
    'head_branch', 'event'}. `status` is 'completed' once it has finished."""
    r = _api(f'{REPO}/actions/runs/{run_id}')
    return {'id': str(r['id']), 'name': r.get('name'), 'url': r.get('html_url'), 'status': r.get('status'),
            'conclusion': r.get('conclusion'), 'head_sha': r.get('head_sha'), 'head_branch': r.get('head_branch'),
            'event': r.get('event')}


def latest_run(workflow, branch):
    """The newest finished run of a workflow (its file name, e.g. deploy.yml) on `branch`, as run_info gives it, or
    None. Scheduled and manually started runs count too (the nightly run, a pipeline started on the branch)."""
    runs = _api(f'{REPO}/actions/workflows/{workflow}/runs?branch={branch}&status=completed&per_page=1')
    r = (runs or {}).get('workflow_runs') or []
    return run_info(r[0]['id']) if r else None


def recent_runs(workflow, branch, limit=10):
    """The newest finished runs of a workflow on `branch`, newest first, as run_info gives them (at most `limit`)."""
    runs = _api(f'{REPO}/actions/workflows/{workflow}/runs?branch={branch}&status=completed&per_page={min(limit, 100)}')
    return [run_info(r['id']) for r in (runs or {}).get('workflow_runs') or []]


def download_test_results(run_id, dest, patterns=('*results*',)):
    """Download a pipeline run's test-result artifacts (JUnit XML) into `dest`: `test-results-*` of the PR pipeline,
    `acceptance-dev-results` of the post-deployment job, `acceptance-ios-results` of the nightly run. Returns None, or
    a short note when nothing could be downloaded."""
    cmd = ['gh', 'run', 'download', str(run_id), '-D', dest]
    for pat in patterns:
        cmd += ['-p', pat]
    p = subprocess.run(cmd, capture_output=True, text=True)
    return None if p.returncode == 0 else ((p.stderr or p.stdout or '').strip()[:300] or 'gh run download failed')


# GitHub's refusal while a required check hasn't finished on the head; one that failed reads "is failing".
CHECK_PENDING = re.compile(r'required status checks? .*?\b(is|are) (expected|pending|queued|waiting|in progress)', re.I)
MERGE_WAIT_S, MERGE_RETRY_S = 1800, 10


def merge_change_request(number, title, sha, method='squash'):
    """Merge the change request, only if its head is still `sha`: squashed, or with a merge commit (`method='merge'`), which keeps
    its commits and their titles. Returns the merge commit's sha. While GitHub
    refuses because a required check hasn't finished, wait and try again; any other refusal raises at once."""
    start = time.time()
    while True:
        try:
            return _api(f'{REPO}/pulls/{number}/merge', '-f', f'merge_method={method}', '-f', f'commit_title={title}',
                        '-f', f'sha={sha}', method='PUT')['sha']
        except RuntimeError as e:
            if not CHECK_PENDING.search(str(e)) or time.time() - start > MERGE_WAIT_S:
                raise
        print(f'#{number}: a required check has not finished; trying the merge again in {MERGE_RETRY_S} s', flush=True)
        time.sleep(MERGE_RETRY_S)


def rerun_failed_jobs(number):
    """Re-run the failed or cancelled jobs on the change request's head commit. Returns the number of workflow runs
    re-run (0 if nothing had failed)."""
    sha = _cr(_api(f'{REPO}/pulls/{number}'))['sha']
    runs = set()
    for r in _latest_check_runs(sha):
        if r.get('conclusion') in ('failure', 'cancelled', 'timed_out', 'startup_failure', 'stale'):
            m = re.search(r'/actions/runs/(\d+)', r.get('details_url') or '')
            if m:
                runs.add(m.group(1))
    for run in runs:
        _api(f'{REPO}/actions/runs/{run}/rerun-failed-jobs', method='POST')
    return len(runs)


# ---------------------------------------------------------------- the protected branch's own runs (hands-off run mode)
def close_change_request(number):
    """Close the change request without merging it."""
    _api(f'{REPO}/pulls/{number}', '-f', 'state=closed', method='PATCH')


def commit_runs(sha):
    """Every workflow run on a commit of the protected branch, finished or not, newest first, as run_info gives them."""
    runs = _api(f'{REPO}/actions/runs?head_sha={sha}&per_page=100')
    return [{'id': str(r['id']), 'name': r.get('name'), 'url': r.get('html_url'), 'status': r.get('status'),
             'conclusion': r.get('conclusion'), 'head_sha': r.get('head_sha'), 'head_branch': r.get('head_branch'),
             'event': r.get('event')} for r in (runs or {}).get('workflow_runs') or []]


def rerun_run(run_id):
    """Run the failed or cancelled jobs of one workflow run again."""
    _api(f'{REPO}/actions/runs/{run_id}/rerun-failed-jobs', method='POST')


def run_logs(run_id, max_lines=150):
    """Log tails of one workflow run's failed jobs, then its failing test cases, as failed_check_logs gives them."""
    out = []
    for j in (_api(f'{REPO}/actions/runs/{run_id}/jobs?per_page=100') or {}).get('jobs') or []:
        if j.get('conclusion') in ('failure', 'timed_out', 'cancelled'):
            lines = [LOG_TIME.sub('', l) for l in _job_log(j['id']).splitlines()]
            out.append(f"### {j['name']} ({j['conclusion']})\n" + '\n'.join(lines[-max_lines:]))
    cases = _failed_test_cases([str(run_id)])
    return '\n\n'.join(out + (['### Failing test cases (JUnit XML)\n' + cases] if cases else []))


def start_run(workflow, branch, inputs=None, timeout_s=120):
    """Start a workflow (its file name, with a workflow_dispatch trigger) on `branch` with `inputs`; returns the new run as
    run_info gives it. GitHub's answer names no run, so it is the first manual run that wasn't there before."""
    url = f'{REPO}/actions/workflows/{workflow}/runs?branch={branch}&event=workflow_dispatch&per_page=20'
    before = {r['id'] for r in (_api(url) or {}).get('workflow_runs') or []}
    args = [x for k, v in (inputs or {}).items() for x in ('-f', f'inputs[{k}]={v}')]
    _api(f'{REPO}/actions/workflows/{workflow}/dispatches', '-f', f'ref={branch}', *args, method='POST')
    start = time.time()
    while time.time() - start < timeout_s:
        time.sleep(3)
        new = [r['id'] for r in (_api(url) or {}).get('workflow_runs') or [] if r['id'] not in before]
        if new:
            return run_info(min(new))
    raise RuntimeError(f'{workflow} was started on {branch}, but no new run showed up in {timeout_s} s')
