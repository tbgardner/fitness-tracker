# PLAN-005 v1 — Fiare — quicker workout logging and a clearer calendar

> Generated from `PLAN-005.yaml` — do not edit. Status: **approved**. Parent: ARCH-005 v1, TST-005 v1, UXD-005 v1.

**35 tasks** — 33 agent, 2 human — in 14 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Walking skeleton: rules and API

The harnesses are proven, and on dev the API stores a bodyweight set, a drop set and a repeated save correctly, with every earlier workout unchanged.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Time how long logging an exercise takes today | human | S | none | 1 | — | 0 |
| TASK-2 | Bring the ARCH-005 contract into contracts/ and merge it in the loader | agent | S | ai | 1 | — | 0 |
| TASK-3 | Copy the UXD-005 theme and generate the muscle picture values | agent | S | two_ai | 1 | — | 0 |
| TASK-4 | Add the draft store to the shared module and hand it to the app | agent | M | ai | 1 | — | 0 |
| TASK-5 | Extend the ui harness: drafts, a silent API, two users and the window size | agent | M | ai | 2 | TASK-4 | 0 |
| TASK-6 | Extend the integration harness: items of the old form | agent | S | two_ai | 1 | — | 0 |
| TASK-7 | Extend the e2e harness: close the app or the tab and come back | agent | M | ai | 1 | — | 0 |
| TASK-8 | Retire the tests of the superseded cases | agent | M | ai | 3 | TASK-5 | 0 |
| TASK-9 | Add the rules for bodyweight, empty sets, drops and the PR order | agent | M | ai | 4 | TASK-2, TASK-8 | 1 |
| TASK-10 | Write the integration cases of the bodyweight exercises | agent | M | ai | 5 | TASK-6, TASK-9 | 0 |
| TASK-11 | Write the integration cases of repeated saves and drops | agent | S | ai | 5 | TASK-6, TASK-9 | 0 |
| TASK-12 | Backend: the new catalogue and added weight | agent | M | ai | 6 | TASK-9, TASK-10 | 7 |
| TASK-13 | Backend: the workout's id from the client, and drops | agent | M | ai | 7 | TASK-11, TASK-12 | 4 |

## MS-2: Faster entry

On the workout screen the next set appears by itself, drops can be marked, bodyweight exercises can be logged, and exercises are picked from cards with a muscle picture.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-14 | Write the ui cases of the set rows | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-15 | Write the ui cases of the drops and the exercise cards | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-16 | Draw the set rows and the add buttons as designed | agent | M | ai | 7 | TASK-3, TASK-12, TASK-14 | 3 |
| TASK-17 | Let the next set appear and leave out empty sets | agent | M | ai | 8 | TASK-16 | 7 |
| TASK-18 | Add the drop button and the drop set | agent | S | ai | 9 | TASK-13, TASK-15, TASK-17 | 5 |
| TASK-19 | Show the exercises as cards with a muscle picture | agent | M | ai | 7 | TASK-3, TASK-12, TASK-15 | 5 |

## MS-3: A clearer calendar

The calendar has one button and shows the sets of the selected day on every platform; the PR list shows records without weight.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-20 | Write the ui cases of the calendar and the PR list | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-21 | Write the e2e cases of a day's sets | agent | S | ai | 5 | TASK-7, TASK-8, TASK-9 | 0 |
| TASK-22 | Calendar: month between two arrows and one button | agent | M | ai | 6 | TASK-3, TASK-20 | 6 |
| TASK-23 | Calendar: the sets of the selected day on every layout | agent | M | ai | 10 | TASK-13, TASK-18, TASK-21, TASK-22 | 5 |
| TASK-24 | PR list: a record without weight | agent | S | ai | 7 | TASK-12, TASK-20 | 1 |

## MS-4: Nothing entered is lost

An unfinished workout and unsaved changes are kept on the device, and saving happens behind the calendar.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-25 | Write the ui cases of an unfinished workout | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-26 | Write the ui cases of saving in the background | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-27 | Write the ui cases of unsaved changes, log-out and two users | agent | M | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-28 | Write the e2e cases of coming back and saving | agent | S | ai | 5 | TASK-7, TASK-8, TASK-9 | 0 |
| TASK-29 | Keep an unfinished workout | agent | M | ai | 10 | TASK-4, TASK-17, TASK-18, TASK-22, TASK-25, TASK-28 | 5 |
| TASK-30 | Save a new workout behind the calendar | agent | M | ai | 11 | TASK-13, TASK-23, TASK-26, TASK-29 | 7 |
| TASK-31 | Keep and save the changes to a saved workout | agent | M | ai | 12 | TASK-27, TASK-30 | 4 |
| TASK-32 | Clear the drafts at log-out and account deletion | agent | S | two_ai | 13 | TASK-27, TASK-31 | 3 |

## MS-5: Wide window and the PM's checks

The web uses a wide window for logging, and the PM has tried the result, timed it and read the cost.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-33 | Write the ui cases of the wide window | agent | S | ai | 5 | TASK-5, TASK-8, TASK-9 | 0 |
| TASK-34 | Lay out the workout screen and the calendar for a wide window | agent | M | ai | 12 | TASK-19, TASK-23, TASK-30, TASK-33 | 3 |
| TASK-35 | Try the result on dev, time it and accept production | human | M | none | 14 | TASK-24, TASK-32, TASK-34 | 0 |
