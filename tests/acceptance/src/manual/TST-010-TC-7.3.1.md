# TST-010 TC-7.3.1 "Reduce Transparency" replaces the glass on the PM's iPhone

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-010/US-7.AC-3 (ARCH-010 D-1: iOS follows the user's setting for
transparency itself). No executable test exists or is needed: Apple's glass can't be seen in a test (TST-010 strategy, manual level).
Done by the PM on the PM's iPhone, right after TC-7.1.1.

## Given
The iPhone and the workout of TC-7.1.1 (iOS 26 or later, a workout with 3 exercises).

## When
The user turns on "Reduce Transparency" in the iPhone's settings and does the same again.

## Then
The glass of the buttons and the menu is replaced as in Apple's own apps, and everything else is as before.

## Settings of the iPhone
Write each one in the record before the first step.
- iOS version: ______ (it must be 26 or later).
- Model: ______
- Reduce Transparency (Settings, Accessibility, Display & Text Size): off at the start, on from step 3.
- Increase Contrast: off. Reduce Motion: off. Appearance: Light.
- Text size and Display Zoom: the same as in TC-7.1.1: ______
- The build and its version number: ______ (the same build as in TC-7.1.1).
- For the comparison: one of Apple's own apps that has a bar with glass buttons, for example Notes or Messages.

## Evidence to attach
- A screenshot per step with a result, kept in `evidence/` as `TST-010-TC-7.3.1-<step>-<yyyy-mm-dd>.png`, and one of the Apple app's bar with
  Reduce Transparency on.
- The filled record below.
No real personal data: the fixed test account only.

## Steps
1. With "Reduce Transparency" off, open the workout and do the steps of TC-7.1.1 that scroll the sets and open the menu ("More").
   Take a screenshot of the bar and of the open menu. This is "before".
2. Open the same Apple app and look at how its bar and menu look with the setting off.
3. In Settings, turn on "Reduce Transparency". Go back to Fiare (it can stay open).
4. Open the workout and do the same again: scroll the sets under the bar, open the menu, hold "Back" and "Save workout". Take
   a screenshot of the bar and of the open menu. This is "after".
5. Look at the Apple app again, with the setting on, and compare. Look: the glass of the buttons and of the menu is replaced as in
   the Apple app.
6. Look at everything else of the workout, compared with "before": the colours, the places of the buttons, the names that are shown
   when holding, the swipe back, and the sets under the bar (still not readable through it).
7. Turn "Reduce Transparency" off again.

## Record
Result of each check: ok / not ok, and a note for each not ok.

| Step | What is checked | Result | Evidence file |
|---|---|---|---|
| 4 | The glass of the buttons is replaced as in the Apple app | | |
| 4 | The glass of the menu is replaced as in the Apple app | | |
| 6 | The colours and the places of the buttons are as before | | |
| 6 | Holding shows "Back" and "Save workout", and the swipe goes back, as before | | |
| 6 | No set can be read through the bar | | |
| 7 | With the setting off again, the glass is back | | |

Findings (each one fixed, or logged as a fast-lane change or issue): ______

## Result
- Result (passed / not passed): ______
- PM name: ______
- Date: ______
