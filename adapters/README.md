# Adapters

Connect the platform-agnostic core (`sdlc/`) to one agent runtime or git platform. Every adapter is thin: it
converts the runtime's own data into the core's neutral formats and calls the core tools. The core never imports
an adapter.

| Adapter | Does | Status |
|---|---|---|
| `claude-code/run_agent.py` | Runs one agent headless (`claude -p`) in its task worktree with fixed permissions, and always logs its usage through `log_usage.py`; a resumed session logs only what the run added (L-049) | ready (test on the Mac); resumed-session usage tested offline (`tests/test_agent_usage.py`) |
| `claude-code/log_usage.py` | Converts a `claude -p --output-format json` result into a usage entry (`sdlc/tools/usage_log.py`); `--baseline` subtracts a resumed session's earlier runs | ready |
| `claude-code/session_usage.py` | Usage of an interactive Claude Code session per step, for the Claude Code mode (`.claude/skills/sdlc/`): `begin` / `end` around a step, priced with `prices.yaml` (overridable in `sdlc/run.yaml → prices`); SessionStart and SessionEnd hooks in `settings.example.json` | ready, tested offline (`tests/test_session_usage.py`); first real use: personal-website |
| `claude-code/` agent pointer files, pipeline wiring | Start agents from `sdlc/agents/` cards with their context packet; post review summaries | to build in PLAN-001/TASK-2 |
| `github/platform.py` | Change requests (open, update the description, merge), comments and pipeline checks for `sdlc/run`, through `gh api` (REST) as the human; pipeline runs and their test results (`run_info`, `download_test_results`) for `sdlc/run close`; each check's start and run time (`check_timings`, optional) for the Timings lines; for the hands-off run mode, the runs of a commit, their logs, re-runs, starting a workflow and closing a change request (`commit_runs`, `run_logs`, `rerun_run`, `start_run`, `close_change_request`) | ready (S1–S7, close), tested offline (`tests/test_github_platform.py`) |
| `github/` (rest) | Pipeline definitions, review-record and usage-ledger commits after merge | to build in PLAN-001/TASK-2 / TASK-5 |
| `gitlab/platform.py` | The same functions as `github/platform.py` for GitLab (gitlab.com or self-managed), through its REST API v4 with a token in `GITLAB_TOKEN` (scope `api`): merge requests, notes, the jobs of the head commit's newest pipeline as checks, the pipeline's JUnit test report for failing cases, pipelines by name (`workflow: name:`) for acceptance, job artifacts by job name. Select it with `adapters.platform: adapters/gitlab/platform.py` in `sdlc/run.yaml`; include `sdlc/ci/gitlab-ci.yml` in the product's `.gitlab-ci.yml` | ready, tested offline (`tests/test_gitlab_platform.py`); first real use: personal-website |
| `copilot/` | A second agent runtime, to prove portability | later |
