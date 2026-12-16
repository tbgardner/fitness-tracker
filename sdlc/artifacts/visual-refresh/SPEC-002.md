---
id: SPEC-002
type: spec
title: "Fitness tracker — visual refresh"
version: 3
status: approved
parents:
  - id: BRF-003
    version: 1
owner: "Tiberiu (PM)"
drafted_by: "AI (spec agent)"
created: 2026-12-15
updated: 2026-12-16
approved_by: "Tiberiu Gradinariu, through FLC-038"
approved_at: 2026-12-16
---

# Fitness tracker — visual refresh — Specification

## 1. Summary
The app gets one new look on Android, iOS and the web: direction A, "Iron" (dark background, lime accent, condensed headings, fixed-width numbers). Lifters move between Calendar, PRs and Profile from a bar at the bottom on phones, start a workout from a button that stays visible on the calendar, see previous performance in its own column while logging, and see today and an empty month marked on the calendar. In a wide browser window the month and the selected day's workout sit side by side. The product is named Liftbook and gets an app icon, a logo and store screenshots. What the app does does not change: SPEC-001 keeps every story, rule and message ([BRF-003](BRF-003.md) `changes: []`).

## 2. Glossary
Terms of SPEC-001 keep their meaning here (User, Exercise, Muscle group, Workout, Set, PR, Previous performance).

