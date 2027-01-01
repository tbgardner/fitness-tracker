# PLAN-003/TASK-31 — runbook: account emails on prod, and the bill

Executor: human (Tiberiu, PM). Depends on TASK-1 (checklists), TASK-26 (sender), TASK-27 and TASK-29, all deployed to prod.
Definition of done (PLAN-003): TC-4.1.1, TC-4.1.2 and TC-4.2.1 confirmed; NFR-3 read from the bill. By hand only, never from a test or a pipeline job (ARCH-003 §11.2): about 20 emails.

## Steps
1. With a new mailbox you control, sign up on `https://fiare.app`; check the sender "Fiare" `no-reply@fiare.app`, the subject, and the 6-digit code. Repeat for a new code (after sign-up and in "Verify your email") and for a password reset (TC-4.1.1).
2. Read the headers of one email: SPF, DKIM and DMARC are "pass" (TC-4.1.2).
3. With a mailbox never verified with SES, sign up and enter the code with no app restart (TC-4.2.1).
4. In Cost Explorer, daily costs by service since the registration (2026-12-21): the domain, DNS and email add at most $3 a month with the fee spread over 12 months (CP-003/NFR-3). Changed 2026-12-28 by the PM's decision: no waiting for the monthly bill; the AWS budget alerts watch from then on.
5. Log in on `https://fiare.app` with one of the accounts signed up above and save a workout (for example Back Squat 5 × 100 kg) from a prod build; take a screenshot of the Calendar showing it. This is the manual try-out that replaces the automated prod part of TC-1.3.1 and TC-7.1.1 (TST-003/Q-2); it adds no account and no cost (ARCH-003 §11.2).
6. Fill in the checklists in `tests/acceptance/src/manual/`, then `sdlc/run confirm TASK-31`.

## Outputs
| What | Name | Where |
|---|---|---|
| Sender, subject and code | result, screenshots | `tests/acceptance/src/manual/TC-4.1.1.md` |
| SPF, DKIM, DMARC | result, headers | `tests/acceptance/src/manual/TC-4.1.2.md` |
| Unverified address works | result | `tests/acceptance/src/manual/TC-4.2.1.md` |
| Prod log-in and saved workout | screenshot | the confirm record |
| Cost review (NFR-3) | read 2026-12-29 for 2026-12-21 to 28: about $2.63 a month (limit $3). Yearly fee $20 + $4.20 tax = $2.02 a month; hosted zone $0.50; DNS queries about $0.0018 a day; email at most $0.0018 a day | this table |
