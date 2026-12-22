# PLAN-003/TASK-6 — runbook: register fiare.app and prepare the AWS account

Executor: human (Tiberiu, PM and tech lead). Depends on TASK-1 (the checklist of TC-5.1.1).
Definition of done (PLAN-003): TC-5.1.1 confirmed with its evidence; every Output below filled in; SES receiving and the prices confirmed (ARCH-003/Q-8).

## Steps
1. Check the prices of ARCH-003 §11.1 (the `.app` registration, the hosted zone, SES) in the AWS price pages. A price that breaks the $3 / month of CP-003/NFR-3 is a question, not a purchase.
2. In the SES console in Frankfurt (eu-central-1), check that email receiving is offered and that no receipt rule set is active. If receiving is not offered, stop: ARCH-003/D-6 changes.
3. Register `fiare.app` in Route 53 in the product account: auto-renew on, transfer lock on, privacy protection on. Registration creates the public hosted zone.
4. Run `cdk bootstrap` for the product account in us-east-1 (ARCH-003/D-2).
5. Fill in the checklist `tests/acceptance/src/manual/TC-5.1.1.md`, then `sdlc/run confirm TASK-6`.

## Outputs
| What | Name | Where |
|---|---|---|
| Domain registration | `fiare.app`, auto-renew on | Route 53, product AWS account |
| Hosted zone id | `HOSTED_ZONE_ID` (not a secret) | `infra/lib/config.ts`, written by TASK-12 from this record |
| Renewal date and yearly fee | date, amount | the confirm record; TASK-28 writes them into `infra/README.md` |
| us-east-1 bootstrap | done, date | the confirm record |
| SES receiving offered, no active rule set | yes / no | the confirm record |
| Registration check | result and date | `tests/acceptance/src/manual/TC-5.1.1.md` |
