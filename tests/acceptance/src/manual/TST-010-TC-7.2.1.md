# TST-010 TC-7.2.1 the top bar is Apple's flat bar on iOS 16 and iOS 18

Manual case (`manual_reason: human_judgement`). Verifies CP-010/US-7.AC-2 (ARCH-010 D-1). No executable test exists or is needed:
whether the bar is Apple's flat one is a judgement of the eye (TST-010 strategy, manual level). Done by the PM in a simulator with
iOS 16 and in one with iOS 18 (an iPhone with those versions can stand in for it). Examples: `ios: '16'` and `ios: '18'`: each
is done and recorded on its own.

## Given
An iPhone or a simulator with the iOS shown (16 or 18).

## When
The user opens a workout and the exercise picker.

## Then
The bar is Apple's flat one without glass, with back at the left and the menu and save at the right.

## Settings of the simulator or iPhone
Write each one in the record before the first step.
- iOS version: 16.______ or 18.______ (one record per version).
- Device model of the simulator or phone: ______
- Appearance: Light (then Dark once, for the extra observation of step 3).
- Reduce Transparency: off. Increase Contrast: off.
- Text size: default (Settings, Display & Brightness, Text Size), Display Zoom: Standard.
- The build and its version number: ______ (a build that talks to dev, signed in to a fixed test account; a workout with 3
  exercises).

## Evidence to attach
- A screenshot of the workout and one of the picker per iOS version, kept in `evidence/` as
  `TST-010-TC-7.2.1-ios<version>-<screen>-<yyyy-mm-dd>.png`.
- The filled record below.
No real personal data: the fixed test account only.

## Steps
1. Open a workout. Look at the top bar: Apple's flat bar, without the glass effect, in the theme's bar colour.
2. Look at the places: "Back" at the left; the menu ("More") and "Save workout" at the right, with the same icons as on iOS 26.
3. Extra observation, not part of the case and it doesn't decide the result: scroll the sets under the bar and look whether any set can be read through it; switch to Dark appearance and look again.
4. Open the exercise picker ("Add exercise"). Look: the same flat bar, with "Back" at the left and "Create exercise" at the right.

## Record
Result of each check: ok / not ok, and a note for each not ok. One column per iOS version.

| Step | What is checked | iOS 16 | iOS 18 |
|---|---|---|---|
| 1 | Apple's flat bar, without glass | | |
| 2 | Back at the left; menu and save at the right | | |
| 3 | Extra observation, doesn't decide the result: no set can be read through the bar (Light and Dark) | | |
| 4 | The picker's bar is the same flat bar, with back at the left | | |

Evidence files: ______

Findings (each one fixed, or logged as a fast-lane change or issue): ______

## Result
- Result per version (passed / not passed): iOS 16: ______ / iOS 18: ______
- PM name: ______
- Date: ______
