# PLAN-009 v1 — Fiare — the workout on the lock screen

> Generated from `PLAN-009.yaml` — do not edit. Status: **approved**. Parent: ARCH-009 v1, TST-009 v1, UXD-009 v2.

**31 tasks** — 28 agent, 3 human — in 16 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Trials and groundwork

Real phones have shown how the lock screen behaves, and the rule, the record and the test harnesses are proven. The app still looks as before.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Try the lock screen on the iPhone and the Samsung | human | S | none | 1 | — | 2 |
| TASK-2 | Create the identifier and the profile of the iPhone extension | human | S | none | 1 | — | 0 |
| TASK-3 | Copy the UXD-009 theme and generate the workout view values | agent | S | two_ai | 2 | TASK-1 | 0 |
| TASK-4 | Build the Android app against Android 17 | agent | M | two_ai | 2 | TASK-1 | 0 |
| TASK-5 | Add the rule of the workout view to the shared module | agent | M | ai | 2 | TASK-1 | 0 |
| TASK-6 | Add the view record and the rest commands without a screen | agent | M | ai | 3 | TASK-5 | 0 |
| TASK-7 | Hand the workout view to the app and start the rest before any screen | agent | M | ai | 4 | TASK-6 | 0 |
| TASK-8 | Extend the ui harness: a workout view that remembers its states | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-9 | Extend the e2e harness: buttons, swiping and the settings of notifications | agent | M | ai | 3 | TASK-4 | 0 |

## MS-2: The view follows the workout

In the app's tests, the workout view says the right thing at every moment of a workout; phones don't show it yet.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-10 | Write the ui cases of the next exercise and set | agent | M | ai | 6 | TASK-8 | 0 |
| TASK-11 | Write the ui cases of when the view is there | agent | M | ai | 6 | TASK-8 | 0 |
| TASK-12 | Write the ui cases of the rest in the view | agent | M | ai | 6 | TASK-8 | 0 |
| TASK-13 | Write the ui cases of a workout left open | agent | M | ai | 6 | TASK-8 | 0 |
| TASK-14 | Show the next exercise and set in the workout view | agent | M | ai | 7 | TASK-10, TASK-11 | 4 |
| TASK-15 | Take the workout view away when it is over | agent | M | two_ai | 8 | TASK-14 | 4 |
| TASK-16 | Follow the rest in the workout view | agent | M | ai | 9 | TASK-12, TASK-15 | 4 |
| TASK-17 | Handle a workout that is left open | agent | M | ai | 10 | TASK-13, TASK-16 | 4 |

## MS-3: The lock screen on Android

On dev, an Android phone shows the next set and the time left, has "+15" and "Skip", and shows one card when a rest is over.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-18 | Write the e2e cases of the card and the end of a rest | agent | M | ai | 4 | TASK-9 | 0 |
| TASK-19 | Write the e2e cases of the two buttons and of saving | agent | M | ai | 4 | TASK-9 | 0 |
| TASK-20 | Write the e2e cases of settings, swiping and layouts | agent | M | ai | 4 | TASK-9 | 0 |
| TASK-21 | Android: show the workout as a notification | agent | M | ai | 11 | TASK-3, TASK-17, TASK-18, TASK-19, TASK-20 | 3 |
| TASK-22 | Android: "+15" and "Skip" without opening the app | agent | M | two_ai | 12 | TASK-21 | 4 |
| TASK-23 | Android: one card at the end of a rest | agent | M | two_ai | 13 | TASK-22 | 3 |
| TASK-24 | Android: swiping away and going after an hour | agent | S | ai | 14 | TASK-23 | 3 |
| TASK-25 | Android: the Live Update on Android 16 and later | agent | M | two_ai | 15 | TASK-24 | 1 |

## MS-4: The lock screen on the iPhone

The same on the iPhone, with the Dynamic Island, and the PM has tried the result on both phones.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-26 | Write the checklists for real phones and allow a second iPhone identifier | agent | M | ai | 6 | TASK-8 | 0 |
| TASK-27 | iPhone: draw the card and the Dynamic Island | agent | M | two_ai | 11 | TASK-3, TASK-17, TASK-26 | 0 |
| TASK-28 | iPhone: start, change and end the Live Activity | agent | M | ai | 12 | TASK-27 | 4 |
| TASK-29 | iPhone: the two buttons and swiping away | agent | M | two_ai | 13 | TASK-28 | 4 |
| TASK-30 | Sign the extension in a release | agent | S | two_ai | 12 | TASK-2, TASK-27 | 0 |
| TASK-31 | Try the result on phones and deploy to production | human | M | none | 16 | TASK-25, TASK-29, TASK-30 | 11 |
