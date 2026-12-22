# PLAN-003/TASK-30 — runbook: store listing fields

Executor: human (Tiberiu, PM). Depends on TASK-1 (checklists), TASK-16 (prod web), TASK-27 (privacy notice) and TASK-29 (clean-up).
Definition of done (PLAN-003): TC-2.3.1, TC-3.3.1 and TC-7.3.2 confirmed; fields saved, nothing submitted.

## Steps
1. In the Google Play Console and App Store Connect, set the privacy-policy URL of the app's record to `https://fiare.app/privacy`.
2. Set each contact email field users can see to `contact@fiare.app`.
3. Save. Do not submit, publish or promote anything (that is the release step).
4. Read every address users can see in both records: none ends in `cloudfront.net` or contains `execute-api`.
5. Fill in the checklists TC-2.3.1, TC-3.3.1 and TC-7.3.2 in `tests/acceptance/src/manual/`, then `sdlc/run confirm TASK-30`.

## Outputs
| What | Name | Where |
|---|---|---|
| Privacy-policy URL in both stores | `https://fiare.app/privacy` | `tests/acceptance/src/manual/TC-2.3.1.md` |
| Contact email in both stores | `contact@fiare.app` | `tests/acceptance/src/manual/TC-3.3.1.md` |
| No generated address in the records | result and date | `tests/acceptance/src/manual/TC-7.3.2.md` |