| Term | Definition |
|---|---|
| Direction A | The visual direction "Iron" that the PM chose from three mocked-up directions (BRF-003 §11): dark background, lime accent, condensed headings, fixed-width numbers. |
| Theme | The one shared set of colours, type sizes, spacing and corner values that every screen takes its look from. The UX design (`UXD-NNN`) defines it and the PM approves it. |
| Navigation bar | The bar at the bottom of the screen on phones with one entry each for Calendar, PRs and Profile. |
| Phone layout | The layout of the signed-in screens on Android and iOS, and on the web when the window is narrower than the wide layout starts ([BR-4](#br-4)). |
| Wide layout | The layout of the Calendar screen on the web in a window wide enough to show the month and the selected day's workout side by side ([BR-4](#br-4)). |
| Today | The current date in the user's time zone. |
| Empty month | A calendar month in which the user has no workout. |
| Wordmark | The product name "Liftbook" drawn as the logo. |

## 3. Coverage
| Brief capability | Stories |
|---|---|
| [BRF-003/CAP-1](BRF-003.md#cap-1) | [US-1](#us-1) |
| [BRF-003/CAP-2](BRF-003.md#cap-2) | [US-2](#us-2) |
| [BRF-003/CAP-3](BRF-003.md#cap-3) | [US-3](#us-3) |
| [BRF-003/CAP-4](BRF-003.md#cap-4) | [US-4](#us-4) |
| [BRF-003/CAP-5](BRF-003.md#cap-5) | [US-5](#us-5) |
| [BRF-003/CAP-6](BRF-003.md#cap-6) | [US-6](#us-6) |
| [BRF-003/CAP-7](BRF-003.md#cap-7) | [US-7](#us-7) |
| [BRF-003/CAP-8](BRF-003.md#cap-8) | [US-8](#us-8) |
| [BRF-003/CAP-9](BRF-003.md#cap-9) | [US-10](#us-10) |
| [BRF-003/CAP-10](BRF-003.md#cap-10) | [US-9](#us-9) |

## 4. User stories

### <a id="us-1"></a>US-1: Every screen in direction A's look
- **Covers:** [BRF-003/CAP-1](BRF-003.md#cap-1)
- **Priority:** must
- **Story:** As a lifter, I want every screen to look like one product, so that the app feels finished on my phone and in the browser.

**Acceptance criteria**

- <a id="us-1-ac-1"></a>**US-1.AC-1** `source: brief`
  - **Given** the app on Android, on iOS and on the web, and the screens sign-up, login, verify your email, password reset, Calendar, log workout, exercise picker, exercise details, create exercise, PRs and Profile
  - **When** the PM opens each screen
  - **Then** it shows the theme's dark background, lime accent, condensed headings and fixed-width numbers, and the PM signs off that each screen matches the approved direction-A mockups ([BRF-003/M-1](BRF-003.md#m-1))
- <a id="us-1-ac-2"></a>**US-1.AC-2** `source: brief`
  - **Given** a phone or a browser set to a light appearance
  - **When** the user opens any screen
  - **Then** the screen is shown in the dark theme ([BR-2](#br-2))
- <a id="us-1-ac-3"></a>**US-1.AC-3** `source: brief`
  - **Given** a day on which the user trained chest, back, legs, shoulders, arms and core
  - **When** the Calendar shows that month
  - **Then** the day shows six dots in the order chest, back, legs, shoulders, arms, core, no two of the six colours are the same, and each dot's colour differs from the day cell's background by a contrast of at least 3:1 ([BR-1](#br-1), [NFR-1](#nfr-1))
- <a id="us-1-ac-4"></a>**US-1.AC-4** `source: inferred`
  - **Given** the source of the app's screens
  - **When** the pipeline check for colour values runs
  - **Then** it finds 0 colour values written in screen code outside the theme (baseline 21 on 13 December 2026, [BR-3](#br-3), [NFR-3](#nfr-3))

**Edge cases & errors**
- Light appearance of the device: [US-1.AC-2](#us-1-ac-2).
- A muscle-group colour that is hard to tell apart from another on the dark background: [US-1.AC-3](#us-1-ac-3).
- Behaviour of every screen: unchanged, as in SPEC-001 (section 7, Out of scope).

### <a id="us-2"></a>US-2: Move between screens from a bottom bar, log out from Profile
- **Covers:** [BRF-003/CAP-2](BRF-003.md#cap-2)
- **Priority:** must
- **Story:** As a lifter on a phone, I want to reach Calendar, PRs and Profile from a bar at the bottom, so that I can switch screens with my thumb and "Log out" is not in the way.

**Acceptance criteria**

- <a id="us-2-ac-1"></a>**US-2.AC-1** `source: brief`
  - **Given** a logged-in user on a phone (Android or iOS) on Calendar, PRs or Profile
  - **When** the screen is shown
  - **Then** the navigation bar is at the bottom of the screen with the entries "Calendar", "PRs" and "Profile", and the entry of the current screen is marked
- <a id="us-2-ac-2"></a>**US-2.AC-2** `source: brief`
  - **Given** a logged-in user on a phone, on Calendar
  - **When** they choose "PRs" in the navigation bar
  - **Then** the PR dashboard of [SPEC-001/US-9](../fitness-tracker/SPEC-001.md#us-9) is shown and "PRs" is the marked entry
- <a id="us-2-ac-3"></a>**US-2.AC-3** `source: brief`
  - **Given** a logged-in user on Profile
  - **When** they choose "Log out"
  - **Then** the session ends and any screen with user data requires logging in again, as in [SPEC-001/US-2.AC-3](../fitness-tracker/SPEC-001.md#us-2-ac-3)
- <a id="us-2-ac-4"></a>**US-2.AC-4** `source: brief`
  - **Given** a logged-in user on Calendar or PRs
  - **When** the screen is shown
  - **Then** no "Log out" control is shown on it
- <a id="us-2-ac-5"></a>**US-2.AC-5** `source: inferred`
  - **Given** a visitor who is not logged in, on sign-up, login, "Verify your email" or password reset
  - **When** the screen is shown
  - **Then** the navigation bar is not shown
- <a id="us-2-ac-6"></a>**US-2.AC-6** `source: answer:Q-1`
  - **Given** a logged-in user in a browser window at least 1024 px wide ([BR-4](#br-4)), on Calendar, PRs or Profile
  - **When** the screen is shown
  - **Then** a navigation bar with the entries "Calendar", "PRs" and "Profile" is shown on the left side of the screen, not at the bottom, and the entry of the current screen is marked
- <a id="us-2-ac-7"></a>**US-2.AC-7** `source: answer:Q-1`
  - **Given** a logged-in user in a browser window 400 px wide, on Calendar, PRs or Profile
  - **When** the screen is shown
  - **Then** the navigation bar is at the bottom of the screen, as on a phone ([US-2.AC-1](#us-2-ac-1))
- <a id="us-2-ac-8"></a>**US-2.AC-8** `source: inferred` (from UXD-002 §4)
  - **Given** a logged-in user on a phone (Android or iOS, or a browser window below 1024 px) logging a workout
  - **When** the exercise picker, an exercise's details or "Create exercise" is shown
  - **Then** the navigation bar is not shown; it is shown again when the user returns to the workout. The wide layout keeps its rail on these screens (UXD-002 §3: "use the rail and keep their phone column")

**Edge cases & errors**
- Navigation on the web in a window wider than a phone: [US-2.AC-6](#us-2-ac-6), [US-2.AC-7](#us-2-ac-7).
- The check that a user is logged in no longer relies on "Log out" being on every screen: the Design defines the new check (BRF-003 §9); not a Spec item.

### <a id="us-3"></a>US-3: A button that starts a workout stays visible on the calendar
- **Covers:** [BRF-003/CAP-3](BRF-003.md#cap-3)
- **Priority:** must
- **Story:** As a lifter, I want to start logging from a button that is always in view on the calendar, so that I don't have to look for it.

**Acceptance criteria**

- <a id="us-3-ac-1"></a>**US-3.AC-1** `source: brief`
  - **Given** a logged-in user on Calendar in a month whose days list workouts so that the screen needs scrolling
  - **When** they scroll to the end of the screen and back to the start
  - **Then** a "Log workout" button is fully visible at every scroll position
- <a id="us-3-ac-2"></a>**US-3.AC-2** `source: brief`
  - **Given** a logged-in user on Calendar
  - **When** they choose "Log workout"
  - **Then** a new workout opens, as [SPEC-001/US-4.AC-2](../fitness-tracker/SPEC-001.md#us-4-ac-2) describes, with the date and time of now

**Edge cases & errors**
- "Log workout" in an empty month: shown next to the message of [US-5.AC-3](#us-5-ac-3); the button of this story stays visible as well.

### <a id="us-4"></a>US-4: Previous performance in its own column
- **Covers:** [BRF-003/CAP-4](BRF-003.md#cap-4)
- **Priority:** must
- **Story:** As a lifter, I want each set's previous performance in its own column next to the reps and weight I enter, so that I can compare at a glance.

**Acceptance criteria**

- <a id="us-4-ac-1"></a>**US-4.AC-1** `source: brief`
  - **Given** the user's most recent earlier workout has Barbell Bench Press set 1 of 5 reps × 105 kg and set 2 of 5 reps × 100 kg
  - **When** they add Barbell Bench Press to a new workout
  - **Then** each set row has three separate columns: previous performance, reps and weight; set 1 shows "5 × 105" and set 2 shows "5 × 100" in the previous-performance column, and the previous workout's date is shown, as [SPEC-001/US-5.AC-1](../fitness-tracker/SPEC-001.md#us-5-ac-1) requires
- <a id="us-4-ac-2"></a>**US-4.AC-2** `source: brief`
  - **Given** previous performance has 3 sets and the user enters 4
  - **When** the sets are shown
  - **Then** the rows are aligned by set number and set 4 has an empty cell in the previous-performance column, as [SPEC-001/US-5.AC-2](../fitness-tracker/SPEC-001.md#us-5-ac-2) requires
- <a id="us-4-ac-3"></a>**US-4.AC-3** `source: brief`
  - **Given** the user has never logged an exercise before the workout's date
  - **When** they add it
  - **Then** the previous-performance column shows "First time logging this exercise", as [SPEC-001/US-5.AC-3](../fitness-tracker/SPEC-001.md#us-5-ac-3) requires
- <a id="us-4-ac-4"></a>**US-4.AC-4** `source: inferred`
  - **Given** a phone 360 dp wide and a set row with previous performance "5 × 105"
  - **When** the log-workout screen is shown
  - **Then** the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways

**Edge cases & errors**
- A previous set with a long weight such as "5 × 1000": [US-4.AC-4](#us-4-ac-4).

### <a id="us-5"></a>US-5: Today and an empty month on the calendar
- **Covers:** [BRF-003/CAP-5](BRF-003.md#cap-5)
- **Priority:** must
- **Story:** As a lifter, I want to see which day is today and an invitation when a month has no workout, so that I find my place and start logging.

**Acceptance criteria**

- <a id="us-5-ac-1"></a>**US-5.AC-1** `source: brief`
  - **Given** today is 2026-12-15 in the user's time zone
  - **When** the Calendar shows December 2026
  - **Then** the day cell of 15 December is marked as today, in a way that does not rely on colour alone
- <a id="us-5-ac-2"></a>**US-5.AC-2** `source: brief`
  - **Given** today is 2026-12-15
  - **When** the Calendar shows November 2026 or January 2027
  - **Then** no day cell is marked as today
- <a id="us-5-ac-3"></a>**US-5.AC-3** `source: answer:BRF-003/Q-3`
  - **Given** the user has no workout in March 2027
  - **When** the Calendar shows March 2027
  - **Then** the message "No workouts this month" is shown, with a "Log workout" button next to it
- <a id="us-5-ac-4"></a>**US-5.AC-4** `source: brief`
  - **Given** the user has at least one workout in December 2026
  - **When** the Calendar shows December 2026
  - **Then** the message "No workouts this month" is not shown
- <a id="us-5-ac-5"></a>**US-5.AC-5** `source: inferred`
  - **Given** the user has no workout in March 2027
  - **When** the Calendar shows March 2027
  - **Then** the month's days, the weekday headers, "Previous month", "Next month" and the legend are still shown, as [SPEC-001/US-8.AC-3](../fitness-tracker/SPEC-001.md#us-8-ac-3) requires

**Edge cases & errors**
- Today inside an empty month (a new user): the day cell is marked and the message is shown ([US-5.AC-1](#us-5-ac-1), [US-5.AC-3](#us-5-ac-3)).
- Today with workouts: the day shows its dots and the today mark ([US-5.AC-1](#us-5-ac-1), [SPEC-001/US-8.AC-1](../fitness-tracker/SPEC-001.md#us-8-ac-1)).

### <a id="us-6"></a>US-6: Month and day side by side in a wide browser window
- **Covers:** [BRF-003/CAP-6](BRF-003.md#cap-6)
- **Priority:** must
- **Story:** As a lifter on a desktop browser, I want the calendar month and the selected day's workout side by side, so that I don't scroll to see them.

**Acceptance criteria**

- <a id="us-6-ac-1"></a>**US-6.AC-1** `source: brief`
  - **Given** a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 5 exercises of 3 sets each, and the user has selected 2026-03-08
  - **When** March 2026 is shown
  - **Then** the whole month and the whole workout of 2026-03-08 are visible side by side without scrolling ([BRF-003/M-3](BRF-003.md#m-3), [BR-4](#br-4))
- <a id="us-6-ac-2"></a>**US-6.AC-2** `source: inferred`
  - **Given** the wide layout with March 2026 shown and workouts on 2026-03-08 and 2026-03-10
  - **When** the user clicks 2026-03-10
  - **Then** the workouts of that day are listed next to the month, and each can be opened to view or edit, as [SPEC-001/US-8.AC-4](../fitness-tracker/SPEC-001.md#us-8-ac-4) requires
- <a id="us-6-ac-3"></a>**US-6.AC-3** `source: inferred`
  - **Given** a logged-in user in a browser window 400 px wide, on Calendar
  - **When** the screen is shown
  - **Then** the phone layout is used: the month and the selected day's workout are not side by side ([BR-4](#br-4))
- <a id="us-6-ac-4"></a>**US-6.AC-4** `source: answer:Q-2`
  - **Given** a logged-in user in the wide layout, today is 2026-12-15, and the user has just opened Calendar
  - **When** the screen is shown
  - **Then** December 2026 is shown with 2026-12-15 selected, and the day panel shows that day's workouts
- <a id="us-6-ac-5"></a>**US-6.AC-5** `source: answer:Q-2`
  - **Given** a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 40 exercises ([SPEC-001/BR-11](../fitness-tracker/SPEC-001.md#br-11)), and the user has selected 2026-03-08
  - **When** March 2026 is shown
  - **Then** the month stays fully visible and the day panel scrolls to show the whole workout; the rule "fully visible without scrolling" of [US-6.AC-1](#us-6-ac-1) applies only to a workout of up to 5 exercises of 3 sets each
- <a id="us-6-ac-6"></a>**US-6.AC-6** `source: answer:Q-2`
  - **Given** a logged-in user in the wide layout with 2026-03-12 selected, a day on which they have no workout
  - **When** the day panel is shown
  - **Then** it shows a "Log workout" button and no other new text

**Edge cases & errors**
- A workout too large to be fully visible, a selected day with no workout and the day selected when the screen opens: [US-6.AC-5](#us-6-ac-5), [US-6.AC-6](#us-6-ac-6), [US-6.AC-4](#us-6-ac-4).
- The size at which the wide layout starts: [BR-4](#br-4).

### <a id="us-7"></a>US-7: An app icon on the home screen
- **Covers:** [BRF-003/CAP-7](BRF-003.md#cap-7)
- **Priority:** must
- **Story:** As a lifter, I want the app to have its own icon in direction A's look, so that I can find it on my home screen.

**Acceptance criteria**

- <a id="us-7-ac-1"></a>**US-7.AC-1** `source: brief`
  - **Given** the app installed from an internal-testing build on an Android phone and on an iPhone
  - **When** the user looks at the home screen
  - **Then** the app shows the app icon the PM approved, in direction A's look, and not the icon of the framework or the platform
- <a id="us-7-ac-2"></a>**US-7.AC-2** `source: brief`
  - **Given** several icon options on the design canvas, drawn by agents
  - **When** the PM reviews them and the installed internal-testing builds
  - **Then** the PM signs off one icon on Android and on iOS ([BRF-003/M-5](BRF-003.md#m-5))

### <a id="us-8"></a>US-8: The Liftbook logo in the app
- **Covers:** [BRF-003/CAP-8](BRF-003.md#cap-8)
- **Priority:** must
- **Story:** As a lifter, I want to see the product's logo in the app, so that it has an identity.

**Acceptance criteria**

- <a id="us-8-ac-1"></a>**US-8.AC-1** `source: brief`
  - **Given** the approved UX design, which names the places where the logo appears
  - **When** the user opens a screen the UX design names
  - **Then** the Liftbook wordmark is shown there, in direction A's look
- <a id="us-8-ac-2"></a>**US-8.AC-2** `source: inferred`
  - **Given** a screen that shows the wordmark
  - **When** a screen reader reads the screen
  - **Then** the wordmark has the text alternative "Liftbook"
- <a id="us-8-ac-3"></a>**US-8.AC-3** `source: brief`
  - **Given** several logo options on the design canvas
  - **When** the PM reviews them
  - **Then** the PM signs off one logo ([BRF-003/M-5](BRF-003.md#m-5))

**Edge cases & errors**
- Where the logo appears: for the UX design to propose, and the PM to approve there ([BRF-003/CAP-8](BRF-003.md#cap-8)).

### <a id="us-9"></a>US-9: The product is called Liftbook
- **Covers:** [BRF-003/CAP-10](BRF-003.md#cap-10)
- **Priority:** should
- **Story:** As a lifter, I want to see the name Liftbook wherever the product's name shows, so that I recognise it.

**Acceptance criteria**

- <a id="us-9-ac-1"></a>**US-9.AC-1** `source: brief`
  - **Given** the app installed on an Android phone and on an iPhone
  - **When** the user looks at the name under the app icon
  - **Then** it reads "Liftbook" ([BR-5](#br-5))
- <a id="us-9-ac-2"></a>**US-9.AC-2** `source: brief`
  - **Given** the web app open in a browser
  - **When** the user looks at the browser tab
  - **Then** its title is "Liftbook" ([BR-5](#br-5))
- <a id="us-9-ac-3"></a>**US-9.AC-3** `source: answer:DES-002/Q-1`
  - **Given** a user who signs up, or asks for a new code or a password reset code
  - **When** the account email arrives
  - **Then** the product's name in the email's subject is "Liftbook", and the text "Fitness tracker" does not appear in the subject ([BR-5](#br-5))
- <a id="us-9-ac-5"></a>**US-9.AC-5** `source: answer:Q-4`
  - **Given** a user who signs up, or asks for a new code or a password reset code
  - **When** the account email arrives
  - **Then** only the product name in the subject has changed; the sender and the rest of the email are as in SPEC-001
- <a id="us-9-ac-6"></a>**US-9.AC-6** `source: answer:Q-4`
  - **Given** the web app open in a browser
  - **When** the user looks at the icon in the browser tab
  - **Then** it is the app icon of [US-7](#us-7)
- <a id="us-9-ac-7"></a>**US-9.AC-7** `source: answer:Q-4`
  - **Given** the published Android app and iOS app
  - **When** the Android package name and the iOS bundle id are compared with their values before this Brief
  - **Then** they are unchanged
- <a id="us-9-ac-4"></a>**US-9.AC-4** `source: brief`
  - **Given** the store listing texts of Google Play and the App Store (PLAN-001/TASK-57)
  - **When** the PM reads the app's name in each
  - **Then** it is "Liftbook" ([BR-5](#br-5))

**Edge cases & errors**
- The privacy notice, which names the product, is not changed by this Spec: a new notice version means users accept it again ([SPEC-001/US-1](../fitness-tracker/SPEC-001.md#us-1)); the PM decides it with the store listings (section 7, Out of scope).
- A name clash with an existing app or trademark: section 7, Out of scope.

### <a id="us-10"></a>US-10: Store screenshots of the restyled screens
- **Covers:** [BRF-003/CAP-9](BRF-003.md#cap-9)
- **Priority:** must
- **Story:** As the PM, I want store screenshots of the restyled screens, so that I can create the Google Play and App Store listings.

**Acceptance criteria**

- <a id="us-10-ac-1"></a>**US-10.AC-1** `source: brief`
  - **Given** every screen is restyled
  - **When** the screenshots are made
  - **Then** the PM has screenshots of restyled screens for the Google Play listing and for the App Store listing, taken from the screenshot evidence of the end-to-end runs (BRF-003 §9)
- <a id="us-10-ac-3"></a>**US-10.AC-3** `source: answer:Q-3`
  - **Given** the Android and iOS end-to-end runs
  - **When** the screenshots are made
  - **Then** there are three screenshots per store: Calendar, log workout (with previous performance) and PRs, in the sizes Google Play and the App Store require for one phone size each; the web app has none, as it is not in the stores
- <a id="us-10-ac-2"></a>**US-10.AC-2** `source: brief`
  - **Given** the screenshots for both stores
  - **When** the PM reviews them
  - **Then** the PM signs off that they show the restyled screens and are good enough to publish ([BRF-003/M-5](BRF-003.md#m-5))

**Edge cases & errors**
- Which screens, how many, which devices: [US-10.AC-3](#us-10-ac-3). Other screens (for example Profile): out of scope.

## 5. Business rules
| ID | Rule | Applies to |
|---|---|---|
| <a id="br-1"></a>BR-1 | The muscle-group colours keep [SPEC-001/BR-5](../fitness-tracker/SPEC-001.md#br-5)'s order (chest, back, legs, shoulders, arms, core), one distinct colour each, and stay distinct from each other and from the dark background. | [US-1](#us-1) |
| <a id="br-2"></a>BR-2 | The app is dark only: there is no light theme and the device's light or dark setting is ignored. | [US-1](#us-1) |
| <a id="br-3"></a>BR-3 | Every colour of every screen comes from the theme; screen code writes no colour value of its own. | [US-1](#us-1) |
| <a id="br-4"></a>BR-4 | The wide layout is used in the web app when the window is at least 1024 px wide; narrower windows use the phone layout. | [US-2](#us-2), [US-6](#us-6) |
| <a id="br-5"></a>BR-5 | The product's name is "Liftbook", written like that everywhere the name shows. | [US-9](#us-9) |

## 6. Non-functional requirements
SPEC-001's NFRs keep applying, among them [SPEC-001/NFR-1](../fitness-tracker/SPEC-001.md#nfr-1) (API speed), [SPEC-001/NFR-4](../fitness-tracker/SPEC-001.md#nfr-4) (cost), [SPEC-001/NFR-6](../fitness-tracker/SPEC-001.md#nfr-6) (supported clients) and [SPEC-001/NFR-7](../fitness-tracker/SPEC-001.md#nfr-7) (accessibility); this Spec does not change them.

| ID | Category | Requirement | Threshold | Verification |
|---|---|---|---|---|
| <a id="nfr-1"></a>NFR-1 | accessibility | The theme meets the accessibility baseline in the dark theme, the only one | Text contrast ≥ 4.5:1; controls, focus marks and meaningful graphics (muscle-group dots) ≥ 3:1 (WCAG 2.1) | Contrast computed by `check_ux.py` on the theme file |
| <a id="nfr-2"></a>NFR-2 | accessibility | The restyled screens keep [SPEC-001/NFR-7](../fitness-tracker/SPEC-001.md#nfr-7): WCAG 2.1 AA on the web, touch targets ≥ 48 dp, calendar dots distinguishable without colour | 0 violations found by the automated accessibility scan ([BRF-003/M-4](BRF-003.md#m-4)); every navigation bar entry ≥ 48 dp | Automated accessibility scan in every UI test run, as in TST-001, plus the manual screen-reader review before release |
| <a id="nfr-3"></a>NFR-3 | maintainability | No colour value is written in screen code outside the theme *(inferred)* | 0 colour values (baseline 21, `Color(0x…)`, `Color.White` and `Color.Black` in app/src/commonMain on 13 December 2026) | Check in the pipeline ([BRF-003/M-2](BRF-003.md#m-2)) |
| <a id="nfr-4"></a>NFR-4 | performance | The web app's download size after the restyle | At most 110% of its size before this Brief | Size of the web build measured before and after |

## 7. Out of scope
- Changing what the app does: SPEC-001's stories, business rules, messages, the API and stored data stay as they are (BRF-003 §4).
- The mockups' extras: the month's workout count, "muscle groups this week", the top-score card and the PR ranking ([BRF-003/Q-2](BRF-003.md#q-2)). Each could be a later Brief.
- A light theme, or following the device's light or dark setting ([BR-2](#br-2)).
- Changing the words the UI and end-to-end tests use, apart from where "Log out" is shown ([US-2](#us-2)) and the empty-month message ([US-5.AC-3](#us-5-ac-3)).
- Changing the privacy notice's text, and with it the notice version users accept ([US-9](#us-9)).
- Store listing artwork other than screenshots, such as Google Play's feature graphic.
- Checking the name Liftbook in both stores and in the EUIPO and USPTO trademark databases: a PM task before the store listings (BRF-003 §9, PLAN-001/TASK-57).
- A "Liftbook" sender name on the account emails: Cognito's built-in email has a fixed sender with no name, and a named sender needs Amazon SES with a verified address. It comes with BRF-002, which moves the account emails to a sender on the product's own domain ([DES-002/Q-1](DES-002.md#q-1)).
- Landscape orientation on phones and layouts for tablets, other than the wide and phone layouts of [US-6](#us-6) *(inferred)*.

## 8. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | [BRF-003/CAP-2](BRF-003.md#cap-2) puts the navigation bar at the bottom "on phones". How does a user move between Calendar, PRs and Profile in the wide web layout (and on a phone-sized web window)? Options: (1) the same bottom bar everywhere; (2) a bar or side rail on the left in the wide layout and the bottom bar below the breakpoint; (3) a top bar in the wide layout. Recommendation: (2), so the wide layout keeps its height for the month and the day; the UX design draws it. | Spec agent | [US-2](#us-2), [US-6](#us-6) | answered | Option (2): a bar or side rail on the left in the wide layout and the bottom bar below the breakpoint. (Tiberiu (PM), 2026-12-15) |
| <a id="q-2"></a>Q-2 | The Brief gives only a 1280 × 800 px window for the wide layout. Four points need your decision. (a) From which width does the wide layout start? Recommendation: 1024 px ([BR-4](#br-4)); narrower windows use the phone layout. (b) Which day is selected when Calendar opens? Recommendation: today. (c) A workout of up to 40 exercises can't be fully visible in 800 px: is the "fully visible" rule of [BRF-003/M-3](BRF-003.md#m-3) only for workouts that fit (recommendation: the 5 exercises × 3 sets of [US-6.AC-1](#us-6-ac-1)), with a scrolling day panel for larger ones? (d) What does the day panel show for a selected day with no workout? Recommendation: a "Log workout" button, with no new text. | Spec agent | [US-6](#us-6), [BR-4](#br-4) | answered | (a) The wide layout starts at 1024 px; narrower windows use the phone layout. (b) Today is selected when Calendar opens. (c) The "fully visible" rule is only for workouts that fit (5 exercises × 3 sets), with a scrolling day panel for larger ones. (d) The day panel shows a "Log workout" button, with no new text. (Tiberiu (PM), 2026-12-15) |
| <a id="q-3"></a>Q-3 | Which store screenshots does [US-10](#us-10) deliver? Recommendation: Calendar, log workout (with previous performance) and PRs, in the sizes Google Play and the App Store require for one phone size each, taken from the Android and iOS end-to-end runs; the web app is not in the stores. Say if you want more screens (for example Profile) or a different count. | Spec agent | [US-10](#us-10) | answered | Calendar, log workout (with previous performance) and PRs, in the sizes Google Play and the App Store require for one phone size each, taken from the Android and iOS end-to-end runs; the web app is not in the stores. (Tiberiu (PM), 2026-12-15) |
| <a id="q-4"></a>Q-4 | Where does the new name replace "Fitness tracker" besides the places [CAP-10](BRF-003.md#cap-10) lists? (a) The text of the account emails: which words? Recommendation: only the product name in the sender name and subject changes; the rest of the email stays. (b) The privacy notice, which names the product: a new notice version means users accept it again ([SPEC-001/US-1](../fitness-tracker/SPEC-001.md#us-1)). Recommendation: leave it for the PM to decide with the store listings. (c) The web app icon in the tab: use the app icon. (d) Android package name and iOS bundle id: unchanged, because they can't change once an app is published; recommendation: keep. Which options do you accept? | Spec agent | [US-9](#us-9) | answered | (a) yes: only the product name in the sender name and subject changes; the rest of the email stays. (b) no: the privacy notice is left for the PM to decide with the store listings. (c) yes: use the app icon for the web tab. (d) keep: Android package name and iOS bundle id unchanged. (Tiberiu (PM), 2026-12-15) |
| <a id="q-5"></a>Q-5 | The Brief says to measure the web download before and after, with no limit. Proposed limit: at most 110% of the size before ([NFR-4](#nfr-4)). Accept, or give another? | Spec agent | [NFR-4](#nfr-4) | answered | Accepted: at most 110% of the size before. (Tiberiu (PM), 2026-12-15) |

## 9. Approval checklist
- [x] Coverage table complete and correct
- [x] All `source: inferred` ACs reviewed and accepted: [US-1.AC-4](#us-1-ac-4), [US-2.AC-5](#us-2-ac-5), [US-2.AC-8](#us-2-ac-8), [US-4.AC-4](#us-4-ac-4), [US-5.AC-5](#us-5-ac-5), [US-6.AC-2](#us-6-ac-2), [US-6.AC-3](#us-6-ac-3), [US-8.AC-2](#us-8-ac-2); and the inferred NFR [NFR-3](#nfr-3)
- [x] Every business rule is exercised by at least one acceptance criterion (a rule no criterion tests is never proven)
- [x] Out of scope agreed
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-15 | AI (spec agent) | Initial draft from BRF-003 v1. Compared with SPEC-001 v7: no item supersedes another, as the Brief's `changes` is empty; the stories restate SPEC-001 behaviour only where the layout changes |
| 2 | 2026-12-15 | AI (by hand, PM's answer) | [US-9.AC-3](#us-9-ac-3) and [US-9.AC-5](#us-9-ac-5): the product name changes in the account emails' subject only, not the sender name (PM's answer to [DES-002/Q-1](DES-002.md#q-1), option 1: Cognito's built-in sender has no name; the named sender comes with BRF-002). Out of scope: the sender name |
| 3 | 2026-12-16 | Claude (by hand), for the tech lead and the PM | [US-2.AC-8](#us-2-ac-8): the navigation bar is left out on a phone while the exercise picker, an exercise's details or "Create exercise" is shown (FLC-038) |
