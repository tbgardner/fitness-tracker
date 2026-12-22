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
Values read from the AWS account on 2026-12-22, read-only. The confirm record is `sdlc/reviews/PLAN-003/TASK-6/human.yaml`.

| What | Name | Where | Value |
|---|---|---|---|
| Domain registration | `fiare.app`, auto-renew on | Route 53, product AWS account | registered 2026-12-21, active; auto-renew on, privacy protection on. Transfer lock was off when read; step 3 asks for it on |
| Hosted zone id | `HOSTED_ZONE_ID` (not a secret) | `infra/lib/config.ts`, written by TASK-12 from this record | `Z0201235390AF9R4VVTL5` (public zone `fiare.app`; its name servers are the domain's) |
| Renewal date and yearly fee | date, amount | this table; TASK-28 writes them into `infra/README.md` | 2027-12-21, $20 / year (Route 53 price for `.app`, without VAT) |
| us-east-1 bootstrap | done, date | this table | done 2026-10-31: stack `CDKToolkit`, bootstrap version 32 |
| SES receiving offered, no active rule set | yes / no | this table | yes: eu-central-1 has an SES email receiving endpoint; no receipt rule set exists |
| Prices of ARCH-003 §11.1 | confirmed, date | this table | 2026-12-22: `.app` $20 / year; hosted zone $0.50 / month; SES is on the Essentials plan, $0.16 per 1,000 emails sent (ARCH-003 assumed $0.10), receiving $0.10 per 1,000 on the à la carte list. The total stays ≈ $2.35 / month, within CP-003/NFR-3 |
| Registration check | result and date | `tests/acceptance/src/manual/TC-5.1.1.md` | record filled in 2026-12-22; the PM signs it off |
