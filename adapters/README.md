# Adapters

Connect the platform-agnostic core (`sdlc/`) to one agent runtime or git platform. Every adapter is thin: it
converts the runtime's own data into the core's neutral formats and calls the core tools. The core never imports
an adapter.

| Adapter | Does | Status |
|---|---|---|
| `claude-code/run_agent.py` | Runs one agent headless (`claude -p`) in its task worktree with fixed permissions, and always logs its usage through `log_usage.py` | ready (test on the Mac) |
| `claude-code/log_usage.py` | Converts a `claude -p --output-format json` result into a usage entry (`sdlc/tools/usage_log.py`) | ready |
| `claude-code/` agent pointer files, pipeline wiring | Start agents from `sdlc/agents/` cards with their context packet; post review summaries | to build in PLAN-001/TASK-2 |
| `github/platform.py` | Change requests (open, update the description, merge), comments and pipeline checks for `sdlc/run`, through `gh api` (REST) as the human; pipeline runs and their test results (`run_info`, `download_test_results`) for `sdlc/run close`; each check's start and run time (`check_timings`, optional) for the Timings lines | ready (S1–S7, close) |
| `github/` (rest) | Pipeline definitions, review-record and usage-ledger commits after merge | to build in PLAN-001/TASK-2 / TASK-5 |
| `gitlab/`, `copilot/` | Second adapter set, to prove portability | later |
