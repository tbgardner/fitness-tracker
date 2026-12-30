# PLAN-009/TASK-1 — runbook: try the lock screen on the iPhone and the Samsung

Executor: human (Tiberiu, PM and tech lead), `when: setup`, before any agent starts. Claude prepares steps 1 to 3 in the project thread; steps 4 to 7 take about 45 minutes, most of it waiting for rests to end.
Definition of done (PLAN-009): the Outputs table is filled in and on this Brief's branch; the differences between ARCH-009 and `main` are settled; the card turned lime at most 2 minutes after the end in every try, or the PM has decided again; the trial code is not merged.

## Before
BRF-006, BRF-010 and BRF-008 are on `main`.

## Steps
1. **Compare with `main` (Claude):** the rest keeper, the timer store, both rest alerts, the stored draft, the iPhone project and the release lane against ARCH-009 §2 and §4 and against PLAN-009's tasks. A difference that changes a decision or a task becomes a new version of that document, which you approve before you go on.
2. **Settings of the run (Claude):** BRF-009 in `sdlc/run.yaml` as a hands-off Brief, with its own block of fast-lane numbers.
3. **Trial build (Claude):** the throwaway branch `trial/lock-screen`, made from `main`: a page with buttons that start a rest of 1:00 or 3:00 as a Live Activity on the iPhone and as an Android Live Update, both changing to "Rest over" without the app running, and a notification at the exact end to compare with.
4. **Install it** from the Mac's checkout of that branch: on the iPhone from Xcode, which creates its own development profile, and on the Samsung from Android Studio.
5. **iPhone, how late is the lime card?** Start a rest of 1:00, swipe Fiare out of the app switcher, lock the phone, and note how many seconds after the notification the card turns lime. Five times with 1:00 and five times with 3:00. Then once with the phone left dark for the whole rest.
6. **iPhone, the button:** with Fiare closed, unlock on the lock screen with Face ID and tap "+15". The time must rise without Fiare opening.
7. **Samsung:** start a rest and lock the phone. Is the card a Live Update (at the top, with a chip in the status bar when another app is open) or a normal notification? Is the time large and readable?
8. Fill in the table. If the card turned lime later than 2 minutes or not at all, stop: you decide again on ARCH-009/Q-1 first.
9. `sdlc/run --plan PLAN-009 confirm TASK-1`. It works only once PR 1095 is merged and the Mac's folder has the newest `main`; before that it says "no Plan file".

## Outputs
| What | Name | Where |
|---|---|---|
| Comparison with `main` | commit, differences and new versions or "none", to fill in | this table |
| Settings of the run | fast-lane block, to fill in | sdlc/run.yaml |
| iPhone and iOS version | to fill in | this table |
| Seconds until the lime card, rests of 1:00 | five values, to fill in | this table |
| Seconds until the lime card, rests of 3:00 | five values, to fill in | this table |
| "+15" with Fiare closed | result, to fill in | this table |
| Samsung, Android and One UI version | to fill in | this table |
| How the Samsung shows the card | Live Update or normal notification, findings, to fill in | this table |
