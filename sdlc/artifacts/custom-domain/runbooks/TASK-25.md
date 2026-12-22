# PLAN-003/TASK-25 — runbook: test message to the contact address

Executor: human (Tiberiu, PM). Depends on TASK-1 (checklist), TASK-22 (forwarder, deployed to prod) and TASK-24 (production access). Blocks TASK-27.
Definition of done (PLAN-003): TC-3.1.1 confirmed with its evidence.

## Steps
1. From a mailbox outside fiare.app that is not the PM's, send an email to `contact@fiare.app` with the subject "Contact test 2026-12-21".
2. Check it arrives in the PM's mailbox with that subject, and that a reply goes to the original sender. If not, read the forwarder's alarm and the `inbound/` objects of the bucket (the README's Domain section, TASK-28).
3. Attach a screenshot to `tests/acceptance/src/manual/TC-3.1.1.md`, then `sdlc/run confirm TASK-25`.

## Outputs
| What | Name | Where |
|---|---|---|
| Contact mail arrival | result, date, screenshot | `tests/acceptance/src/manual/TC-3.1.1.md` |
