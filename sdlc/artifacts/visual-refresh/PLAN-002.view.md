# PLAN-002 v1 — Fitness tracker — visual refresh

> Generated from `PLAN-002.yaml` — do not edit. Status: **draft**. Parent: DES-002 v1, TST-002 v2, UXD-002 v1.

**32 tasks** — 29 agent, 3 human — in 12 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

## MS-1: Theme and navigation

The walking skeleton: baselines and test harnesses first, then the generated dark theme at the root of the app and the navigation bar with Log out on Profile, on every platform.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Record the web size and store id baselines and add the web size check | agent | S | human | 1 | — | 0 |
| TASK-2 | Extend the ui harness: window width, clock, light setting, accessibility scan, navigation helpers | agent | M | ai | 1 | — | 0 |
| TASK-3 | Extend the e2e harness: window size, tab title, screenshots per screen | agent | M | ai | 1 | — | 0 |
| TASK-4 | Extend the infra harness: script fixtures, user pool assertion, resource readers | agent | M | ai | 2 | TASK-1 | 0 |
| TASK-5 | Write the infra tests for the theme and the colour check | agent | S | ai | 3 | TASK-4 | 0 |
| TASK-6 | Write the ui tests for the dark theme and the navigation bar | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-7 | Generate the theme from the approved theme file and add the theme and colour checks | agent | M | human | 4 | TASK-1, TASK-5 | 2 |
| TASK-8 | Bundle the fonts and apply the dark theme at the root of the app | agent | M | ai | 5 | TASK-6, TASK-7 | 2 |
| TASK-9 | Build the navigation bar and move Log out to Profile | agent | M | ai | 6 | TASK-6, TASK-8 | 7 |

## MS-2: Restyled screens

Every screen takes the theme; the calendar gets its button, today mark and empty month, log workout its previous-performance column, and the web its wide layout.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-10 | Write the ui tests for the calendar and the log-workout screen | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-11 | Write the ui and e2e tests for the wide layout | agent | M | ai | 2 | TASK-2, TASK-3 | 0 |
| TASK-12 | Restyle the calendar: Log workout button, today mark, empty month, dot colours | agent | M | human | 7 | TASK-9, TASK-10 | 8 |
| TASK-13 | Restyle log workout: previous performance in its own column | agent | M | ai | 6 | TASK-8, TASK-10 | 4 |
| TASK-14 | Restyle sign-up, code entry, login, verify your email and password reset | agent | M | ai | 6 | TASK-8 | 1 |
| TASK-15 | Restyle the exercise picker, exercise details and create exercise | agent | M | ai | 6 | TASK-8 | 1 |
| TASK-16 | Restyle PRs and Profile, with the empty, loading and error states | agent | M | ai | 7 | TASK-9 | 1 |
| TASK-17 | Build the wide layout: month and day panel side by side | agent | M | ai | 8 | TASK-9, TASK-11, TASK-12 | 6 |

## MS-3: Liftbook identity

The name, the account emails' subject, the app icon and the wordmark; no colour value is left in screen code.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-18 | Write the ui tests for the wordmark | agent | S | ai | 2 | TASK-2 | 0 |
| TASK-19 | Write the e2e test for the browser tab title | agent | S | ai | 2 | TASK-3 | 0 |
| TASK-20 | Write the infra tests for the name, the icon, the email subject and the store ids | agent | M | ai | 3 | TASK-4 | 0 |
| TASK-21 | Rename the app to Liftbook on Android, iOS and the web, and check the store ids | agent | S | human | 4 | TASK-1, TASK-19, TASK-20 | 3 |
| TASK-22 | Change the subject of the account emails to Liftbook | agent | S | human | 4 | TASK-20 | 2 |
| TASK-23 | Add the app icon on Android, iOS and the web | agent | M | ai | 5 | TASK-20, TASK-21 | 2 |
| TASK-24 | Add the Liftbook wordmark to the login screens and the wide rail | agent | M | ai | 9 | TASK-14, TASK-17, TASK-18 | 2 |
| TASK-25 | Remove the last colour values from screen code and enforce the colour check | agent | S | ai | 10 | TASK-7, TASK-12, TASK-13, TASK-14, TASK-15, TASK-16, TASK-17, TASK-24 | 1 |

## MS-4: Store launch readiness

Store screenshots, verification that nothing but the look changed, and the PM's sign-offs.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-26 | Write the e2e tests for the store screenshots | agent | S | ai | 2 | TASK-3 | 0 |
| TASK-27 | Write the sign-off protocol for the manual cases | agent | S | ai | 1 | — | 0 |
| TASK-28 | Collect the store screenshots and check their sizes | agent | M | human | 11 | TASK-3, TASK-25, TASK-26 | 2 |
| TASK-29 | Verify that behaviour, the shared module and the web size are unchanged | agent | S | ai | 11 | TASK-25 | 0 |
| TASK-30 | PM signs off that every screen matches direction A, and the screen-reader review | human | S | none | 12 | TASK-27, TASK-25, TASK-29 | 1 |
| TASK-31 | PM signs off the app icon and the logo | human | S | none | 10 | TASK-27, TASK-23, TASK-24 | 2 |
| TASK-32 | PM checks the name in the store listings and signs off the store screenshots | human | S | none | 12 | TASK-27, TASK-21, TASK-28 | 2 |
