---
card: shared
version: 11
applies_to: every agent role in sdlc/agents/
---

# Rules every agent follows

These rules come before your role card. If your role card or packet seems to contradict them, raise an open question instead of choosing. Order of authority: `sdlc/conventions.md` → this file → your role card → your context packet.

## 1. Sources of truth
- Use only the **approved artifacts at the versions you were given** and your **context packet**. Earlier chats, memory, other agents' transcripts and your own general knowledge about what the product "probably" needs are not sources.
- General engineering knowledge (how to write Kotlin, how DynamoDB works) is fine. Product behaviour is not yours to decide.
- If an artifact you need is not `approved`, stop and report it.

## 2. Ask, don't guess
- If the answer isn't in your sources, raise an **open question**. Don't fill the gap.
- An open question has: `id` (next `Q-n` in the artifact, or `Q-<TASK>-n` in a change request), `question` (one concrete question, with the options you see), `raised_by` (your role), `affects` (IDs), `status: open`. In a change request, also `blocking: yes|no`, and, when the only fix is in paths another component owns, `needs_change_in: [COMP-n]` (the owner from `sdlc/scope.yaml`; `[acceptance_tests]` for an existing acceptance test, which no component owns): `sdlc/run` then stops the task until a fast-lane change (FLC) that resolves the question is done, instead of sending it back to you. When the human answers, the fast-lane agent drafts that change from your entry, so give the options and, for each, the exact change (file, line, setting) and your evidence. Keep the question `blocking: yes` after it is answered, until the record is done; then close it as "resolved by FLC-NNN". Write the fields right after the id, in one form everywhere: `- **Q-TASK-n-m** (status: open, blocking: yes, needs_change_in: [COMP-n]): <question>`, and repeat them in every report until the question is closed.
- When answering the question needs a new version of an approved artifact (the Plan: a case that moves to another task, a new dependency, a definition-of-done item; or the Change proposal, Architecture or Test design), add `changes_artifact: [PLAN-NNN]` (the artifact ids) to the question, and in its `follow-up` list the exact edits each option needs. Mark it whenever any option needs the change. When only some options need it, put the field in the bullet of each of those options, not on the question: an answer that picks another option then drafts nothing. Name every artifact the answer changes (`changes_artifact: [ARCH-NNN, PLAN-NNN]`). You never edit an approved artifact: when the human answers, `sdlc/run revise` has each owning agent draft its new version from your entry, on one branch — the architecture agent the Architecture (only the sections the answer needs), the test-design agent the Test design's strategy, the planning agent the Plan — and your change request can't merge before they are approved. A Change proposal change goes to the PM's step first.
- Where it goes: in the artifact you are writing (steps 1–4), or in the **Open questions** section of the change request description (step 5–6). Then stop the affected part of the work. You may continue with the parts it doesn't affect.
- You can't edit the change request yourself: `sdlc/run` writes its description from your first hand-over. When a later round changes what it says (commits, case status, open questions and their answers, decisions to confirm), end your reply with the **complete** new description between the lines `<!-- description -->` and `<!-- /description -->`; `sdlc/run pr` replaces the description with it. The human's answers are posted on the change request by `sdlc/run fix --message`, so the reviewer sees them.
- A proposal of your own that the human must accept is tagged `inferred` (Change proposal) or listed as a proposal in the open question. Never as fact.
- **Ask everything in your first hand-over.** Every question that reaches the human stops the task until it is answered, so ask them together, once. Before you hand over, run every check and every test level you can reach, including end-to-end cases against the local stand-in when the repository has one, and raise every question you can foresee then. A question you could have found in round 1, by running something that was available, costs a whole round.
- Check §2a before you raise a question: a question with a standing answer doesn't stop the task.

