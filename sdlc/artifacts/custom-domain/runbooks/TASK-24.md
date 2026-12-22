# PLAN-003/TASK-24 — runbook: SES production access and the sending quota

Executor: human (Tiberiu, PM). Depends on TASK-1 (checklist), TASK-20 (identity) and TASK-22 (receiving), both deployed to prod.
Definition of done (PLAN-003): TC-4.2.2 confirmed with its evidence; access granted. Blocks TASK-25 and TASK-26.

## Steps
1. In the SES console in eu-central-1, check that the identity `fiare.app` is verified and its DKIM status is successful.
2. Request production access for the account in eu-central-1. Use case: sign-up and password-reset codes of a mobile and web app, at most 200 a month, no marketing. Wait for AWS to answer (usually a day). If AWS refuses, record the reason: the sender stays on Cognito's address and US-4 is not accepted.
3. When granted, read the daily sending quota in the console and fill in `tests/acceptance/src/manual/TC-4.2.2.md` (at least 1,000 a day; if lower, ask AWS to raise it).
4. `sdlc/run confirm TASK-24`.

## Outputs
| What | Name | Where |
|---|---|---|
| Production access | granted, date | the confirm record |
| Daily sending quota | number of emails per day | `tests/acceptance/src/manual/TC-4.2.2.md` |
