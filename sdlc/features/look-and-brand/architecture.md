# Look, navigation and brand — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| — | — | — |

## Design

<!-- from: ARCH-002#d-2 -->
### <a id="d-2"></a>D-2: One theme, generated from the approved theme file, on foundation components
- **Decision:** `UXD-002-theme.yaml` (approved with the UX design) is the only source of colours, type sizes, spacing and corners. A script, `.github/scripts/generate-theme.py`, writes `app/src/commonMain/kotlin/io/github/tbgardner/fitness/app/ui/theme/Theme.kt` (the object `AppTheme`, §3.1) and the Android colour resource the window background uses ([D-3](../../archive/visual-refresh/ARCH-002.md#d-3)). Screens read `AppTheme` through a composition local and write no colour, size or corner value of their own. The components stay the app's own foundation-based ones (`BasicText`, `Box`, `Row`); no new UI library is added.
- **Alternatives:** Material 3 (`MaterialTheme` and its components: more code for free, but a new dependency that grows the web download against [CP-002/NFR-4](../../archive/visual-refresh/CP-002.md#nfr-4), and its defaults would have to be overridden to match direction A); a hand-written theme file (can drift from the approved yaml, a mistake only a person would find).
- **Consequences:** A colour change is a change to the yaml and a regeneration; the pipeline fails when the committed `Theme.kt` differs from the generated one ([D-10](../../archive/visual-refresh/ARCH-002.md#d-10)). The generated file is excluded from ktlint like the generated resource accessors. Every theme value reaches the code unchanged, so the contrast that `check_ux.py` computes on the yaml ([CP-002/NFR-1](../../archive/visual-refresh/CP-002.md#nfr-1)) is the contrast on screen.

<!-- from: ARCH-002#d-3 -->
### <a id="d-3"></a>D-3: Dark only, no flash of a light colour
- **Decision:** The app never reads the device's light or dark setting ([CP-002/BR-2](../../archive/visual-refresh/CP-002.md#br-2)): `AppTheme` has one set of tokens. The places that show a colour before Compose draws take the theme's `background`: the Android window background (a colour resource written by the generator), the web page background and `color-scheme: dark` (in `index.html`, whose value the check of [D-10](../../archive/visual-refresh/ARCH-002.md#d-10) compares with the theme), and the iOS hosting view's background (set from `AppTheme` in the Kotlin entry point).
- **Alternatives:** A light and a dark token set that follows the device (the Brief's [Q-1](../../archive/visual-refresh/ARCH-002.md#q-1) answer rules it out); leaving the platform defaults (a white flash before the app draws, and a light scroll bar in a dark app).
- **Consequences:** The status and navigation bar icons of Android and iOS are set to light-on-dark. A browser or phone in light mode shows the app dark ([CP-002/US-1.AC-2](../../archive/visual-refresh/CP-002.md#us-1-ac-2)).

<!-- from: ARCH-002#d-5 -->
### <a id="d-5"></a>D-5: Log out moves to Profile; the signed-in check changes
- **Decision:** "Log out" is a button on Profile only. The navigation bar is part of the signed-in shell, which is shown only while the session is signed in (ARCH-001 §3.1 "Session"), so it is also the new test for "logged in": a navigation entry is shown. The screens before login show no navigation bar ([CP-002/US-2.AC-5](../../archive/visual-refresh/CP-002.md#us-2-ac-5)). Tests that signed out through "Log out" on any screen first choose "Profile".
- **Alternatives:** Keep "Log out" in a corner of every screen (the Change proposal says it is not shown on Calendar or PRs, [CP-002/US-2.AC-4](../../archive/visual-refresh/CP-002.md#us-2-ac-4)); a separate label "Signed in" on the shell (a new word for nothing the user needs).
- **Consequences:** Existing UI and end-to-end tests that look for "Log out" as the sign of a logged-in user fail until the Test design's tasks change their check (Brief §9); §3.2 gives the new check.

<!-- from: ARCH-002#d-9 -->
### <a id="d-9"></a>D-9: The product name Fiare, and the subject of the account emails
- **Decision:** "Fiare" replaces "Fitness tracker" in: the Android launcher label (`android:label` in `AndroidManifest.xml`), the iOS display name (`CFBundleDisplayName` in `Info.plist`), the web tab title (`index.html`), the wordmark on the login screen, and the subject of the Cognito emails, set in the user pool in CDK (`userVerification.emailSubject`, [COMP-4](../../archive/visual-refresh/ARCH-002.md#comp-4)). The subject is "Verify your new Fiare account": Cognito's current subject, "Verify your new account", with only the name added, so nothing else about the email changes ([CP-002/US-9.AC-5](../../archive/visual-refresh/CP-002.md#us-9-ac-5)). Cognito uses one message template for sign-up, new-code and reset codes, so one subject covers the three. The Android package name and the iOS bundle id stay `io.github.tbgardner.fitness` ([CP-002/US-9.AC-7](../../archive/visual-refresh/CP-002.md#us-9-ac-7)); a check compares them with the recorded values ([D-10](../../archive/visual-refresh/ARCH-002.md#d-10)). The web tab icon is the app icon ([CP-002/US-9.AC-6](../../archive/visual-refresh/CP-002.md#us-9-ac-6)). Not changed: the privacy notice's text and page title (CP-002 section 7), and the names of the operators' alarm topics ("Fitness tracker `<env>` alarms" in `infra/lib/observability/`), which only the tech lead sees.
- **Alternatives:** A new subject wording (a message change the Change proposal does not ask for); renaming the package or bundle id (impossible once published); changing the email body (the Change proposal says the rest of the email stays).
- **Consequences:** The email subject is checked by a CDK assertion test on the user pool, because the dev stack sends no email (ARCH-001 §10). The sender of the prod account emails is set by [D-5](../../artifacts/custom-domain/ARCH-003.md#d-5) below ([CP-003/US-4.AC-1](../../artifacts/custom-domain/CP-003.md#us-4-ac-1)).


<!-- from: ARCH-003#d-5 -->
### <a id="d-5"></a>D-5: Prod account emails through SES, as "Fiare"
- **Decision:** The prod user pool uses `UserPoolEmail.withSES`: `fromEmail` `no-reply@fiare.app`, `fromName` "Fiare", region eu-central-1, verified domain `fiare.app`. Subject, body, code flow and triggers don't change. The dev user pool keeps its custom sender (the code catcher) and sends nothing. The switch is its own task, which starts only after AWS has granted SES production access; until then prod keeps Cognito's built-in sender.
- **Alternatives:** A custom email-sender trigger that sends through SES (full control, but a function, a KMS key and templates for what one setting does); keep Cognito's sender (no name and no domain: [CP-003/US-4](../../artifacts/custom-domain/CP-003.md#us-4) fails).
- **Consequences:** The daily limit becomes the SES quota (NFR-2). SES problems now affect sign-up; rolling back is the previous setting. A CDK assertion test checks the prod `EmailConfiguration`, and that dev has none of it.

<!-- from: ARCH-003#d-7 -->
### <a id="d-7"></a>D-7: Sender authentication records
- **Decision:** Easy DKIM (2048-bit) with its three CNAME records; custom MAIL FROM `mail.fiare.app` with the SES feedback MX and `v=spf1 include:amazonses.com -all`; `v=spf1 -all` on `fiare.app` itself; `_dmarc.fiare.app` `v=DMARC1; p=quarantine`, with no report address.
- **Alternatives:** DMARC `p=none` (passes the same checks but lets anyone's forgery through); no custom MAIL FROM (SPF passes for amazonses.com only and isn't aligned); `p=reject` (a later step, once mail is known to pass).
- **Consequences:** Only SES can send as the domain. Sending from the PM's mailbox as `contact@fiare.app` would fail DMARC; it is out of scope (CP-003 section 7).

<!-- from: ARCH-002#d-11 -->
### <a id="d-11"></a>D-11: Fonts bundled, assets as resources, store screenshots from the end-to-end runs
- **Decision:** The fonts the theme names (a condensed display face and a body face with fixed-width digits) are bundled as Compose resources, under a free licence, in the Latin subset the app needs; nothing is loaded from a third-party host, so no user data reaches one (CON/P-8). The wordmark is a vector drawable in Compose resources, drawn once and used on every platform. The app icon is an Android adaptive icon (`app/src/androidMain/res/`), an iOS app-icon set (`iosApp/iosApp/Assets.xcassets`) and a favicon in `app/src/wasmJsMain/resources/`, all from the one design the PM signed off ([CP-002/US-7.AC-2](../../archive/visual-refresh/CP-002.md#us-7-ac-2)). The store screenshots are the screenshot evidence that the Android and iOS end-to-end cases for Calendar, log workout (with previous performance) and PRs already save (Test design rule 12), named after their screen, on one device profile per store whose screenshot size the store accepts ([CP-002/US-10.AC-3](../../archive/visual-refresh/CP-002.md#us-10-ac-3)); a step in the e2e workflows copies those three files per platform into a pipeline output, and `check-visual-refresh.sh screenshots` checks their dimensions against the store rules recorded in the script's header. The store rules (sizes, formats) are confirmed by the PM against the live store pages when the listings are made (PLAN-001/TASK-57).
- **Alternatives:** A font loaded from a font service (a GDPR and availability cost); the wordmark as live text in the display font (no logo shape, and a missing font would change the logo); a separate screenshot job with its own device scripts (a second harness to keep).
- **Consequences:** The fonts count toward [CP-002/NFR-4](../../archive/visual-refresh/CP-002.md#nfr-4) and the theme must pick faces small enough to stay inside it. The icon and the wordmark are drawn by agents as several options on the design canvas first; the PM picks ([CP-002/US-7.AC-2](../../archive/visual-refresh/CP-002.md#us-7-ac-2), [CP-002/US-8.AC-3](../../archive/visual-refresh/CP-002.md#us-8-ac-3)). The screenshots can only be made once every screen is restyled, so the screenshots task is the last one (BRF-003 §9).

<!-- from: ARCH-007#d-2 -->
### <a id="d-2"></a>D-2: One file for the home page and /about, with a script that acts only at the root
- **Decision:** `web/about/about.html` is the home page and `/about`. A small inline script in its head runs before anything is drawn: when the path is `/` and `fitness.auth.endsAt` is in the future, it hides the page and calls `location.replace('/app/')`. In every other case, and when storage can't be read, it does nothing. It never reads a token. The page has no other script, loads nothing from other hosts and is complete without JavaScript ([CP-007/US-1.AC-4](../../artifacts/public-home-page/CP-007.md#us-1-ac-4)). Both addresses get the same bytes ([CP-007/BR-4](../../artifacts/public-home-page/CP-007.md#br-4)).
- **Pictures:** three WebP files of 780 × 1400 pixels in `web/about/`, taken by a ui test from the real app in Chromium with made-up workouts and committed, with their size in the page. The font stays the one the page has. A test holds the page's downloads at 1 MB or less.
- **Alternatives:** A cookie read by the CloudFront function (the server would know before it answers, but the notice says there are no cookies, and it would travel with every request); two files (they would drift apart, against BR-4); a redirect from the app's side (13.9 MB before the home page shows).
- **Consequences:** With JavaScript off, a remembered login shows the home page, as the Change proposal says. `location.replace` leaves no entry in the history, so "back" from the app doesn't return to a page that leads forward again.

<!-- from: ARCH-007 §3.2 "Home page" -->
| Screen | Control | Text |
|---|---|---|
| Home page | Button (a link to `/app/`) | "Get started" (UXD); the only button |
| Home page | Heading of the part about the account | "Your account" (UXD), with the text of UXD-007 §5 |
| Home page | Links at the bottom | "Privacy notice" to `/privacy` and "contact@fiare.app" (UXD) |
| Home page | Three pictures | The text alternatives of UXD-007 §5, adapted to the final pictures |

<!-- from: ARCH-007 §7 "[CP-007/BR-4](CP-007.md#br-4)" -->
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-007/BR-4](../../artifacts/public-home-page/CP-007.md#br-4) | [COMP-8](../../artifacts/public-home-page/ARCH-007.md#comp-8) | One file for both addresses; the script acts only at `/` ([D-2](../../artifacts/public-home-page/ARCH-007.md#d-2)) |
