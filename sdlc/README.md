# AI SDLC framework

A spec-driven way to take a product request from a PM to running, measured software, with AI agents doing
most of the work and humans approving at the points that matter.

**Core idea:** every step consumes approved artifacts and produces new ones that a machine can check.
Determinism comes from the artifacts, IDs and validators — not from the AI. Any agent (Claude Code, Copilot, …)
on any git platform (GitHub, GitLab, …) is judged by the same checks.

Detailed rules: [`conventions.md`](conventions.md) (v1.0). Templates: [`templates/`](templates/). Tools: [`tools/`](tools/). Agent instructions: [`agents/`](agents/).

## The steps

| # | Step | Artifact | Template | Written by | Gate (approver) | Checker |
|---|---|---|---|---|---|---|
| 0 | Constitution (once per product) | `CON` | `constitution.md` | Tech lead / AI extraction | Tech lead, PM | — |
| 1 | Intake | Brief `BRF` | `brief.md` | PM, AI assists | PM | rules in conventions |
| 2 | Specification | Spec `SPEC` | `spec.md` | Spec agent | PM | rules in conventions |
| 3a | Test design — cases | `TST` | `test.yaml` | Test agent (Spec only) | PM | `check_test.py` |
| 3b | Design (parallel with 3a) | `DES` + OpenAPI + data files | `design.md` | Design agent | Tech lead (+ PM for data files) | `check_design.py` |
| 3c | Test design — strategy | `TST` | `test.yaml` | Test agent | Tech lead | `check_test.py` |
| 4 | Planning | `PLAN` (+ generated view) | `plan.yaml` | Planning agent | Tech lead | `check_plan.py`, `render_plan.py` |
| 5 | Implementation | Code + tests per task | — | Orchestrator; test agent (acceptance tests first), coding agent | Review step | `build_context.py`, `check_change.py`, `check_cases.py`, pipeline |
| 6 | Review | `REV` per round | `review.yaml` | Pipeline + review agent (+ human) | Merge rules | merge rules (validator to build) |
| 7 | Acceptance | `ACC` per milestone | `acceptance.yaml` | Generated | PM | (to build) |
| 8 | Release | `REL` | `release.yaml` | Generated + agent | Tech lead, PM | (to build) |
| 9 | Feedback | `FBK` | `feedback.yaml` | Generated + agent | PM, tech lead | (to build) |
| — | Fast lane (small changes) | `FLC` | `fastlane.yaml` | Agent | Tech lead (+ PM) | (to build) |
| all | Usage, per Brief | `sdlc/usage/BRF-NNN.yaml` | `usage.yaml` | Adapter (from the runtime's own figures) + approvers' minutes | — | `usage_log.py`, `usage_report.py` |

Every artifact also passes `linkify.py` / `checklinks.py` (Markdown) where relevant.

## Rules that hold everywhere

1. **Traceability:** Goal ← Capability ← Story ← Acceptance criterion ← Test case ← Task ← Executable test ← Change request. Every item has a stable ID; every step declares what upstream items it covers, so gaps and orphans are found by scripts.
2. **Ask, don't guess:** agents raise open questions instead of inventing behaviour; AI-proposed criteria are tagged `inferred` and accepted explicitly.
3. **Immutability:** approved artifacts are never edited; changes create a new version, and downstream artifacts on the old version are flagged.
4. **Gaps flow upstream:** a gap found in a later step is answered in a new version of the earlier artifact first.
5. **Independence:** the agent that writes code never writes the acceptance tests that judge it, and never reviews its own work.
6. **Automation:** ≥ 95% of test cases automated; manual only by exception; PM acceptance reviews evidence instead of re-testing.
7. **Platform-agnostic core:** this folder never depends on a specific agent or git platform; adapters connect it to them.

## Folder layout (in a product repository)

```
sdlc/
  constitution.md
  scope.yaml               component → paths map (template: templates/scope.yaml)
  artifacts/<feature>/     BRF, SPEC, TST, DES (+ .openapi.yaml, data files), PLAN (+ view), FLC
  reviews/<PLAN>/<TASK>/   review records, written after merge
  releases/                REL, ACC, FBK
  usage/                   one usage ledger per Brief (+ product.yaml)
  templates/  tools/  agents/  conventions.md  README.md   (the framework itself)
```

## Status

- Steps 0–4: templates and checkers done; tried end to end on the fitness tracker (BRF-001 → PLAN-001, all approved).
- Steps 5–6: agent role cards (orchestrator, implementation test agent, coding agent, review agent), the context-packet builder and the change and case checkers done; to be validated on PLAN-001 MS-1.
- Steps 7–9 and the fast lane: templates done, agent cards are stubs; written in full when each step first runs.
- Usage per Brief: ledger template, `usage_log.py`, `usage_report.py` and the Claude Code adapter (`adapters/claude-code/log_usage.py`) done; BRF-001 steps 1–4 are recorded as not measured.
- To build: the shared `sdlc validate` command, platform adapters (GitHub + Claude Code first; GitLab + Copilot to prove portability), tracker sync.
