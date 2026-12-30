---
id: ARCH-009
type: architecture
title: "Fiare — the workout on the lock screen"
version: 1
status: approved         # draft | in_review | approved | superseded
parents:
  - id: CP-009
    version: 3           # must be an approved version
contracts:
  - ARCH-009.openapi.yaml
data_files: []
ui_components: [COMP-2]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-30
updated: 2026-12-30
approved_by: "Tiberiu Gradinariu"
approved_at: 2026-12-30
---

# Fiare — the workout on the lock screen — Architecture

## 1. Summary
Everything happens on the phone. One shared rule works out what the lock screen shows from the unfinished workout and the running rest; each platform only draws it. On Android that is a notification, with Android's Live Update where the phone shows one. On an iPhone it is a Live Activity, drawn by a small second program inside the app (a widget extension) in Swift. The phone counts the time down by itself, so nothing of Fiare runs during a rest. The two buttons change the rest through the same code as the app. No server, no API change and no running cost. The iPhone part needs one more identifier and one more signing profile at Apple.

## 2. Inputs and constraints
- Change proposal: CP-009 v3 (parent Brief BRF-009 v2); screens: UXD-009 v2 with its theme. Brief constraints carried forward: no server, $0 added to AWS, tests add no cost, Android 8 and iOS 16 stay supported, no store release in this Brief.
- **A delta on ARCH-006.** Components keep their IDs; there is no new one. Where this Architecture differs on the same item, ARCH-009 wins once approved: on Android the rest alert's text and what it replaces ([D-4](#d-4)), and what the alarm carries ([ARCH-006/D-3](../rest-timer/ARCH-006.md#d-3)).
- **Written against `epic/BRF-006` on 2026-12-30** (ARCH-006 v3, PLAN-006 at TASK-30 of 38). The rest alerts of Android (TASK-31) and iOS (TASK-32) weren't built yet; the Plan's first task compares this document with `main`.
- **BRF-010 and BRF-008 are built before this.** Files shared with BRF-010: `LogWorkoutScreen.kt`, `WorkoutKeeper.kt`, the stored draft, `generate-theme.py` and the iPhone project. Its open exercise (decision 4 of ARCH-010) isn't the next exercise of [CP-009/BR-2](CP-009.md#br-2): opening an exercise to look at it changes nothing on the lock screen.
- Facts from Apple's and Google's documentation, read on 2026-12-28 to 30:
  - A Live Activity can be started only with the app open, holds 4 KB, ends after 8 hours and leaves the lock screen after at most 12. Its buttons need iOS 17. An app that isn't running can plan one change of it, the stale date, from iOS 16.2 on.
  - An Android Live Update must use one of Android's own layouts. The one for values (`MetricStyle`) needs Android 17.
