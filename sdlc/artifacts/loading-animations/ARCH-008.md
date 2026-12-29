---
id: ARCH-008
type: architecture
title: "Fiare — animations while the app is working"
version: 3
status: approved         # draft | in_review | approved | superseded
parents:
  - id: CP-008
    version: 2           # must be an approved version
contracts:
  - ARCH-008.openapi.yaml
data_files: []
ui_components: [COMP-2, COMP-3, COMP-8]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-28
updated: 2026-12-29
approved_by: "Tiberiu Gradinariu (tech lead, PM)"
approved_at: 2026-12-29
---

# Fiare — animations while the app is working — Architecture

## 1. Summary
Everything happens in the app's screens and in two web pages; the API, the database and the login service don't change. One small piece of common code decides when a sign is visible, one draws the barbell and one draws the moving shapes, and all 23 waits use them. The web app's start page and the page on the way to Apple or Google draw the same barbell with plain HTML and CSS, before the app itself runs. No new library, no new AWS resource, $0 of added cost.

## 2. Inputs and constraints
- Change proposal: CP-008 v2 (parent Brief BRF-008 v1); screens: UXD-008 v2. Constraints carried forward: tests add no cost, reduced motion is respected, the web app's download grows by at most 1%.
- **A delta on ARCH-001 to ARCH-007 and ARCH-010.** Components keep their IDs; there is no new one.
- **Built on top of BRF-006, BRF-007 and BRF-010**, once all three have landed. BRF-010 rebuilds the workout and exercise screens and gives them a top bar, on iPhones Apple's (ARCH-010/D-1). For the first two, this Architecture is written against their code on 2026-12-28, for BRF-010 against ARCH-010 v1: BRF-007 moves the web app to `/app/`, adds the security headers and shows "Signing you in" while a remembered login is checked; BRF-006 changes the workout screen. The Plan checks the list of waits again on `main` before the first task.
- Constitution CON v3 applies without an exception. P-3: no new dependency; the animation classes are in the Compose version the app has. P-4: no business rule moves into a screen; BR-1 to BR-3 of CP-008 are rules of display and stand once, in [D-1](#d-1).

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-2"></a>COMP-2 | Mobile app (common screens) | The wait clock ([D-1](#d-1)), the working sign and the loading shapes ([D-2](#d-2)), the buttons that show a wait ([D-3](#d-3)), the log-out state ([D-4](#d-4)), the words for reduced motion and screen readers ([D-5](#d-5)) | Compose Multiplatform |
| <a id="comp-3"></a>COMP-3 | Web app | The same; the sign in its start page while it is downloaded ([D-6](#d-6)) | Compose Multiplatform for Web (Wasm), HTML, CSS |
| <a id="comp-8"></a>COMP-8 | Web hosting | The sign on the sign-in start page ([D-6](#d-6)) | HTML, CSS |
| <a id="comp-11"></a>COMP-11 | Delivery | The theme generator's blocks `working_sign` and `loading_shape`, for the app and for the two pages ([D-7](#d-7)); the size check | Python, shell |

### 3.1 Public interfaces between components
**In [COMP-2](#comp-2)** (`app/ui`, common code; [COMP-3](#comp-3) uses it too):

| Part | Meaning |
|---|---|
| wait visible | Given "is waiting", says whether the sign is to be shown: false for the first 300 ms, then true, and false at once when the wait ends. With "at once" it is true from the start |
| working sign | Draws the barbell in one of the sizes and colours of UXD-008-theme.yaml; still with reduced motion |
| loading shape | A grey shape of a given size and corner; before the 300 ms it takes its place but isn't drawn |
| button with a wait | The app's primary, provider and text buttons get one more state: working, with the words for it |
| action of the top bar | The one action that a screen gives the bar (ARCH-010 §3.1) gets the same state: working, with the words for it |
| announcement | Says a text once to screen readers ([D-5](#d-5)) |

**Between the web page and the app:** the start page has two elements, `app`, which the app draws into, and `starting`, which holds the sign. The app removes `starting` when its first screen is drawn.

### 3.2 Screen texts
Only the rows this change adds; every other word stays. "Working" means that the wait has lasted 300 ms. The words in the third column are drawn with reduced motion and announced in every case ([D-5](#d-5)); without reduced motion the button keeps the words it has today. All come from UXD-008 §5.

| Screen | Control | Text |
|---|---|---|
| Log in | "Log in", working | "Logging in…" |
| Log in, Sign up | "Continue with Apple", working | Title unchanged; a line under the two buttons: "Opening Apple…" |
| Log in, Sign up | "Continue with Google", working | Title unchanged; the same line: "Opening Google…" |
| Sign up | "Sign up", working | "Signing up…" |
| Code entry, Verify your email | "Verify", working | "Verifying…" |
| Code entry, Verify your email | "Send a new code", working | "Sending code…" |
| Forgot password | "Send reset code", working | "Sending code…" |
| Forgot password | "Change password", working | "Changing password…" |
| Notice step | "Continue", working | "Saving…" |
| Notice step | "Already have an account? Log in with your email", working | "Logging out…" |
| Create exercise | "Save", the check mark of the top bar, working | "Saving…": as the bar's title, in place of "Create exercise". The name of the check mark stays "Save" |
| Delete workout, confirmation | "Confirm deletion", working | "Deleting…" |
| Delete account, confirmation | "Confirm deletion", working | "Deleting…", until the login screen is there |
| Profile | "Log out", working | "Logging out…" |
| Log out, confirmation | "Log out and discard", working | "Logging out…" |
| Signing you in | Heading | "Signing you in", as today |
| Start with a remembered login | Heading | "Signing you in", as BRF-007 builds it |
| Web app, download | Status text | "Loading…": drawn with reduced motion, for screen readers in every case |
| Web page on the way to the provider | Heading | "Signing you in", as today |
| Calendar, PRs, Saved workout, Exercise picker | Loading shapes | "Loading…": drawn with reduced motion, announced in every case |
| Workout, exercise just added; Profile | Loading shape of the previous performance and of the email | None: skipped by screen readers |
| Calendar, saving | Card | "Saving workout…", as today |

## 4. Decisions

### <a id="d-1"></a>D-1: One wait clock decides when a sign is visible
- **Decision:** A single function in the common code turns "is waiting" into "show the sign". It starts a delay of 300 ms when the wait starts; if the wait ends before, nothing was shown. When the wait ends the sign goes in the same frame, and nothing waits for the animation ([CP-008/BR-1](CP-008.md#br-1), [CP-008/BR-3](CP-008.md#br-3)). The states that screens have today ("busy", "saving", "deleting", "loading") stay what they are: they dim the button and block a second press at once, and are handed to the clock.
  - **Two waits in a row are one:** the return from Apple or Google, the check of the notice and the check of a remembered login each show "Signing you in" from a branch of their own today. They become one branch, so the sign doesn't start again between them.
  - **Shapes** use the same clock per screen, not per shape, so all of them appear together. A day's sets that the app has already aren't a wait; a month is loaded again each time, as today.
- **Alternatives:** A delay inside every screen (23 places to get right and to test); no delay but a minimum time of display (holds results back, which [CP-008/US-5.AC-3](CP-008.md#us-5-ac-3) rules out).
- **Consequences:** An answer after 310 ms shows a sign for 10 ms. CP-008 accepts that.

### <a id="d-2"></a>D-2: The sign and the shapes are drawn by the app, without an animation library
- **Decision:** The barbell is five rounded rectangles on a canvas; the position and strength of the plates follow from one number between 0 and 1 that runs through the 2.4 s loop. The band of a loading shape is a gradient whose place follows from the frame time modulo 1.8 s, so all shapes move together without knowing of each other. Both read that number only while drawing, so a running animation redraws its own few pixels and doesn't rebuild the screen. All values come from the theme ([D-7](#d-7)).
  - The endless loops use Compose's infinite animations, never a loop of their own ([D-8](#d-8)).
  - With reduced motion no animation is started: the sign shows all plates, the shapes are plain grey.
- **Alternatives:** Lottie or an animated image (a new dependency or file, a bigger download, and no theme colours); the platforms' own spinners (three looks instead of one, against [CP-008/BR-2](CP-008.md#br-2)).
- **Consequences:** The ring in a day's cell stays as it is (UXD-008 §2).

### <a id="d-3"></a>D-3: A button has three states: ready, busy, working
- **Decision:** The shared buttons get an optional "working" with its words. Ready and busy look as today. Working keeps the button's fill dimmed and draws the sign and the words over it at full strength, so the dimming is applied to the fill and no longer to the whole button in this state. The button stays disabled from the press until the wait ends, so a second press reaches nothing ([CP-008/US-1.AC-5](CP-008.md#us-1-ac-5)); its size doesn't change.
  - A screen with several buttons remembers which one was pressed, so that only that one works and the others are only busy. Today they share one "busy".
  - **"Save" of a new exercise** is the check mark of the top bar. Working, the sign takes the place of the check mark on the dimmed button. An icon has no words, so with reduced motion the bar's title shows them. On iPhones, where the bar is Apple's, the bar button shows a small view of its own meanwhile, which draws the five rectangles and moves them with iOS's own animations, from the same theme values: the shared drawing can't be laid over Apple's bar. The check mark of a workout itself needs no sign: saving leads to the calendar at once, and the card there has it.
  - On success the button stays working until the next screen is there: also after a deletion of the account, whose log-out follows, and after a verification, whose login follows.
- **Alternatives:** A sheet over the whole screen (hides what the user did, and isn't "at the button"); the sign in place of the words (the words would be gone, and the button's width would jump).
- **Consequences:** Every screen of §3.2 changes by a few lines.

### <a id="d-4"></a>D-4: Logging out becomes a state of the app
- **Decision:** Today "Log out" starts the request and no screen knows about it. From now on the app keeps "logging out" next to the session: set when any of the ways out is pressed, cleared when the session has ended, which happens in every case, also without a connection. While it is set, Profile shows "Log out" as working, and "Delete account", the navigation and a second "Log out" do nothing ([CP-008/US-1.AC-2](CP-008.md#us-1-ac-2)). The confirmation "Log out and discard" stays on the screen, with its button working and "Cancel" disabled, until the login screen is there.
- **Alternatives:** Log out on the device first and tell the server later (shorter, but BRF-008 §4 excludes it, and a login would stay valid on the server if the message never arrives).
- **Consequences:** The phone's back action leaves the app as today; the log-out goes on while the app lives.

### <a id="d-5"></a>D-5: Words come from one table, and one place announces them
- **Decision:** The words of §3.2 stand with the other screen labels. With reduced motion a working button draws them instead of its label, and its name for screen readers changes with them; without it the button's name stays, so today's tests still find it. One invisible, polite live region per window, always present, receives the words when a sign or shapes become visible, and is emptied when the wait ends. A region that is there before its text changes is read out reliably in browsers too. Sign and shapes themselves are hidden from screen readers.
  - "Signing you in" and "Saving workout…" are text on the screen and are announced as today, not a second time.
  - Reduced motion is read as today, once per screen, from each platform's own setting.
- **Alternatives:** A live region at every sign (it appears together with its text, which some screen readers skip); the words always on the button (longer than some buttons' labels, and movement already says it).
- **Consequences:** Two waits at once announce the later one.

### <a id="d-6"></a>D-6: Two web pages draw the sign themselves, with CSS only
- **Decision:** The web app's start page draws the barbell as inline SVG with CSS animations, in the middle of the page, from the first bytes on. It needs no script and no further file. The app draws into its own element that fills the window instead of the page's body: Compose hides whatever else its element holds as soon as it starts, before it has drawn anything. The sign lies behind that element, and the app removes it when its first screen has been drawn.
  - The sign-in start page gets the same drawing over its heading; the animation starts 300 ms after the page opens. Its script doesn't change, so its hash in the content security policy ([ARCH-007/D-8](../public-home-page/ARCH-007.md#d-8)) stays; inline styles are allowed there.
  - Reduced motion is a media query: the plates stand still, and the start page shows "Loading…".
- **Alternatives:** An animated GIF or WebP file (a further request before anything is seen, and no reduced motion); a small script (needs a hash in the policy, and stops while the browser is busy compiling the app).
- **Consequences:** About 2 KB more in the start page, against 13.9 MB of the web app. The animation moves only positions and opacity, which browsers draw apart from the page's main work, so it goes on while the app is compiled.

### <a id="d-7"></a>D-7: The theme file feeds the app and both pages
- **Decision:** The theme generator learns the two blocks of UXD-008-theme.yaml. It writes their values into the app's theme object, and the finished SVG and CSS into both pages, between two marker comments. Its check mode, which runs on every pull request, fails when a page or the app differs from the theme.
- **Alternatives:** Copy the values by hand into the pages (they drift apart, against [CP-008/BR-2](CP-008.md#br-2)).
- **Consequences:** None for the running product.

### <a id="d-8"></a>D-8: Tests hold the clock; no test waits for an endless animation
- **Decision:** Compose's test framework stops infinite animations while its clock runs by itself, so a test that waits until the screen is idle isn't held up; the ring in the day's cell already relies on that. The 300 ms run on the same test clock, so a test moves the clock and says exactly when a sign appears.
  - **Presence:** a fake login client or API that answers when the test says so; the clock is moved by 200, 300 and 500 ms.
  - **Movement:** one test for the sign and one for the shapes stop the clock from running by itself, take two pictures some hundred milliseconds apart and compare them; with reduced motion the two are equal. For this, reduced motion can be set from outside in tests.
  - **Apple's bar:** the shared tests use the bar that the app draws, as in ARCH-010. A unit test in the iOS part holds the state and the values of the bar's sign, and the PM looks at it on the iPhone.
  - **The two web pages:** a browser test on the local stand-in delays the app's files, and the answer of the sign-in address. The same tests run in the usual deploy run, where the browser holds these answers back.
- **Alternatives:** Real waits in end-to-end tests against dev (slow, unsteady, and they need the shared environment).
- **Consequences:** The tests of this change need no round on dev beyond the usual ones.

## 5. Data model

### 5.1 Entities
Nothing is stored. The glossary's terms exist only while a screen is shown.

| Entity | Fields | Notes |
|---|---|---|
| Wait | is waiting, started at | Memory only ([D-1](#d-1)) |
| Working sign | size, colour, words | Memory only ([D-2](#d-2)) |
| Loading shapes | size, corner | Memory only ([D-2](#d-2)) |
| Reduced motion | on or off | Read from the device or browser ([D-5](#d-5)) |

### 5.2 Storage design
No change.

### 5.3 Access patterns
None.

| ID | Need | Implementation | Used by |
|---|---|---|---|

## 6. API contract
No operation is added, changed or removed (`ARCH-008.openapi.yaml` is empty on purpose).

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-008/BR-1](CP-008.md#br-1) | [COMP-2](#comp-2), [COMP-3](#comp-3), [COMP-8](#comp-8) | The wait clock ([D-1](#d-1)); the card of a workout and the web download use "at once"; the sign-in start page by its CSS delay ([D-6](#d-6)) |
| [CP-008/BR-2](CP-008.md#br-2) | [COMP-2](#comp-2), [COMP-11](#comp-11) | One drawing in the common code ([D-2](#d-2)); the pages are generated from the same theme values ([D-7](#d-7)) |
| [CP-008/BR-3](CP-008.md#br-3) | [COMP-2](#comp-2) | The clock ends the sign with the wait ([D-1](#d-1)) |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-008/NFR-1](CP-008.md#nfr-1) | 300 ms of delay, then the next frame ([D-1](#d-1)) | ui tests on a set clock for every app wait: not there at 200 ms, there at 500 ms; browser tests for the two pages; the start of the apps once by hand on both phones |
| [CP-008/NFR-2](CP-008.md#nfr-2) | No library, no file; drawn shapes ([D-2](#d-2), [D-6](#d-6)) | The size of the web build before the first task and after the last one, with the same build settings; the existing size check stays |
| [CP-008/NFR-3](CP-008.md#nfr-3) | Words and announcements ([D-5](#d-5)), contrast of UXD-008 §7, one loop in 2.4 s. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-008/NFR-7` | The accessibility scan in every ui run; a screen-reader pass before release |
| [CP-008/NFR-4](CP-008.md#nfr-4) | Common code on all three platforms; SVG and CSS that every browser of the matrix has. This also keeps [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6), read as `CP-008/NFR-6` | The ui tests on every target; the device and browser matrix |
| [CP-008/NFR-5](CP-008.md#nfr-5) | No AWS resource, no extra request (§11) | §11; a ui test that a second press sends no second request |

## 9. Security
- No new data, no new request and no new permission.
- The two pages load nothing from other hosts, and no script is added or changed; the content security policy stays ([D-6](#d-6)).
- "Logging out" blocks the screens while the login is being revoked, so nothing new is sent with a login that is about to end ([D-4](#d-4)).

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | The usual end-to-end run after the merge | The web app and the pages, in the existing deploy run |
| prod | Users | The same run after the approval. New builds for Android and iOS |

Order of the work: (1) the theme blocks and the generator; (2) the clock, the sign, the shapes and the announcement; (3) the buttons, the top bar's action and the log-out state; (4) the sign-in screens; (5) the loading shapes of each screen and the saving card; (6) the two web pages. Steps 3 to 6 don't depend on each other, apart from `App.kt`, which 3 and 4 both change. No secret and no console step.

**Together with the Brief for the lock screen (BRF-009):** if both are built at the same time, both may change the workout screen; this Brief touches only the place of the previous performance and the loading of a saved workout there.

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| All AWS services | No new request, resource or stored byte | $0 |
| **Added** | | **$0** |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Only the end-to-end run that every merge has already | Monthly active user, 10,000 free on Lite | $0 | No new case signs anyone up or logs in. The three e2e cases of TST-008 also run in the deploy run that the merge has anyway, without an account |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-008/US-1.AC-1](CP-008.md#us-1-ac-1), [CP-008/US-1.AC-2](CP-008.md#us-1-ac-2) | [COMP-2](#comp-2): the log-out state ([D-4](#d-4)) |
| [CP-008/US-1.AC-3](CP-008.md#us-1-ac-3), [CP-008/US-1.AC-4](CP-008.md#us-1-ac-4), [CP-008/US-1.AC-5](CP-008.md#us-1-ac-5), [CP-008/US-1.AC-6](CP-008.md#us-1-ac-6) | [COMP-2](#comp-2): the buttons with a wait ([D-3](#d-3)) |
| [CP-008/US-2.AC-1](CP-008.md#us-2-ac-1), [CP-008/US-2.AC-2](CP-008.md#us-2-ac-2) | [COMP-2](#comp-2): the sign on "Signing you in", one branch for all three waits ([D-1](#d-1)) |
| [CP-008/US-2.AC-3](CP-008.md#us-2-ac-3) | [COMP-8](#comp-8): the sign-in start page ([D-6](#d-6)) |
| [CP-008/US-2.AC-4](CP-008.md#us-2-ac-4) | [COMP-3](#comp-3): the start page of the web app ([D-6](#d-6)) |
| [CP-008/US-3.AC-1](CP-008.md#us-3-ac-1), [CP-008/US-3.AC-2](CP-008.md#us-3-ac-2), [CP-008/US-3.AC-3](CP-008.md#us-3-ac-3), [CP-008/US-3.AC-4](CP-008.md#us-3-ac-4), [CP-008/US-3.AC-5](CP-008.md#us-3-ac-5), [CP-008/US-3.AC-6](CP-008.md#us-3-ac-6) | [COMP-2](#comp-2), [COMP-3](#comp-3): the loading shapes ([D-1](#d-1), [D-2](#d-2)) |
| [CP-008/US-4.AC-1](CP-008.md#us-4-ac-1), [CP-008/US-4.AC-2](CP-008.md#us-4-ac-2) | [COMP-2](#comp-2): the sign on the card, at once; the save itself runs as in ARCH-005 |
| [CP-008/US-5.AC-1](CP-008.md#us-5-ac-1), [CP-008/US-5.AC-2](CP-008.md#us-5-ac-2), [CP-008/US-5.AC-3](CP-008.md#us-5-ac-3) | [COMP-2](#comp-2): the wait clock ([D-1](#d-1)) |
| [CP-008/US-6.AC-1](CP-008.md#us-6-ac-1), [CP-008/US-6.AC-2](CP-008.md#us-6-ac-2), [CP-008/US-6.AC-3](CP-008.md#us-6-ac-3) | [COMP-2](#comp-2), [COMP-3](#comp-3), [COMP-8](#comp-8): still drawings, the words of §3.2 and the announcement ([D-2](#d-2), [D-5](#d-5), [D-6](#d-6)) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| The web app draws into an element of its own instead of the page's body | Typing, scrolling or a browser test behaves differently | It is the first task of the web pages; the whole local browser suite runs on it before anything else is built on it |
| Existing tests look at loading shapes or buttons right after a press | Tests fail that prove nothing wrong | Shapes keep their place from the first frame, and buttons keep their names; the ui suite runs after the clock and the buttons are in |
| The browser stops the animation while it compiles the app | The sign stands still for a moment on slow computers | Only positions and opacity are animated ([D-6](#d-6)); looked at once with a slowed-down browser |
| BRF-006, BRF-007 or BRF-010 changes once more before it lands | A wait is missed or has moved | The Plan's first task compares the list of BRF-008 §1 with `main` |
| The sign in Apple's bar is drawn a second time, by iOS | It looks or moves differently from the other signs | All its values come from the theme; compared side by side in the demo on the iPhone |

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
| 1 | 2026-12-28 | AI (Claude, project thread) | Initial draft from CP-008 v1 and UXD-008 v1. Approved on a decision card in the project thread on 2026-12-28 |
| 2 | 2026-12-28 | AI (Claude, project thread) | Parent CP-008 v1 → v2: a month is loaded again (D-1). D-8 and §11.2: the three e2e cases also run in the usual deploy run, as the strategy of TST-008 says. Two links in §8 that led nowhere are plain text. No other decision, component or text changed. Both follow from the approval of TST-008 on a decision card in the project thread on 2026-12-28; v1 was approved the same day |
| 3 | 2026-12-29 | AI (Claude, project thread) | In line with ARCH-010, the new Log workout screen, which is built first: the action of the top bar gets the state working (§3.1, §3.2, D-3), on iPhones with a view in Apple's bar; its tests (D-8) and risk (§13). The other decisions are as approved in v1 and v2 on 2026-12-28. Approved on a decision card in the project thread on 2026-12-29 |
