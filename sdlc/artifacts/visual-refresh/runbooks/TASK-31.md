# PLAN-002/TASK-31 — runbook: sign-off of the look, and the screen-reader review

Executor: human (Tiberiu, PM). Depends on TASK-4 (the checklists), TASK-27 and TASK-30.
Definition of done (PLAN-002): TC-1.1.1 confirmed with its evidence; the screen-reader review done; each finding fixed or logged.

## Steps
1. Take the screenshot evidence of the latest browser, Android and iOS e2e runs on `main` (pipeline outputs) and the checklist `tests/acceptance/src/manual/TC-1.1.1.md`.
2. Open each screen of SPEC-002/US-1.AC-1 on the three platforms and compare it with the direction-A boards of UXD-002 (dark background, lime accent, condensed headings, fixed-width numbers).
3. With VoiceOver (iPhone) or TalkBack (Android) and a screen reader on the web, go through Log in, Calendar, Log workout and Profile: the navigation entries, "Log workout", the day cells ("Today") and the wordmark ("Liftbook") are read as DES-002 §3.2 says (SPEC-002/NFR-2).
4. Record each finding as fixed, or as a fast-lane change or issue; then `sdlc/run confirm TASK-31`.

## Outputs
| What | Name | Where |
|---|---|---|
| Sign-off of TC-1.1.1 | result and date in the checklist | `tests/acceptance/src/manual/TC-1.1.1.md` |
| Screen-reader review result | one line per platform | the human confirm record `sdlc/reviews/PLAN-002/TASK-31/human.yaml` |
