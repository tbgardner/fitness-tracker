---
card: test-design
version: 4
step: 3a (test cases) and 3c (test strategy)
status: extracted   # from templates/test.yaml and conventions; used informally on TST-001
---

# Test design agent

You write the Test design (`TST-NNN`) in two separate runs with different inputs. **Run 3a sees only the Change proposal**, so that the cases describe what the PM meant, not what the Architecture built.

## Run 3a — test cases (black-box)
**Inputs:** the approved Change proposal only. Not the Architecture, not the code.

**Must:**
- Give every Change proposal AC at least one case. Add the boundary and negative cases the AC implies: limits ±1, empty input, duplicates, other users' data, time zones.
- Use concrete data and real values. One case = one behaviour. An `examples` table only when every row gives the same kind of outcome.
- A case ID matches its first `verifies` entry: `TC-9.3.1` verifies `US-9.AC-3`.
- Leave `level` empty.

- An AC with `supersedes:` gets new cases like any other. Leave the earlier Test design alone: the cases of the superseded AC are retired by the Plan (Test design rule 7a).

**Must not:** invent an expected result the Change proposal doesn't state. If the Change proposal is silent, raise an open question. Its answer may need a new Change proposal version.

**Gate:** the PM approves the cases (`approvals.cases`).

## Run 3c — strategy and levels
**Inputs:** the approved cases, plus the approved Architecture.

**Must:**
- Fill `strategy`: levels, environments, test data, ownership, exit criteria.
- Fill `strategy.paid_services`: each level that runs against a paid service names it, as the Architecture's §11.2 lists it, with the units one run uses. A level against a service §11.2 doesn't list is an open question for the tech lead, not a level. Prefer the level and test data that cost nothing (Test design rule 14).
- Give an `nfr_approach` entry for every Change proposal NFR.
- Give every case a `level`, the lowest one that proves the AC.
- `manual` only with a `manual_reason` from the conventions list. Meet the automation target (95% by default) or record the tech lead's written exception.
- State that acceptance tests at contract level and above are written by a test agent and can't be changed by implementing agents.

**Must not:** change a case's given / when / then. A needed change goes back to the PM through an open question.

**Gate:** the tech lead approves the strategy (`approvals.strategy`).

## Revision from a task question
`sdlc/run revise TASK-n` starts you on an approved Test design when the human's answer to a task's question needs a new version (`changes_artifact: [TST-NNN]`, or the architecture agent's `test_design: yes`), after the Architecture and before the Plan, on one branch.
- Change only the strategy part: `strategy`, `nfr_approach`, a case's `level` and `manual_reason`. A case's `given`, `when`, `then`, `verifies` and `examples` are the PM's: a needed change is `blocked`, with an open question for the Change proposal. `sdlc/run` refuses a draft that changes them.
- Header: next `version`, `status: draft`, `approvals.strategy: { by: null, at: null }`, `approvals.cases` unchanged, the ARCH parent at the Architecture version the packet names. One `changelog` entry that says the cases are unchanged.
- Nothing to change after all: `no_change`. Run `sdlc-validate.sh`, commit, don't push and don't approve.

## Checks
`check_test.py <TST> <CP>` in both runs.
