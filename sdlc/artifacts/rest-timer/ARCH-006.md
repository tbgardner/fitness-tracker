---
id: ARCH-006
type: architecture
title: "Fiare — timed workouts with a rest timer"
version: 3
status: approved               # draft | in_review | approved | superseded
parents:
  - id: CP-006
    version: 2           # must be an approved version
contracts:
  - ARCH-006.openapi.yaml
data_files:
  - ARCH-006-catalogue.yaml
ui_components: [COMP-2, COMP-3]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-28
updated: 2026-12-28
approved_by: "AI gate (gate-reviewer@3, claude-opus-5-5)"
approved_at: 2026-12-28
---

# Fiare — timed workouts with a rest timer — Architecture

## 1. Summary
The timer runs in the apps. A rest is a moment at which it ends, kept on the device, so closing the app or locking the phone changes nothing; the phone's own alarm (Android) or a local notification (iOS) tells the user, without a server. The API gets three operations for the rest settings, which are kept with the account, and one optional property on a set: when it was finished. The predefined rest times stand in the catalogue on the server and can be changed there without an app release. No new AWS resource; the running cost stays the same.

## 2. Inputs and constraints
- Change proposal: CP-006 v2 (parent Brief BRF-006 v1); screens: UXD-006 v1. Brief constraints carried forward: AWS cost ≤ $10 / month in total, tests add no cost, no sound with the app open, no settings screen, no lock-screen view yet.
- **A delta on ARCH-001, ARCH-003, ARCH-004 and ARCH-005.** Components keep their IDs; there is no new one. Where this Architecture differs on the same item, ARCH-006 wins once approved: the catalogue (ARCH-005-catalogue.yaml, now ARCH-006-catalogue.yaml) and how the apps read answers with properties they don't know ([D-8](#d-8)).
- **The next roadmap item shows the workout on the lock screen.** It needs the running rest from outside the workout screen, so the rest is a small record of its own ([D-1](#d-1)). Nothing else is built for it here.
- BRF-007 (public home page) is built at the same time. §10 says what both touch.
- Constitution CON v3 applies without an exception. P-4: every rule about rests and set times is written once, in [COMP-1](#comp-1). P-17: the time between two sets is worked out when shown, never stored.
- Usage assumptions: ARCH-001 §2 (100 users, about 3 workouts a week each).

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The rules: when a workout is current, when a set is finished, what a rest does, which rest time counts, the times between sets ([D-1](#d-1), [D-2](#d-2), [D-7](#d-7)); the timer store on the device ([D-1](#d-1), [D-5](#d-5)); the API client's new operations ([D-8](#d-8)) | Kotlin Multiplatform |
| <a id="comp-2"></a>COMP-2 | Mobile app | The rest keeper ([D-1](#d-1)), the changed screens of UXD-006, the rest alert of Android and iOS ([D-3](#d-3), [D-4](#d-4)) | Compose Multiplatform; Android `AlarmManager`, iOS `UserNotifications` |
| <a id="comp-3"></a>COMP-3 | Web app | The same screens and keeper, the wide layout; no notification | Compose Multiplatform for Web (Wasm) |
| <a id="comp-6"></a>COMP-6 | API service (backend module) | The rest settings (new package `rest`), `finishedAt` on sets, the catalogue's `rest` | Kotlin/JVM 21 on Lambda |
| <a id="comp-7"></a>COMP-7 | Database | No change to the table or its index; two new kinds of item and one attribute inside the stored sets (§5.2) | DynamoDB |
| <a id="comp-8"></a>COMP-8 | Web hosting | The privacy notice's text and version date (§3.2) | S3, CloudFront |
| <a id="comp-11"></a>COMP-11 | Delivery | The contract copies in `contracts/`, the theme generator's `rest_timer` block, the `rest` package in `sdlc/scope.yaml` under [COMP-6](#comp-6) | GitHub Actions, Python |

### 3.1 Public interfaces between components
**Rules in [COMP-1](#comp-1)** (`shared/rest`), pure functions that get the current time as an argument:

| Function | Result |
|---|---|
| is current | whether a new workout's date and time lies at most 12 hours before now ([CP-006/BR-1](CP-006.md#br-1)) |
| rest time of an exercise | the own one, else the predefined one, else 60 seconds ([CP-006/BR-4](CP-006.md#br-4)) |
| step | a rest time one step of 15 seconds up or down, held between 15 and 600 ([CP-006/BR-3](CP-006.md#br-3)) |
| start, add, take off, restart, skip | the next state of the rest ([D-1](#d-1)) |
| set times to keep | a workout's sets with or without their set times ([D-7](#d-7)) |
| times between sets | for every set nothing, or the seconds since the set before and which set that was ([CP-006/BR-5](CP-006.md#br-5)) |

**Timer store in [COMP-1](#comp-1)** (`shared/rest`): one JSON document per user id with `format` (1), beside the drafts and in the same kind of place as [ARCH-005/D-5](../logging-and-calendar/ARCH-005.md#d-5). It holds:

| Part | Content |
|---|---|
| settings | the last RestSettings the server answered |
| pending | the changes that the server hasn't confirmed: the timer's state and own rest times, each with `changedAt` ([D-5](#d-5)) |
| rest | the one rest of this account on this device, or none ([D-1](#d-1)) |

Its operations are read, write and clear, as for drafts; a document that can't be read is ignored and removed. Tests use an in-memory one. One flag belongs to the device and not to an account: whether Fiare has asked for notifications ([D-4](#d-4)).

**Rest keeper in [COMP-2](#comp-2)** (`app/rest`, common code, so [COMP-3](#comp-3) uses it too): created per signed-in session above the screens, next to the workout keeper. It publishes the settings and the rest; the screens change both only through it.

**Rest alert** (`app/rest`, one interface with a part per platform, handed to the app like the provider sheet):

| Operation | Meaning |
|---|---|
| state | whether alerts are: not asked, allowed, refused, allowed but possibly late (Android, [D-3](#d-3)), or not available (web) |
| ask | shows the phone's question and returns the new state |
| schedule | end moment and exercise name; replaces the alert scheduled before |
| cancel | nothing is scheduled, and a shown alert is removed |
| open settings | the phone's settings page for the state above |
| vibrate | once; nothing on the web |

### 3.2 Screen texts
Only the rows this change adds; every other word of ARCH-001, ARCH-002, ARCH-004, ARCH-005 and ARCH-007 §3.2 stays. Texts marked (UXD) come from UXD-006 §5. Labels in quotes that are not drawn are for the accessibility tree. As before, a text drawn in upper case keeps these words there.

| Screen | Control | Text |
|---|---|---|
| Workout, rest running | Switch | "Rest timer" (UXD), with an on/off state; shown only in a current workout |
| Workout, rest running | Rest time of an exercise | Drawn "<m:ss>", for example "3:00"; label "Rest time of <exercise name>: <m:ss>" (UXD) |
| Workout, rest running | Rest row | A group "Rest, time left" (UXD) whose value is "<m:ss>", for example "2:41"; not announced by itself |
| Workout, rest running | Buttons of the rest row | Drawn "−15" and "+15", labels "15 seconds less" and "15 seconds more"; two icons with the labels "Restart" and "Skip" (UXD). On the web the last two also show as a tooltip |
| Workout, entering the next set | Rest row | The same row and buttons |
| Workout, rest over | Rest row | "Rest over" (UXD), announced once as an alert; the button "Restart" |
| Workout, rest row out of sight | Bar at the bottom | The same words as the row; while the bar is shown, the row is not in the accessibility tree, so each name is found once |
| Calendar, PRs, Profile, exercise picker: rest over | Bar | One button "Rest over" (UXD); announced once as an alert |
| Workout, rest timer off | Switch | "Rest timer", off; no rest time and no rest row |
| Changing a rest time | Row under the exercise's name | "Rest time"; buttons with the labels "15 seconds less" and "15 seconds more" around "<m:ss>"; "Kept for <exercise name> in your next workouts too." (UXD). The row is a group "Rest time of <exercise name>", which tells its buttons apart from those of the rest row |
| Notifications, explanation | Heading, text, button | "Know when your rest is over"; "Fiare can send you a notification when a rest ends while your phone is locked or you use another app. Your phone asks for permission next."; "Continue" (UXD) |
| Workout, notifications refused | Line and link on the "Rest timer" card | "Notifications are off, so there is no alert while the app is closed."; "Open phone settings" (UXD) |
| Workout, alerts possibly late (Android 12 and later) | Line and link in the same place and look | New ([Q-1](#q-1)): "Your phone may show the alert some minutes late."; "Allow alerts on time" |
| Rest alert | Notification | Title "Rest over", text "<exercise name>" (UXD). Its category in Android's settings is named "Rest timer" |
| Saved workout | Time between sets | "<m:ss> since set <n>", for example "3:20 since set 1"; "<m:ss> since the last set of <exercise name>", for example "3:10 since the last set of Back Squat" (UXD) |
| Privacy notice | Training data | The entry becomes: "**Training data:** your workouts (date and time, exercises, sets, repetitions, weights and, when you use the rest timer, the time you finished each set), the exercises you create (name and muscle groups) and your rest settings (whether the rest timer is on and the rest times you chose). Your personal records are calculated from your workouts." |
| Privacy notice | Version | "Version <yyyy-mm-dd>", a new date; the app's `PRIVACY_NOTICE_VERSION` is the same date |

## 4. Decisions

### <a id="d-1"></a>D-1: A rest is a record with an end moment, kept by one keeper
- **Decision:** The rest holds: the workout's id, the exercise's id and name, the number of the set it follows, the moment it started, the moment it ends, and its length for the line that shrinks. It has no running counter: every second the screen shows the end moment minus now, rounded up, and the rest is over once that is zero. The rest keeper owns it and writes it to the timer store at every change. That gives [CP-006/US-3.AC-6](CP-006.md#us-3-ac-6) and [CP-006/US-5.AC-5](CP-006.md#us-5-ac-5) without anything running in the background.
  - **Start:** the start moment is the set time. A new rest replaces the old one ([CP-006/BR-2](CP-006.md#br-2)).
  - **"+15" and "−15"** move the end moment and change no rest time. "−15" with 15 seconds or less left skips; "+15" is disabled when more than 10:00 would be left. **"Restart"** starts a rest with the exercise's rest time of now.
  - **Place:** the row stands under the set with that number. When a set above it is removed the number goes down with it; when the exercise is removed, the bar stands in (UXD-006 §5).
  - **End without a flash:** the timer is turned off, the workout is no longer current, the next set is marked as a drop while it is empty, the workout is saved or discarded, the user logs out or deletes the account, or the session ends by itself. The alert is cancelled with it.
  - **Flash:** only when the zero is reached while the app is on screen. A rest that is already over when the app opens is shown as over, without a flash and without a vibration. When the zero is reached while the app is on screen, the rest alert is cancelled at once (a scheduled one and a shown one); the receiver of [D-3](#d-3) and the delegate of [D-4](#d-4) still show nothing while the app is on screen, for an alarm that fires just before the app sees zero.
- **Alternatives:** A counter that is reduced every second (wrong as soon as the phone sleeps or the browser slows down a hidden tab); the rest inside the workout's draft (the draft is removed when it is empty, and the lock-screen view would have to read a whole workout for one time).
- **Consequences:** A change of the phone's clock moves the rest; CP-006 §7 accepts that. A rest found for a workout that the device no longer keeps is dropped.

### <a id="d-2"></a>D-2: A set is finished once, and the draft remembers it
- **Decision:** Leaving a field already runs one function on every platform (ARCH-005: focus lost, screen left, app in the background). There, in a current workout, a set that is complete and not yet marked `finished` gets the mark. If the timer is on, it also gets its set time and starts the rest; if it is off, it gets the mark only. So a set finished with the timer off neither starts a rest nor gets a time when it is corrected later ([CP-006/US-1.AC-5](CP-006.md#us-1-ac-5), [CP-006/US-2.AC-3](CP-006.md#us-2-ac-3), [CP-006/US-7.AC-3](CP-006.md#us-7-ac-3)), and Pull-Up's added weight comes after the start ([CP-006/US-2.AC-4](CP-006.md#us-2-ac-4)). The stored draft's set gets `finished` and `finishedAt`, both optional, so a draft written by an earlier build still opens; its complete sets count as finished. A set that the app adds is new and unmarked.
- **Alternatives:** Work out from the set times alone whether a set is finished (a set from before the timer was turned on would start a rest when it is corrected); start when the next set appears (set 50 has none, and a set can be completed that isn't the last).
- **Consequences:** Clearing a finished set and typing it again starts no second rest; "Restart" does.

### <a id="d-3"></a>D-3: Android: an exact alarm with the user's permission, and a late one without
- **Decision:** The alert is set with `setExactAndAllowWhileIdle` for the end moment, at the start of the rest and not when the app is left, so an app that is closed or stopped by the system still alerts. A receiver in the app shows the notification from what the alarm carries, without reading the store or the network. If the app is on screen at that moment, it shows nothing ([CP-006/US-4.AC-1](CP-006.md#us-4-ac-1)).
  - **Permission:** Android 12 and later count this as "Alarms & reminders" (`SCHEDULE_EXACT_ALARM`). Android 12 and 13 give it at installation; from Android 14 on it is off until the user allows it in the phone's settings. `USE_EXACT_ALARM`, which needs no question, is reserved by Google Play for alarm, timer and calendar apps, and an app that doesn't qualify can't be published.
  - **Without it:** the alarm is set inexact, with `setWindow`; Android may deliver it 10 minutes late or later. The line of §3.2 says so and leads to the settings page. When the user returns with the permission, the line goes and a running rest is set again, exact. The line comes only when notifications are allowed: one line at a time.
  - **Notification:** a category "Rest timer" of high importance with the phone's standard sound and vibration, visible on the lock screen. A tap opens the app on the workout.
- **Alternatives:** A foreground service that keeps the app alive during a rest: it needs no visit to the settings, but shows a second, permanent notification during every rest, which CP-006 §7 leaves to the next roadmap item, and Google Play reviews its use (`specialUse`); the type without a review ends after about 3 minutes, and rests go to 10. `setAlarmClock` (needs the same permission and shows an alarm clock in the status bar at every rest). A push message from a server (against [CP-006/NFR-6](CP-006.md#nfr-6), and it needs a connection).
- **Consequences:** On Android 14 and later, one visit to the phone's settings, once. Removing the permission later stops the app and cancels the alarm: Android's rule. [CP-006/NFR-1](CP-006.md#nfr-1) holds with the permission given.

### <a id="d-4"></a>D-4: iOS: a local notification; both phones ask at one moment
- **Decision:** iOS gets a `UNTimeIntervalNotificationRequest` with one fixed identifier when the rest starts, with the standard sound and the normal interruption level, so silent mode and focus modes decide. The app's notification delegate is set when the app starts and shows nothing while the app is on screen; a tap reaches it, also when it starts the app.
  - **Asking:** when the timer is turned on, or a current workout is opened with it on, and the state is "not asked", the app shows the explanation and then the phone's question, for sound and alert only. Android before version 13 has no question: the state is "allowed", unless the user turned notifications off. A flag on the device remembers that Android was asked, because Android doesn't say so; "Log out" keeps that flag.
  - **State:** read again at every return to the app, as the user can change it in the settings.
  - **Stale alerts:** opening the app, or the next rest, removes a shown alert ([CP-006/US-5.AC-2](CP-006.md#us-5-ac-2)).
- **Alternatives:** AlarmKit (iOS 26 and later only, rings through silent mode and focus, which CP-006 rules out); the time-sensitive level (breaks through a focus mode).
- **Consequences:** No entitlement and no change at Apple's developer pages.

### <a id="d-5"></a>D-5: Rest settings live with the account; the device sends changes when it can
- **Decision:** The screens always use the device's copy: the last answer of the server with the pending changes over it. A change is written there first and then sent with setRestTimer or setRestTime. While something is pending it is sent again after 5 seconds, then with doubled waits up to 5 minutes, and at once when the app starts, returns to the screen or opens a workout. No error is shown.
  - **The last change wins** (CP-006 §4): each change carries `changedAt`, and the server keeps it only if the one it has is not newer. A phone that was offline for a day can't undo a newer change from the web. A moment in the future counts as the server's now. The answer is always the settings as kept, and replaces the device's copy.
  - **An answer the server gives for good** (404, 422) removes that change from pending; no connection, 5xx or 429 keeps it.
  - **Reading:** getRestSettings runs at the app's start, when a new workout is opened, and on a return to the screen after more than 15 minutes. The screen doesn't wait for it. On a device without a copy the switch is off until the answer comes; an answer never overwrites what the user has just changed.
- **Alternatives:** One operation that replaces all settings (two devices would overwrite each other's exercises); the last request to arrive wins (an old offline change would beat a newer one); the settings in the profile (read at every start and tied to the account's acceptance of the notice).
- **Consequences:** "Log out" clears the copy, with changes that never reached the server. The order depends on the devices' clocks, which is good enough for a rest time.

### <a id="d-6"></a>D-6: The predefined rest times stand in the catalogue and come with the settings
- **Decision:** Each exercise of ARCH-006-catalogue.yaml has `rest` in seconds, and the backend's catalogue reader refuses an exercise without one, so a gap fails the build. getRestSettings gives all 60 and the one for custom exercises, 60 seconds. A changed value reaches the apps with their next read, after a deployment of the API and without an app release; own rest times are other data and stay ([CP-006/US-6.AC-7](CP-006.md#us-6-ac-7)). The app has 60 seconds built in for an id it has no value for, for example a custom exercise just made.
- **Alternatives:** `rest` in the answer of listExercises (every build from before this change would refuse the whole exercise list, as ARCH-005 §13 describes); the list inside the apps (a release for every change, which the PM ruled out); a table edited in the AWS console (a change that no review sees).
- **Consequences:** The list of §5.4 is the PM's to approve.

### <a id="d-7"></a>D-7: Set times are part of the set, and one rule decides whether they are kept
- **Decision:** A set gets `finishedAt` in UTC and whole seconds, in the contract and in the stored workout; not in the performance items, so previous performance and PRs never carry it. One function in [COMP-1](#comp-1) decides: if a set time of the workout lies more than 12 hours from its date and time, before or after, all of them are left out ([CP-006/BR-1](CP-006.md#br-1)). The app applies it when it builds the request, the backend again before it stores. Editing a saved workout sends the times it was opened with; added sets have none ([CP-006/US-7.AC-6](CP-006.md#us-7-ac-6)).
  - **Shown** in a saved workout, worked out by "times between sets": the set time minus the latest earlier one of the whole workout, without drops, first sets and gaps over 60 minutes. "since set <n>" when that earlier set belongs to the same exercise; else "since the last set of <exercise name>", also between two sets when the user alternates exercises.
- **Alternatives:** Store the rest's length ([CP-006/Q-1](CP-006.md#q-1) decided against it); refuse such a workout with 422 (the user can't see or repair a set time, so saving must not fail because of one).
- **Consequences:** Without the attribute a set has no time, so old workouts need no migration ([CP-006/NFR-5](CP-006.md#nfr-5)). The workout keeper's check after an interrupted save compares sets including their times; whole seconds and one rule on both sides keep that exact.

### <a id="d-8"></a>D-8: From this build on, the apps skip properties they don't know
- **Decision:** The API client reads answers with "ignore unknown properties". The shared `ApiJson` and the contract tests stay strict. The backend's request readers keep their current tolerance of unknown properties (DES-001).
- **Alternatives:** Keep refusing (every new optional property breaks the installed apps, which after the store launch can't all be updated at once); an API version per app version (two contracts to keep for one reader).
- **Consequences:** Builds from before this change can't open a workout with set times (§13). Later additions don't have this problem.

## 5. Data model

### 5.1 Entities
| Entity | Fields | Notes |
|---|---|---|
| Rest | workoutId, exerciseId, exerciseName, afterSet, startedAt, endsAt, length | On the device only ([D-1](#d-1)) |
| Rest timer setting | on, changedAt | With the account; missing means off |
| Own rest time | exerciseId, seconds, changedAt | With the account; one per exercise the user changed |
| Predefined rest time | in the catalogue: `rest` | 180, 120 or 60; custom exercises 60 ([D-6](#d-6)) |
| Set | as in ARCH-005 §5.1, plus finishedAt | The set time ([D-7](#d-7)) |
| Set as typed, in a draft | as in ARCH-005 §3.1, plus finished, finishedAt | On the device only ([D-2](#d-2)) |
| Time between sets | not stored | Worked out when shown ([D-7](#d-7)) |

### 5.2 Storage design
The table `fitness-<env>`, its keys and its index are unchanged. New items, both under the user's partition, so account deletion removes them with everything else:

| Item | Key | Attributes |
|---|---|---|
| Rest timer setting | `PK` = `USER#<userId>`, `SK` = `REST#TIMER` | `on` (BOOL), `changedAt` (S, sortable UTC) |
| Own rest time | `PK` = `USER#<userId>`, `SK` = `REST#EXERCISE#<exerciseId>` | `seconds` (N), `changedAt` |

Inside the `sets` lists of the workout item a set may have `finishedAt` (S). Nothing is migrated.

### 5.3 Access patterns
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | All rest settings of a user | Query, `PK` and `SK` begins with `REST#`, consistent; joined with the bundled catalogue | getRestSettings, and the answer of the two writes |
| <a id="ap-2"></a>AP-2 | Keep a change unless a newer one is kept | A transaction: the profile exists (ARCH-001 §9 "Deleted accounts", else 404); put, on condition that there is no item or its `changedAt` is not newer. A failed second condition is no error | setRestTimer, setRestTime |
| <a id="ap-3"></a>AP-3 | Is the exercise the user's to change | The bundled catalogue, else the custom exercises as in ARCH-001 §5.3 | setRestTime |
| <a id="ap-4"></a>AP-4 | Create, replace and read a workout | The create, replace and read patterns of ARCH-005 §5.3, with the rule of [D-7](#d-7) before storing | createWorkout, updateWorkout, getWorkout |

### 5.4 The predefined rest times
The same list as in ARCH-006-catalogue.yaml, for the PM's approval ([BRF-006/Q-12](BRF-006.md#q-12)): 3:00 for the 8 heaviest barbell lifts, 2:00 for the 24 other exercises that work several joints, 1:00 for the 28 that work one joint or the core. A custom exercise has 1:00.

| Rest time | Main muscle group | Exercises |
|---|---|---|
| 3:00 | Chest | Barbell Bench Press, Incline Barbell Bench Press, Decline Barbell Bench Press |
| 3:00 | Back | Deadlift, Rack Pull |
| 3:00 | Legs | Back Squat, Front Squat |
| 3:00 | Shoulders | Overhead Press |
| 2:00 | Chest | Dumbbell Bench Press, Incline Dumbbell Press, Machine Chest Press, Dip, Push-Up |
| 2:00 | Back | Barbell Row, Pendlay Row, Dumbbell Row, T-Bar Row, Seated Cable Row, Lat Pulldown, Pull-Up, Chin-Up |
| 2:00 | Legs | Hack Squat, Goblet Squat, Leg Press, Romanian Deadlift, Bulgarian Split Squat, Walking Lunge, Hip Thrust |
| 2:00 | Shoulders | Seated Dumbbell Shoulder Press, Arnold Press, Machine Shoulder Press |
| 2:00 | Arms | Close-Grip Bench Press |
| 1:00 | Chest | Dumbbell Fly, Cable Crossover, Pec Deck |
| 1:00 | Back | Barbell Shrug |
| 1:00 | Legs | Leg Extension, Lying Leg Curl, Standing Calf Raise |
| 1:00 | Shoulders | Dumbbell Lateral Raise, Cable Lateral Raise, Dumbbell Front Raise, Rear Delt Fly, Face Pull |
| 1:00 | Arms | Barbell Curl, Dumbbell Curl, Hammer Curl, Preacher Curl, Cable Curl, Skull Crusher, Triceps Pushdown, Overhead Triceps Extension, Wrist Curl |
| 1:00 | Core | Cable Crunch, Machine Crunch, Weighted Decline Sit-Up, Weighted Russian Twist, Pallof Press, Cable Woodchopper, Landmine Rotation |

## 6. API contract
Full contract in `ARCH-006.openapi.yaml`, a delta on the product's contract with ARCH-004's and ARCH-005's merged over it. Every operation not named here keeps its definition. New error cases use the existing codes.

| Operation | Method and path | Main stories |
|---|---|---|
| getRestSettings | `GET /rest-settings` | [CP-006/US-1](CP-006.md#us-1), [CP-006/US-6](CP-006.md#us-6) |
| setRestTimer | `PUT /rest-settings/timer` | [CP-006/US-1](CP-006.md#us-1) |
| setRestTime | `PUT /rest-settings/exercises/{exerciseId}` | [CP-006/US-6](CP-006.md#us-6) |
| createWorkout | `POST /workouts` | [CP-006/US-1](CP-006.md#us-1), [CP-006/US-7](CP-006.md#us-7) |
| getWorkout | `GET /workouts/{workoutId}` | [CP-006/US-7](CP-006.md#us-7) |
| updateWorkout | `PUT /workouts/{workoutId}` | [CP-006/US-1](CP-006.md#us-1), [CP-006/US-7](CP-006.md#us-7) |

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-006/BR-1](CP-006.md#br-1) | [COMP-1](#comp-1), [COMP-2](#comp-2), [COMP-3](#comp-3), [COMP-6](#comp-6) | "Is current" when the workout is opened, its date is changed, a set is finished and once a minute while it is open; the rule of [D-7](#d-7) in the app and again in the backend |
| [CP-006/BR-2](CP-006.md#br-2) | [COMP-1](#comp-1), [COMP-2](#comp-2) | The timer store holds one rest per account; a phone has one alert, which every schedule replaces ([D-3](#d-3), [D-4](#d-4)) |
| [CP-006/BR-3](CP-006.md#br-3) | [COMP-1](#comp-1), [COMP-6](#comp-6) | The step function in the app; the shared validator in the backend, 422 `VALIDATION_ERROR` on `seconds` |
| [CP-006/BR-4](CP-006.md#br-4) | [COMP-1](#comp-1), [COMP-6](#comp-6) | One function chooses the rest time (§3.1); own and predefined ones are kept apart ([D-6](#d-6)) |
| [CP-006/BR-5](CP-006.md#br-5) | [COMP-1](#comp-1) | "Times between sets" ([D-7](#d-7)) |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-1](CP-006.md#nfr-1) | The phone's own exact alarm and local notification ([D-3](#d-3), [D-4](#d-4)) | By hand, 10 rests of 60 seconds on an Android phone and on an iPhone, locked, permissions given, filmed next to a clock |
| [CP-006/NFR-2](CP-006.md#nfr-2) | The rest starts without a tap, and the row never takes the cursor or scrolls the screen | Timed by hand at acceptance, the rests left out |
| [CP-006/NFR-3](CP-006.md#nfr-3) | Words next to every colour, names for the icon buttons (§3.2), 2 flashes a second, sizes of UXD-006-theme.yaml. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-006/NFR-7` | The accessibility scan in every ui run; a ui test that counts the flash's changes on a set clock; a screen-reader pass before release |
| [CP-006/NFR-4](CP-006.md#nfr-4) | Every key starts with the caller's user id; account deletion removes the whole partition (§5.2) | Isolation tests of the three new operations with two users; the deletion test with rest items and set times in place |
| [CP-006/NFR-5](CP-006.md#nfr-5) | No migration; a missing `finishedAt` means none ([D-7](#d-7)) | An integration test that writes items in the old form, taken from today's code, and reads them through the API |
| [CP-006/NFR-6](CP-006.md#nfr-6) | No new AWS resource, no message from a server (§11). This also keeps [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4) | §11 and the monthly cost review; a ui test that counts requests from the start of a rest to its alert: 0 for the alert |

**How tests reach the clock and the phone:** the keeper gets the clock and the rest alert as arguments, so ui tests set the time and read what was scheduled. The Android end-to-end test gives both permissions through `adb` and checks the real notification of a 15-second rest.

## 9. Security
- **Who can see what:** the three operations take the user from the token only; an exercise id that is neither in the catalogue nor the caller's own answers 404, so nobody learns another user's ids.
- **On the device:** the timer store holds rest settings, an exercise's name and moments; no email and no token. "Log out" and account deletion clear it, cancel the alert and remove a shown one; what is left is the flag that Android was asked.
- **On the lock screen:** the alert shows the exercise's name, as [CP-006/US-5.AC-1](CP-006.md#us-5-ac-1) asks. The phone's own setting for sensitive notifications can hide it.
- **Android's receiver** is not open to other apps. The tap's intent carries no data, only "open the workout"; it goes past the provider sign-in's callback check, which accepts its own address only.
- **Logs:** neither side logs set times or rest settings (CON/P-6).

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and end-to-end tests, shared with BRF-007 | The API function first, then the web app, in the existing deploy run |
| prod | Users | The same run after the tech lead's approval, started by the PM |

Order of the work: (1) the contract copies, the catalogue, the backend's operations and `finishedAt`; (2) the shared rules and the timer store; (3) the keeper and the screens, with an alert that does nothing; (4) the alerts of Android and iOS; (5) the privacy notice. No secret and no console step. New builds for Android and iOS are needed for the phones.

**Together with BRF-007:**
- Both change the privacy notice and its version: whichever reaches production second keeps the other's text and takes a later date.
- Both change `App.kt`; this Brief adds the rest keeper next to the workout keeper only.
- New browser tests open the web app at the address in `DevStack`: once PLAN-007/TASK-1 is there, at `DevStack.APP_URL`. Whichever Brief lands second changes its own tests (PLAN-007/Q-1).

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| Lambda, API Gateway | 100 users × 13 workouts × 3 reads of the settings, and 5 changes per user: about 4,400 requests | < $0.01 |
| DynamoDB | The same, one read each; a transaction per change; about 40 bytes more per set | < $0.01 |
| Notifications | Made by the phone itself | $0 |
| **Added** | | **< $0.02**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11 and ARCH-005 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Integration and end-to-end runs, with the fixed accounts that exist | Monthly active user, 10,000 free on Lite | $0 | No case needs a new sign-up. The deletion of rest items is proven against the local database and in the existing weekly deletion run |
| Lambda, API Gateway, DynamoDB (dev) | The same runs | Requests, mostly inside the free allowance | < $0.01 | None needed |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-006/US-1.AC-1](CP-006.md#us-1-ac-1), [CP-006/US-1.AC-3](CP-006.md#us-1-ac-3), [CP-006/US-1.AC-4](CP-006.md#us-1-ac-4), [CP-006/US-1.AC-5](CP-006.md#us-1-ac-5), [CP-006/US-1.AC-6](CP-006.md#us-1-ac-6), [CP-006/US-6.AC-9](CP-006.md#us-6-ac-9) | [COMP-1](#comp-1): "is current" and the finished mark ([D-2](#d-2)); [COMP-2](#comp-2), [COMP-3](#comp-3): the switch and what is shown |
| [CP-006/US-2.AC-1](CP-006.md#us-2-ac-1), [CP-006/US-2.AC-2](CP-006.md#us-2-ac-2), [CP-006/US-2.AC-3](CP-006.md#us-2-ac-3), [CP-006/US-2.AC-4](CP-006.md#us-2-ac-4), [CP-006/US-2.AC-5](CP-006.md#us-2-ac-5), [CP-006/US-2.AC-6](CP-006.md#us-2-ac-6), [CP-006/US-2.AC-7](CP-006.md#us-2-ac-7), [CP-006/US-2.AC-8](CP-006.md#us-2-ac-8) | [COMP-1](#comp-1), [COMP-2](#comp-2), [COMP-3](#comp-3): the rest starts and ends ([D-1](#d-1), [D-2](#d-2)) |
| [CP-006/US-3.AC-1](CP-006.md#us-3-ac-1), [CP-006/US-3.AC-2](CP-006.md#us-3-ac-2), [CP-006/US-3.AC-3](CP-006.md#us-3-ac-3), [CP-006/US-3.AC-4](CP-006.md#us-3-ac-4), [CP-006/US-3.AC-5](CP-006.md#us-3-ac-5), [CP-006/US-3.AC-6](CP-006.md#us-3-ac-6) | [COMP-1](#comp-1): the rest's states; [COMP-2](#comp-2), [COMP-3](#comp-3): the row and the bar ([D-1](#d-1)) |
| [CP-006/US-4.AC-1](CP-006.md#us-4-ac-1), [CP-006/US-4.AC-2](CP-006.md#us-4-ac-2), [CP-006/US-4.AC-3](CP-006.md#us-4-ac-3), [CP-006/US-4.AC-4](CP-006.md#us-4-ac-4), [CP-006/US-4.AC-5](CP-006.md#us-4-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): the flash, the words and the vibration ([D-1](#d-1), §3.2); the phone's reduced-motion setting as today |
| [CP-006/US-5.AC-1](CP-006.md#us-5-ac-1), [CP-006/US-5.AC-2](CP-006.md#us-5-ac-2), [CP-006/US-5.AC-3](CP-006.md#us-5-ac-3), [CP-006/US-5.AC-4](CP-006.md#us-5-ac-4) | [COMP-2](#comp-2): the rest alert ([D-3](#d-3), [D-4](#d-4)) |
| [CP-006/US-5.AC-5](CP-006.md#us-5-ac-5) | [COMP-3](#comp-3): no alert on the web; the end moment gives the time left ([D-1](#d-1)) |
| [CP-006/US-6.AC-1](CP-006.md#us-6-ac-1), [CP-006/US-6.AC-2](CP-006.md#us-6-ac-2), [CP-006/US-6.AC-3](CP-006.md#us-6-ac-3), [CP-006/US-6.AC-5](CP-006.md#us-6-ac-5), [CP-006/US-6.AC-6](CP-006.md#us-6-ac-6), [CP-006/US-6.AC-8](CP-006.md#us-6-ac-8) | [COMP-1](#comp-1): the rest time that counts and its steps; the device's copy and pending changes ([D-5](#d-5), [D-6](#d-6)) |
| [CP-006/US-7.AC-1](CP-006.md#us-7-ac-1), [CP-006/US-7.AC-2](CP-006.md#us-7-ac-2), [CP-006/US-7.AC-3](CP-006.md#us-7-ac-3), [CP-006/US-7.AC-4](CP-006.md#us-7-ac-4), [CP-006/US-7.AC-5](CP-006.md#us-7-ac-5), [CP-006/US-7.AC-6](CP-006.md#us-7-ac-6) | [COMP-1](#comp-1): the times between sets ([D-7](#d-7)); [COMP-2](#comp-2), [COMP-3](#comp-3): the saved workout |
| [CP-006/US-8.AC-1](CP-006.md#us-8-ac-1), [CP-006/US-8.AC-2](CP-006.md#us-8-ac-2) | [COMP-8](#comp-8): the privacy notice; [COMP-2](#comp-2): its version. Accounts are asked only when they never accepted one, as today |
| [CP-006/US-8.AC-3](CP-006.md#us-8-ac-3) | [COMP-7](#comp-7): the items under the user's key (§5.2), removed by the existing deletion; [COMP-2](#comp-2), [COMP-3](#comp-3): the device's store is cleared (§9) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| Android 14 and later: the user never allows alerts on time | The alert comes minutes late, or after the next set | The line of §3.2; the countdown in the app is always right. [Q-1](#q-1) |
| A phone maker's battery saver stops the alarm | No alert on that phone | The test by hand runs on the PM's Samsung, a maker known for this; [CP-006/NFR-1](CP-006.md#nfr-1) decides |
| App builds from before this change refuse a workout with set times | Such a workout doesn't open on an old test build or in a web tab that wasn't reloaded | No public release exists; the exercise list still works there ([D-6](#d-6)). New test builds follow the prod deployment, and [D-8](#d-8) ends the problem |
| Google Play asks why the app uses exact alarms | A question at the store review | The permission used is the one for apps outside the alarm and calendar group, given by the user; the store listing names the rest timer |
| The row between the sets moves the fields under the user's finger | A tap reaches the wrong field | The row opens after the tap has done its work (UXD-006 §5); a ui test taps the next field while the rest starts |
| BRF-007 changes the same few files | Conflicts when the second Brief lands | §10 |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | How does the alert come on time on Android 14 and later? (1) The user allows "Alarms & reminders" for Fiare once, in the phone's settings. Until then the "Rest timer" card says "Your phone may show the alert some minutes late." with the link "Allow alerts on time". (2) Nothing to allow, but every rest shows a second, permanent notification while it runs, and Google reviews this use before the app can be published. iPhones and Android 13 or earlier need neither. Recommendation: (1): one visit to the settings, once, and no risk at the store. | Architecture agent | [D-3](#d-3), [CP-006/US-5](CP-006.md#us-5) | answered | (1): allowed once in the phone's settings, with the line and link as written (Tiberiu Gradinariu, 2026-12-28) |
| <a id="q-task-3-1"></a>Q-TASK-3-1 | What does "the backend still refuses" in D-8 mean? (A) The shared strict `ApiJson` and the strict contract tests; the backend's request readers keep their tolerance. (B) The backend's request readers change to refuse unknown properties. | Coding agent (TASK-3) | [D-8](#d-8) | answered | (A) (Tiberiu Gradinariu, 2026-12-28). Resolved by this version |
| <a id="q-task-26-1"></a>Q-TASK-26-1 | What should "the phone shows no rest alert" mean when a rest ends with the app on screen? (a) The alert is cancelled at once when the zero is reached on screen. (b) Another reading. | Coding agent (TASK-26) | [D-1](#d-1), [D-3](#d-3), [D-4](#d-4) | answered | (a) (Tiberiu Gradinariu, 2026-12-28). Resolved by this version |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] Data files approved by their owner: the 60 predefined rest times of §5.4 (PM)
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-28 | AI (Claude, project thread) | Initial draft from CP-006 v2 and UXD-006 v1 |
| 2 | 2026-12-28 | Claude (architecture agent, sdlc/run revise), for the tech lead | TASK-3's Q-TASK-3-1 asked what "the backend still refuses" means; answer: option A (the shared strict `ApiJson` and the contract tests stay strict; the backend's request readers keep their tolerance, DES-001). Changed: §4 D-8 Decision; §14 new row Q-TASK-3-1. Not changed: components, other decisions, API, data. v1 was approved on 2026-12-28 by Tiberiu Gradinariu (tech lead, PM) |
| 3 | 2026-12-28 | Claude (architecture agent, sdlc/run revise), for the tech lead | TASK-26's Q-TASK-26-1 asked what "the phone shows no rest alert" means when a rest ends with the app on screen; answer: option (a), the rest alert is cancelled at once when the zero is reached on screen. Changed: §4 D-1 "Flash" bullet; §14 new row Q-TASK-26-1. Not changed: components, other decisions (D-3 and D-4 stay), API, data. v2 was approved on 2026-12-28 by AI gate (gate-reviewer@3, claude-opus-5-5) |
