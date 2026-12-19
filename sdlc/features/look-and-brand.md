---
type: feature_spec
feature: look-and-brand
title: "Look, navigation and brand"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-002]
---

# Look, navigation and brand — Feature Spec

## 1. Purpose
Every screen takes one dark theme (direction A, "Iron"), signed-in screens share a navigation bar with Log out on Profile, and the product is named Liftbook, with its app icon, wordmark and store screenshots.

## 2. Stories and acceptance criteria

### Every screen in direction A's look (CP-002/US-1)
As a lifter, I want every screen to look like one product, so that the app feels finished on my phone and in the browser.

- **CP-002/US-1.AC-1**: Given the app on Android, on iOS and on the web, and the screens sign-up, login, verify your email, password reset, Calendar, log workout, exercise picker, exercise details, create exercise, PRs and Profile, when the PM opens each screen, then it shows the theme's dark background, lime accent, condensed headings and fixed-width numbers, and the PM signs off that each screen matches the approved direction-A mockups ([BRF-003/M-1](../artifacts/visual-refresh/BRF-003.md#m-1)).
- **CP-002/US-1.AC-2**: Given a phone or a browser set to a light appearance, when the user opens any screen, then the screen is shown in the dark theme ([CP-002/BR-2](../artifacts/visual-refresh/CP-002.md#br-2)).
- **CP-002/US-1.AC-3**: Given a day on which the user trained chest, back, legs, shoulders, arms and core, when the Calendar shows that month, then the day shows six dots in the order chest, back, legs, shoulders, arms, core, no two of the six colours are the same, and each dot's colour differs from the day cell's background by a contrast of at least 3:1 ([CP-002/BR-1](../artifacts/visual-refresh/CP-002.md#br-1), [CP-002/NFR-1](../artifacts/visual-refresh/CP-002.md#nfr-1)).
- **CP-002/US-1.AC-4**: Given the source of the app's screens, when the pipeline check for colour values runs, then it finds 0 colour values written in screen code outside the theme (baseline 21 on 13 December 2026, [CP-002/BR-3](../artifacts/visual-refresh/CP-002.md#br-3), [CP-002/NFR-3](../artifacts/visual-refresh/CP-002.md#nfr-3)).

### Move between screens from a bottom bar, log out from Profile (CP-002/US-2)
As a lifter on a phone, I want to reach Calendar, PRs and Profile from a bar at the bottom, so that I can switch screens with my thumb and "Log out" is not in the way.

- **CP-002/US-2.AC-1**: Given a logged-in user on a phone (Android or iOS) on Calendar, PRs or Profile, when the screen is shown, then the navigation bar is at the bottom of the screen with the entries "Calendar", "PRs" and "Profile", and the entry of the current screen is marked.
- **CP-002/US-2.AC-2**: Given a logged-in user on a phone, on Calendar, when they choose "PRs" in the navigation bar, then the PR dashboard of [CP-001/US-9](../artifacts/fitness-tracker/CP-001.md#us-9) is shown and "PRs" is the marked entry.
- **CP-002/US-2.AC-3**: Given a logged-in user on Profile, when they choose "Log out", then the session ends and any screen with user data requires logging in again, as in [CP-001/US-2.AC-3](../artifacts/fitness-tracker/CP-001.md#us-2-ac-3).
- **CP-002/US-2.AC-4**: Given a logged-in user on Calendar or PRs, when the screen is shown, then no "Log out" control is shown on it.
- **CP-002/US-2.AC-5**: Given a visitor who is not logged in, on sign-up, login, "Verify your email" or password reset, when the screen is shown, then the navigation bar is not shown.
- **CP-002/US-2.AC-6**: Given a logged-in user in a browser window at least 1024 px wide ([CP-002/BR-4](../artifacts/visual-refresh/CP-002.md#br-4)), on Calendar, PRs or Profile, when the screen is shown, then a navigation bar with the entries "Calendar", "PRs" and "Profile" is shown on the left side of the screen, not at the bottom, and the entry of the current screen is marked.
- **CP-002/US-2.AC-7**: Given a logged-in user in a browser window 400 px wide, on Calendar, PRs or Profile, when the screen is shown, then the navigation bar is at the bottom of the screen, as on a phone ([CP-002/US-2.AC-1](../artifacts/visual-refresh/CP-002.md#us-2-ac-1)).
- **CP-002/US-2.AC-8**: Given a logged-in user on a phone (Android or iOS, or a browser window below 1024 px) logging a workout, when the exercise picker, an exercise's details or "Create exercise" is shown, then the navigation bar is not shown; it is shown again when the user returns to the workout. The wide layout keeps its rail on these screens (UXD-002 §3: "use the rail and keep their phone column").

### An app icon on the home screen (CP-002/US-7)
As a lifter, I want the app to have its own icon in direction A's look, so that I can find it on my home screen.

- **CP-002/US-7.AC-1**: Given the app installed from an internal-testing build on an Android phone and on an iPhone, when the user looks at the home screen, then the app shows the app icon the PM approved, in direction A's look, and not the icon of the framework or the platform.
- **CP-002/US-7.AC-2**: Given several icon options on the design canvas, drawn by agents, when the PM reviews them and the installed internal-testing builds, then the PM signs off one icon on Android and on iOS ([BRF-003/M-5](../artifacts/visual-refresh/BRF-003.md#m-5)).

### The Liftbook logo in the app (CP-002/US-8)
As a lifter, I want to see the product's logo in the app, so that it has an identity.

- **CP-002/US-8.AC-1**: Given the approved UX design, which names the places where the logo appears, when the user opens a screen the UX design names, then the Liftbook wordmark is shown there, in direction A's look.
- **CP-002/US-8.AC-2**: Given a screen that shows the wordmark, when a screen reader reads the screen, then the wordmark has the text alternative "Liftbook".
- **CP-002/US-8.AC-3**: Given several logo options on the design canvas, when the PM reviews them, then the PM signs off one logo ([BRF-003/M-5](../artifacts/visual-refresh/BRF-003.md#m-5)).

### The product is called Liftbook (CP-002/US-9)
As a lifter, I want to see the name Liftbook wherever the product's name shows, so that I recognise it.

- **CP-002/US-9.AC-1**: Given the app installed on an Android phone and on an iPhone, when the user looks at the name under the app icon, then it reads "Liftbook" ([CP-002/BR-5](../artifacts/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-2**: Given the web app open in a browser, when the user looks at the browser tab, then its title is "Liftbook" ([CP-002/BR-5](../artifacts/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-3**: Given a user who signs up, or asks for a new code or a password reset code, when the account email arrives, then the product's name in the email's subject is "Liftbook", and the text "Fitness tracker" does not appear in the subject ([CP-002/BR-5](../artifacts/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-5**: Given a user who signs up, or asks for a new code or a password reset code, when the account email arrives, then only the product name in the subject has changed; the sender and the rest of the email are as in CP-001.
- **CP-002/US-9.AC-6**: Given the web app open in a browser, when the user looks at the icon in the browser tab, then it is the app icon of [CP-002/US-7](../artifacts/visual-refresh/CP-002.md#us-7).
- **CP-002/US-9.AC-7**: Given the published Android app and iOS app, when the Android package name and the iOS bundle id are compared with their values before this Brief, then they are unchanged.
- **CP-002/US-9.AC-4**: Given the store listing texts of Google Play and the App Store (PLAN-001/TASK-57), when the PM reads the app's name in each, then it is "Liftbook" ([CP-002/BR-5](../artifacts/visual-refresh/CP-002.md#br-5)).

### Store screenshots of the restyled screens (CP-002/US-10)
As the PM, I want store screenshots of the restyled screens, so that I can create the Google Play and App Store listings.

- **CP-002/US-10.AC-1**: Given every screen is restyled, when the screenshots are made, then the PM has screenshots of restyled screens for the Google Play listing and for the App Store listing, taken from the screenshot evidence of the end-to-end runs (BRF-003 §9).
- **CP-002/US-10.AC-3**: Given the Android and iOS end-to-end runs, when the screenshots are made, then there are three screenshots per store: Calendar, log workout (with previous performance) and PRs, in the sizes Google Play and the App Store require for one phone size each; the web app has none, as it is not in the stores.
- **CP-002/US-10.AC-2**: Given the screenshots for both stores, when the PM reviews them, then the PM signs off that they show the restyled screens and are good enough to publish ([BRF-003/M-5](../artifacts/visual-refresh/BRF-003.md#m-5)).

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-002/BR-1** | The muscle-group colours keep [CP-001/BR-5](../artifacts/fitness-tracker/CP-001.md#br-5)'s order (chest, back, legs, shoulders, arms, core), one distinct colour each, and stay distinct from each other and from the dark background. | CP-002/US-1 |
| **CP-002/BR-2** | The app is dark only: there is no light theme and the device's light or dark setting is ignored. | CP-002/US-1 |
| **CP-002/BR-3** | Every colour of every screen comes from the theme; screen code writes no colour value of its own. | CP-002/US-1 |
| **CP-002/BR-4** | The wide layout is used in the web app when the window is at least 1024 px wide; narrower windows use the phone layout. | CP-002/US-2, CP-002/US-6 |
| **CP-002/BR-5** | The product's name is "Liftbook", written like that everywhere the name shows. | CP-002/US-9 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-002/NFR-1** | The theme meets the accessibility baseline in the dark theme, the only one (accessibility) | Text contrast ≥ 4.5:1; controls, focus marks and meaningful graphics (muscle-group dots) ≥ 3:1 (WCAG 2.1) | Contrast computed by `check_ux.py` on the theme file |
| **CP-002/NFR-2** | The restyled screens keep [CP-001/NFR-7](../artifacts/fitness-tracker/CP-001.md#nfr-7): WCAG 2.1 AA on the web, touch targets ≥ 48 dp, calendar dots distinguishable without colour (accessibility) | 0 violations found by the automated accessibility scan ([BRF-003/M-4](../artifacts/visual-refresh/BRF-003.md#m-4)); every navigation bar entry ≥ 48 dp | Automated accessibility scan in every UI test run, as in TST-001, plus the manual screen-reader review before release |
| **CP-002/NFR-3** | No colour value is written in screen code outside the theme *(inferred)* (maintainability) | 0 colour values (baseline 21, `Color(0x…)`, `Color.White` and `Color.Black` in app/src/commonMain on 13 December 2026) | Check in the pipeline ([BRF-003/M-2](../artifacts/visual-refresh/BRF-003.md#m-2)) |
| **CP-002/NFR-4** | The web app's download size after the restyle (performance) | At most 110% of its size before this Brief | Size of the web build measured before and after |

## 5. Out of scope
- A light theme, or following the device's light or dark setting.
- Store listing artwork other than screenshots, such as Google Play's feature graphic.
- Landscape orientation on phones and tablet layouts, other than the wide and phone layouts.
- Changing the privacy notice's text.

## 6. Interfaces
- Theme: [UXD-002-theme.yaml](../artifacts/visual-refresh/UXD-002-theme.yaml), generated into the app ([ARCH-002 D-2](../artifacts/visual-refresh/ARCH-002.md#d-2), [D-3](../artifacts/visual-refresh/ARCH-002.md#d-3)).
- Screens and navigation: [UXD-002](../artifacts/visual-refresh/UXD-002.md) §3 and §4; Log out on Profile: [ARCH-002 D-5](../artifacts/visual-refresh/ARCH-002.md#d-5).
- Name and account email subject: [ARCH-002 D-9](../artifacts/visual-refresh/ARCH-002.md#d-9); icon, fonts and store screenshots: [D-11](../artifacts/visual-refresh/ARCH-002.md#d-11).

## 7. Tests
- TST-002: TC-1.1.1, TC-1.2.1, TC-1.3.1, TC-1.3.2, TC-1.4.1, TC-1.4.2, TC-2.1.1, TC-2.1.2, TC-2.2.1, TC-2.3.1, TC-2.4.1, TC-2.5.1, TC-2.6.1, TC-2.6.2, TC-2.6.3, TC-2.7.1, TC-2.7.2, TC-2.8.1, TC-2.8.2, TC-7.1.1, TC-7.2.1, TC-8.1.1, TC-8.2.1, TC-8.3.1, TC-9.1.1, TC-9.2.1, TC-9.3.1, TC-9.3.2, TC-9.3.3, TC-9.4.1, TC-9.5.1, TC-9.5.2, TC-9.5.3, TC-9.6.1, TC-9.7.1, TC-10.1.1, TC-10.2.1, TC-10.3.1, TC-10.3.2

## 8. Change log
- 2026-12-19 CP-002 (BRF-003): dark theme, navigation bar, Liftbook name, app icon, wordmark, store screenshots.
