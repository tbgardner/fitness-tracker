#!/usr/bin/env python3
"""Claude Code adapter: run ONE agent headless with the Claude Code CLI and log its usage (orchestrator card: every
agent run goes through run_agent; a run without a usage entry is a failed step).

"Headless" = `claude -p`: the agent works through its brief from start to finish with no chat and no questions to a
human, so what it may do is fixed up front (Permissions below).

Fresh run (a new agent with only its context packet):
  run_agent.py --packet packets/TASK-12.md --worktree ../wt/TASK-12 \
      --subject PLAN-001/TASK-12 --phase implementation --role coder@2 [--model <id>]
Resume the same agent (pipeline failure or review findings, conventions: Review rounds):
  run_agent.py --resume <session-id> --message findings.md --worktree ../wt/TASK-12 \
      --subject PLAN-001/TASK-12 --phase implementation --role coder@2 --round 2
Test the setup (one short call; logs an entry with phase orchestration, then delete sdlc/usage/product.yaml to drop it):
  run_agent.py --test --subject framework

Permissions (agreed 2026-11-30): file edits and shell commands; the shell starts in the task's worktree. Not allowed:
git push, the GitHub/GitLab CLIs, web search and web fetch (use --allow-web to permit the two web tools for one run).
Pushing and change requests are done by the orchestrator (sdlc/run) with the human's credentials.
Known limit: the CLI's tool rules can't confine shell commands to the worktree or block network access by package
tools; the agent card tells it to stay in its worktree, and check_change.py catches changes outside the task's paths.

Usage of a resumed session: the CLI reports the whole session's tokens and cost, earlier runs included, so the entry
and the summary's cost hold only what this run added: the session's last result is kept in .sdlc/agent-sessions/
<session-id>.json (outside git) and passed to log_usage.py as --baseline (L-049).

Output: the agent's final report on stdout, a usage line on stderr, the raw CLI result in <worktree>/.sdlc/runs/.
Exit code: 0 if the agent finished and its usage entry was written; 1 otherwise (the step failed)."""
import argparse, datetime, glob, hashlib, json, os, shutil, subprocess, sys, time

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, '..', '..'))
SESSIONS = os.path.join(ROOT, '.sdlc', 'agent-sessions')
sys.path.insert(0, HERE)
from log_usage import load_result, run_delta   # noqa: E402


def session_baseline(session_id, runs, exclude):
    """The last result of agent session `session_id`: the copy kept in SESSIONS, else the newest raw result of that
    session in `runs` (a run from before the copies were kept). None if there is neither."""
    kept = os.path.join(SESSIONS, f'{session_id}.json')
    if os.path.isfile(kept):
        return kept
    for raw in sorted(glob.glob(os.path.join(runs, '*.json')), reverse=True):
        if os.path.abspath(raw) == os.path.abspath(exclude):
            continue
        try:
            if load_result(raw).get('session_id') == session_id:
                return raw
        except (ValueError, StopIteration, OSError, AttributeError):
            continue
    return None

ALLOWED = ['Read', 'Edit', 'Write', 'Glob', 'Grep', 'Bash', 'TodoWrite']
DENIED = ['Bash(git push:*)', 'Bash(gh:*)', 'Bash(glab:*)', 'WebSearch', 'WebFetch', 'Task', 'Agent']

ap = argparse.ArgumentParser(description=__doc__.split('\n')[0])
ap.add_argument('--packet', help='context packet (fresh run)')
ap.add_argument('--resume', metavar='SESSION_ID', help='resume this agent session')
ap.add_argument('--message', help='file with the message for a resumed agent (findings, pipeline failure)')
ap.add_argument('--extra', help='file appended to a fresh run\'s prompt after the packet (inputs of this run, e.g. a diff)')
ap.add_argument('--worktree', help="the task's git worktree; the agent works there")
ap.add_argument('--subject', required=True, help='PLAN-NNN/TASK-n (or a Brief id for --test)')
ap.add_argument('--phase', default='implementation', help='implementation | review | ...')
ap.add_argument('--role', default='test@0', help='role card and version, e.g. coder@2')
ap.add_argument('--round', type=int)
ap.add_argument('--model', help='model id or alias; default: the CLI default')
ap.add_argument('--allow-web', action='store_true', help='also allow WebSearch and WebFetch for this run')
ap.add_argument('--test', action='store_true', help='one short call to check sign-in and usage logging')
ap.add_argument('--packet-hash', help="hash to log for the packet (default: sha256 of the packet file); sdlc/run passes build_context.py's hash")
ap.add_argument('--summary-out', help="also write {session_id, is_error, result, cost_usd (this run's), usage_logged, raw} as JSON here")
a = ap.parse_args()

