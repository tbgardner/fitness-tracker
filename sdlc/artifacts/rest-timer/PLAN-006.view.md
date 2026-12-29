# PLAN-006 v5 — Fiare — timed workouts with a rest timer

> Generated from `PLAN-006.yaml` — do not edit. Status: **draft**. Parent: ARCH-006 v3, TST-006 v1, UXD-006 v1.

**38 tasks** — 37 agent, 1 human — in 17 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Walking skeleton: rules, stores and API

The harnesses are proven, and on dev the API keeps rest settings and set times per account, with every earlier workout unchanged.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Bring the ARCH-006 contract into contracts/ and register the rest package | agent | S | ai | 1 | — | 0 |
| TASK-2 | Copy the UXD-006 theme and generate the rest timer values | agent | S | two_ai | 1 | — | 0 |
| TASK-3 | Add the rest settings and set times to the shared API client | agent | M | ai | 2 | TASK-1 | 0 |
| TASK-4 | Add the rules of the rest timer to the shared module | agent | M | ai | 3 | TASK-3 | 0 |
| TASK-5 | Add the timer store and the rest alert interface and hand them to the app | agent | M | ai | 4 | TASK-4 | 0 |
| TASK-6 | Extend the ui harness: rest settings, a clock that moves and a faked rest alert | agent | M | ai | 5 | TASK-3, TASK-5 | 0 |
| TASK-7 | Extend the integration, infra and e2e-prod harnesses | agent | M | two_ai | 3 | TASK-3 | 0 |
| TASK-8 | Extend the e2e harness: notifications, the lock screen and rests of 15 seconds | agent | M | ai | 3 | TASK-3 | 0 |
| TASK-9 | Write the integration cases of the rest settings | agent | M | ai | 4 | TASK-7 | 0 |
| TASK-10 | Write the integration cases of set times, old workouts and deletion | agent | S | two_ai | 4 | TASK-7 | 0 |
| TASK-11 | Backend: predefined rest times in the catalogue | agent | S | ai | 4 | TASK-4 | 0 |
| TASK-12 | Backend: read and change the rest settings | agent | M | two_ai | 5 | TASK-8, TASK-9, TASK-11 | 4 |
| TASK-13 | Backend: keep the time each set was finished | agent | M | ai | 6 | TASK-4, TASK-10, TASK-12 | 3 |

## MS-2: The rest runs in the workout

With the timer on, finishing a set starts the exercise's own rest time, which can be seen, changed, skipped and found again after closing the app.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-14 | Write the ui cases of turning the timer on and off | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-15 | Write the ui cases of the rest time of each exercise | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-16 | Write the ui cases of a rest that starts by itself | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-17 | Write the ui cases of the running rest | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-18 | Write the e2e cases of coming back during a rest | agent | M | ai | 4 | TASK-8 | 0 |
| TASK-19 | Turn the rest timer on and off in a new workout | agent | M | ai | 7 | TASK-2, TASK-12, TASK-14, TASK-15 | 4 |
| TASK-20 | Show and change the rest time next to each exercise | agent | M | ai | 8 | TASK-15, TASK-19 | 7 |
| TASK-21 | Remember when each set was finished | agent | M | ai | 8 | TASK-13, TASK-14, TASK-19 | 1 |
| TASK-22 | Start a rest when a set is finished and show the time left | agent | M | ai | 9 | TASK-16, TASK-18, TASK-20, TASK-21 | 11 |
| TASK-23 | Add the buttons of the rest row and "Rest over" | agent | M | ai | 10 | TASK-17, TASK-18, TASK-22 | 7 |
| TASK-24 | End the rest quietly | agent | S | ai | 11 | TASK-14, TASK-16, TASK-23 | 4 |
| TASK-25 | Keep the rest in view while the user scrolls or types | agent | M | ai | 12 | TASK-17, TASK-24 | 1 |

## MS-3: Nobody misses the end of a rest

The row flashes and the phone vibrates with the app open; a locked Android phone or iPhone shows an alert.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-26 | Write the ui cases of the end of a rest and of the notifications | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-27 | Flash, say and vibrate when the rest is over | agent | M | ai | 13 | TASK-25, TASK-26 | 5 |
| TASK-28 | Explain and ask for notifications at the right moment | agent | M | ai | 14 | TASK-24, TASK-26, TASK-27 | 3 |
| TASK-29 | Write the e2e cases of the rest alert and the checklist for real phones | agent | M | ai | 4 | TASK-8 | 0 |
| TASK-30 | Show "Rest over" on the other screens | agent | S | ai | 14 | TASK-26, TASK-27 | 1 |
| TASK-31 | Android: the rest alert | agent | M | two_ai | 15 | TASK-27, TASK-28, TASK-29 | 2 |
| TASK-32 | iOS: the rest alert | agent | M | two_ai | 15 | TASK-27, TASK-28 | 1 |

## MS-4: Times between sets and the PM's checks

A saved workout shows the time between sets, the privacy notice names the new data, and the PM has tried and timed the result.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-33 | Write the ui cases of the time between sets | agent | M | ai | 6 | TASK-6 | 0 |
| TASK-34 | Write the cases of the privacy notice, log-out and deletion | agent | M | ai | 6 | TASK-6, TASK-7 | 0 |
| TASK-35 | Show the time between sets in a saved workout | agent | M | ai | 13 | TASK-25, TASK-33 | 6 |
| TASK-36 | Clear the rest from the device at log-out and account deletion | agent | S | two_ai | 16 | TASK-31, TASK-32, TASK-34 | 1 |
| TASK-37 | Name the set times and rest settings in the privacy notice | agent | S | two_ai | 7 | TASK-34 | 2 |
| TASK-38 | Try the result on phones, time the alert and deploy to production | human | M | none | 17 | TASK-30, TASK-31, TASK-32, TASK-35, TASK-36, TASK-37 | 2 |
