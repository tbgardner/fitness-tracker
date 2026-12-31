# TST-010 TC-7.1.1 the top bar is Apple's with the glass effect on an iPhone with iOS 26 or later

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-010/US-7.AC-1 (ARCH-010 D-1). No executable test exists or is
needed: Apple's glass can't be seen in a test (TST-010 strategy, manual level). The bar of the shared screen is Apple's, so tests of
the shared app prove only the drawn bar with the same names. Done by the PM on the PM's iPhone, in the same session as TC-1.3.2 and
TC-7.3.1.

## Given
The PM's iPhone with iOS 26 or later, and a workout with 3 exercises.

## When
The user scrolls the sets under the top bar, opens its menu, opens the exercise picker, holds a finger on back and on save, and goes
back with a swipe from the left edge.

## Then
The bar is Apple's; its buttons and its menu have the glass effect; no set can be read through the bar; holding shows "Back" and
"Save workout" and does nothing else; the swipe goes back.

## Settings of the iPhone
Write each one in the record before the first step.
- iOS version: ______ (it must be 26 or later).
- Model: ______
- Reduce Transparency: off (Settings, Accessibility, Display & Text Size). TC-7.3.1 turns it on.
- Increase Contrast: off. Reduce Motion: off.
- Appearance: Light for steps 1 to 6, then Dark for step 7 (Settings, Display & Brightness).
- Text size and Display Zoom: the usual ones: ______
- Touch Accommodations, "Hold Duration": off. VoiceOver and Zoom: off.
- Portrait Orientation Lock on.
- The build and its version number: ______ (a build that talks to dev, signed in to a fixed test account).

## Evidence to attach
- A screenshot of each step with a "Look at" result, and a short screen recording of steps 2 and 6, kept in `evidence/` as
  `TST-010-TC-7.1.1-<step>-<yyyy-mm-dd>.png` (or `.mp4`).
- The filled record below.
No real personal data: the fixed test account only, with its email hidden.

## Steps
1. Open the workout of the Given. Look at the top bar: it is Apple's bar, with "Back" at the left and the menu ("More") and
   "Save workout" at the right.
2. Scroll the sets slowly up and down under the bar. Look at the bar's buttons: they have the glass effect. Look under the bar: no
   set can be read through it.
3. Open the menu of the bar. Look: the menu is iOS's own menu, with the glass effect, and its entries have an icon and words.
   Close it.
4. Open the exercise picker ("Add exercise"). Look at its bar: Apple's bar, with "Back" and "Create exercise".
5. Hold a finger on "Back", and then on "Save workout" (in the workout). Look: each shows its name, "Back" and "Save workout", below
   the bar, and nothing else happens: no going back, no saving.
6. Go back from the picker and from the workout with a swipe from the left edge. Look: each swipe goes back one screen, and the
   workout is as it was left. (Extra observation: Calendar says "Continue workout".)
7. Extra observation, not part of the case: switch to Dark appearance and look at steps 1 and 2 again.

## Record
Result of each check: ok / not ok, and a note for each not ok.

| Step | What is checked | Result | Evidence file |
|---|---|---|---|
| 1 | The bar is Apple's, with the buttons in their places | | |
| 2 | The buttons have the glass effect | | |
| 2 | No set can be read through the bar | | |
| 3 | The menu has the glass effect, entries with icon and words | | |
| 4 | The bar of the picker is Apple's | | |
| 5 | Holding "Back" shows "Back" and does nothing else | | |
| 5 | Holding "Save workout" shows "Save workout" and does nothing else | | |
| 6 | The swipe from the left edge goes back | | |
| 7 | Extra observation, doesn't decide the result: steps 1 and 2 in Dark appearance | | |

Findings (each one fixed, or logged as a fast-lane change or issue): ______

## Result
- Result (passed / not passed): ______
- PM name: ______
- Date: ______