if a.test:
    prompt, cwd, packet_hash, a.phase, a.role = 'Reply with exactly the word OK.', ROOT, None, 'orchestration', 'run_agent-test@1'
elif a.resume:
    if not (a.message and a.worktree):
        ap.error('--resume needs --message and --worktree')
    prompt, cwd, packet_hash = open(a.message, encoding='utf-8').read(), a.worktree, None
else:
    if not (a.packet and a.worktree):
        ap.error('a fresh run needs --packet and --worktree')
    packet = open(a.packet, encoding='utf-8').read()
    packet_hash = a.packet_hash or hashlib.sha256(packet.encode('utf-8')).hexdigest()
    prompt = ('Your entire brief is the context packet below. Read it in full and follow it exactly: its rules, '
              f'your role card and the task. Work only in the current directory ({os.path.abspath(a.worktree)}), '
              'a git worktree already on the task branch. Commit your work there; do not push. End with your '
              'hand-over report as your role card requires.\n\n' + packet)
    if a.extra:
        prompt += '\n\n# Inputs for this run\n\n' + open(a.extra, encoding='utf-8').read()
    cwd = a.worktree

denied = [d for d in DENIED if not (a.allow_web and d in ('WebSearch', 'WebFetch'))]
cmd = ['claude', '-p', '--output-format', 'json', '--permission-mode', 'acceptEdits',
       '--allowedTools', *ALLOWED, '--disallowedTools', *denied]
if a.resume:
    cmd += ['--resume', a.resume]
if a.model:
    cmd += ['--model', a.model]

started = datetime.datetime.now(datetime.timezone.utc).strftime('%Y%m%dT%H%M%SZ')
t0 = time.monotonic()
proc = subprocess.run(cmd, input=prompt, capture_output=True, text=True, cwd=cwd)
took = round(time.monotonic() - t0)   # the CLI's duration_ms leaves out the turns before a background task's end (L-094)
runs = os.path.join(os.path.abspath(cwd), '.sdlc', 'runs')
os.makedirs(runs, exist_ok=True)
raw = os.path.join(runs, f'{started}-{a.subject.replace("/", "_")}-{a.phase}.json')
with open(raw, 'w', encoding='utf-8') as f:
    f.write(proc.stdout)
try:
    result = json.loads(proc.stdout)
except ValueError:
    sys.stderr.write(f'run_agent: the CLI returned no JSON (exit {proc.returncode}).\n{proc.stderr[-2000:]}\n')
    sys.exit(1)

baseline = None
if a.resume:
    baseline = session_baseline(a.resume, runs, raw)
    if not baseline:
        sys.stderr.write(f'run_agent: no earlier result of session {a.resume} found; its usage entry holds the whole '
                         'session, earlier runs included\n')
own, _ = run_delta(result, load_result(baseline) if baseline else None)

log = [sys.executable, os.path.join(HERE, 'log_usage.py'), raw, '--subject', a.subject, '--phase', a.phase,
       '--role', a.role, '--root', ROOT, '--runtime', 'Claude Code ' + subprocess.run(
           ['claude', '--version'], capture_output=True, text=True).stdout.split()[0], '--duration', str(took)]
if a.round:
    log += ['--round', str(a.round)]
if packet_hash:
    log += ['--packet', packet_hash]
if baseline:
    log += ['--baseline', baseline]
logged = subprocess.run(log).returncode == 0
if result.get('session_id'):   # after logging: it replaces the baseline that log_usage.py has just read
    os.makedirs(SESSIONS, exist_ok=True)
    shutil.copyfile(raw, os.path.join(SESSIONS, f"{result['session_id']}.json"))

if a.summary_out:
    with open(a.summary_out, 'w', encoding='utf-8') as f:
        json.dump({'session_id': result.get('session_id'), 'is_error': bool(result.get('is_error')),
                   'result': result.get('result') or '', 'cost_usd': own.get('total_cost_usd'),
                   'duration_s': took, 'usage_logged': logged, 'raw': raw}, f)
print(result.get('result') or '')
cost = own.get('total_cost_usd')
sys.stderr.write(f"run_agent: session {result.get('session_id')}, {result.get('num_turns')} turns, "
                 f"{took}s, cost {cost} USD (estimate), "
                 f"usage {'logged' if logged else 'NOT LOGGED'}, raw result {raw}\n")
sys.exit(0 if logged and not result.get('is_error') else 1)
