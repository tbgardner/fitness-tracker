---
type: feature_spec
feature: look-and-brand
title: "Look, navigation and brand"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-002, CP-003, CP-007]
---

# Look, navigation and brand — Feature Spec

## 1. Purpose
Every screen takes the product's dark theme (direction A, "Iron"), the signed-in screens share a navigation bar with Log out on Profile, and the product is named Fiare, with its app icon, wordmark and store screenshots. A public home page at `fiare.app`, the same page as `/about`, says what Fiare does and leads to the login screen.

## 2. Stories and acceptance criteria

### Every screen in direction A's look (CP-002/US-1)
As a lifter, I want every screen to look like one product, so that the app feels finished on my phone and in the browser.

- **CP-002/US-1.AC-1**: Given the app on Android, on iOS and on the web, and the screens sign-up, login, verify your email, password reset, Calendar, log workout, exercise picker, exercise details, create exercise, PRs and Profile, when the PM opens each screen, then it shows the theme's dark background, lime accent, condensed headings and fixed-width numbers, and the PM signs off that each screen matches the approved direction-A mockups ([BRF-003/M-1](../../archive/visual-refresh/BRF-003.md#m-1)).
- **CP-002/US-1.AC-2**: Given a phone or a browser set to a light appearance, when the user opens any screen, then the screen is shown in the dark theme ([CP-002/BR-2](../../archive/visual-refresh/CP-002.md#br-2)).
- **CP-002/US-1.AC-3**: Given a day on which the user trained chest, back, legs, shoulders, arms and core, when the Calendar shows that month, then the day shows six dots in the order chest, back, legs, shoulders, arms, core, no two of the six colours are the same, and each dot's colour differs from the day cell's background by a contrast of at least 3:1 ([CP-002/BR-1](../../archive/visual-refresh/CP-002.md#br-1), [CP-002/NFR-1](../../archive/visual-refresh/CP-002.md#nfr-1)).
- **CP-002/US-1.AC-4**: Given the source of the app's screens, when the pipeline check for colour values runs, then it finds 0 colour values written in screen code outside the theme (baseline 21 on 13 December 2026, [CP-002/BR-3](../../archive/visual-refresh/CP-002.md#br-3), [CP-002/NFR-3](../../archive/visual-refresh/CP-002.md#nfr-3)).

### Move between screens from a bottom bar, log out from Profile (CP-002/US-2)
As a lifter on a phone, I want to reach Calendar, PRs and Profile from a bar at the bottom, so that I can switch screens with my thumb and "Log out" is not in the way.

- **CP-002/US-2.AC-1**: Given a logged-in user on a phone (Android or iOS) on Calendar, PRs or Profile, when the screen is shown, then the navigation bar is at the bottom of the screen with the entries "Calendar", "PRs" and "Profile", and the entry of the current screen is marked.
- **CP-002/US-2.AC-2**: Given a logged-in user on a phone, on Calendar, when they choose "PRs" in the navigation bar, then the PR dashboard of [CP-001/US-9](../../archive/fitness-tracker/CP-001.md#us-9) is shown and "PRs" is the marked entry.
- **CP-002/US-2.AC-3**: Given a logged-in user on Profile, when they choose "Log out", then the session ends and any screen with user data requires logging in again, as in [CP-001/US-2.AC-3](../../archive/fitness-tracker/CP-001.md#us-2-ac-3).
- **CP-002/US-2.AC-4**: Given a logged-in user on Calendar or PRs, when the screen is shown, then no "Log out" control is shown on it.
- **CP-002/US-2.AC-5**: Given a visitor who is not logged in, on sign-up, login, "Verify your email" or password reset, when the screen is shown, then the navigation bar is not shown.
- **CP-002/US-2.AC-6**: Given a logged-in user in a browser window at least 1024 px wide ([CP-002/BR-4](../../archive/visual-refresh/CP-002.md#br-4)), on Calendar, PRs or Profile, when the screen is shown, then a navigation bar with the entries "Calendar", "PRs" and "Profile" is shown on the left side of the screen, not at the bottom, and the entry of the current screen is marked.
- **CP-002/US-2.AC-7**: Given a logged-in user in a browser window 400 px wide, on Calendar, PRs or Profile, when the screen is shown, then the navigation bar is at the bottom of the screen, as on a phone ([CP-002/US-2.AC-1](../../archive/visual-refresh/CP-002.md#us-2-ac-1)).
- **CP-002/US-2.AC-8**: Given a logged-in user on a phone (Android or iOS, or a browser window below 1024 px) logging a workout, when the exercise picker, an exercise's details or "Create exercise" is shown, then the navigation bar is not shown; it is shown again when the user returns to the workout. The wide layout keeps its rail on these screens (UXD-002 §3: "use the rail and keep their phone column").

### An app icon on the home screen (CP-002/US-7)
As a lifter, I want the app to have its own icon in direction A's look, so that I can find it on my home screen.

- **CP-002/US-7.AC-1**: Given the app installed from an internal-testing build on an Android phone and on an iPhone, when the user looks at the home screen, then the app shows the app icon the PM approved, in direction A's look, and not the icon of the framework or the platform.
- **CP-002/US-7.AC-2**: Given several icon options on the design canvas, drawn by agents, when the PM reviews them and the installed internal-testing builds, then the PM signs off one icon on Android and on iOS ([BRF-003/M-5](../../archive/visual-refresh/BRF-003.md#m-5)).

### The Fiare logo in the app (CP-002/US-8)
As a lifter, I want to see the product's logo in the app, so that it has an identity.

- **CP-002/US-8.AC-1**: Given the approved UX design, which names the places where the logo appears, when the user opens a screen the UX design names, then the Fiare wordmark is shown there, in direction A's look.
- **CP-002/US-8.AC-2**: Given a screen that shows the wordmark, when a screen reader reads the screen, then the wordmark has the text alternative "Fiare".
- **CP-002/US-8.AC-3**: Given several logo options on the design canvas, when the PM reviews them, then the PM signs off one logo ([BRF-003/M-5](../../archive/visual-refresh/BRF-003.md#m-5)).

### The product is called Fiare (CP-002/US-9)
As a lifter, I want to see the name Fiare wherever the product's name shows, so that I recognise it.

- **CP-002/US-9.AC-1**: Given the app installed on an Android phone and on an iPhone, when the user looks at the name under the app icon, then it reads "Fiare" ([CP-002/BR-5](../../archive/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-2**: Given the web app open in a browser, when the user looks at the browser tab, then its title is "Fiare" ([CP-002/BR-5](../../archive/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-3**: Given a user who signs up, or asks for a new code or a password reset code, when the account email arrives, then the product's name in the email's subject is "Fiare", and the text "Fitness tracker" does not appear in the subject ([CP-002/BR-5](../../archive/visual-refresh/CP-002.md#br-5)).
- **CP-002/US-9.AC-6**: Given the web app open in a browser, when the user looks at the icon in the browser tab, then it is the app icon of [CP-002/US-7](../../archive/visual-refresh/CP-002.md#us-7).
- **CP-002/US-9.AC-7**: Given the published Android app and iOS app, when the Android package name and the iOS bundle id are compared with their values before this Brief, then they are unchanged.
- **CP-002/US-9.AC-4**: Given the store listing texts of Google Play and the App Store (PLAN-001/TASK-57), when the PM reads the app's name in each, then it is "Fiare" ([CP-002/BR-5](../../archive/visual-refresh/CP-002.md#br-5)).

### Store screenshots of the restyled screens (CP-002/US-10)
As the PM, I want store screenshots of the restyled screens, so that I can create the Google Play and App Store listings.

- **CP-002/US-10.AC-1**: Given every screen is restyled, when the screenshots are made, then the PM has screenshots of restyled screens for the Google Play listing and for the App Store listing, taken from the screenshot evidence of the end-to-end runs (BRF-003 §9).
- **CP-002/US-10.AC-3**: Given the Android and iOS end-to-end runs, when the screenshots are made, then there are three screenshots per store: Calendar, log workout (with previous performance) and PRs, in the sizes Google Play and the App Store require for one phone size each; the web app has none, as it is not in the stores.
- **CP-002/US-10.AC-2**: Given the screenshots for both stores, when the PM reviews them, then the PM signs off that they show the restyled screens and are good enough to publish ([BRF-003/M-5](../../archive/visual-refresh/BRF-003.md#m-5)).

### The home page says what Fiare does (CP-007/US-1)
As a visitor, I want to see at fiare.app what Fiare does, so that I can decide whether to sign up without creating an account first.

- **CP-007/US-1.AC-2**: Given the home page, when a visitor reads it, then it names Fiare, says that it is a workout log for people who lift weights, and says that a user can log workouts, compare with the last time, see their training days and follow their records; it links the privacy notice (`https://fiare.app/privacy`) and the contact address (`contact@fiare.app`).
- **CP-007/US-1.AC-3**: Given the home page, when a visitor looks at it, then it shows three app pictures: logging a workout, the calendar and the records; each has a text alternative that says what it shows, and shows only made-up workouts and no email address.
- **CP-007/US-1.AC-4**: Given a browser with JavaScript turned off, with or without a remembered login, when a visitor opens `https://fiare.app`, then the home page is shown with all its text, app pictures and links.
- **CP-007/US-1.AC-5**: Given the home page, when a visitor reads it, then it does not mention the App Store, Google Play or apps to install.
- **CP-007/US-1.AC-6**: Given a browser window 360 px wide, and one 1280 px wide, when a visitor opens the home page, then all of it can be read without scrolling sideways.

### One button from the home page to the login (CP-007/US-2)
As a visitor, I want one button on the home page that takes me to the login screen, so that I don't have to choose before I start.

- **CP-007/US-2.AC-1**: Given the home page and a browser that remembers no login, when the visitor chooses "Get started", then the login screen of the web app is shown, in the same tab, and "Sign up" on it opens the sign-up screen, as today.
- **CP-007/US-2.AC-3**: Given the home page, when a visitor looks for a way into the app, then "Get started" is the only button, and no other control of the page leads to the app.

### Keep the page Google checked (CP-007/US-6)
As the PM, I want `/about` to stay as Google checked it, so that the sign-in keeps showing the name Fiare.

- **CP-007/US-6.AC-1**: Given the prod deployment, and a browser with or without a remembered login, when someone opens `https://fiare.app/about`, then the same page as the home page is shown at that address, without a login and without leading to another address.
- **CP-007/US-6.AC-2**: Given the page at `https://fiare.app/about`, when a visitor reads it, then it says why Fiare asks for a Google account, that it takes only the email address and the Google user id and uses them only to sign the user in, and it links the same privacy notice as Google's branding settings.
- **CP-007/US-6.AC-3**: Given the prod deployment of this change, when the PM opens the branding settings in Google's console, then the branding is shown as published, with `https://fiare.app/about` as the home page.

### Account emails come from Fiare (CP-003/US-4)
As a new user, I want the code email to come from Fiare, so that I recognise it and don't take it for spam.

- **CP-003/US-4.AC-1**: Given a user on prod who signs up, or asks for a new code or a password reset code, when the account email arrives, then its sender is the name "Fiare" with the address `no-reply@fiare.app`, its subject names "Fiare" as in [CP-002/US-9.AC-3](../../archive/visual-refresh/CP-002.md#us-9-ac-3), and the rest of the email is as in CP-001.
- **CP-003/US-4.AC-2**: Given a visitor on prod with an email address that was never verified with the email service, when they sign up and enter the 6-digit code from the account email, then the account is verified, as in [CP-001/US-1.AC-3](../../archive/fitness-tracker/CP-001.md#us-1-ac-3).

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-002/BR-4** | The wide layout is used in the web app when the window is at least 1024 px wide; narrower windows use the phone layout. | CP-002/US-2, CP-002/US-6 |
| **CP-002/BR-5** | The product's name is "Fiare", written like that everywhere the name shows. | CP-002/US-9 |
| **CP-007/BR-4** | The home page and `/about` have the same content, and `/about` never leads to another address. | [CP-007/US-6](../../artifacts/public-home-page/CP-007.md#us-6) |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| — | No NFR of its own; see platform | — | — |
| **CP-003/NFR-2** | Daily limit on prod account emails ([BRF-002/M-5](../../artifacts/custom-domain/BRF-002.md#m-5)) (performance) | ≥ 1,000 emails / day | SES sending quota in the AWS console |
| **CP-003/NFR-4** | A prod account email passes the sender checks of the receiving mail provider (security) | SPF, DKIM and DMARC all "pass" | Message headers of a real sign-up email at acceptance |

## 5. Out of scope
- Store listing artwork other than screenshots, such as Google Play's feature graphic.
- Landscape orientation on phones and tablet layouts, other than the wide and phone layouts.
- Changing the privacy notice's text.
- New kinds of email, and any change to the account emails other than the sender.
- A sender for dev: dev sends no real email.
- Which folder (inbox or spam) a mail provider puts an account email in.
- Changing Google's branding settings.
- A store release (REL).

## 6. Change log
- 2026-12-19 CP-002 (BRF-003): dark theme, navigation bar, Liftbook name, app icon, wordmark, store screenshots.
- 2026-12-21 FLC-058 (CP-002 v4): the product is named Fiare, not Liftbook.
- 2026-12-26 FLC-078: test case TST-002/TC-2.8.2 starts from the exercise picker that is already open in the wide layout; no behaviour changes.
- 2026-12-31 CP-003 (BRF-002): account emails come from "Fiare" at `no-reply@fiare.app` (replaces CP-002/US-9.AC-5) and pass the sender checks.
- 2026-12-31 CP-007 (BRF-007): the public home page at `https://fiare.app` and at `/about`, with its app pictures and one button, "Get started", to the login screen.
