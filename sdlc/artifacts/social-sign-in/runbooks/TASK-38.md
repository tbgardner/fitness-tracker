# PLAN-004/TASK-38 — runbook: real sign-ins on dev

Executor: human (Tiberiu, PM), `when: final`: after the last agent task. Depends on TASK-24 (the checklists), TASK-30, TASK-32, TASK-34 and TASK-37.
Definition of done (PLAN-004): TC-1.3.2 and TC-6.3.1 confirmed with evidence; the real sign-ins of ARCH-004 §10.2 recorded; every Output below filled in. Use your own Apple and Google accounts and the dev build with `testProviders` off, so the real providers are used.

## Steps
1. On dev, with a phone already signed in to the provider: sign up with Google and with Apple on Android, iOS and the web (US-1.AC-1, US-1.AC-2), log in again as a returning user (US-2.AC-1, US-2.AC-2), cancel once and fail once (US-4.AC-3), hide the email with Apple (US-7.AC-1), and join a password account with a real Google and a real Apple account (US-3).
2. Time TC-1.3.2 once with Apple and once with Google, from the sign-up screen to the calendar: 30 seconds or less. Fill in `tests/acceptance/src/manual/TC-1.3.2.md`.
3. Delete an Apple account in the app, then open the Apple account settings, Sign in with Apple, and check that Fiare is gone. Fill in `tests/acceptance/src/manual/TC-6.3.1.md`. Delete a Google account and sign in again: a new account starts on the notice step (US-6.AC-4).
4. Look at the buttons against Apple's and Google's design rules and do a screen-reader pass on the notice step (CP-004/NFR-5).
5. `sdlc/run confirm TASK-38`, listing findings (each fixed, or logged as a fast-lane change or issue).

## Outputs
| What | Name | Where |
|---|---|---|
| Timed run | TC-1.3.2 result and date, Apple and Google | `tests/acceptance/src/manual/TC-1.3.2.md` |
| Apple access removed | TC-6.3.1 result and date, with a screenshot | `tests/acceptance/src/manual/TC-6.3.1.md` |
| Real sign-ins | the list of §10.2 done, per platform, with date | this table, filled at confirm |
| Design and screen-reader pass | result and date | this table, filled at confirm |
