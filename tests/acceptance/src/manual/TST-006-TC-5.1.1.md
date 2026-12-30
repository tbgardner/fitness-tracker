# TST-006 TC-5.1.1 the rest alert comes at most 2 seconds after the end of the rest, on each real phone

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-006/US-5.AC-1 and CP-006/NFR-1. No executable test exists or is needed:
the delay on a locked, real phone can't be measured on an emulator (TST-006 strategy, manual level).
Done by the PM on two phones: the PM's Samsung and the PM's iPhone. Same session as the other manual checks of TST-006: tapping the alert on the
iPhone, the vibration in the app, and the timed logging of CP-006/NFR-2.

## Given
The phone shown, with the permissions given and a rest of 1:00 running after a set of Back Squat. The screen is locked.
A clock with seconds is filmed next to it.

## When
The rest ends. This is repeated 10 times.

## Then
In 10 of 10 rests, the rest alert "Rest over", "Back Squat" comes at most 2 seconds after the end, with the sound and
vibration that the phone's settings give it.

## Evidence to attach
- One film per phone (or one per rest), kept in `evidence/` as `TC-5.1.1-<phone>-<yyyy-mm-dd>.mp4`, that shows the phone and the clock in one frame for all 10 rests.
- The filled table below, one row per rest.
- A screenshot of the phone's settings that are listed under "Settings that must be on".
No real personal data in the films or screenshots: the lock screen shows only "Rest over" and "Back Squat"; hide other notifications and the name of the account.

## Settings that must be on
Check each one before the first rest and write it in the record.

Both phones:
- A build that talks to dev or prod, signed in to a fixed test account, with the rest timer on (the "Rest timer" switch in a current workout).
- Back Squat with a rest time of 1:00 ("Rest time of Back Squat: 1:00").
- Notifications for Fiare allowed.
- The phone is not muted and not in a focus mode (Do Not Disturb off), with the ringer or vibration the PM wants to judge on.
- The battery saver is off, and Fiare is not restricted in the background.
- The phone's own clock is set automatically.

Samsung (Android):
- "Alarms & reminders" allowed for Fiare (Settings, Apps, Fiare, "Alarms & reminders"; on Android 14 and later it is off until allowed). Without it the alarm is inexact and the alert may come minutes late: the line "Your phone may show the alert some minutes late." must not be shown in the workout.
- The category "Rest timer" of Fiare's notifications is on, with sound and vibration, and shown on the lock screen.

iPhone:
- Notifications for Fiare on: allow notifications, lock screen on, sounds on.
- Time Sensitive notifications allowed, and no focus mode on.

## How to film the rests
1. Put the phone flat, lock screen towards the camera. Put a clock with seconds (a second phone, a watch, or a clock website on a screen) next to it, so both are in one frame. Use a camera of at least 30 frames per second, ideally 60, so one second is at least 30 frames.
2. Start filming. Say the phone and the number of the rest aloud ("Samsung, rest 1").
3. In Fiare, log a set of Back Squat (for example 5 × 100) so that the rest of 1:00 starts, and look at the countdown start. Write down the time on the clock at which the rest started.
4. Lock the phone with its power button. Don't touch it until the alert has come.
5. The rest ends 1:00 after it started. Read the time on the clock at which the rest should end (start + 1:00) and the time on the clock when the alert appears on the lock screen, frame by frame if needed. The delay is the second minus the first. Also note whether you heard the sound and felt the vibration the phone's settings give it.
6. Dismiss the alert, open Fiare, finish or remove the set, and repeat from step 3, until there are 10 rests. Don't stop the film between rests, or start a new film and name it with the rest numbers.
7. After 10 rests, stop the film, and repeat for the other phone.
A rest passes when the delay is at most 2 seconds and the alert says "Rest over" and "Back Squat". One failed rest fails the case: it needs 10 of 10.

## Record
Phone 1: the PM's Samsung. Android version: ______. Build (dev or prod): ______. Date: ______.

| Rest | Rest started (clock) | Rest should end (clock) | Alert seen (clock) | Delay (s) | At most 2 s | Text "Rest over", "Back Squat" | Sound | Vibration |
|---|---|---|---|---|---|---|---|---|
| 1 | | | | | | | | |
| 2 | | | | | | | | |
| 3 | | | | | | | | |
| 4 | | | | | | | | |
| 5 | | | | | | | | |
| 6 | | | | | | | | |
| 7 | | | | | | | | |
| 8 | | | | | | | | |
| 9 | | | | | | | | |
| 10 | | | | | | | | |

Phone 2: the PM's iPhone. iOS version: ______. Build (dev or prod): ______. Date: ______.

| Rest | Rest started (clock) | Rest should end (clock) | Alert seen (clock) | Delay (s) | At most 2 s | Text "Rest over", "Back Squat" | Sound | Vibration |
|---|---|---|---|---|---|---|---|---|
| 1 | | | | | | | | |
| 2 | | | | | | | | |
| 3 | | | | | | | | |
| 4 | | | | | | | | |
| 5 | | | | | | | | |
| 6 | | | | | | | | |
| 7 | | | | | | | | |
| 8 | | | | | | | | |
| 9 | | | | | | | | |
| 10 | | | | | | | | |

Settings checked (write yes or no, and where the screenshot is):

| Setting | Samsung | iPhone |
|---|---|---|
| Rest timer on, Back Squat rest time 1:00 | | |
| Notifications for Fiare allowed | | |
| Not muted, no focus mode | | |
| Battery saver off, Fiare not restricted | | |
| "Alarms & reminders" allowed (Samsung) / Time Sensitive allowed (iPhone) | | |
| Evidence files | | |

Findings: ______

## Result
Where the PM records it: this file.

- Result (confirmed / not confirmed): ______ (10 of 10 rests at most 2 seconds late, on each phone)
- PM name: ______
- Date: ______
