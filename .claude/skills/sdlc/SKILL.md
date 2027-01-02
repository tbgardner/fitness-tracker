---
name: sdlc
description: Run a step of this repository's SDLC framework (constitution, Brief, Change proposal, Test design, Architecture, UX design, Plan, a Plan task, review, acceptance, fast lane) with Claude Code itself instead of sdlc/run. Use for "write/draft/revise BRF-…/CP-…/ARCH-…/UXD-…/PLAN-…", "implement/review TASK-n", "approve …", or "what's next" in a repository that has sdlc/framework.lock.yaml.
---

# SDLC framework, run by Claude Code

This repository follows the SDLC framework in `sdlc/` (start at `sdlc/README.md`; rules in `sdlc/conventions.md`). In
this mode **you** do what `sdlc/run` would otherwise do: you play the step's agent role, run its checker, and open a
change request for the human's approval. The artifacts, IDs, templates, checkers and gates are the same as with
`sdlc/run`; only the driver differs. Framework files (listed in `sdlc/framework.lock.yaml`) are never edited here.

## 1. Find the step
Read `sdlc/constitution.md` (cadence, standing answers §8) and run `python3 sdlc/tools/readiness.py` to see what is
waiting. Then pick the row for what the human asked:

| Step | Role card (`sdlc/agents/`) | Writes | Checker(s) | `phase` | Approves |
|---|---|---|---|---|---|
| 0 Constitution | constitution.md | `sdlc/constitution.md` | checklinks | constitution | tech lead (+ PM §1, §6) |
| 1 Brief | intake.md | `sdlc/artifacts/<feature>/BRF-NNN.md` | check_brief | intake | PM |
| 2 Change proposal | proposal.md | `CP-NNN.md` | check_proposal, check_supersedes | proposal | PM |
| 3a/3c Test design | test-design.md | `TST-NNN.yaml` | check_test | test_design | PM (cases), tech lead (strategy) |
| 3b Architecture | architecture.md | `ARCH-NNN.md` (+ openapi, data files) | check_architecture | architecture | tech lead |
| 3d UX design | ux.md | `UXD-NNN.md`, `UXD-NNN-theme.yaml`, mockups | check_ux | ux | PM |
| 4 Plan | planning.md | `PLAN-NNN.yaml` + `render_plan.py` view | check_plan | planning | tech lead |
| 5 Test task | implementation-test.md | tests in `acceptance_tests` | check_change | implementation | review step |
| 5 Code task | coder.md | code in the task's components | check_change, check_cases, pipeline | implementation | review step |
| 6 Review | reviewer.md | review record (`templates/review.yaml`) | the card's outcome rule | review | merge rules |
| 7a Feature folder (`sdlc/run consolidate`) | proposal.md (consolidation mode) | `sdlc/features/<feature>/` | build_feature, check_feature | proposal | PM |
| FLC | fastlane.md | `FLC-NNN.yaml` | — | fastlane | tech lead (+ PM) |

Checkers are `python3 sdlc/tools/<name>.py`; run each with `-h` for its arguments, or copy the call from
`sdlc/ci/sdlc-validate.sh`, which runs them all (`bash sdlc/ci/sdlc-validate.sh`).

## 2. Do the step
1. **Start the usage record** (section 4) before any other work on the step.
2. Read, in this order: `sdlc/agents/_shared.md`, the role card, the template it names (`sdlc/templates/`), the
   approved parent artifacts, and the constitution. The order of authority is conventions → `_shared.md` → card.
3. Work on a branch of its own: `draft/<ID>-v<version>` for an artifact, `task/<PLAN>-<TASK-n>` for a task,
   `flc/<FLC-NNN>`. Never commit to the protected branch (`base` in `sdlc/run.yaml`).
4. Follow the card's *Must* and *Must not*. **Ask, don't guess** (`_shared.md` §2): questions go into the artifact's
   open questions (steps 1–4) or the change request (steps 5–6), and you ask the human all of them at once. A standing
   answer (`_shared.md` §2a, constitution §8) is applied instead of asked, and listed for the human to confirm.
5. For a Plan task, build the packet first: `python3 sdlc/tools/build_context.py <plan> <TASK-n>` and work only from
   it. The coding role never writes the acceptance tests that judge it, and never reviews its own work: a review is a
   **fresh** session (or subagent) that gets only the packet, the diff and the test results, never this conversation.
6. Run every checker of the row, and `bash sdlc/ci/sdlc-validate.sh`. Hand over only when they pass, or say exactly
   what fails. Never weaken a check. Before you run tests, a pipeline job or a script that uses a **paid service**
   (users billed per month, a hosted API or model, cloud resources), check it against the Architecture's §11.2
   (`_shared.md` §9a). If it isn't listed there for that use, stop and tell the human the service, the billed unit,
   the units the run would use and the estimated cost, and run it only once they approve.
7. **End the usage record** (section 4); it writes the ledger entry into the working tree. Commit it with the step.
8. Open the change request: title `<ID> v<version>: <title>` for an artifact, `<PLAN>/<TASK-n>: <task title>` for a
   task (the pipeline's scope check reads it). Body: what the step produced, the IDs it covers, the open questions,
   and decisions to confirm. Use the git platform's CLI or API (`adapters.platform` in `sdlc/run.yaml` names it).

## 3. Approval
Before a Brief is approved in a product whose `sdlc/run.yaml` has `autonomy.mode: hands_off`, the PM has chosen its `pace`, fast or
standard (Brief rule 9): ask, and never fill it in yourself.

Only a human approves, by saying so (in the change request or in the conversation). Then, on the same branch, set
`status: approved`, `approved_by` and `approved_at` in the artifact's front matter (and in its theme file for a UX
design), bump nothing else, run the checkers again, and let the human merge. Log the approver's minutes when they
give them: `python3 sdlc/tools/usage_log.py human --subject "<ID> v<n>" --phase <phase> --who "<name (role)>"
--activity approval --minutes <m>`. An approved artifact is never edited again: a change is a new version.

## 4. Usage record
Every step is measured from Claude Code's own session log, never estimated:

    python3 adapters/claude-code/session_usage.py begin --subject "<ID> v<n> | PLAN-NNN/TASK-n" --phase <phase> --role <card>@<card version>
    ... the step ...
    python3 adapters/claude-code/session_usage.py end [--outcome done|blocked|failed]

`end` sums the tokens this session (and its subagents) used since `begin`, prices them with
`adapters/claude-code/prices.yaml` (`unit: usd_estimate`) and appends the entry to the Brief's ledger
(`sdlc/usage/BRF-NNN.yaml`) through `sdlc/tools/usage_log.py`. It needs the hooks in
`adapters/claude-code/settings.example.json` in the repository's `.claude/settings.json`. If it reports that no
session log was found (a cloud or web session that keeps none), say so in the change request; never type figures in.