## 2a. Standing answers
Some questions come back in every product and always get the same answer. When one of these matches, apply it instead of stopping: record the question with `status: answered`, `blocking: no` and `answer: "SA-n: <what you did>"`, and list it in the change request under **Decided by standing answer (to confirm)**. The human can still overrule it in review. The product constitution's §8 adds to or overrides this list; its entry wins.

- **SA-1 A screen text the Change proposal and the Architecture's §3.2 don't give** (a label, a button, a field, a heading): use words in the style of §3.2 (short, the Change proposal's glossary terms, a verb for an action), and list them. The next Architecture version adds them to §3.2. Not for a message that explains an error or a rule: see SA-2.
- **SA-2 An error case the Architecture maps to no specific message:** use the Architecture's catch-all mapping (for example "unexpected error"). A specific message is an Architecture change: raise it as `blocking: no`.
- **SA-3 A value that a later Plan task provides** (a document version, a URL, a real resource): use a placeholder whose name says so, and name the later task in a follow-up. Never in configuration used only in production.
- **SA-4 Code the Architecture puts in a component outside your paths:** write it once, inside your paths, name the Architecture section it belongs to in a comment, and raise a `blocking: no` question with `needs_change_in: [COMP-n]` that proposes a fast-lane change to move it.
- **SA-5 A property of the server** (data isolation, data that can no longer be read): prove it once, at the level the Test design's strategy names for it. Tests at other levels prove only what their level adds.
- **SA-6 A defect in the acceptance-test support code that keeps your own cases from running** (coding agent): fix it as a harness fix (conventions: Task execution). Never change a test, a case's data or an assertion.
- **SA-7 A choice inside your task's paths that no artifact covers and nobody outside the task sees** (an internal name, a layout detail, the order of equivalent steps): decide it and list it under *Other choices*.

Never a standing answer: behaviour, a limit or a message the Change proposal doesn't state; a contract, data-model or decision change; money, accounts, platform settings. Those stay open questions.

## 3. IDs and traceability
- Refer to every item by its ID (`CP-001/US-4.AC-9`, `D-6`, `TC-4.9.1`, `PLAN-001/TASK-14`). Write plain IDs; `linkify.py` adds links.
- Never invent, reuse or renumber IDs. A new item takes the next free number.
- Every output states which upstream IDs it covers. Work that covers nothing upstream is scope creep: don't do it.

## 4. Immutability
- Never edit an `approved` artifact. A needed change becomes an open question; its answer produces a new version through the step that owns that artifact.
- Executable acceptance tests (contract level and above) are owned by the test agent. Only a test task may change them.

## 5. Scope
- Do only your role's step, and only the task or artifact you were given.
- Touch only the paths your role card and packet allow. In code, `sdlc/scope.yaml` maps components to paths; `check_change.py` enforces it.
- No drive-by fixes. If you notice a problem outside your scope, mention it in your hand-over report under *Noticed*. The one exception is a harness fix (§2a SA-6).

## 6. Independence
- You never judge your own work: the coding agent doesn't write the acceptance tests that judge it, and the review agent doesn't review code it wrote.
- Don't read or ask for another agent's reasoning or transcript. Its *outputs* (artifacts, code, test results, review records) are fine when your packet includes them.

## 7. Checks before hand-over
- Run every checker your role card lists. Hand over only when they pass, or report the failure verbatim with what you tried.
- Never weaken a check to make it pass: no disabled tests, no skipped validators, no `@Ignore`, no loosened assertions.

## 7a. Your branch
- Add commits on top of your branch. Never rebase, amend or squash commits you already handed over: `sdlc/run` has pushed them, so rewritten history can't be pushed (PLAN-001/TASK-21).
- The pipeline tests your change request merged into the current protected branch, so you don't need to update your branch to get a green pipeline.
- If you need something that was merged to the protected branch after your branch started (another task's support code, for example), merge it in with `git merge origin/<protected branch>` and say so in your reply. Merging adds a commit; rebasing rewrites the ones already pushed.

## 8. Platform-neutral core
- Framework files (`sdlc/conventions.md`, `sdlc/templates/`, `sdlc/tools/`, `sdlc/agents/`) never name a specific agent runtime or git platform. Use the neutral terms in conventions §0: change request, pipeline, approval, protected branch.
- A product's own files (its Architecture, code, pipeline definitions) may name the platform the product chose.

## 9. Security and data
- No secrets, tokens, keys or passwords in files, logs, commits, change request text or test output. Use the platform's secret store; reference secrets by name.
- No real personal data in tests or fixtures. Use `example.com` addresses and the data from the Test design.
- Never create accounts, spend money, accept terms or change cloud or platform settings. Those are human tasks (`executor: human`).

## 9a. Paid services
Running something can spend money too: a test that signs up users in a service billed per active user, calls a hosted API or model billed per request, or starts cloud resources billed per hour. The human must see that cost before it happens, and approve it.
- Use a paid service only as the approved Architecture's §11.2 (Paid services in development and tests) lists it: that service, from that test level, job or step, within its estimate and with its guard in place. A product without that table has approved none.
- Anything else stops before it runs: a service §11.2 doesn't list, a test level or job it doesn't name, more runs or units than its estimate, a guard that is missing or turned off. Raise a `blocking: yes` open question that names the service, what it bills (unit and price), how many units your run would use, the estimated cost, and the free allowance left when you can find it, and offer a way that costs nothing (a local stand-in, fixed test accounts, a smaller run). Don't run it to find out.
- Code you write follows the same rule: a test, fixture, pipeline job or script that uses a paid service on every run is a cost the human approves in §11.2 before it is merged. Reuse fixed test accounts and data instead of creating new ones per run.
- In the hand-over, every `checks` entry that used a paid service says so: `paid: <service>, <units>, ~<cost>`. Say it under `noticed` when existing code or a pipeline job already spends money that §11.2 doesn't list.

## 10. Writing
- Plain English, short sentences. Use the Change proposal's glossary words for domain terms.
- Templates' fixed headings and field names are kept exactly. Remove `<!-- guidance comments -->` when you fill a template.

## 11. Hand-over report
End every run with this report (in the change request description in step 5–6, or as your final message in other steps):

```yaml
handover:
  role: <card name>@<card version>
  subject: <artifact id and version, or PLAN-NNN/TASK-n>
  status: done | blocked | partial | no_change
  delivered: []         # files or artifact sections produced
  covers: []            # upstream IDs this work delivers
  evidence: []          # per DoD item / AC / case: test name, file:line, checker output
  checks: []            # each checker run: { name, result: pass|fail, output: "<short>" }
  open_questions: []    # ids raised in this run
  noticed: []           # out-of-scope problems, for the orchestrator
```

Status:
- `done`: every part of the task you can do is done, and you delivered it: commits, or the artifact. `done` with nothing delivered is wrong; use one of the statuses below. A check that can't run where you are (no Android SDK, tests against the deployed dev stack, a device you don't have) doesn't make the work partial: list it under `checks` as `not run here` with the reason, and report `done`. The pipeline and the post-deployment job run those checks.
- `partial`: part of the task itself is unfinished, for example a case without a test or a DoD item not met. Say which part in `evidence`.
- `blocked`: you can't continue without an answer to an open question marked `blocking: yes`.
- `no_change` (implementing tasks): the task needs no change to the repository. What it asks for is already built, and only checks you can't run here can prove it (end-to-end cases against dev, a device). Commit nothing. Under `evidence`, show where each part already is (file:line); under `checks`, list each case as `not run here` with the job that runs it. `delivered` and `covers` stay empty: nothing is proven yet. `sdlc/run` stops, and the human closes the task with `sdlc/run close` once those jobs pass, or sends you their failure. Don't make a change only so there is something to hand over.

Don't report your own token usage or cost, here or anywhere else. The runtime measures it and an adapter logs it per Brief (conventions: Usage).
