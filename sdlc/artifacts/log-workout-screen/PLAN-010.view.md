# PLAN-010 v3 — Fiare — a better Log workout screen

> Generated from `PLAN-010.yaml` — do not edit. Status: **in_review**. Parent: ARCH-010 v3, TST-010 v4, UXD-010 v3.

**37 tasks** — 35 agent, 2 human — in 20 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Groundwork and a trial on the iPhone

Apple's bar and the keyboard are tried on a real iPhone, and the building blocks and test harnesses are proven. The app still looks as before.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Try Apple's bar and the keyboard on the iPhone | human | S | none | 1 | — | 3 |
| TASK-2 | Copy the UXD-010 theme and generate the workout screen values | agent | S | two_ai | 1 | — | 0 |
| TASK-3 | Keep the open exercise in the draft of a new workout | agent | S | ai | 1 | — | 0 |
| TASK-4 | Add the hint rule and the hint store to the shared module | agent | M | ai | 1 | — | 0 |
| TASK-5 | Add the icon button, the top bar and the parts that the platforms hand in | agent | M | ai | 2 | TASK-1, TASK-2, TASK-4 | 0 |
| TASK-6 | Extend the ui harness: screen size, keyboard, hints and one place for every control | agent | M | ai | 3 | TASK-3, TASK-5 | 0 |
| TASK-7 | Let the existing ui tests use the shared helpers | agent | M | ai | 4 | TASK-6 | 0 |
| TASK-8 | Extend the e2e harness: the phone’s keyboard, a swipe and the way back | agent | M | ai | 3 | TASK-5 | 0 |

## MS-2: Room for the sets and a way back

On dev, a workout on a phone has a top bar with back, a menu and save, no navigation bar, compact set rows without numbers, and nothing slides under the clock.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-9 | Write the ui cases of more room for the sets | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-10 | Write the ui cases of going back | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-11 | Write the ui cases of the top bar and the alert | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-12 | Write the ui cases of sets without numbers | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-13 | Write the e2e cases and the checklists for the iPhone | agent | M | ai | 4 | TASK-8 | 0 |
| TASK-14 | Give a workout a top bar with back, without the navigation bar | agent | M | ai | 6 | TASK-9, TASK-10, TASK-13 | 5 |
| TASK-15 | Move save, discard and delete into the top bar | agent | M | ai | 7 | TASK-11, TASK-14 | 2 |
| TASK-16 | Say in an alert why a workout can’t be saved | agent | M | ai | 8 | TASK-15 | 3 |
| TASK-17 | Bring the top bar to the exercise screens | agent | M | ai | 7 | TASK-14 | 2 |
| TASK-18 | Draw the sets as compact rows without numbers | agent | M | ai | 9 | TASK-12, TASK-16, TASK-17 | 8 |
| TASK-19 | Let only the app make room for the keyboard | agent | M | ai | 10 | TASK-18 | 2 |

## MS-3: Logging without scrolling

On dev, only the current exercise is open, a set goes with a swipe and comes back with "Undo", and the next set is reached from the keyboard.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-20 | Write the ui cases of the open exercise | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-21 | Write the ui cases of removing a set | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-22 | Write the ui cases of removing an exercise and of the line with "Undo" | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-23 | Write the ui cases of the next set while typing | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-24 | Keep only the current exercise open | agent | M | ai | 11 | TASK-3, TASK-19, TASK-20 | 6 |
| TASK-25 | Remove a set with a swipe or a bin | agent | M | ai | 12 | TASK-10, TASK-21, TASK-24 | 3 |
| TASK-26 | Bring a removed set back with "Undo" | agent | M | ai | 13 | TASK-13, TASK-22, TASK-25 | 6 |
| TASK-27 | Bring a removed exercise back, and give screen readers time | agent | S | ai | 14 | TASK-26 | 2 |
| TASK-28 | Add the keyboard bar with "Close keyboard" and "Add set" | agent | M | ai | 15 | TASK-9, TASK-23, TASK-27 | 5 |
| TASK-29 | Go to the next field from the keyboard | agent | M | ai | 16 | TASK-28 | 2 |

## MS-4: Icons that explain themselves, at home on the iPhone

Hints, names on holding an icon, the wide layout and Apple's own bar and alert are in place, and the PM has tried and timed the result.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-30 | Write the ui cases of icons without words and of the hint about drop sets | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-31 | Write the ui cases of the other hints | agent | M | ai | 5 | TASK-7 | 0 |
| TASK-32 | Finish the wide layout with icons | agent | M | ai | 17 | TASK-29, TASK-30 | 2 |
| TASK-33 | Show the hint about drop sets | agent | M | ai | 18 | TASK-32 | 2 |
| TASK-34 | Show the hints about the keyboard bar and the swipe | agent | M | ai | 19 | TASK-31, TASK-33 | 3 |
| TASK-35 | iOS: Apple's own top bar | agent | M | two_ai | 18 | TASK-32 | 3 |
| TASK-36 | iOS: Apple's own alert | agent | S | ai | 19 | TASK-35 | 0 |
| TASK-37 | Try the result on phones, time the logging and deploy to production | human | M | none | 20 | TASK-34, TASK-36 | 4 |
