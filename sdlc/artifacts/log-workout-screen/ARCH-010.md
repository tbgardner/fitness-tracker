---
id: ARCH-010
type: architecture
title: "Fiare — a better Log workout screen"
version: 3
status: approved         # draft | in_review | approved | superseded
parents:
  - id: CP-010
    version: 4           # must be an approved version
contracts:
  - ARCH-010.openapi.yaml
data_files: []
ui_components: [COMP-2, COMP-3]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-29
updated: 2026-12-30
approved_by: "Tiberiu Gradinariu"
approved_at: 2026-12-30
---

# Fiare — a better Log workout screen — Architecture

## 1. Summary
Everything happens in the apps; the server, the API and the stored workouts stay as they are. The screens and the way through them stay in the shared code. On iPhones only the top bar and the alert are Apple's own, placed into the shared screen, so iOS draws the glass. Each platform makes room for the keyboard in one place instead of two, which ends the slide under the clock. New on the device are the exercise that is open in the unfinished workout and a list of the hints already shown. No new library and no running cost.

## 2. Inputs and constraints
- Change proposal: CP-010 v4 (parent Brief BRF-010 v2); screens: UXD-010 v3 with its theme. Brief constraints carried forward: no new AWS cost, tests add none, no store release, no new date.
- **A delta on ARCH-001, ARCH-002, ARCH-005 and ARCH-006.** Components keep their IDs; there is no new one. Where this Architecture differs on the same item, ARCH-010 wins once approved: the look and place of the workout screen's buttons, the words of §3.2, and the line of the time between sets ([ARCH-006/D-7](../rest-timer/ARCH-006.md#d-7)).
- **Built on BRF-006's result.** Compared with `main` on 2026-12-30 (commit 7d86f67, with BRF-006 and BRF-007). The host view of iPhones and the app do both make room for the keyboard there, as [D-2](#d-2) assumes.
- The app uses Compose Multiplatform 1.10.3 and Kotlin 2.4.21; release builds use Xcode 26 and iOS 16 is the oldest iOS.
- Constitution CON v3 applies without an exception. P-4: rules about sets, hints and the open exercise are written once, in [COMP-1](#comp-1) or in the common code that all three apps share.

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The rule of the hints and the hint store ([D-7](#d-7)); the open exercise in the stored draft ([D-4](#d-4)) | Kotlin Multiplatform |
| <a id="comp-2"></a>COMP-2 | Mobile app | The workout and exercise screens of UXD-010; the top bar and the alert, on iPhones Apple's ([D-1](#d-1), [D-9](#d-9)); room for the keyboard ([D-2](#d-2)); removing and "Undo" ([D-5](#d-5), [D-6](#d-6)); going back ([D-8](#d-8)) | Compose Multiplatform; UIKit on iOS |
| <a id="comp-3"></a>COMP-3 | Web app | The same screens, the wide layout, the room for a phone browser's keyboard ([D-2](#d-2)) | Compose Multiplatform for Web (Wasm) |
| <a id="comp-11"></a>COMP-11 | Delivery | The theme generator reads the `workout_screen` block; `contracts/theme.yaml` follows UXD-010-theme.yaml | GitHub Actions, Python |

### 3.1 Public interfaces between components
**Top bar** (`app/ui`, common code). A screen describes its bar; it doesn't draw it:

| Part | Content |
|---|---|
| title | the text in the middle (iPhone) or at the left (Android, web) |
| back | what happens on "Back" |
| actions | at most one icon with a name, enabled or not, and whether it is the main one ("Save workout", "Save"; "Create exercise" isn't) |
| menu | entries with an icon, words, whether they remove something for good, and what they do; none means no menu icon |

The app draws this bar itself by default. The iPhone app hands in its own version when it starts ([D-1](#d-1)), and the same way its own alert (a text and "OK"). The shared code never asks which platform it runs on.

**Hint store in [COMP-1](#comp-1)** (`shared/hint`): one JSON document per device, not per account, with `format` (1) and the names of the hints already shown, in the same kind of place as the drafts ([ARCH-005/D-5](../logging-and-calendar/ARCH-005.md#d-5)). Read, and add one name. A document that can't be read counts as empty. The app takes the store as an argument, like the draft store; tests use one in memory.

**Hint rule in [COMP-1](#comp-1)**, a pure function: from the hints already shown and what is on the screen it gives the one hint to show now, or none ([D-7](#d-7)).

**Room for the keyboard** (`app/ui`): one value, the height of the on-screen keyboard over the app's content, 0 when there is none ([D-2](#d-2)).

### 3.2 Screen texts
Only what this change adds or replaces; every other word of ARCH-001 to ARCH-006 §3.2 stays, also when the button around it became an icon. Texts marked (UXD) come from UXD-010 §5. "Name" means the accessibility label of an icon, which is also the word shown when the icon is held or the mouse rests on it. The names of the fields, with their set numbers, stay.

| Screen | Control | Text |
|---|---|---|
| Workout | Title of the top bar | "Log workout" for a new workout, "Edit workout" for a saved one (UXD) |
| Workout | Icons of the top bar | Names "Back", "More", "Save workout" (UXD) |
| Workout | Entries of the top bar's menu | "Discard workout"; "Discard changes"; "Delete workout" (today's words) |
| Workout | Icon to add an exercise | Name "Add exercise", as today |
| Workout | Without exercises | "No exercises yet. Add the first one to start logging." (UXD) |
| Workout, open exercise | Its menu icon | Name "More for <exercise name>" (UXD) |
| Workout, open exercise | Entries of its menu | "Remove sets"; "Remove exercise" (UXD) |
| Workout, open exercise | Add icon below the sets | Name "Add set to <exercise name>", as today |
| Workout, open exercise | Link icon of a set | Name "<exercise name> set <n> is a drop of set <n − 1>", with an on/off state, as today; the word shown when it is held is "Drop set" |
| Workout, open exercise | Bin of a set | Name "Remove <exercise name> set <n>", as today; in the accessibility tree of every set at any time, drawn after a short swipe, in "Remove sets" and in the wide layout |
| Workout, "Remove sets" | Check mark in the menu's place | Name "Done" (UXD) |
| Workout, closed exercise | The whole card, a button | "<exercise name>" and "<n> sets · <reps> × <kg>, …", for example "2 sets · 10 × 82.5, 8 × 92.5"; "1 set · …" for one; a set without a weight as on the calendar, "8 reps"; "No sets yet" without filled sets (UXD). State "Collapsed"; an open one says "Expanded" |
| Workout, keyboard open | Icons of the keyboard bar | Names "Add set", "Next field", "Close keyboard" (UXD) |
| Workout, after removing | Line | "<reps> × <kg> removed", for example "8 × 92.5 removed"; for a half-filled set only what is there, "8 reps removed" or "92.5 kg removed"; "<exercise name> removed"; announced once |
| Workout, after removing | Button | "Undo" (UXD) |
| Workout, can't be saved | Alert | Today's message, for example "Add at least one exercise."; several stand below each other; button "OK". For a saved workout without exercises also "Delete workout instead" (today's words) |
| Hint, drop | Text | "Drop set. Links this set to the one above, when you go on with less weight and no rest." (UXD) |
| Hint, next field | Text | "Next field. From reps to weight, then on to the next set or exercise." (UXD) |
| Hint, add set | Text | "Add set. Adds one more set to this exercise." (UXD) |
| Hint, swiping | Text | "Swipe to remove. Pull a set to the left and it’s gone." (UXD) |
| Hint, close keyboard | Text | "Set done. Closes the keyboard and, with the rest timer on, starts your rest." (UXD) |
| Any hint | The whole bubble, a button | Its text; announced once. The cross isn't in the accessibility tree |
| Saved workout | Time between sets | "<m:ss> since the last set", for example "3:20 since the last set" (UXD). It replaces "since set <n>". "since the last set of <exercise name>" stays, for a set that followed one of another exercise |
| Exercise picker | Top bar | Title "Add exercise"; names "Back" and "Create exercise". "Back" replaces "Cancel" |
| Exercise's details | Top bar | Title "<exercise name>"; name "Back" |
| Create exercise | Top bar | Title "Create exercise"; names "Back" and "Save". "Back" replaces "Cancel" |
| Workout, wide | Icons at the bottom right | Names "More" and "Save workout" |
| Workout, wide | Icon next to "Add exercise", the list's title | Name "Create exercise" |

"Back" is also a muscle group. The icon is a button named exactly "Back"; the group's filter keeps the name "Back filter", so a test finds each by its name.

## 4. Decisions

### <a id="d-1"></a>D-1: The iPhone's bar is Apple's, inside a shared screen
- **Decision:** On iPhones the top bar is a `UINavigationBar` that the shared screen places at its top, above the drawn content (Compose's interop view, `placedAsOverlay`). The way through the screens stays in the shared code. The bar is written in Kotlin in the iOS part of the app and handed in when the app starts (§3.1).
  - **Solid, with glass buttons:** the bar has an opaque background in the theme's bar colour, set in every state of iOS's appearance, so nothing shows through ([CP-010/US-7.AC-1](CP-010.md#us-7-ac-1)). Back, the menu and save are iOS's own bar buttons with Apple's symbols; "Save workout" has the prominent style in lime. From iOS 26 on iOS gives them the glass, and the menu opens as iOS's own menu. On iOS 16 to 18 the same code gives the flat look, and iOS follows the user's setting for transparency itself.
  - **Height:** the bar tells the screen its height, and the content starts below it.
  - **Holding an icon:** one gesture of the bar recognises a long press on back and on save, shows the name below the bar and cancels the tap. The menu opens instead; its entries have words.
  - **First step of the build:** a trial on the PM's iPhone with the bar, a menu and scrolling sets. If the glass doesn't appear on an opaque bar, the bar gets no background of its own and the screen draws the solid colour behind it; nothing else changes.
- **Alternatives:** SwiftUI or a `UINavigationController` owns the screens, as [JetBrains suggests for full glass](https://kotlinlang.org/docs/multiplatform/ios-liquid-glass.html): the way through the app would exist twice, in Swift and in the shared code, for one screen of this Brief, and every test that drives the shared app would no longer cover it. A bar that only imitates glass: the PM asked for the native one.
- **Consequences:** The screen slides in from the right and a swipe from the left edge goes back, but the page doesn't follow the finger during the swipe, as it does in Apple's own apps. That needs the first alternative; the Brief that brings the whole app into the design language can decide on it again. The bar isn't part of the shared accessibility tree; iOS reads it itself. Tests of the shared app use the drawn bar with the same names; Apple's is checked by hand and by screenshots (§8).

### <a id="d-2"></a>D-2: Only the app makes room for the keyboard
- **Decision:** Today iOS's host view moves the whole screen up for the keyboard, and the app then shrinks the screen for the same keyboard. That is the likely cause of the sets under the clock and the empty space, by reading the code; the first task confirms it on an iPhone. From now on the host view does nothing (`OnFocusBehavior.DoNothing`), and the app alone keeps the keyboard's height free and scrolls the field into view. This holds for every screen of the app, the sign-in screens too.
  - **Android** already works like this and stays.
  - **Web:** a phone's browser lays its keyboard over the page. The app takes the height from the browser's `visualViewport`, only on devices with a touch screen as the main pointer, and only from 100 px on, so that a moving address bar isn't taken for a keyboard.
  - The top bar never moves, so nothing of the workout can stand under the clock.
- **Alternatives:** Leave it to iOS and stop shrinking (the bar would move out of the screen with the content); correct the double height with a number (breaks with the next keyboard or iPhone).
- **Consequences:** The sign-in, profile and create-exercise forms change their behaviour on iPhones too, so they are part of the check by hand.

### <a id="d-3"></a>D-3: The keyboard bar is part of the screen, and "next" follows the same rules as a tap
- **Decision:** The app draws the bar directly above the keyboard whenever the on-screen keyboard is open in a set's field, on all three platforms. In "Date and time" it has only "Close keyboard". Its icons never take the cursor themselves, as the drop button today.
  - **Next field:** from reps to weight; from weight to the reps of the next set. Before it moves on from a weight, the app does what leaving the field does (the set is finished, the rest starts, the next empty set appears), so the new set is there to go to. After the last field of an exercise it opens the next exercise below that has an empty field and goes to the first one. Without one, the icon is disabled.
  - **Add set:** adds a set at the end of the exercise with the cursor and goes to its reps; with 50 sets today's message.
  - **Close keyboard**, at the right edge: takes the cursor out of the field, exactly as "Done" on Android's keyboard does. Leaving the field finishes the set and starts the rest by the rules of [ARCH-006/D-2](../rest-timer/ARCH-006.md#d-2); there is no second way to start one. The iPhone's number keyboard has no such key, so this icon is its "Done".
  - The field with the cursor is always scrolled between the top bar and whatever stands above the keyboard: the keyboard bar, the rest row, the "Undo" line or a hint.
- **Alternatives:** iOS's own strip above the keyboard (`inputAccessoryView`): only for iPhones, so everything would be built and tested twice; the "next" or "done" key of the keyboard (the number keyboard of iPhones has none, and an app can't add one); Apple's other keyboard with numbers and a return key (its keys are much smaller).
- **Consequences:** The keyboard stays open from field to field, because the cursor moves directly.

### <a id="d-4"></a>D-4: Which exercise is open belongs to the workout on the device
- **Decision:** The workout being entered has at most one open exercise. Adding or tapping an exercise opens it; removing the open one opens none; a failed save opens the first one with a wrong set. The stored draft of a **new** workout gets the optional `openExerciseId`; "Continue workout" opens that exercise ([CP-010/US-8.AC-4](CP-010.md#us-8-ac-4)). A draft without it, from an earlier build, opens its last exercise.
  - A saved workout starts closed, or open when it has one exercise; nothing about it is stored.
  - Opening is no change to a workout: it creates no draft, no "unsaved changes" and no request.
  - The wide layout ignores it and shows all open.
  - The rest row belongs to its set; when its exercise is closed it counts as out of sight, and the bar of BRF-006 shows it.
- **Alternatives:** Keep it only while the screen is open (the app could be closed between two sets, and a long workout would open somewhere else); keep it for saved workouts too (contradicts [CP-010/US-8.AC-3](CP-010.md#us-8-ac-3)).
- **Consequences:** When the window grows to the wide layout and back, the same exercise is open again.

### <a id="d-5"></a>D-5: A removal happens at once, and "Undo" puts the same thing back
- **Decision:** The set or exercise leaves the workout immediately, as today, and is kept on the device without it. The screen remembers the last removal in memory only: the removed set or exercise itself with its set times, its place, the drop marks around it, whether the exercise was open, and the set number the running rest had. "Undo" puts exactly that back; a set returns to its old place, or to the end when the exercise is shorter now.
  - **The rest** itself goes on. Today the rest keeper moves the row's number up when a set above it is removed; "Undo" gives the row its remembered number back, if the same rest still runs.
  - **The line goes** after 10 seconds of the app's clock, with the next removal, when the workout is left or saved, and as soon as "Undo" has become impossible (50 sets, 40 exercises, or the exercise was added again). An empty set gets no line.
  - **With a screen reader** it stays until it is used or the next of these things happens: on Android through the phone's recommended time for messages, on iPhones when VoiceOver runs. The web can't know whether a screen reader runs, so there it stays 10 seconds, and longer while the keyboard focus or the mouse is on it.
- **Alternatives:** Hide the set and remove it later (the stored workout, the rest and the number of sets would be wrong for 10 seconds, and closing the app would bring the set back); keep the removal in the draft (rule [CP-010/BR-1](CP-010.md#br-1) ends "Undo" with the workout screen).
- **Consequences:** Closing the app within the 10 seconds makes the removal final.

### <a id="d-6"></a>D-6: One swipe, and the bin is always there for a screen reader
- **Decision:** A set's row follows a finger that moves sideways to the left; a movement that starts up or down belongs to scrolling. Let go before 40 dp it goes back, from there on it stays open on the bin, 72 dp wide, and from 180 dp on the set is removed. A swipe that starts less than 24 dp from the right edge is left to the phone. At most one row is open; touching anything else closes it.
  - The bin lies behind every row in the accessibility tree, with today's name "Remove Back Squat set 2", also while it isn't visible. So a screen reader offers it on every set, on all three platforms, without a special action. Keyboard focus reaches it only when it is visible.
  - "Remove sets" and the wide layout draw the same bin in the row.
  - Removing the set with the cursor first moves the cursor to the set that takes its place, so the keyboard stays open.
- **Alternatives:** A ready-made swipe component (it comes with the Material library, which the app doesn't use); accessibility actions of the row (work differently on each platform and not in a browser).
- **Consequences:** None for tests: a set's bin keeps its name.

### <a id="d-7"></a>D-7: One rule decides which hint is shown
- **Decision:** The hint rule (§3.1) gives the first hint, in this order, that wasn't shown yet and whose moment is there:

| Hint | Moment |
|---|---|
| drop | the first link icon is on the screen |
| next field | a set's field has the cursor and the keyboard bar is shown |
| add set | the cursor is in the last set of an exercise |
| swiping | the first set of a workout is filled in, in the phone layout |
| close keyboard | the keyboard opens again after "next field" and "add set" were shown |

  - "Drop" is the first of all: until it was shown, no other hint appears, also when the workout has no link icon yet ([CP-010/US-6.AC-2](CP-010.md#us-6-ac-2)).
  - Never two at once, and none while the "Undo" line, a menu, an alert or a question is shown. A hint counts as shown, and is stored, when it appears; so closing the app doesn't bring it back.
  - A hint is a button over its whole area; its tap goes nowhere else. A tap beside it closes it and does what it was meant for. The first swipe closes the hint about swiping.
  - A hint is drawn over the screen and takes no place in it. The screen scrolls so that the field with the cursor isn't covered; where that isn't possible, the hint waits.
  - Logging out and deleting the account keep the list: it says nothing about a person, and [CP-010/US-6](CP-010.md#us-6) shows hints once per device.
- **Alternatives:** Every icon decides for itself (two hints at once, and the order would depend on chance); with the account on the server (needs the API, and a hint about swiping is of no use in the wide web layout).
- **Consequences:** Every existing test that starts the app would meet the hints. The tests' starting point hands in a store in which all hints were shown; only the tests about hints use an empty one. The end-to-end tests on real apps close the hint when it appears.

### <a id="d-8"></a>D-8: One order for going back
- **Decision:** The bar's back, Android's back and the iPhone's swipe from the edge call the same function. It closes the first of these that is open: a menu, an alert or question, the bins of "Remove sets", the exercise's details or the create form, the picker, the workout. The app remembers from which screen the workout was opened and returns there; from a rest alert that is Calendar.
  - The app uses Compose's `BackHandler`, as the notice step does today; it covers Android and the iPhone's edge.
  - What stands in the workout's place gets the top bar with back alone, because the navigation bar was the way out there: a saved workout that is loading or can't be loaded, and the explanation of the notifications. Leaving the explanation asks nothing and stores nothing, so it comes again.
  - On Calendar, PRs and Profile nothing changes.
  - Leaving does what choosing "Calendar" does today: finished sets are marked, and the draft is written at once.
- **Alternatives:** A navigation library with a stack of screens: the shell has three screens and one workout, and the change would touch every screen.
- **Consequences:** The confirmation before discarding or deleting keeps its own "Cancel" and can also be left with back.

### <a id="d-9"></a>D-9: A failed save moves to the set, or says why in an alert
- **Decision:** The checks before saving stay the ones of today. With a wrong set, its exercise opens, the screen scrolls to it and its message stands at the field. Every other reason is shown in one alert. With both, the alert is shown over the set. On iPhones the alert is a `UIAlertController`; on Android and the web the app draws it.
  - When a saved workout has no exercises left, the alert also has "Delete workout instead", which leads to the question of today. So the offer stays, in the place where the save failed.
  - The lines "Not saved", "This workout has unsaved changes." and the messages for 50 sets and 40 exercises stay in the screen, where they are today.
- **Alternatives:** Messages at the top of the list (out of sight when scrolled, the PM asked for an alert).
- **Consequences:** "Delete workout instead" is a second button with words in this one alert; an alert has no icons.

### <a id="d-10"></a>D-10: One icon button, and widths from the theme
- **Decision:** One new control in `app/ui` is used for every icon that the app draws: a 48 dp target, a name, an optional state, a tooltip after holding or with the mouse, the focus ring, and the choice not to take the cursor. A press that showed the name does nothing else. The drawings are vector images in the app, made for UXD-010; no icon library.
  - The workout and the exercise screens leave the column of 400 dp and use the width with the theme's margin of 8 dp, up to 600 dp in a browser window below the wide layout. The other screens keep the column.
  - Column widths, indents and all other sizes come from the `workout_screen` block through the generated theme, with its narrow values below 400 dp.
- **Alternatives:** Google's icon library (a new dependency of some MB for about 15 icons, with another line style).
- **Consequences:** Later Briefs that bring other screens into the design language reuse the control, the top bar and the hints.

## 5. Data model

### 5.1 Entities
CP-010's words that hold data; the others are parts of the screen.

| Entity | Fields | Notes |
|---|---|---|
| Unfinished workout (draft) | as in ARCH-005 §3.1 and ARCH-006 §5.1, plus openExerciseId | On the device only; optional ([D-4](#d-4)) |
| Last removal | the set or exercise, its place, drop marks, open or not, the rest's set number, the moment | In memory only ([D-5](#d-5)) |
| Hints shown | the names: drop, nextField, addSet, swipe, closeKeyboard | On the device, one list for all accounts ([D-7](#d-7)) |

### 5.2 Storage design
No change on the server. On the device: one optional property in the document of the drafts, and one new small document for the hints. Nothing is migrated; an earlier build ignores both.

### 5.3 Access patterns
No access pattern of the server is added or changed. The app sends the same requests at the same moments as today.

| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | Which hints were shown on this device | Read once when the app starts; one write per hint, at most five in the life of an installation | The hint rule, no operation |

## 6. API contract
`ARCH-010.openapi.yaml` holds no operation. The product's contract stays as it is.

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-010/BR-1](CP-010.md#br-1) | [COMP-2](#comp-2), [COMP-3](#comp-3) | The one remembered removal and its time ([D-5](#d-5)) |
| [CP-010/BR-2](CP-010.md#br-2) | [COMP-2](#comp-2), [COMP-3](#comp-3) | The icon button and the top bar, which only take icons with names ([D-10](#d-10), [D-1](#d-1)); a ui test that looks for words in buttons of the workout screen |
| [CP-010/BR-3](CP-010.md#br-3) | [COMP-1](#comp-1) | The hint rule knows five hints and no other ([D-7](#d-7)) |
| Rules of earlier Change proposals that CP-010 names, read by `check_architecture.py` as `CP-010/BR-4`, `CP-010/BR-8` and `CP-010/BR-11` | [COMP-1](#comp-1), [COMP-3](#comp-3) | Unchanged: the wide layout from 1024 px on; one entry per exercise and the limits in the shared validators, which "Undo" asks too ([D-5](#d-5)) |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-010/NFR-1](CP-010.md#nfr-1) | "Next field" and "Add set" within reach of the thumb, no scrolling between fields ([D-3](#d-3)) | Timed by hand on the PM's iPhone, 3 tries, as in BRF-005 |
| [CP-010/NFR-2](CP-010.md#nfr-2) | One icon button with a name and 48 dp ([D-10](#d-10)); the bin in the tree of every set ([D-6](#d-6)); rows that break into two lines with large text. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-010/NFR-7` | The accessibility scan in every ui run, also with 200% text at 360 dp; a pass with VoiceOver and TalkBack before release |
| [CP-010/NFR-3](CP-010.md#nfr-3) | Common code for everything but the top bar, the alert and the keyboard's height ([D-1](#d-1), [D-2](#d-2), [D-9](#d-9)). This also keeps [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6), which `check_architecture.py` reads as `CP-010/NFR-6` | ui tests in the pipeline; the device and browser matrix; the iPhone end-to-end tests with the drawn bar; by hand: Apple's bar on an iPhone with iOS 26 or later and in a simulator with iOS 16 to 18, and the keyboard in Safari and Chrome on a phone |
| [CP-010/NFR-4](CP-010.md#nfr-4) | No request, resource or stored byte on the server (§11). This also keeps [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4) | §11 and the monthly cost review |

**How tests reach it:** the app takes the hint store, the top bar and the alert as arguments. The keyboard's height can be set in a ui test, so the keyboard bar, the scrolling and the number of visible sets are tested at 440 × 956 and 360 × 800 dp without a phone. Existing tests keep finding the controls by name; the helpers that press "Discard workout", "Delete workout" and "Remove <exercise>" open the menu first, and the ones for an exercise that is closed open it first.

## 9. Security
- No new data leaves the device. The list of hints names only hints; the open exercise is an id inside the draft, which "Log out" and account deletion remove as today.
- Nothing new is logged (CON/P-6).

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | The usual end-to-end run after the merge | The web app, in the existing deploy run |
| prod | Users | The same run after the approval. New builds for Android and iOS |

Order of the work: (1) compare with `main` once BRF-006 and BRF-007 have landed, and the trial of [D-1](#d-1) and [D-2](#d-2) on the PM's iPhone; (2) the theme block, the icon button, the top bar and going back; (3) the rows, the open exercise, saving and its alert; (4) removing with "Undo", the keyboard bar; (5) the hints; (6) the wide layout, the iPhone's bar and alert, the checks by hand. No secret and no console step.

**Together with other Briefs:** BRF-006 and BRF-007 land first. BRF-008 (animations) follows and draws its loading shapes for this screen's new rows. BRF-009 (lock screen) opens the workout from outside the app; going back then leads to Calendar, as from a rest alert.

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| All AWS services | No new request, resource or stored byte | $0 |
| **Added** | | **$0** |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Only the end-to-end run that every merge has already | Monthly active user, 10,000 free on Lite | $0 | No new case signs anyone up; the fixed accounts are used |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-010/US-1.AC-1](CP-010.md#us-1-ac-1), [CP-010/US-1.AC-2](CP-010.md#us-1-ac-2), [CP-010/US-1.AC-4](CP-010.md#us-1-ac-4), [CP-010/US-1.AC-5](CP-010.md#us-1-ac-5), [CP-010/US-1.AC-6](CP-010.md#us-1-ac-6) | [COMP-2](#comp-2), [COMP-3](#comp-3): the screen without the navigation bar, its widths and rows ([D-10](#d-10)) |
| [CP-010/US-1.AC-3](CP-010.md#us-1-ac-3) | [COMP-2](#comp-2), [COMP-3](#comp-3): room for the keyboard ([D-2](#d-2)) |
| [CP-010/US-2.AC-1](CP-010.md#us-2-ac-1), [CP-010/US-2.AC-2](CP-010.md#us-2-ac-2), [CP-010/US-2.AC-3](CP-010.md#us-2-ac-3), [CP-010/US-2.AC-4](CP-010.md#us-2-ac-4), [CP-010/US-2.AC-5](CP-010.md#us-2-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): one order for going back ([D-8](#d-8)) |
| [CP-010/US-3.AC-1](CP-010.md#us-3-ac-1), [CP-010/US-3.AC-3](CP-010.md#us-3-ac-3) | [COMP-2](#comp-2), [COMP-3](#comp-3): the top bar ([D-1](#d-1)) |
| [CP-010/US-3.AC-2](CP-010.md#us-3-ac-2), [CP-010/US-3.AC-4](CP-010.md#us-3-ac-4) | [COMP-2](#comp-2), [COMP-3](#comp-3): a failed save ([D-9](#d-9)) |
| [CP-010/US-4.AC-1](CP-010.md#us-4-ac-1), [CP-010/US-4.AC-7](CP-010.md#us-4-ac-7), [CP-010/US-4.AC-8](CP-010.md#us-4-ac-8) | [COMP-2](#comp-2), [COMP-3](#comp-3): the swipe and the bin ([D-6](#d-6)) |
| [CP-010/US-4.AC-2](CP-010.md#us-4-ac-2), [CP-010/US-4.AC-3](CP-010.md#us-4-ac-3), [CP-010/US-4.AC-4](CP-010.md#us-4-ac-4), [CP-010/US-4.AC-5](CP-010.md#us-4-ac-5), [CP-010/US-4.AC-6](CP-010.md#us-4-ac-6) | [COMP-2](#comp-2), [COMP-3](#comp-3): "Undo" ([D-5](#d-5)) |
| [CP-010/US-5.AC-1](CP-010.md#us-5-ac-1), [CP-010/US-5.AC-2](CP-010.md#us-5-ac-2), [CP-010/US-5.AC-3](CP-010.md#us-5-ac-3), [CP-010/US-5.AC-4](CP-010.md#us-5-ac-4), [CP-010/US-5.AC-5](CP-010.md#us-5-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): the keyboard bar ([D-3](#d-3)) |
| [CP-010/US-6.AC-1](CP-010.md#us-6-ac-1), [CP-010/US-6.AC-4](CP-010.md#us-6-ac-4), [CP-010/US-6.AC-5](CP-010.md#us-6-ac-5) | [COMP-2](#comp-2), [COMP-3](#comp-3): the icon button ([D-10](#d-10)) and the bar ([D-1](#d-1)) |
| [CP-010/US-6.AC-2](CP-010.md#us-6-ac-2), [CP-010/US-6.AC-3](CP-010.md#us-6-ac-3), [CP-010/US-6.AC-6](CP-010.md#us-6-ac-6), [CP-010/US-6.AC-7](CP-010.md#us-6-ac-7) | [COMP-1](#comp-1): the hint rule and store ([D-7](#d-7)); [COMP-2](#comp-2), [COMP-3](#comp-3): the bubble |
| [CP-010/US-7.AC-1](CP-010.md#us-7-ac-1), [CP-010/US-7.AC-2](CP-010.md#us-7-ac-2), [CP-010/US-7.AC-3](CP-010.md#us-7-ac-3) | [COMP-2](#comp-2): Apple's bar ([D-1](#d-1)) |
| [CP-010/US-8.AC-1](CP-010.md#us-8-ac-1), [CP-010/US-8.AC-2](CP-010.md#us-8-ac-2), [CP-010/US-8.AC-3](CP-010.md#us-8-ac-3), [CP-010/US-8.AC-4](CP-010.md#us-8-ac-4), [CP-010/US-8.AC-5](CP-010.md#us-8-ac-5), [CP-010/US-8.AC-6](CP-010.md#us-8-ac-6) | [COMP-1](#comp-1): the open exercise in the draft; [COMP-2](#comp-2), [COMP-3](#comp-3): the closed and open cards ([D-4](#d-4), [D-9](#d-9)) |
| [CP-010/US-9.AC-1](CP-010.md#us-9-ac-1), [CP-010/US-9.AC-2](CP-010.md#us-9-ac-2) | [COMP-2](#comp-2), [COMP-3](#comp-3): the rows ([D-10](#d-10)); the numbers stay in the names of the fields (§3.2) |
| [CP-010/US-9.AC-3](CP-010.md#us-9-ac-3) | [COMP-2](#comp-2), [COMP-3](#comp-3): the new words around the times that [COMP-1](#comp-1) works out as in ARCH-006 (§3.2) |
| Criteria of earlier Change proposals that CP-010 names, read by `check_architecture.py` as `CP-010/US-2.AC-8`, `CP-010/US-4.AC-11` and `CP-010/US-10.AC-3` | [COMP-2](#comp-2), [COMP-3](#comp-3): the first is replaced by CP-010/US-1.AC-1; the message for 50 sets stays ([D-3](#d-3)); deleting a workout without exercises is still offered ([D-9](#d-9)) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| Apple's bar inside a drawn screen flickers, or takes taps meant for the content | The bar feels worse than a drawn one | The trial on the PM's iPhone comes before anything is built on it. If it fails, the drawn bar, which exists anyway, is used on iPhones too until the PM decides |
| The new handling of the keyboard changes other screens on iPhones | A field on "Log in" or "Create exercise" stands under the keyboard | [D-2](#d-2) names them; the check by hand goes through every screen with a field |
| A phone browser reports the keyboard's height late or not at all | The keyboard bar stands under the keyboard there | "Add set" also stands below the sets, and the browser's own arrows go to the next field; tried in Safari and Chrome on a phone |
| Swiping, scrolling and the phone's edge gestures get in each other's way | A set is removed by mistake | A sideways movement is needed first; the edge is left to the phone; "Undo" |
| Many existing tests press buttons that are now in a menu or in a closed exercise | A long red test run hides real errors | The helpers change first, in one task, before the screen does (§8) |
| BRF-006 changes the same screen until it lands | This document describes something that turned out differently | The Plan's first task compares it with `main` |

## 14. Open questions
None.

| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] Data files approved by their owner: none
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-29 | AI (Claude, project thread) | Initial draft from CP-010 v2 and UXD-010 v1 |
| 2 | 2026-12-30 | AI (Claude, project thread) | Follows CP-010 v3 and UXD-010 v2: [D-3](#d-3) says what "Close keyboard" does and where it stands; the words of its hint in §3.2. v1 was approved on 2026-12-29 |
| 3 | 2026-12-30 | AI (Claude, project thread) | Compared with `main` after BRF-006 and BRF-007: [D-8](#d-8) also covers what stands in the workout's place, [D-5](#d-5) says how the rest's row gets its number back. No other decision changed. v2 was approved on 2026-12-30 |
