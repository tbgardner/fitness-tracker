# PLAN-002/TASK-32 — runbook: name in the store listings, store screenshots

Executor: human (Tiberiu, PM). Depends on TASK-4 (the checklists), TASK-15 (name) and TASK-29 (screenshots). Works with the store listings of PLAN-001/TASK-57; blocks the launch (PLAN-001/TASK-63).
Definition of done (PLAN-002): TC-9.4.1 and TC-10.2.1 confirmed with their evidence; the name search and the size rules recorded.

## Steps
1. Search the name "Liftbook" in Google Play, the App Store and the EUIPO and USPTO trademark databases (SPEC-002 section 7); record the result. A clash is a new Brief or a question, not a fix here.
2. Check the screenshot size rules the `screenshots` check uses (header of `.github/scripts/check-visual-refresh.sh`) against the live store pages; a difference is a fast-lane change to the script.
3. Download the e2e pipeline output with the six screenshots (Calendar, log workout, PRs, for each store) and judge them (checklist `tests/acceptance/src/manual/TC-10.2.1.md`).
4. Read the app name in both store listing texts (checklist `tests/acceptance/src/manual/TC-9.4.1.md`).
5. Record each finding as fixed, or as a fast-lane change or issue; then `sdlc/run confirm TASK-32`.

## Outputs
| What | Name | Where |
|---|---|---|
| Listing name sign-off | result and date | `tests/acceptance/src/manual/TC-9.4.1.md` |
| Screenshot sign-off | result and date | `tests/acceptance/src/manual/TC-10.2.1.md` |
| Name search result | store and trademark hits | the human confirm record `sdlc/reviews/PLAN-002/TASK-32/human.yaml` |
