# TST-010 TC-1.3.2 the keyboard makes room on the PM's iPhone and nothing stands under the clock

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-010/US-1.AC-3 (ARCH-010 D-2). No executable test exists or is
needed: how iOS makes room for its keyboard can't be seen in a test (TST-010 strategy, manual level). Done by the PM on the PM's iPhone,
in the same session as TC-7.1.1 and TC-7.3.1.

## Given
The PM's iPhone, with a build that talks to dev, signed in to a fixed test account, and a workout with 3 exercises and 6 sets each.

## When
The user scrolls to the top, the middle and the end, and each time taps a field there. After that they tap each field of Log in,
Sign up, Create exercise and Delete account.

## Then
Each time the field is visible, nothing is shown under the clock, and there is no empty space above the keyboard.

## Settings of the iPhone
Write each one in the record before the first step.
- iOS version: ______ (the phone's Settings, General, About).
- Model and screen: ______
- Text size (Settings, Display & Brightness, Text Size) and "Bold Text": the usual ones, and written down: ______
- Display Zoom (Settings, Display & Brightness, View): Standard.
- Keyboard: Settings, General, Keyboard: "Predictive" on or off as the PM uses it: ______; one keyboard language: ______
- Reduce Motion and Reduce Transparency: off (TC-7.3.1 turns Reduce Transparency on later).
- Orientation: portrait, Portrait Orientation Lock on.
- A hardware keyboard is not connected.
- The build and its version number: ______

## Evidence to attach
- One screenshot, or a short screen recording, per place and field, kept in `evidence/` as `TST-010-TC-1.3.2-<place>-<yyyy-mm-dd>.png`.
- The filled record below.
No real personal data in the screenshots: use the fixed test account, and hide the account's email.

## Steps
1. Open the workout of the Given. Open the first exercise of it; open the others when a step needs them.
2. Scroll to the top. Tap a field of a set there. Look at the three checks of "Then". Write the result. Close the keyboard.
3. Scroll to the middle. Tap a field of a set there. Check, write, close the keyboard.
4. Scroll to the end. Tap the weight of the last set. Check, write, close the keyboard.
5. Go to Log in (sign out, or use a second build) and tap each of its fields: email, password. Check, write.
6. Do the same for each field of Sign up, of Create exercise (Profile or the picker, "Create exercise") and of Delete account.

## Record
Result of each check: ok / not ok, and a note for each not ok.

| Place and field | Field visible | Nothing under the clock | No empty space above the keyboard | Evidence file |
|---|---|---|---|---|
| Workout, top, a field | | | | |
| Workout, middle, a field | | | | |
| Workout, end, weight of the last set | | | | |
| Log in, email | | | | |
| Log in, password | | | | |
| Sign up, each field (list them) | | | | |
| Create exercise, each field (list them) | | | | |
| Delete account, each field (list them) | | | | |

Findings (each one fixed, or logged as a fast-lane change or issue): ______

## Result
- Result (passed / not passed): ______
- PM name: ______
- Date: ______
