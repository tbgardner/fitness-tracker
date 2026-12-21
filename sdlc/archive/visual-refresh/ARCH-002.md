---
id: ARCH-002
type: architecture
title: "Fitness tracker — visual refresh"
version: 6
status: in_review   # approved through FLC-058 once its approvals are in
parents:
  - id: CP-002
    version: 4
contracts:
  - ARCH-002.openapi.yaml
data_files: []
ui_components: [COMP-2, COMP-3]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (architecture agent)"
created: 2026-12-15
updated: 2026-12-21
approved_by: null
approved_at: null
---

# Fitness tracker — visual refresh — Architecture

## 1. Summary
A client-side change on top of ARCH-001 v23: no API operation, data item, business rule or AWS service changes. One theme, generated from the PM-approved theme file of the UX design, gives every screen of [COMP-2](../../artifacts/fitness-tracker/ARCH-001.md#comp-2) and [COMP-3](../../artifacts/fitness-tracker/ARCH-001.md#comp-3) its colours, type, spacing and corners, and a pipeline check keeps colour values out of screen code. A navigation bar (bottom bar on phones, left rail in a web window of 1024 px or more) replaces the three buttons at the top, and "Log out" moves to Profile. The calendar gets a "Log workout" button outside its scrolling area, a today mark, an empty-month message and, in the wide web layout, a day panel next to the month. Previous performance gets its own column. The product is renamed Fiare in the places [CP-002/US-9](CP-002.md#us-9) lists, with an app icon, a wordmark and store screenshots taken from the end-to-end runs. Running cost does not change (about $3–4 per month, ARCH-001 §11).

## 2. Inputs and constraints
- Change proposal: CP-002 v2 (parent Brief BRF-003 v1). Brief constraints carried forward: Kotlin Multiplatform and Compose Multiplatform, WCAG 2.1 AA, touch targets ≥ 48 dp, AWS cost ≤ $10 / month, behaviour unchanged (`changes: []`).
- **A delta on ARCH-001.** ARCH-001 v23 stays the Architecture of the product and is not edited. ARCH-002 changes or adds only what its sections say; where the two differ on the same item (the "Signed-in screens" rows and the "Calendar" day cell of ARCH-001 §3.2, and the calendar dot colours of ARCH-001 §7 for [CP-001/BR-5](../../artifacts/fitness-tracker/CP-001.md#br-5)), ARCH-002 wins for the product once it is approved. The components keep the IDs of ARCH-001 §3 (scope.yaml maps them).
- The UX design `UXD-002` and its theme file `UXD-002-theme.yaml` are drafted in parallel and are not approved yet. This Architecture fixes how the theme reaches the code and which words the screens share ([D-2](#d-2), §3.2); it does not fix a colour, a font or a layout detail. Per Architecture rule 7b, the screens of §3.2 carry the names of the screens in UXD-002 §3: if UXD-002 names a screen differently, one of the two changes before approval.
- Usage assumptions: those of ARCH-001 §2 (100 users × 4 workouts/week). The wide layout adds at most one `getWorkout` call per workout of the day the user selects on the web ([AP-1](#ap-1)).

## 3. Components
The components keep the IDs and the paths of ARCH-001 §3 and `sdlc/scope.yaml`. Only those that this Architecture changes are listed.

| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | Unchanged: no business rule, model or API client changes | — |
| <a id="comp-2"></a>COMP-2 | Mobile app | The restyled screens on Android and iOS: theme, navigation bar at the bottom, calendar and log-workout changes, Fiare name, icon and wordmark | Compose Multiplatform, foundation components only (no new UI library, [D-2](#d-2)) |
| <a id="comp-3"></a>COMP-3 | Web app | The same screens on the web, plus the wide layout (left rail, day panel next to the month), the tab title and icon | Compose Multiplatform for Web (Wasm) |
| <a id="comp-4"></a>COMP-4 | Identity | The subject of the verification and reset emails ([D-9](#d-9)); nothing else | Cognito user pool (CDK) |
| <a id="comp-9"></a>COMP-9 | Email | Unchanged ([Q-1](#q-1): the sender name comes with BRF-002) | Cognito built-in email |
| <a id="comp-11"></a>COMP-11 | Delivery | One new check script and a pipeline step for four checks ([D-10](#d-10)); the theme generator; the store-screenshot collection ([D-11](#d-11)) | GitHub Actions, shell and Python scripts in `.github/scripts/` |

[COMP-2](#comp-2) and [COMP-3](#comp-3) share `app/src/commonMain` (scope.yaml), so the restyled screens are written once.

### 3.1 Public interfaces between components
- **Theme** (internal to [COMP-2](#comp-2)/[COMP-3](#comp-3), used by every screen and by the UI tests): a Kotlin object `AppTheme` with the tokens of the theme file — colours (`background`, `surface`, `text`, `textMuted`, `accent`, `onAccent`, `error`, `focus`, one colour per muscle group), type styles, spacing steps, corner radii and the 48 dp touch-target minimum. It is the only place in the source with colour values ([D-2](#d-2)).
- **Layout mode** (internal): `LayoutMode` is `Phone` or `Wide`. The web entry point passes `allowWide = true`, the Android and iOS entry points `false` ([D-4](#d-4)).
- The Cognito client, the API client and the string resources of ARCH-001 §3.1 are unchanged.

### 3.2 Screen texts
UI and end-to-end tests are written from this table before the screens exist. It lists the words of every screen the stories of CP-002 touch, using the names of the screens in [CP-002/US-1.AC-1](CP-002.md#us-1-ac-1). "Unchanged" means the words of ARCH-001 §3.2 and the string resources of ARCH-001 §3.1 stay as they are, and the screen is restyled only. Words marked (Change proposal) are copied from CP-002; words marked (SA-1) are chosen here in the style of ARCH-001 §3.2 and listed in the change request for the tech lead to confirm. Messages that explain errors and rules are string resources and are not listed.

| Screen | Control | Text |
|---|---|---|
| Navigation bar (on Calendar, PRs and Profile; never on the screens before login) | Bar | the accessibility label "Navigation bar" (SA-1); at the bottom of the screen on phones and in a web window narrower than 1024 px, on the left side in a web window of 1024 px or more |
| | Entries | "Calendar", "PRs", "Profile" (Change proposal); the entry of the current screen reports the selected state in the accessibility tree; each entry is at least 48 dp |
| Sign-up | Fields, privacy-notice checkbox and buttons | Unchanged |
| Code entry (shown after sign-up) | Field and buttons | Unchanged |
| Login | Fields and buttons | Unchanged, except that "Log out" is no longer a control of the screens that follow the login |
| | Logo | the wordmark, with the accessibility label "Fiare" (Change proposal); it replaces the heading text "Fitness tracker" of today's login screen |
| Verify your email | Field and buttons | Unchanged |
| Password reset | Fields and buttons | Unchanged |
| Calendar | Navigation, month header, weekday headers, legend | Unchanged ("Previous month", "Next month", "<Month> <yyyy>", "Mon" to "Sun", "Legend") |
| | Start button | "Log workout" (Change proposal): one button outside the scrolling area, fully visible at every scroll position |
| | Day cell | ARCH-001 §3.2's label "Calendar day <yyyy-MM-dd>" followed by ", <Muscle group> dot" per dot, and, for today's cell only, a last part ", Today" (SA-1), for example "Calendar day 2026-12-15, Chest dot, Today" and "Calendar day 2026-12-15, Today" without workouts; the cell also has a ring around it, so the mark is not colour alone ([D-6](#d-6)) |
| | Empty month | a group with the accessibility label "Empty month" (SA-1), holding the message "No workouts this month" (Change proposal) and a button "Log workout" (Change proposal) next to it. The calendar's own "Log workout" button stays as well, so two buttons have this text and tests find this one inside the group |
| Calendar, wide layout (web, 1024 px or more) | Day panel | a group with the accessibility label "Day panel" (SA-1), next to the month. For a day with workouts it holds, per workout, the rows of ARCH-001 §3.2 "Workout (from the calendar)" (the time and the exercise names) and under each exercise its sets as "<reps> × <weight>", for example "5 × 105"; choosing a workout opens it as ARCH-001 §3.2 describes. For a day with no workout it holds only a button "Log workout" (Change proposal) and no other text. The calendar's own "Log workout" button stays as well, so two buttons have this text and tests find this one inside the group |
| | Selected day | the selected day's cell reports the selected state in the accessibility tree; no new text |
| Log workout | Controls | Unchanged ("Log workout", "Add exercise", "Search exercises", "Save workout", "Date and time", "Add set to <exercise name>") |
| | Set row | three columns in this order: previous performance, reps, weight. Unchanged labels: "Previous performance set <n>" on the previous-performance cell with the text "<reps> × <weight>", for example "5 × 105", and empty when there is no previous set; "<exercise name> set <n> reps"; "<exercise name> set <n> weight (kg)". The previous workout's date line and the line "First time logging this exercise" (Change proposal, [CP-001/US-5.AC-3](../../artifacts/fitness-tracker/CP-001.md#us-5-ac-3)) stay above the exercise's set rows, in the previous-performance column |
| | Column headings | "Previous", "Reps", "kg" (SA-1), visible text above the columns; they are hidden from the accessibility tree because every cell already has its full label, so tests don't find them |
| Exercise picker | Filter and rows | Unchanged ("<Muscle group> filter", "Details of <exercise name>") |
| Exercise details | Controls and lines | Unchanged |
| Create exercise | Form | Unchanged |
| PRs | Rows and filter | Unchanged (a row shows "<reps> × <weight>" and the score; "<Muscle group> filter") |
| Profile | Log out | the button "Log out" (Change proposal), moved here from the top of every signed-in screen |
| | Delete account | Unchanged ("Delete account", "Confirm your email", "Confirm deletion") |
| Any signed-in screen | Logged in | replaces ARCH-001 §3.2's "Logged in" row: "logged in" is the navigation bar's three entries shown ("Profile" is enough for a test), and "not logged in" is "Log in" shown with no entry of the navigation bar ([D-5](#d-5)) |
| Any screen that shows the wordmark | Wordmark | the accessibility label "Fiare" (Change proposal); the screens are those UXD-002 §4 names, so this Architecture lists the label, not the places |

Upper-case display text: where the theme draws a text in upper case (UXD-002), the text is drawn upper case and the accessibility tree keeps the words as this table gives them (for example "Log workout", not "LOG WORKOUT"). Tests find controls by those words (Q-7). Exception: exercise names in the day panel stay in mixed case, as ARCH-001 §3.2 gives them; the theme does not draw them in upper case (Q-8).

Words outside the screens: the app's name under the icon, the browser tab title and the store listing name are "Fiare" (Change proposal). The subject of the sign-up, new-code and reset emails is "Verify your new Fiare account" ([D-9](#d-9)).

## 4. Decisions

### <a id="d-1"></a>D-1: No change to the API, the data or the business rules
- **Decision:** The visual refresh is client-side only. ARCH-002.openapi.yaml declares no path; ARCH-001.openapi.yaml stays the contract. The wide layout's day panel and the empty-month message use data that listWorkouts and getWorkout already return.
- **Alternatives:** A new operation that returns a day's workouts in one call (one request instead of several, but a contract and data-model change, and the Brief says behaviour and API do not change); a "workout count" for the empty month on the server (the same, and unneeded: an empty list is an empty month).
- **Consequences:** No contract tests, backend or infrastructure tasks for the screens. The day panel makes one getWorkout call per workout of the selected day, at most a few per click ([AP-1](#ap-1)).

### <a id="d-2"></a>D-2: One theme, generated from the approved theme file, on foundation components
- **Decision:** `UXD-002-theme.yaml` (approved with the UX design) is the only source of colours, type sizes, spacing and corners. A script, `.github/scripts/generate-theme.py`, writes `app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui/theme/Theme.kt` (the object `AppTheme`, §3.1) and the Android colour resource the window background uses ([D-3](#d-3)). Screens read `AppTheme` through a composition local and write no colour, size or corner value of their own. The components stay the app's own foundation-based ones (`BasicText`, `Box`, `Row`); no new UI library is added.
- **Alternatives:** Material 3 (`MaterialTheme` and its components: more code for free, but a new dependency that grows the web download against [CP-002/NFR-4](CP-002.md#nfr-4), and its defaults would have to be overridden to match direction A); a hand-written theme file (can drift from the approved yaml, a mistake only a person would find).
- **Consequences:** A colour change is a change to the yaml and a regeneration; the pipeline fails when the committed `Theme.kt` differs from the generated one ([D-10](#d-10)). The generated file is excluded from ktlint like the generated resource accessors. Every theme value reaches the code unchanged, so the contrast that `check_ux.py` computes on the yaml ([CP-002/NFR-1](CP-002.md#nfr-1)) is the contrast on screen.

### <a id="d-3"></a>D-3: Dark only, no flash of a light colour
- **Decision:** The app never reads the device's light or dark setting ([CP-002/BR-2](CP-002.md#br-2)): `AppTheme` has one set of tokens. The places that show a colour before Compose draws take the theme's `background`: the Android window background (a colour resource written by the generator), the web page background and `color-scheme: dark` (in `index.html`, whose value the check of [D-10](#d-10) compares with the theme), and the iOS hosting view's background (set from `AppTheme` in the Kotlin entry point).
- **Alternatives:** A light and a dark token set that follows the device (the Brief's [Q-1](#q-1) answer rules it out); leaving the platform defaults (a white flash before the app draws, and a light scroll bar in a dark app).
- **Consequences:** The status and navigation bar icons of Android and iOS are set to light-on-dark. A browser or phone in light mode shows the app dark ([CP-002/US-1.AC-2](CP-002.md#us-1-ac-2)).

### <a id="d-4"></a>D-4: Layout mode from the window width, wide only on the web
- **Decision:** The signed-in shell reads the width it is given. `LayoutMode.Wide` applies when `allowWide` is true (only the web entry point sets it) and the width is at least 1024 dp, which on the web is 1024 CSS px ([CP-002/BR-4](CP-002.md#br-4)); in every other case it is `Phone`. The mode is recomputed when the window is resized, so 1023 px gives `Phone` and 1024 px gives `Wide`. In `Phone` the navigation bar is at the bottom; in `Wide` it is a rail on the left, and the Calendar screen shows the month and the day panel side by side, the panel scrolling when its workout is taller than the window ([CP-002/US-6.AC-5](CP-002.md#us-6-ac-5)).
- **Alternatives:** A width test on every platform (a wide tablet or a phone in landscape would switch layouts, which the Change proposal puts out of scope, [CP-002/US-6](CP-002.md#us-6)); a separate web screen set (two sets of screens to keep in step).
- **Consequences:** One shell, one navigation component with two placements, one calendar with an optional panel. The day panel selects today when the screen opens ([CP-002/US-6.AC-4](CP-002.md#us-6-ac-4)). The ui-level tests set the width in the test window; end-to-end tests set the browser window size.

### <a id="d-5"></a>D-5: Log out moves to Profile; the signed-in check changes
- **Decision:** "Log out" is a button on Profile only. The navigation bar is part of the signed-in shell, which is shown only while the session is signed in (ARCH-001 §3.1 "Session"), so it is also the new test for "logged in": a navigation entry is shown. The screens before login show no navigation bar ([CP-002/US-2.AC-5](CP-002.md#us-2-ac-5)). Tests that signed out through "Log out" on any screen first choose "Profile".
- **Alternatives:** Keep "Log out" in a corner of every screen (the Change proposal says it is not shown on Calendar or PRs, [CP-002/US-2.AC-4](CP-002.md#us-2-ac-4)); a separate label "Signed in" on the shell (a new word for nothing the user needs).
- **Consequences:** Existing UI and end-to-end tests that look for "Log out" as the sign of a logged-in user fail until the Test design's tasks change their check (Brief §9); §3.2 gives the new check.

### <a id="d-6"></a>D-6: The today mark is a ring plus a label
- **Decision:** Today's day cell gets a ring (a 2 dp outline in the theme's `focus` colour, a shape that other cells don't have) and the accessibility label suffix ", Today" ([CP-002/US-5.AC-1](CP-002.md#us-5-ac-1)). Today is computed from `LocalClock` and `LocalTimeZone` (`AppTime.kt`), so it is the date in the user's time zone and ui tests set it with the fixed clock.
- **Alternatives:** A filled cell in the accent colour (colour alone, and a filled cell hides the dots); a "T" in the cell (a new visible word).
- **Consequences:** The ring is not the cell's selected state: a selected cell shows a filled border of its own in the theme's `accent` colour, so a selected today shows both. The day cell's dots stay on the theme's `surface` colour, where the contrast of every muscle-group colour is computed ([D-7](#d-7)).

### <a id="d-7"></a>D-7: Muscle-group colours come from the theme
- **Decision:** The six dot colours are the theme's `categories`, in the order of [CP-001/BR-5](../../artifacts/fitness-tracker/CP-001.md#br-5). Each is checked by `check_ux.py` for 3:1 contrast against the `surface` colour and for being distinct from the other five ([CP-002/BR-1](CP-002.md#br-1), [CP-002/NFR-1](CP-002.md#nfr-1)). Day cells and legend entries draw their dots on `surface`. The 1 dp `#1C1B1F` outline and the Okabe-Ito hex values of ARCH-001 §7 end with the light theme (core's `#000000` has no contrast on dark); the dots keep the text in the cell's label and the legend, so they are still not colour alone.
- **Alternatives:** Keep the Okabe-Ito colours with a light outline (some colours would still fail 3:1 against dark, and the outline hides the shape of the small dot); two palettes (a light theme the Brief rules out).
- **Consequences:** The colours are the UX design's choice, the PM approves them with the theme, and a failing pair stops the UX design at its own gate, not at the code.

### <a id="d-8"></a>D-8: Previous performance in its own column, wrapping instead of clipping
- **Decision:** A set row has three columns, previous performance, reps and weight, with column weights, and the numbers in the theme's fixed-width figures. A cell that does not fit its column wraps to a second line; it is never clipped, ellipsised or scrolled sideways ([CP-002/US-4.AC-4](CP-002.md#us-4-ac-4)), at 360 dp and at the longest value ("5 × 1000" or longer, with the unit). Column headings are visible text hidden from accessibility, so no test locator changes.
- **Alternatives:** A horizontally scrolling row (the Change proposal says no sideways scrolling); shrinking the text to fit (below the theme's body size, which the contrast and size rules of the theme assume).
- **Consequences:** Rows can be two lines tall for a long value. The labels of ARCH-001 §3.2 for the three cells stay, so the existing log-workout tests keep finding their nodes.

### <a id="d-9"></a>D-9: The product name Fiare, and the subject of the account emails
- **Decision:** "Fiare" replaces "Fitness tracker" in: the Android launcher label (`android:label` in `AndroidManifest.xml`), the iOS display name (`CFBundleDisplayName` in `Info.plist`), the web tab title (`index.html`), the wordmark on the login screen, and the subject of the Cognito emails, set in the user pool in CDK (`userVerification.emailSubject`, [COMP-4](#comp-4)). The subject is "Verify your new Fiare account": Cognito's current subject, "Verify your new account", with only the name added, so nothing else about the email changes ([CP-002/US-9.AC-5](CP-002.md#us-9-ac-5)). Cognito uses one message template for sign-up, new-code and reset codes, so one subject covers the three. The Android package name and the iOS bundle id stay `io.github.tbgardner.fitness` ([CP-002/US-9.AC-7](CP-002.md#us-9-ac-7)); a check compares them with the recorded values ([D-10](#d-10)). The web tab icon is the app icon ([CP-002/US-9.AC-6](CP-002.md#us-9-ac-6)). Not changed: the privacy notice's text and page title (CP-002 section 7), and the names of the operators' alarm topics ("Fitness tracker `<env>` alarms" in `infra/lib/observability/`), which only the tech lead sees.
- **Alternatives:** A new subject wording (a message change the Change proposal does not ask for); renaming the package or bundle id (impossible once published); changing the email body (the Change proposal says the rest of the email stays).
- **Consequences:** The email subject is checked by a CDK assertion test on the user pool, because the dev stack sends no email (ARCH-001 §10). The sender stays Cognito's built-in one, with no name: [CP-002/US-9.AC-3](CP-002.md#us-9-ac-3) and [CP-002/US-9.AC-5](CP-002.md#us-9-ac-5) ask for the subject only, and the sender name comes with BRF-002 ([Q-1](#q-1)).

### <a id="d-10"></a>D-10: One check script, four pipeline checks
- **Decision:** `.github/scripts/check-visual-refresh.sh` runs on every pull request, in the existing build job ([COMP-11](#comp-11)):
  1. **colours** ([CP-002/NFR-3](CP-002.md#nfr-3), [CP-002/BR-3](CP-002.md#br-3)): fails when `Color(0x…)`, `Color.White`, `Color.Black` or another colour literal appears in `app/src/**` outside `ui/theme/`; today's count is 21 (13 December 2026);
  2. **theme** ([D-2](#d-2)): regenerates `Theme.kt` and the Android colour resource from the approved theme file and fails on any difference; checks that the web page background of [D-3](#d-3) equals the theme's `background`;
  3. **web size** ([CP-002/NFR-4](CP-002.md#nfr-4)): after `wasmJsBrowserDistribution`, fails when the distribution's total size exceeds 110% of the number in `.github/web-size-baseline.txt`, which the first task of the Plan records from the unchanged app, before any screen changes;
  4. **store ids** ([CP-002/US-9.AC-7](CP-002.md#us-9-ac-7)): fails when the Android `applicationId` or the iOS `PRODUCT_BUNDLE_IDENTIFIER` differs from the values recorded in `.github/store-ids.txt` (both `io.github.tbgardner.fitness` today).
- **Alternatives:** A ktlint rule or detekt (a new tool for one rule); a Gradle task per check (checks 3 and 4 need the build output and the iOS project file, which a shell step reads directly); a manual review only (the Brief wants 0 colour values as a pipeline check, [BRF-003/M-2](BRF-003.md#m-2)).
- **Consequences:** Pipeline changes are proven in the pipeline (conventions: Task execution): the step runs on the pull request that adds it, and the script has a test with a fixture that contains a colour literal, in the style of `.github/scripts/fixtures`.

### <a id="d-11"></a>D-11: Fonts bundled, assets as resources, store screenshots from the end-to-end runs
- **Decision:** The fonts the theme names (a condensed display face and a body face with fixed-width digits) are bundled as Compose resources, under a free licence, in the Latin subset the app needs; nothing is loaded from a third-party host, so no user data reaches one (CON/P-8). The wordmark is a vector drawable in Compose resources, drawn once and used on every platform. The app icon is an Android adaptive icon (`app/src/androidMain/res/`), an iOS app-icon set (`iosApp/iosApp/Assets.xcassets`) and a favicon in `app/src/wasmJsMain/resources/`, all from the one design the PM signed off ([CP-002/US-7.AC-2](CP-002.md#us-7-ac-2)). The store screenshots are the screenshot evidence that the Android and iOS end-to-end cases for Calendar, log workout (with previous performance) and PRs already save (Test design rule 12), named after their screen, on one device profile per store whose screenshot size the store accepts ([CP-002/US-10.AC-3](CP-002.md#us-10-ac-3)); a step in the e2e workflows copies those three files per platform into a pipeline output, and `check-visual-refresh.sh screenshots` checks their dimensions against the store rules recorded in the script's header. The store rules (sizes, formats) are confirmed by the PM against the live store pages when the listings are made (PLAN-001/TASK-57).
- **Alternatives:** A font loaded from a font service (a GDPR and availability cost); the wordmark as live text in the display font (no logo shape, and a missing font would change the logo); a separate screenshot job with its own device scripts (a second harness to keep).
- **Consequences:** The fonts count toward [CP-002/NFR-4](CP-002.md#nfr-4) and the theme must pick faces small enough to stay inside it. The icon and the wordmark are drawn by agents as several options on the design canvas first; the PM picks ([CP-002/US-7.AC-2](CP-002.md#us-7-ac-2), [CP-002/US-8.AC-3](CP-002.md#us-8-ac-3)). The screenshots can only be made once every screen is restyled, so the screenshots task is the last one (BRF-003 §9).

## 5. Data model

### 5.1 Entities
No stored entity is added or changed: CP-002's glossary terms are not data of the product. They are listed here so each has an owner.

| Entity | Fields | Notes |
|---|---|---|
| Theme | tokens of the theme file: colours, type, spacing, corners | A build-time file (`UXD-002-theme.yaml`), turned into `Theme.kt` by the generator ([D-2](#d-2)); never stored per user |
| Direction A, Navigation bar, Phone layout, Wide layout | — | Concepts of the client: [D-4](#d-4); nothing stored |
| Today, Empty month | — | Computed on the client from `LocalClock`, `LocalTimeZone` and the loaded month ([D-6](#d-6)); nothing stored |
| Wordmark | one vector drawable | A resource of the app ([D-11](#d-11)) |
| Workout, Set, Previous performance | unchanged | ARCH-001 §5.1; nothing added |

### 5.2 Storage design
No change: ARCH-001 §5.2 (one DynamoDB table `fitness-<env>`) is untouched.

### 5.3 Access patterns
No new read or write. The one new use of existing ones:

| ID | Need | Implementation | Used by |
|---|---|---|---|
| <a id="ap-1"></a>AP-1 | The workouts of the selected day, with their exercises and sets, for the wide layout's day panel and for the empty-month check | The month's summaries are already loaded by [ARCH-001/AP-1](../../artifacts/fitness-tracker/ARCH-001.md#ap-1) (listWorkouts); an empty list is an empty month; the panel then calls [ARCH-001/AP-2](../../artifacts/fitness-tracker/ARCH-001.md#ap-2) (getWorkout) once per workout of the selected day | listWorkouts, getWorkout (ARCH-001.openapi.yaml) |

## 6. API contract
No operation is added, changed or removed: ARCH-002.openapi.yaml declares no path, and ARCH-001.openapi.yaml (version 2.2.1) stays the contract of the product. The operations the screens use are listed in ARCH-001 §6. The table has no row because no operation belongs to this Architecture.

| Operation | Method and path | Main stories |
|---|---|---|
| None | — | — |

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-002/BR-1](CP-002.md#br-1) | [COMP-2](#comp-2)/[COMP-3](#comp-3) calendar dots and legend, with the colours of the theme's `categories` ([D-7](#d-7)); order from the shared `calendarDots()` of ARCH-001 §7 ([CP-001/BR-5](../../artifacts/fitness-tracker/CP-001.md#br-5)), unchanged | Client; the contrast and distinctness of the six colours by `check_ux.py` on the theme file, and ui tests for the dots' order |
| [CP-002/BR-2](CP-002.md#br-2) | [D-3](#d-3): one set of tokens, the device setting never read | Client; ui test with a light device setting (TC-1.2.1) |
| [CP-002/BR-3](CP-002.md#br-3) | [D-2](#d-2) and [D-10](#d-10) check 1 | Pipeline check on every pull request |
| [CP-002/BR-4](CP-002.md#br-4) | [D-4](#d-4): `LayoutMode` from `allowWide` and the width | Client, on the web only |
| [CP-001/BR-11](../../artifacts/fitness-tracker/CP-001.md#br-11) (`check_architecture.py` reads it as `CP-002/BR-11`: [CP-002/US-6.AC-5](CP-002.md#us-6-ac-5) cites it) | Unchanged: ARCH-001 §7 (40 exercises, 50 sets); the day panel scrolls for a workout of 40 exercises ([D-4](#d-4)) | Client and backend, as ARCH-001 §7 |
| [CP-002/BR-5](CP-002.md#br-5) | [D-9](#d-9): manifest, plist, `index.html`, wordmark, user pool subject; store ids unchanged | Resource and CDK assertion tests; the check of [D-10](#d-10); the store listing by the PM |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-002/NFR-1](CP-002.md#nfr-1) | The theme file is the source of every colour ([D-2](#d-2)); text pairs ≥ 4.5:1, controls, focus and the six dot colours ≥ 3:1 ([D-7](#d-7)) | `check_ux.py` on the theme file at the UX design's gate |
| [CP-002/NFR-2](CP-002.md#nfr-2) | Navigation entries and every control at least 48 dp (the theme's `touch_target_min`); entries report the selected state; the today mark has a shape and a label ([D-6](#d-6)); canvas accessibility is checked early ([ARCH-001/D-2](../../artifacts/fitness-tracker/ARCH-001.md#d-2)) | The automated accessibility scan in every UI test run, as in TST-001, and the manual screen-reader review before release |
| [CP-002/NFR-3](CP-002.md#nfr-3) | [D-10](#d-10) check 1 | Pipeline check: 0 colour values outside the theme (baseline 21) |
| [CP-002/NFR-4](CP-002.md#nfr-4) | No new UI library ([D-2](#d-2)); fonts subset to Latin ([D-11](#d-11)); images as vector drawables; the check of [D-10](#d-10) | Size of the web distribution at most 110% of `.github/web-size-baseline.txt`, on every pull request |

CP-001's NFRs keep their rows in ARCH-001 §8: [CP-001/NFR-6](../../artifacts/fitness-tracker/CP-001.md#nfr-6) (supported clients, read by `check_architecture.py` as `CP-002/NFR-6`) is kept because no platform or browser target changes ([D-4](#d-4): the wide layout adds none), and [CP-001/NFR-7](../../artifacts/fitness-tracker/CP-001.md#nfr-7) (read as `CP-002/NFR-7`) is kept and tightened by [CP-002/NFR-2](CP-002.md#nfr-2); this Architecture changes none of their thresholds. The API's p95 ([CP-001/NFR-1](../../artifacts/fitness-tracker/CP-001.md#nfr-1)) is unaffected: the day panel adds at most a few getWorkout calls per click.

## 9. Security
- No change to authentication, authorisation, secrets, roles or data stores.
- Fonts and images are served from the app's own CloudFront distribution; no third-party host is called ([D-11](#d-11)), so no user data leaves the EU (CON/P-8).
- The new `check-visual-refresh.sh` step reads only the repository and the build output; it uses no secret and no AWS role, so a pull request from a fork can run it (ARCH-001 §9).
- The emails' subject change touches [COMP-4](#comp-4), whose changes are reviewed by a human (CON/P-13); it changes no permission.

## 10. Environments and delivery
No new environment. The pull-request pipeline of ARCH-001 §10 gains one step, `check-visual-refresh.sh`, which runs after the build step that makes the web distribution. Store releases are unchanged ([D-10](#d-10) of ARCH-001): the icon, the name and the screenshots are made before the store launch (PLAN-001/TASK-63 waits for this Brief, BRF-003 §7).

| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and end-to-end tests, which also make the store screenshots ([D-11](#d-11)) | As ARCH-001 §10; the user pool's new email subject deploys with the stack |
| prod | Real users | As ARCH-001 §10 |
| Store testing, store production | Icon, name and screenshots reach the stores | As ARCH-001 §10 |

## 11. Cost estimate
| Service | Assumption | Estimate / month |
|---|---|---|
| S3 + CloudFront | The web distribution grows by at most 10% ([CP-002/NFR-4](CP-002.md#nfr-4)); fonts are a few hundred KB per first visit, cached | +$0.00–0.05, inside the ~$0.50 of ARCH-001 §11 |
| API Gateway, Lambda, DynamoDB | At most a few extra getWorkout calls per click on the web's wide layout; 100 users × 4 workouts/week | Under $0.05 |
| Cognito, CloudWatch, KMS | No change | $0 |
| **Total** | ARCH-001 §11: ≈ $3–4; this Architecture adds under $0.10 | **≈ $3–4**, within the $10 of [CP-001/NFR-4](../../artifacts/fitness-tracker/CP-001.md#nfr-4) |

## 12. Acceptance criteria covered outside the API
Every acceptance criterion of CP-002 is covered by a component below; none by an API operation ([D-1](#d-1)). Criteria that end in the PM's sign-off are met by a manual acceptance case; the components give what the PM signs off.

| Acceptance criteria | Covered by |
|---|---|
| [CP-002/US-1.AC-1](CP-002.md#us-1-ac-1), [CP-002/US-1.AC-2](CP-002.md#us-1-ac-2) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the generated `AppTheme` on every screen ([D-2](#d-2), [D-3](#d-3)); the PM's sign-off on the screenshot evidence |
| [CP-002/US-1.AC-3](CP-002.md#us-1-ac-3) | [COMP-2](#comp-2)/[COMP-3](#comp-3) calendar dots on `surface` with the theme's `categories` ([D-7](#d-7)); the 3:1 contrast by `check_ux.py` |
| [CP-002/US-1.AC-4](CP-002.md#us-1-ac-4) | [COMP-11](#comp-11): [D-10](#d-10) check 1 |
| [CP-002/US-2.AC-1](CP-002.md#us-2-ac-1), [CP-002/US-2.AC-2](CP-002.md#us-2-ac-2), [CP-002/US-2.AC-5](CP-002.md#us-2-ac-5), [CP-002/US-2.AC-7](CP-002.md#us-2-ac-7), [CP-002/US-2.AC-8](CP-002.md#us-2-ac-8) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the navigation bar in the signed-in shell, at the bottom in `Phone` ([D-4](#d-4), [D-5](#d-5)); left out in `Phone` while an exercise screen covers Log workout (UXD-002 §4) |
| [CP-002/US-2.AC-3](CP-002.md#us-2-ac-3), [CP-002/US-2.AC-4](CP-002.md#us-2-ac-4) | [COMP-2](#comp-2)/[COMP-3](#comp-3): "Log out" on Profile only ([D-5](#d-5)); the sign-out of ARCH-001 §3.1 (signOut) is unchanged |
| [CP-002/US-2.AC-6](CP-002.md#us-2-ac-6) | [COMP-3](#comp-3): the left rail in `Wide` ([D-4](#d-4)) |
| [CP-002/US-3.AC-1](CP-002.md#us-3-ac-1), [CP-002/US-3.AC-2](CP-002.md#us-3-ac-2) | [COMP-2](#comp-2)/[COMP-3](#comp-3): "Log workout" outside the calendar's scrolling area; it opens a new workout as before |
| [CP-002/US-4.AC-1](CP-002.md#us-4-ac-1), [CP-002/US-4.AC-2](CP-002.md#us-4-ac-2), [CP-002/US-4.AC-3](CP-002.md#us-4-ac-3), [CP-002/US-4.AC-4](CP-002.md#us-4-ac-4) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the three-column set row ([D-8](#d-8)); the values come from getPreviousPerformance ([ARCH-001/AP-4](../../artifacts/fitness-tracker/ARCH-001.md#ap-4)) as before |
| [CP-002/US-5.AC-1](CP-002.md#us-5-ac-1), [CP-002/US-5.AC-2](CP-002.md#us-5-ac-2) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the today mark from `LocalClock` and `LocalTimeZone` ([D-6](#d-6)) |
| [CP-002/US-5.AC-3](CP-002.md#us-5-ac-3), [CP-002/US-5.AC-4](CP-002.md#us-5-ac-4), [CP-002/US-5.AC-5](CP-002.md#us-5-ac-5) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the empty-month group when the month's loaded list is empty ([AP-1](#ap-1)); the rest of the screen stays |
| [CP-002/US-6.AC-1](CP-002.md#us-6-ac-1), [CP-002/US-6.AC-2](CP-002.md#us-6-ac-2), [CP-002/US-6.AC-3](CP-002.md#us-6-ac-3), [CP-002/US-6.AC-4](CP-002.md#us-6-ac-4), [CP-002/US-6.AC-5](CP-002.md#us-6-ac-5), [CP-002/US-6.AC-6](CP-002.md#us-6-ac-6) | [COMP-3](#comp-3): the `Wide` layout and the day panel ([D-4](#d-4), [AP-1](#ap-1)) |
| [CP-002/US-7.AC-1](CP-002.md#us-7-ac-1), [CP-002/US-7.AC-2](CP-002.md#us-7-ac-2) | [COMP-2](#comp-2): the Android adaptive icon and the iOS icon set ([D-11](#d-11)); the PM's sign-off on the design canvas and on internal-testing builds |
| [CP-002/US-8.AC-1](CP-002.md#us-8-ac-1), [CP-002/US-8.AC-2](CP-002.md#us-8-ac-2), [CP-002/US-8.AC-3](CP-002.md#us-8-ac-3) | [COMP-2](#comp-2)/[COMP-3](#comp-3): the wordmark drawable with the label "Fiare" ([D-11](#d-11)); the places are UXD-002's; the PM's sign-off |
| [CP-002/US-9.AC-1](CP-002.md#us-9-ac-1), [CP-002/US-9.AC-2](CP-002.md#us-9-ac-2), [CP-002/US-9.AC-6](CP-002.md#us-9-ac-6) | [COMP-2](#comp-2)/[COMP-3](#comp-3): manifest label, tab title and favicon ([D-9](#d-9)) |
| [CP-002/US-9.AC-3](CP-002.md#us-9-ac-3), [CP-002/US-9.AC-5](CP-002.md#us-9-ac-5) | [COMP-4](#comp-4): the email subject ([D-9](#d-9)); no sender name ([Q-1](#q-1)) |
| [CP-002/US-9.AC-4](CP-002.md#us-9-ac-4) | The PM, with the store listings (PLAN-001/TASK-57): the listing name is "Fiare" |
| [CP-002/US-9.AC-7](CP-002.md#us-9-ac-7) | [COMP-11](#comp-11): [D-10](#d-10) check 4 |
| [CP-002/US-10.AC-1](CP-002.md#us-10-ac-1), [CP-002/US-10.AC-2](CP-002.md#us-10-ac-2), [CP-002/US-10.AC-3](CP-002.md#us-10-ac-3) | [COMP-11](#comp-11): the screenshot collection and size check ([D-11](#d-11)); the PM's sign-off |
| [CP-001/US-8.AC-4](../../artifacts/fitness-tracker/CP-001.md#us-8-ac-4) (`check_architecture.py` reads it as `CP-002/US-8.AC-4`: [CP-002/US-6.AC-2](CP-002.md#us-6-ac-2) cites it; CP-002's US-8 has only three criteria) | ARCH-001 §12, unchanged; the day panel's rows open a workout to view or edit ([D-4](#d-4)) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| UXD-002 is not approved yet and may name screens or places for the wordmark differently | §3.2 and the tests use another word than the screens | Rule 7b: screen names and §3.2 are aligned before either is approved; the wordmark's label is the same wherever it is placed (§3.2) |
| Compose for Web is canvas-drawn ([ARCH-001/D-2](../../artifacts/fitness-tracker/ARCH-001.md#d-2)): the navigation rail, the day panel and the new groups can lose accessibility semantics | NFR-2 fails, or tests can't find the groups | Accessibility labels and selected states are in §3.2; the scan and screen-reader review run early (BRF-003 §9) |
| Two "Log workout" buttons on the calendar of an empty month, and on the wide layout's empty day | A test finds the wrong one, or a screen reader announces the button twice | The groups "Empty month" and "Day panel" scope them (§3.2); the Test design's tasks use them |
| The font files and the larger widget set grow the web download | [CP-002/NFR-4](CP-002.md#nfr-4) breached | Latin subset, a baseline recorded first, a check on every pull request ([D-10](#d-10)) |
| A single Cognito message template for sign-up, new-code and reset emails is assumed, from Cognito's documentation (not verified against the dev pool, which sends no email) | The reset email keeps the old subject | The CDK assertion test checks the template; if a second template exists, the task raises an open question |
| The e2e screenshots on the available simulator and emulator may not have a size the stores accept | The store listings can't use them | The size check of [D-11](#d-11) runs on every e2e run; the Plan's screenshot task may change the device profile |
| Existing UI and e2e tests rely on "Log out" on every signed-in screen, on today's login heading text "Fitness tracker" (`AppStartTest`) and on exact day-cell labels | They fail for a reason unrelated to the look | The Test design's tasks update the cases before the screens change; the day cell's ", Today" suffix is last, so prefix matches survive (§3.2) |
| The name "Fiare" may clash with an app or trademark | The store rejects the listing | A PM check before the listings (CP-002 section 7) |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | [CP-002/US-9.AC-3](CP-002.md#us-9-ac-3) asks for "Liftbook" in the email's sender name and subject. The emails come from Cognito's built-in email ([COMP-9](#comp-9)), whose sender is a fixed address (`no-reply@verificationemail.com`) with no name that can be set; a sender name needs Amazon SES with a verified sender address ([ARCH-001/Q-1](../../artifacts/fitness-tracker/ARCH-001.md#q-1): no domain exists). Options: (1) keep the built-in email and change the Change proposal: a new CP-002 version drops "sender name" from US-9.AC-3, leaving the subject (this Architecture's [D-9](#d-9)); (2) move to Amazon SES with a verified sender address and the name "Liftbook": the PM or tech lead creates and verifies the SES identity and asks AWS for production access (a platform setting and an account task; the sandbox only mails verified addresses), and [COMP-9](#comp-9), [COMP-4](#comp-4), ARCH-001 §11 and the delivery runbook change. Recommendation: (1), because the sender name is invisible to most mail apps next to a fixed `no-reply` address, and SES needs the domain the product doesn't have; revisit with the move to SES that ARCH-001 §13 already names. | Architecture agent | [CP-002/US-9.AC-3](CP-002.md#us-9-ac-3), [D-9](#d-9), [COMP-9](#comp-9), [COMP-4](#comp-4) | answered | Option 1. CP-002 v2 drops the sender name from US-9.AC-3 and AC-5 (subject only); the sender name comes with BRF-002. Move the Architecture's parent to CP-002 v2. (Tiberiu (PM), 2026-12-15) |
| <a id="q-2"></a>Q-2 | The signed-in check for tests, now that "Log out" leaves most screens (BRF-003 §9): what shows that a user is logged in? | Architecture agent | [D-5](#d-5), §3.2 | answered | Decided by the agent (to confirm): the navigation bar's entries are shown, and "Log in" is shown with no entry for "not logged in". Options: a new label on the shell; keep "Log out" visible on Profile only and open Profile first. Why: the bar is already in the Change proposal's words and exists exactly while the session is signed in, so no new text is needed. |
| <a id="q-3"></a>Q-3 | Where does the wide layout apply: on the web only, or on every platform at 1024 dp or more? | Architecture agent | [D-4](#d-4), [CP-002/BR-4](CP-002.md#br-4) | answered | Decided by the agent (to confirm): the web only, by a flag the web entry point sets. Options: any platform (a tablet or a landscape phone would switch layouts). Why: CP-002 defines the wide layout for the web and puts tablets and landscape out of scope. |
| <a id="q-4"></a>Q-4 | How does the theme file reach the code so that screens write no colour? | Architecture agent | [D-2](#d-2), [CP-002/BR-3](CP-002.md#br-3) | answered | Decided by the agent (to confirm): a generator script writes the Kotlin theme from the approved yaml, and the pipeline fails on a difference; foundation components, no Material 3. Options: Material 3 with overridden defaults; a hand-written theme. Why: no drift from the approved theme and no new dependency against the web size limit. |
| <a id="q-5"></a>Q-5 | Which words does this Architecture add that CP-002 doesn't give? | Architecture agent | §3.2 | answered | SA-1: "Navigation bar", "Empty month" and "Day panel" (accessibility labels of groups), ", Today" (the last part of today's day-cell label), and the column headings "Previous", "Reps", "kg" (hidden from accessibility), all in the style of ARCH-001 §3.2 and the Change proposal's glossary terms. Listed for the tech lead to confirm; the next UX design or Architecture version may reword them. |
| <a id="q-6"></a>Q-6 | The subject of the account emails: which words? | Architecture agent | [D-9](#d-9), [CP-002/US-9.AC-3](CP-002.md#us-9-ac-3), [CP-002/US-9.AC-5](CP-002.md#us-9-ac-5) | answered | Decided by the agent (to confirm): "Verify your new Liftbook account", the current subject with only the name added. Options: "Your Liftbook verification code"; "Liftbook: verify your new account". Why: [CP-002/US-9.AC-5](CP-002.md#us-9-ac-5) says only the name changes. |
| <a id="q-7"></a>Q-7 | Does text drawn in upper case change the words a test finds? (raised by TASK-21 as Q-TASK-21-2) | Coding agent | §3.2 | answered | Option (a): display text is drawn upper case and the accessibility tree keeps the original words. §3.2 states the rule. (Human answer, 2026-12-16) |
| <a id="q-8"></a>Q-8 | Are exercise names in the day panel drawn in upper case like other display text? (raised by TASK-25 as Q-TASK-25-2) | Coding agent | §3.2 | answered | Option (a): they stay in mixed case. No code change. §3.2 notes the exception. (Human answer, 2026-12-17) |
| <a id="q-9"></a>Q-9 | On a wide-layout day with no workout, does the calendar's top "Log workout" stay next to the day panel's button? (raised by TASK-25 as Q-TASK-25-1) | Coding agent | §3.2 | answered | Option (a): it stays; two buttons have this text and tests find the panel's inside the "Day panel" group. §3.2 states it. (Human answer, 2026-12-17) |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] Data files approved by their owner (e.g. PM for product content): none in this Architecture
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-15 | AI (architecture agent) | Initial draft from CP-002 v1, as a delta on ARCH-001 v23; [Q-1](#q-1) (the email sender name) open |
| 2 | 2026-12-16 | Claude (by hand), for the tech lead and the PM | FLC-038: parent CP-002 v3; §8 row of US-2.AC-1, AC-2, AC-5, AC-7 gains US-2.AC-8 (bar left out in `Phone` while an exercise screen covers Log workout). No decision changes |
| 3 | 2026-12-16 | Claude (architecture agent, sdlc/run revise), for the tech lead | TASK-21's Q-TASK-21-2, answer option (a): §3.2 gains the rule that upper-case display text keeps the original words in the accessibility tree; §14 gains Q-7. Components, decisions, API and data did not change. v2 was approved on 2026-12-16 by Tiberiu Gradinariu, through FLC-038 |
| 4 | 2026-12-17 | Claude (architecture agent, sdlc/run revise), for the tech lead | TASK-25's Q-TASK-25-2, answer option (a): §3.2 notes that exercise names in the day panel stay in mixed case; §14 gains Q-8. Components, decisions, API and data did not change. v3 was approved on 2026-12-16 by Tiberiu Gradinariu (tech lead) |
| 5 | 2026-12-17 | Claude (architecture agent, sdlc/run revise), for the tech lead | TASK-25's Q-TASK-25-1, answer option (a): §3.2's Day panel row says the calendar's own "Log workout" stays on a day with no workout; §14 gains Q-9. Components, decisions, API and data did not change. v4 was approved on 2026-12-17 by Tiberiu Gradinariu |
| 6 | 2026-12-21 | Claude (project thread), for the tech lead | FLC-058: parent CP-002 v4; the product name is Fiare in §1, COMP-2, §3.2, [D-9](#d-9) (the email subject is "Verify your new Fiare account") and §14; the wordmark drawable is regenerated with "Fi" and "are" ([D-11](#d-11)). Package name and bundle id unchanged. v5 was approved on 2026-12-17 by Tiberiu Gradinariu |
