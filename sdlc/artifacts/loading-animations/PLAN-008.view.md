# PLAN-008 v1 — Fiare — animations while the app is working

> Generated from `PLAN-008.yaml` — do not edit. Status: **in_review**. Parent: ARCH-008 v2, TST-008 v1, UXD-008 v1.

**25 tasks** — 24 agent, 1 human — in 13 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Walking skeleton: the two animations and the harnesses

The working sign, the loading shapes and the clock behind them exist and are proven, and the test levels are ready for the new cases. Users see no change, apart from the grey blocks of today, which move.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Bring the two animations into the theme and note the size of the web app | agent | M | two_ai | 1 | — | 0 |
| TASK-2 | Extend the ui harness: slow answers and a clock that stands still | agent | M | ai | 1 | — | 0 |
| TASK-3 | Extend the e2e harness: hold back files and the sign-in address | agent | S | ai | 1 | — | 0 |
| TASK-4 | Build the wait clock and the working sign | agent | M | ai | 2 | TASK-1 | 0 |
| TASK-5 | Build the loading shapes and the announcement | agent | M | ai | 3 | TASK-4 | 0 |

## MS-2: Buttons, logging out and signing in

On dev every button that asks the server shows the working sign, logging out can be seen, and "Signing you in" moves.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-6 | Write the ui cases of the buttons that show a wait | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-7 | Write the ui cases of logging out and of deleting the account | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-8 | Write the ui cases of "Signing you in" | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-9 | Show the wait at the buttons of Log in and Sign up | agent | M | ai | 4 | TASK-5, TASK-6 | 3 |
| TASK-10 | Show the wait at the other buttons that ask the server | agent | M | ai | 5 | TASK-9 | 3 |
| TASK-11 | Make logging out a state of the app and show it | agent | M | two_ai | 6 | TASK-7, TASK-10 | 5 |
| TASK-12 | Show the working sign on "Signing you in" | agent | S | two_ai | 7 | TASK-8, TASK-11 | 2 |

## MS-3: Loading shapes and saving

On dev every screen that loads shows moving shapes, the card of a workout that is being saved shows the sign, and all of it is right with reduced motion and a screen reader.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-13 | Write the ui cases of the calendar and of saving a workout | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-14 | Write the ui cases of loading shapes on the other screens | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-15 | Write the ui cases of quick answers, reduced motion and screen readers | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-16 | Show loading shapes in the calendar | agent | M | ai | 4 | TASK-5, TASK-13 | 1 |
| TASK-17 | Show the working sign on the card of a workout that is being saved | agent | S | ai | 5 | TASK-16 | 2 |
| TASK-18 | Show loading shapes in PRs and Profile | agent | S | ai | 7 | TASK-11, TASK-14 | 3 |
| TASK-19 | Show loading shapes in a saved workout, the exercise picker and the previous performance | agent | M | ai | 8 | TASK-16, TASK-18 | 3 |
| TASK-20 | Prove quick answers, reduced motion and the words on every screen | agent | M | ai | 9 | TASK-12, TASK-15, TASK-17, TASK-19 | 5 |

## MS-4: The two web pages, and everyone

The web app shows the sign while it is downloaded and on the way to Apple and Google, and after the PM's checks all of it is in production.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-21 | Write the e2e cases of the two web pages | agent | M | ai | 2 | TASK-3 | 0 |
| TASK-22 | Let the web app draw into its own element | agent | M | ai | 10 | TASK-12, TASK-20, TASK-21 | 1 |
| TASK-23 | Show the working sign while the web app is downloaded | agent | M | two_ai | 11 | TASK-22 | 2 |
| TASK-24 | Show the working sign on the way to Apple and Google, and compare the download size | agent | M | two_ai | 12 | TASK-23 | 2 |
| TASK-25 | Try the result on phones and a computer, and deploy to production | human | M | none | 13 | TASK-24 | 0 |