- The PM accepted the three limits of §14; they are part of CP-009 v3.
- Constitution CON v3 applies without an exception. P-4: what is shown is decided once, in [COMP-1](#comp-1). P-2 names Kotlin for the apps; Apple's lock screen can be drawn only in SwiftUI, so the extension is Swift and holds no rule ([D-5](#d-5)).

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The rule of the workout view ([D-1](#d-1)), the view record ([D-2](#d-2)), the last used exercise in the stored draft, the change of a rest without a screen ([D-3](#d-3)) | Kotlin Multiplatform |
| <a id="comp-2"></a>COMP-2 | Mobile app | The view keeper ([D-2](#d-2)); Android's notification, its receiver and the merged rest alert ([D-4](#d-4)); the Live Activity, the widget extension and the two buttons on iPhones ([D-5](#d-5)) | Compose Multiplatform; Android notifications; Swift with ActivityKit, WidgetKit and App Intents |
| <a id="comp-11"></a>COMP-11 | Delivery | The theme generator's `workout_view` block, also as Swift; signing and building the extension ([D-6](#d-6)) | GitHub Actions, fastlane, Python |

### 3.1 Public interfaces between components
**View rule in [COMP-1](#comp-1)** (`shared/workoutview`), a pure function. It gets the unfinished workout, whether the timer is on, the rest, the view record and the current time, and gives nothing or one view state:

| Part of the state | Content |
|---|---|
| kind | no rest, resting, rest over, left open |
| exercise name, next set | the set's number, or none when all sets are filled in; both missing for "left open" on iPhones |
| rest start, rest end, length | only while resting; the phone counts and shrinks the line from them |
| changes at | the moment the state becomes another one by itself, and which one: the end of the rest, or 60 minutes after the last activity |

**Workout view** (`app/workoutview`), one interface with a part per platform, handed to the app like the rest alert:

| Operation | Meaning |
|---|---|
| show | shows this state; replaces the one before; makes no sound |
| remove | nothing is shown any more |
| was swiped away | whether the user removed the view of this workout |

On the web, and by default, it does nothing. Tests use one that remembers what it was given.

**Rest commands in [COMP-1](#comp-1)**: "15 seconds more" and "skip" for the rest on this device, without a screen ([D-3](#d-3)).

### 3.2 Screen texts
Texts marked (UXD) come from UXD-009 §5. The app's own screens get no new word. A text drawn in upper case keeps these words for screen readers.

| Screen | Control | Text |
|---|---|---|
| iPhone lock screen, rest running | Card | "<exercise name>"; "Next: set <n>", for example "Next: set 3" (UXD); the time "<m:ss>", for example "2:40", with the label "Rest, time left" |
| iPhone lock screen, rest running | Buttons | Drawn "+15", label "15 seconds more"; the skip icon, label "Skip" (UXD) |
| iPhone lock screen, rest over | Card | "<exercise name>"; "Next: set <n>"; "Rest over" (UXD) |
| iPhone lock screen, rest over, dimmed | Card | The same words |
| iPhone lock screen, no rest | Card | "<exercise name>"; "Next: set <n>" |
| iPhone lock screen, left open | Card | "Workout not saved" (UXD) |
| iPhone, another app open | Small Dynamic Island | "<m:ss>"; without a rest "Set <n>" (UXD); the label of the whole is "<exercise name>, next: set <n>" and during a rest the time left |
| iPhone, another app open | Large Dynamic Island | The words and buttons of the lock screen in the same state |
| iPhone, larger text | Card | The same words; only the name may be cut off with "…" |
| Trying it | none | A mockup only |
| Android 8 to 15 | Notification | "Next: set <n> · <exercise name>", for example "Next: set 3 · Back Squat" (UXD); "Time left"; the time "<m:ss>" |
| Android 8 to 15 | Buttons | "+15" and "Skip" (UXD) |
| Android 16 | Live Update | The same line and buttons; the time in Android's own first line |
| Android 17 and later | Live Update | The same line and buttons; the value "Time left" |
| Android, rest over | Notification | Title "Rest over", text "Next: set <n> · <exercise name>" (UXD); no buttons |
| Android, no rest | Notification | "Next: set <n> · <exercise name>"; no buttons |
| Android 16 and later, another app open | Chip in the status bar | The time, drawn by Android; without a rest "Set <n>" (UXD) |
| Android's notification settings | Name of the category | "Workout" (UXD) |

When all sets are filled in, the part with the set is left out: "Back Squat" alone.

## 4. Decisions

### <a id="d-1"></a>D-1: One rule decides what is shown
- **Decision:** The view rule of §3.1 is the only place that knows [CP-009/BR-1](CP-009.md#br-1), BR-2 and BR-3. The platforms draw its answer and never work anything out from the workout.
  - **Next exercise:** the stored draft gets the optional `lastExerciseId`, set when a set of an exercise is typed in, changed, marked as a drop or removed, and when an exercise is added. When that exercise is removed, the one used before it counts, else the first. A draft without the property uses the exercise of the latest set time, else the last one.
  - **Next set:** the first set without reps, or without a weight where one is needed: the same check that makes a set "finished" ([ARCH-006/D-2](../rest-timer/ARCH-006.md#d-2)). Its number is its place in the list, drops included.
  - **Left open:** 60 minutes after the latest of three moments: the last change, the end of the last rest, and the last time the workout was opened in the app. The third one makes the view come back in [CP-009/US-4.AC-5](CP-009.md#us-4-ac-5).
  - **Saving:** no view while a workout is being saved. After a failed save it comes back when the user opens the workout.
- **Alternatives:** Let each platform decide (three copies of the rules, one of them in Swift, against P-4); use the open exercise of BRF-010 (looking up an earlier exercise would change the lock screen).
- **Consequences:** Every case of the rules is a unit test without a phone.

### <a id="d-2"></a>D-2: A view keeper follows the workout, and a small record remembers the view
- **Decision:** The view keeper is created per signed-in session next to the workout keeper and the rest keeper. It watches both, asks the rule after every change and calls "show" only when the state is another one, so typing a number doesn't redraw the lock screen.
  - **Leaving the app:** locking the phone finishes a set and starts a rest at that moment ([ARCH-006/D-2](../rest-timer/ARCH-006.md#d-2)). The keeper passes the new state on before the app sleeps; on iPhones it asks iOS for the few seconds this takes.
  - **View record:** one JSON document per device with `format` (1), in the same kind of place as the timer store: the user id, the workout id, the last state, when it was shown, when the workout was last opened, and the id of a workout whose view was swiped away. The buttons and Android's alarm need it when no screen exists.
  - **Clean-up:** "remove" runs when the workout is saved or discarded, the timer is turned off, the workout is no longer current, the user logs out or deletes the account, or the session ends. At every start of the app, a view that belongs to no current workout of the signed-in user is removed.
- **Alternatives:** Let the workout screen do it (the view must also follow a log-out, and the rest that is changed from another screen); no record (a button pressed with the app closed wouldn't know whose rest it changes).
- **Consequences:** After a crash the old view stays until the app is opened again, as [CP-009/US-4](CP-009.md#us-4) accepts.

### <a id="d-3"></a>D-3: The two buttons use the app's own code, with or without a screen
- **Decision:** A button starts Fiare's process if needed, without opening the app: on Android through a receiver, on iPhones through a `LiveActivityIntent`, which iOS runs in the app's process. It calls the rest command of [COMP-1](#comp-1):
  - **The app is alive:** the command goes to the rest keeper, as if the button in the rest row had been pressed. So there is one owner of the rest, and no two writers of one file.
  - **The app is closed:** the command reads the user id from the view record and the rest from the timer store, applies the same rule function ("add" or "skip" of ARCH-006 §3.1), writes the rest back, sets or cancels the rest alert and shows the new state. It reads no token and sends nothing.
  - **Too late or too much:** without a running rest, or with more than 10:00 left after the change, nothing is changed.
- **Alternatives:** Open the app for every tap (the Change proposal rules it out); a second copy of the rest in a store shared with the extension (two truths, and the rule would exist in Swift as well).
- **Consequences:** The rest keeper, the timer store and the rest alert must be usable before any screen exists: they are created with the process, not with the first screen. The rest alert interface of ARCH-006 §3.1 stays.

### <a id="d-4"></a>D-4: Android: one notification of its own, three ways to draw it
- **Decision:** The view is an ongoing notification with a fixed id in a new category "Workout": normal importance, but without sound and vibration, visible on the lock screen. It belongs to no service; Android keeps showing it when the app is closed.
  - **Drawing it while a rest runs:**

| Phone | Layout |
|---|---|
| Android 17 and later | Live Update with `MetricStyle` and one value, "Time left", which Android counts down |
| Android 16 | Live Update in the standard layout, with Android's countdown in the first line |
| Android 8 to 15, and a phone that doesn't show Live Updates of Fiare | Fiare's own layout with the large time, inside Android's notification frame |

  - **Does the phone show Live Updates of Fiare?** The app asks Android before it shows one. After showing it, it looks at whether Android really made it a Live Update; if not, it shows it again in Fiare's own layout and remembers that until the app's next start. So no list of phone makers is needed.
  - **Without a rest** all phones use the standard layout.
  - **At the end of a rest** the alarm of [ARCH-006/D-3](../rest-timer/ARCH-006.md#d-3) shows the rest alert, in its category "Rest timer" with its sound, and removes the view in the same step. So there is one card ([CP-009/US-2.AC-2](CP-009.md#us-2-ac-2)). For that the alarm carries the line "Next: set 3 · Back Squat" too, and still reads no store. Without a view, or with the category "Workout" turned off, the alert is the one of CP-006. With the category "Rest timer" turned off, the view changes to "Rest over", also without a sound.
  - **With Fiare on screen at the end of a rest** there is no alert (CP-006), and the view changes to "Rest over" without a sound.
  - **When the app is opened after that**, the alert goes and the view stands there again, silently.
  - **After 60 minutes** Android removes the view or the merged alert by itself: each time it is shown it gets the time that is left as its time limit. Nothing of Fiare has to run.
  - **Late alarms:** without the permission for alerts on time ([ARCH-006/D-3](../rest-timer/ARCH-006.md#d-3)), the running view gets the end of the rest as its time limit, so it never counts below zero. "Rest over" comes with the alarm ([Q-2](#q-2)).
  - **Swiping away:** Android reports it to the receiver, which writes the workout's id into the view record; the merged alert is left out of this, so the next rest shows the view again. A removal at the time limit isn't counted as one.
  - **Permissions:** one new entry in the manifest, `POST_PROMOTED_NOTIFICATIONS`, which asks the user nothing. The question for notifications stays the one of CP-006.
- **Alternatives:** A foreground service (a declaration and a review at Google Play, and nothing here needs a running app); Fiare's own layout everywhere (Android then shows no Live Update: no place at the top and no chip); one notification that changes its category (Android's behaviour for that isn't documented).
- **Consequences:** `MetricStyle` needs `androidx.core` 1.19 and Android 17's SDK to compile against; the app keeps targeting Android 16. The Android Gradle plugin of the project (8.13) was made for Android 16, and 9.2 names Android 17 as supported. The first Android task tries the smaller step and upgrades the plugin only if the build needs it.

### <a id="d-5"></a>D-5: iPhone: a Live Activity, drawn in Swift, told by the shared code
- **Decision:** A widget extension, "WorkoutView", holds the drawing of UXD-009 for the lock screen and the Dynamic Island. It is Swift only, without the shared Kotlin code, and contains no rule: it draws the view state it is given.
  - **The bridge:** Swift implements the workout view interface with ActivityKit and hands it to the shared code when the process starts, also when a button started it and no screen exists.
  - **Starting:** with the first state while the app is open. If iOS has ended the activity (8 hours, a restart), the next opening of the workout starts a new one.
  - **Counting:** `Text(timerInterval:)` and a progress view with the same interval; iOS counts, stops at 0:00 and needs no update.
  - **The planned change:** every update gives iOS the moment "changes at" as the stale date; when iOS marks the content as stale, the extension draws the next state: "Rest over" after a rest, "Workout not saved" without one. While the app is alive it sends the real state itself.
  - **How punctual that is:** developers report delays of up to two minutes, above all when the moment is less than two minutes away; Apple's documentation gives no figure. The rest alert isn't affected. [Q-1](#q-1), and the first iPhone task measures it on the PM's iPhone.
  - **Swiped away:** iOS tells a running app. For a closed one, a view that is missing at the next start counts as swiped away, unless the phone was restarted or the view is older than 8 hours.
  - **Buttons:** two intents that exist in the app and in the extension; iOS runs them in the app. With iOS 16 the card has none.
  - **From iOS 16.2 on** ([Q-3](#q-3)): the planned change doesn't exist before.
  - **Look:** colours, sizes and fonts come from the generated theme file; the two font files are the app's own. With a dimmed screen (`isLuminanceReduced`) the lime card is drawn dark.
- **Alternatives:** A push message from a server at the end of each rest (exact, but against [CP-009/NFR-6](CP-009.md#nfr-6) and useless without a connection); AlarmKit, which rings on time and shows its own countdown (iOS 26 and later only, and it rings through silent mode and focus, which CP-006 rules out); the shared Kotlin code inside the extension (iOS gives an extension little memory, and there is no rule for it to run).
- **Consequences:** A few hundred lines of Swift (an estimate) that the shared tests don't cover. They hold no decision, so they are checked with previews of every state and by hand.

### <a id="d-6"></a>D-6: The extension is signed and released with the app
- **Decision:** The extension gets the identifier `io.github.tbgardner.fitness.WorkoutView` and a distribution profile of its own. The PM creates both at Apple once and stores the profile as the GitHub secret `IOS_WIDGET_PROVISIONING_PROFILE_BASE64`. Neither needs a new capability, an app group or a certificate.
  - `release.yml` writes the second profile next to the first. The Fastfile installs both and gives each target its own; today it sets one profile for the whole build, which would fail with two targets.
  - The app's `Info.plist` says that it has Live Activities.
  - **Proven before the secret is used:** the iOS job of the pull-request pipeline builds the app with its extension, unsigned, and loads the lanes. What only a real release can show is an "after merge" item of the Plan.
- **Alternatives:** Let Xcode create profiles in the pipeline (needs an App Store Connect key with more rights than today's upload).
- **Consequences:** The profile expires after a year, as the app's does; both are renewed together.

## 5. Data model

### 5.1 Entities
| Entity | Fields | Notes |
|---|---|---|
| Workout view | kind, exerciseName, nextSet, startsAt, endsAt, length, changesAt | Worked out, never stored on a server ([D-1](#d-1)) |
| View record | format, userId, workoutId, the last workout view, shownAt, openedAt, swipedAwayWorkoutId | On the device only ([D-2](#d-2)) |
| Next exercise | `lastExerciseId` in the stored draft | Optional ([D-1](#d-1)) |
| Next set | not stored | Worked out ([D-1](#d-1)) |
| Workout left open | not stored | Worked out from the record, the draft and the rest ([D-1](#d-1)) |

### 5.2 Storage design
Nothing changes on the server. On the device: one optional property in the drafts and one new small document. Nothing is migrated; an earlier build ignores both. The document is written like the timer store: left out of backups and, on iPhones, readable after the first unlock since the phone's start.

### 5.3 Access patterns
| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | Whose view is shown, and of which workout | Read the view record; written with every new state | The rest commands and the view keeper, no operation |

## 6. API contract
`ARCH-009.openapi.yaml` holds no operation. The product's contract stays as it is.

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-009/BR-1](CP-009.md#br-1) | [COMP-1](#comp-1), [COMP-2](#comp-2) | The view rule gives nothing in every other case ([D-1](#d-1)); one fixed notification id on Android, and on iPhones every other activity of Fiare is ended before one is started |
| [CP-009/BR-2](CP-009.md#br-2) | [COMP-1](#comp-1) | `lastExerciseId` and the first set that isn't filled in ([D-1](#d-1)) |
| [CP-009/BR-3](CP-009.md#br-3) | [COMP-1](#comp-1) | "Changes at" in the view rule ([D-1](#d-1)); Android's time limit ([D-4](#d-4)) and the stale date on iPhones ([D-5](#d-5)) carry it out |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-009/NFR-1](CP-009.md#nfr-1) | The phone counts to the same end moment as the app ([D-4](#d-4), [D-5](#d-5)) | By hand: 10 rests on the PM's Android phone and iPhone, locked, compared with the app |
| [CP-009/NFR-2](CP-009.md#nfr-2) | The buttons work without opening the app ([D-3](#d-3)) | By hand on the same phones; on Android also an end-to-end test that presses both with the app closed |
| [CP-009/NFR-3](CP-009.md#nfr-3) | "Remove" in the same step as saving or discarding ([D-2](#d-2)) | By hand, 10 workouts on each phone; a ui test for each way a workout ends |
| [CP-009/NFR-4](CP-009.md#nfr-4) | Words and labels of §3.2, sizes and colours of UXD-009-theme.yaml | By hand with TalkBack, VoiceOver and the largest text; the contrast by `check_ux.py`. The 48 dp targets of [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7) hold for Fiare's own buttons on iPhones; Android draws its own |
| [CP-009/NFR-5](CP-009.md#nfr-5) | The view state has only a name, a number and moments; nothing sends it (§9) | A ui test that counts requests from the start of a rest to its end with the view shown: 0 caused by the view |
| [CP-009/NFR-6](CP-009.md#nfr-6) | No AWS resource (§11). This also keeps [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4) | §11 |

**How tests reach it:** the rule is tested in [COMP-1](#comp-1) with a set clock. Ui tests hand in the workout view that remembers its states. The Android end-to-end test reads the real notification, presses its buttons and swipes it away, as BRF-006's does with the alert. iPhone: a build of the extension in the pipeline, previews of every state, and the checks by hand.

## 9. Security
- **On the lock screen** anyone who holds the phone sees the exercise and the set, and can press "+15" and "Skip" on Android without unlocking. That is what [CP-009/US-3](CP-009.md#us-3) asks for; the buttons can't change or show anything else. A phone set to hide sensitive notifications hides the content.
- **No new data leaves the phone.** The view holds no user id, email or token. The view record holds the user id, as the drafts and the timer store do, and goes at log-out and account deletion.
- **Android's receiver** isn't open to other apps; the intents of the buttons are fixed and can't be changed by another app. The tap carries no data, only "open the workout".
- **iPhone:** the intents take no input. They are hidden from Shortcuts and Siri.
- **Logs:** neither the exercise nor the rest is logged (CON/P-6).

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | The Android end-to-end test against the existing stack | No change of the stack |
| prod | Users | New builds of both apps at the next store release; nothing on AWS |

Order of the work: (1) two trials on real phones: how punctual the iPhone's planned change is, and how an Android phone, the PM's Samsung, shows a Live Update; (2) the rule, the record and the view keeper with a view that does nothing; (3) the rest commands without a screen; (4) Android; (5) the extension and the buttons on iPhones; (6) the signing of the release. The PM's step at Apple ([D-6](#d-6)) can be done any time before (6).

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| AWS | No request, resource or stored byte more | $0 |
| Apple, Google | Covered by the developer accounts that exist | $0 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Lambda, API Gateway, DynamoDB (dev) | The Android end-to-end test, with the fixed accounts that exist | Requests, mostly inside the free allowance | < $0.01 | No case needs a new sign-up |

GitHub's macOS runners build the extension only in runs started by hand and in releases, as today.

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-009/US-1.AC-1](CP-009.md#us-1-ac-1), [CP-009/US-1.AC-2](CP-009.md#us-1-ac-2), [CP-009/US-1.AC-3](CP-009.md#us-1-ac-3), [CP-009/US-1.AC-4](CP-009.md#us-1-ac-4) | [COMP-1](#comp-1): the view rule ([D-1](#d-1)); [COMP-2](#comp-2): the keeper and the drawing ([D-2](#d-2), [D-4](#d-4), [D-5](#d-5)) |
| [CP-009/US-1.AC-5](CP-009.md#us-1-ac-5), [CP-009/US-1.AC-6](CP-009.md#us-1-ac-6) | [COMP-2](#comp-2): the Dynamic Island, the notification and the tap ([D-4](#d-4), [D-5](#d-5)) |
| [CP-009/US-2.AC-1](CP-009.md#us-2-ac-1), [CP-009/US-2.AC-3](CP-009.md#us-2-ac-3), [CP-009/US-2.AC-4](CP-009.md#us-2-ac-4), [CP-009/US-2.AC-5](CP-009.md#us-2-ac-5) | [COMP-1](#comp-1): the state from the rest ([D-1](#d-1)); [COMP-2](#comp-2): shown at every change ([D-2](#d-2)) and counted by the phone |
| [CP-009/US-2.AC-2](CP-009.md#us-2-ac-2) | [COMP-2](#comp-2): the merged alert on Android ([D-4](#d-4)), the planned change on iPhones ([D-5](#d-5), [Q-1](#q-1)) |
| [CP-009/US-3.AC-1](CP-009.md#us-3-ac-1), [CP-009/US-3.AC-2](CP-009.md#us-3-ac-2), [CP-009/US-3.AC-4](CP-009.md#us-3-ac-4) | [COMP-1](#comp-1), [COMP-2](#comp-2): the rest commands ([D-3](#d-3)) |
| [CP-009/US-3.AC-3](CP-009.md#us-3-ac-3) | [COMP-2](#comp-2): buttons only while a rest runs, and on iPhones only from iOS 17 on |
| [CP-009/US-4.AC-1](CP-009.md#us-4-ac-1), [CP-009/US-4.AC-2](CP-009.md#us-4-ac-2) | [COMP-2](#comp-2): "remove" ([D-2](#d-2)) |
| [CP-009/US-4.AC-3](CP-009.md#us-4-ac-3) | [COMP-2](#comp-2): Android's time limit ([D-4](#d-4)) |
| [CP-009/US-4.AC-4](CP-009.md#us-4-ac-4), [CP-009/US-4.AC-6](CP-009.md#us-4-ac-6) | [COMP-2](#comp-2): the planned change ([D-5](#d-5)); iOS removes the view after 12 hours at most |
| [CP-009/US-4.AC-5](CP-009.md#us-4-ac-5) | [COMP-1](#comp-1): the moment the workout was opened ([D-1](#d-1)) |
| [CP-009/US-5.AC-1](CP-009.md#us-5-ac-1), [CP-009/US-5.AC-5](CP-009.md#us-5-ac-5) | [COMP-2](#comp-2): a category of its own on Android; ActivityKit's own switch on iPhones; without permission "show" does nothing |
| [CP-009/US-5.AC-2](CP-009.md#us-5-ac-2) | [COMP-2](#comp-2): the id of the workout that was swiped away ([D-2](#d-2), [Q-2](#q-2)) |
| [CP-009/US-5.AC-6](CP-009.md#us-5-ac-6) | [COMP-2](#comp-2): swiping the merged alert away isn't written into the view record ([D-4](#d-4)) |
| [CP-009/US-5.AC-3](CP-009.md#us-5-ac-3), [CP-009/US-5.AC-4](CP-009.md#us-5-ac-4) | [COMP-2](#comp-2): the three layouts and the look at what Android made of it ([D-4](#d-4)) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| The iPhone makes the planned change late | "0:00" on the dark card for up to two minutes; the alert has rung | Measured first, on the PM's iPhone; [Q-1](#q-1) |
| The iPhone doesn't make it at all | No lime card with the app closed | The trial shows it before anything is built; the Plan then stops and comes back to the PM |
| Android 17's SDK doesn't work with the project's build tools | An upgrade of the Android Gradle plugin inside this Brief | Tried first ([D-4](#d-4)). Without it Android 17 would look like Android 16, which is the PM's to decide |
| A phone maker shows ongoing notifications in another way | The card looks different or stands lower | The check after showing it ([D-4](#d-4)); tried on a real phone before anything is built (§10) |
| A button starts the closed app too slowly | The time jumps a moment after the tap | Only the stores are read, no screen and no network ([D-3](#d-3)); measured by hand |
| BRF-010 or BRF-008 changes the same files | Conflicts, or a rule read from an old draft | They land first; the Plan's first task compares (§2) |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | With Fiare closed, an iPhone may turn the card lime too late: developers report up to two minutes, above all for rests under two minutes. The alert still rings on time; until then the card shows 0:00. (1) Accept it, and measure it on the PM's iPhone before anything is built; if it comes later than two minutes or not at all, ask again. (2) Leave the lime card out for a closed app and stay at 0:00. Recommendation: (1). | Architecture agent | [D-5](#d-5), [CP-009/US-2.AC-2](CP-009.md#us-2-ac-2) | answered | (1) (Tiberiu Gradinariu, 2026-12-30) |
| <a id="q-2"></a>Q-2 | On Android the end of a rest is one card. What does swiping it away mean? (1) It only clears the card; the next rest shows it again. Swiping the card away at any other time hides it for the whole workout, as agreed. (2) It hides the card for the whole workout too. And on Android 14 and later without the permission for alerts on time, the card goes at 0:00 and comes back as "Rest over" with the late alert. Recommendation: (1), because people clear alerts out of habit. | Architecture agent | [D-4](#d-4), [CP-009/US-5.AC-2](CP-009.md#us-5-ac-2), [CP-009/US-2](CP-009.md#us-2) | answered | (1) (Tiberiu Gradinariu, 2026-12-30) |
| <a id="q-3"></a>Q-3 | CP-009 leaves out iPhones with iOS 16.0. iOS 16.1 can't plan the change to "Rest over" either. (1) The card needs iOS 16.2 or later; every iPhone with 16.1 can be updated for free. (2) Show it on 16.1 too, where it stays at 0:00. Recommendation: (1). | Architecture agent | [D-5](#d-5), [CP-009/US-5.AC-5](CP-009.md#us-5-ac-5) | answered | (1) (Tiberiu Gradinariu, 2026-12-30) |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-30 | AI (Claude, project thread) | Initial draft from CP-009 v2 and UXD-009 v1; the PM accepted the three limits of §14, which moved the parent to CP-009 v3; approved by the PM on 2026-12-30 |
