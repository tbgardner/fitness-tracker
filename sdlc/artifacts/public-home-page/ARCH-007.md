---
id: ARCH-007
type: architecture
title: "Fiare — public home page at fiare.app"
version: 1
status: approved         # draft | in_review | approved | superseded
parents:
  - id: CP-007
    version: 2           # must be an approved version
contracts:
  - ARCH-007.openapi.yaml
data_files: []
ui_components: [COMP-3, COMP-8]
owner: "Tiberiu (tech lead)"
drafted_by: "AI (Claude, project thread)"
created: 2026-12-28
updated: 2026-12-28
approved_by: "Tiberiu Gradinariu (tech lead)"
approved_at: 2026-12-28
---

# Fiare — public home page at fiare.app — Architecture

## 1. Summary
The web app's files move into the folder `/app/` of the same bucket and the same address, and the page that `/about` serves today, rebuilt as UXD-007 says, becomes the first page of fiare.app too. A few lines of script at the top of that page look whether the browser remembers a login and, only at the root address, go to the app. The web app keeps its login in the browser's local storage instead of the tab's, with the moment it ends, 30 days after the login. Tabs hear about a log-out through the browser's own storage event. Apple and Google return to `/app/`. The API, the database and the phone apps' addresses stay as they are, and AWS costs nothing more.

## 2. Inputs and constraints
- Change proposal: CP-007 v2 (parent Brief BRF-007 v2); screens: UXD-007 v1. Brief constraints carried forward: AWS cost ≤ $10 / month in total, tests add no cost, `/about` stays as Google checked it, no change to the phone apps' addresses, existing users' stored logins and habits don't count.
- **A delta on ARCH-001, ARCH-003, ARCH-004 and ARCH-005.** Components keep their IDs; there is no new one. Where this Architecture differs on the same item, ARCH-007 wins once approved: where the web app keeps the refresh token ([ARCH-001/D-11](../../archive/fitness-tracker/ARCH-001.md#d-11), now [D-3](#d-3)), what the root address serves (ARCH-003 [D-3](#d-3), now [D-1](#d-1)), and the web app's return address (ARCH-004 [D-7](#d-7), now [D-6](#d-6)).
- Constitution CON v3 applies without an exception. P-4: the 30 days are written once, in [COMP-1](#comp-1) ([D-3](#d-3)). P-13: changes to [COMP-4](#comp-4) and to the token storage get two review agents.
- BRF-006 (rest timer) is built at the same time and its tests open the web app on the same dev. So the app's address gets a setting of its own first, while it still is the root ([D-7](#d-7), §10).
- Usage assumptions: ARCH-001 §2 (100 users).

## 3. Components
| ID | Component | Responsibility | Technology |
|---|---|---|---|
| <a id="comp-1"></a>COMP-1 | Shared module | The token storage on the web and the end of a remembered login ([D-3](#d-3)); the Cognito client's part when another tab ends or changes the login ([D-4](#d-4)) | Kotlin Multiplatform |
| <a id="comp-2"></a>COMP-2 | Mobile app (common screens) | The notice step whenever the API asks for it ([D-5](#d-5)); the new privacy notice version | Compose Multiplatform |
| <a id="comp-3"></a>COMP-3 | Web app | Runs in the folder `/app/`; listens to the other tabs ([D-4](#d-4)); its return address ([D-6](#d-6)) | Compose Multiplatform for Web (Wasm) |
| <a id="comp-4"></a>COMP-4 | Identity | The web client's return address ([D-6](#d-6)); the refresh token's 30 days written down in the CDK | Amazon Cognito |
| <a id="comp-8"></a>COMP-8 | Web hosting | The home page with its script ([D-2](#d-2)), the app's folder and the address rules ([D-1](#d-1)), the security headers ([D-8](#d-8)), the privacy notice, the sign-in start page | S3, CloudFront |
| <a id="comp-11"></a>COMP-11 | Delivery | The app address as a setting for builds and tests ([D-7](#d-7)); the local stand-in serves the same addresses | GitHub Actions, AWS CDK, Gradle |

### 3.1 Public interfaces between components
**Addresses** (prod; dev the same under `dev.fiare.app`):

| Address | Answer |
|---|---|
| `/` | The home page, file `about.html` |
| `/about`, `/about/` | The same file; never leads elsewhere |
| `/app` | 301 to `/app/`, with its query string |
| `/app/` | The web app, file `app/index.html` |
| `/app/<file>` | A file of the web app |
| `/privacy`, `/privacy/`, `/sign-in-start.html` | As today |
| `www.fiare.app/<path>`, `http://…` | As today: to `https://fiare.app/<path>`, then the rules above |

**The remembered login** (`localStorage` of the web address), written only by the web's `SecureTokenStorage` in [COMP-1](#comp-1):

| Key | Content | Read by |
|---|---|---|
| `fitness.auth.refreshToken` | The refresh token | [COMP-1](#comp-1) |
| `fitness.auth.userId`, `fitness.auth.email` | As today | [COMP-1](#comp-1) |
| `fitness.auth.endsAt` | The end of the login, in milliseconds since 1970. Written last, removed first, so it never stands without a login | [COMP-1](#comp-1), the home page's script |

**`TokenStorage`** gets one operation next to read, write and clear: *update* (the tokens of a refresh, the refresh token that was used) answers whether they were kept. *write* is for a login and sets a new end; *update* never does, and keeps nothing when the stored refresh token is no longer the one that was used. On Android, iOS and in memory the same rule holds, without the end.

**`CognitoClient`** gets *storageChanged*: read the storage again after another tab changed it ([D-4](#d-4)).

**App address:** `infra/lib/config.ts` `webAppAddress(env)`; stack output `AppUrl`; test setting `appUrl` in `infra/dev-stack.json`, `DevStack.APP_URL` ([D-7](#d-7)). `WebAppUrl` keeps its meaning, the address without a path: privacy links and the API's allowed origin use it.

### 3.2 Screen texts
Texts marked (UXD) come from UXD-007 §5 or, unchanged, from today's `/about`. Every word of the app's screens stays.

| Screen | Control | Text |
|---|---|---|
| Home page | Button (a link to `/app/`) | "Get started" (UXD); the only button |
| Home page | Heading of the part about the account | "Your account" (UXD), with the text of UXD-007 §5 |
| Home page | Links at the bottom | "Privacy notice" to `/privacy` and "contact@fiare.app" (UXD) |
| Home page | Three pictures | The text alternatives of UXD-007 §5, adapted to the final pictures |
| Login, after the remembered login was refused, or ended by another tab | Message | The existing "Your session has expired. Please log in again." |
| Privacy notice | "On your device" | "The apps keep you signed in with sign-in tokens. The Android and iOS apps keep them in the device's secure storage. The web app keeps them in the browser until you log out, for at most 30 days. We use no cookies." |
| Privacy notice | Deleting the account | "You can delete your account in the app: open "Profile", choose "Delete account" and confirm by typing DELETE." The rest of the paragraph stays |

## 4. Decisions

### <a id="d-1"></a>D-1: The app in a folder of the same address
- **Decision:** One bucket and one CloudFront distribution as today. The web app's build goes to the folder `app/`; the pages of `web/` stay at the top. All of it is still one upload (`BucketDeployment`), assembled by the CDK, so a deployment replaces the site as a whole and removes the app's old files from the top. The distribution's default file becomes `about.html`. The CloudFront function gets two rules: `/app` answers 301 to `/app/`, and `/app/` serves `app/index.html`.
- **Alternatives:** Serving the app at `/app` without the redirect: the page's files and Compose's resources are addressed relative to the page's path (`getResourceUrl` in Compose 1.10.3 joins them with the path as it is), so they would be looked for at the top. Another host, `app.fiare.app`: the home page could not see the login, and it needs a certificate, a DNS name and another allowed origin. A second distribution: more to run for nothing gained.
- **Consequences:** The address bar shows `fiare.app/app/`, which [CP-007/US-3.AC-4](CP-007.md#us-3-ac-4) allows. The build itself doesn't know its folder, so local runs and ui tests stay as they are. An address inside the app other than `/app/` is still not found.

### <a id="d-2"></a>D-2: One file for the home page and /about, with a script that acts only at the root
- **Decision:** `web/about/about.html` is the home page and `/about`. A small inline script in its head runs before anything is drawn: when the path is `/` and `fitness.auth.endsAt` is in the future, it hides the page and calls `location.replace('/app/')`. In every other case, and when storage can't be read, it does nothing. It never reads a token. The page has no other script, loads nothing from other hosts and is complete without JavaScript ([CP-007/US-1.AC-4](CP-007.md#us-1-ac-4)). Both addresses get the same bytes ([CP-007/BR-4](CP-007.md#br-4)).
- **Pictures:** three WebP files of 780 × 1400 pixels in `web/about/`, taken by a ui test from the real app in Chromium with made-up workouts and committed, with their size in the page. The font stays the one the page has. A test holds the page's downloads at 1 MB or less.
- **Alternatives:** A cookie read by the CloudFront function (the server would know before it answers, but the notice says there are no cookies, and it would travel with every request); two files (they would drift apart, against BR-4); a redirect from the app's side (13.9 MB before the home page shows).
- **Consequences:** With JavaScript off, a remembered login shows the home page, as the Change proposal says. `location.replace` leaves no entry in the history, so "back" from the app doesn't return to a page that leads forward again.

### <a id="d-3"></a>D-3: The login in local storage, with its end
- **Decision:** On the web, `SecureTokenStorage` keeps the refresh token, the user id and the email in `localStorage`; the access and ID tokens stay in memory. A login writes the end as well, 30 days after it, from one constant in [COMP-1](#comp-1). A token refresh doesn't move it: Cognito gives no new refresh token, and token rotation stays off. A read after the end, or without one, clears the login and answers "nobody". The user pool's clients get `refreshTokenValidity` of 30 days written into the CDK; it is Cognito's default and today's value, so nothing changes there except that a test can hold it.
- **Alternatives:** An HttpOnly cookie set by our own service: scripts couldn't read the token, but every sign-in and refresh would go through a new service, and it would be the product's first cookie. IndexedDB: the same exposure as `localStorage`, and slower for the home page's script to ask. Only the end in `localStorage` and the token in the tab: the login would not survive the tab.
- **Consequences:** A script that got into fiare.app could read a login that lives up to 30 days instead of one tab's. [D-8](#d-8) answers that. Logins kept by today's version are not carried over; those users log in once more. Safari may delete the storage after 7 days without a tap ([CP-007/BR-2](CP-007.md#br-2)); token and end go together.

### <a id="d-4"></a>D-4: Tabs follow each other through the browser's storage event
- **Decision:** The browser tells every other tab of the same address when `localStorage` changes. The web app listens, and checks again when a tab becomes visible, because a sleeping tab may miss the event. Then, for the tab that is told:
  - The login is gone: the tokens in memory are dropped, the session turns signed out at once, and the login screen shows the existing message. No request is needed.
  - Another user's login is there while this tab is signed in: the page loads itself again and so shows that user's calendar ([CP-007/BR-3](CP-007.md#br-3)).
  - The same user has a newer login: it is used from the next refresh on.
  - A tab on the login or sign-up screen stays there, so that nothing typed is lost; a reload opens the calendar.
- **Late refresh:** a refresh that was under way during a log-out must not bring the login back. *update* (§3.1) keeps nothing then, and the session ends.
- **Alternatives:** `BroadcastChannel` (a second channel that can disagree with the storage); asking every few seconds (work for nothing, and browsers slow down timers of hidden tabs).
- **Consequences:** A log-out reaches the other tab well within the 5 seconds. "Log out" still clears the unfinished workout for that user (ARCH-005 [D-5](#d-5)); the other tab's workout keeper is closed and must not write it back. With one unfinished workout in two tabs the last change is kept, as [CP-005](../logging-and-calendar/CP-005.md) already says.

### <a id="d-5"></a>D-5: The notice step whenever the API asks for it
- **Decision:** Today only a fresh provider sign-in asks whether the notice was accepted. From now on, an answer 403 `PRIVACY_NOTICE_REQUIRED` to any request of the signed-in screens puts the notice step in their place, in the common code. The calendar's first request at a start gets that answer, so a remembered login of someone who left the notice step comes back to it ([CP-007/US-4.AC-6](CP-007.md#us-4-ac-6)).
- **Alternatives:** Asking for the profile at every start before anything is shown (every user waits for one more request, and a lost connection would end the session); a mark in the browser that the step is open (a second truth next to the server's).
- **Consequences:** The calendar's empty frame can be seen for a moment before the step. The API refuses all data until then, as since ARCH-004 [D-4](#d-4). The phone apps have the same gap today and get the fix with their next build.

### <a id="d-6"></a>D-6: Apple and Google return to /app/
- **Decision:** The web client's return address in Cognito changes from `https://<host>/` to `https://<host>/app/`, in the same deployment as the move. Only the new one is registered. The web app's fallback without a setting is the page's own folder. The sign-in start page stays at `/sign-in-start.html`, where the installed phone apps look for it and where Cognito's sign-out address points; with nothing to do it now goes to `/app/`. The pending sign-in stays in the tab's own storage.
- **Alternatives:** Keeping the old address registered too: a sign-in from a tab opened before the deployment would then return to the home page and end there, which helps nobody, and the address would have to be removed later.
- **Consequences:** A sign-in under way at the deployment fails and is started again (out of scope in CP-007). Apple's and Google's own settings don't change: they return to `auth.fiare.app`. The phone apps return to `fiare://auth/callback` as before ([CP-007/US-5.AC-3](CP-007.md#us-5-ac-3)).

### <a id="d-7"></a>D-7: The app's address as a setting of its own, before the move
- **Decision:** The first task adds the app's address (§3.1) with the value of today, the root, and changes every browser test that opens the app to use it. A later task gives it the value `/app/` together with the move. Tests of the privacy notice and of `/about` keep `WebAppUrl`. The local stand-in serves the same addresses as CloudFront: the home page at the top and the app in `/app/`.
- **Alternatives:** Changing the meaning of `WebAppUrl`: it also builds the privacy link and the API's allowed origin, which must not get a path.
- **Consequences:** BRF-006's tests keep working on the shared dev before and after the move, as long as they use the setting.

### <a id="d-8"></a>D-8: Security headers for everything at the web address
- **Decision:** CloudFront sends one set of headers with every file: a content security policy, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and `Strict-Transport-Security`. The policy allows scripts only from the own address, WebAssembly, and the two inline scripts of the home page and the start page by their hashes, which the CDK computes from the files. Connections go only to the own address, the API, Cognito in eu-central-1 and the sign-in address; pictures and fonts only from the own address or from memory; no frames, no plugins, no forms to other places. Inline styles stay allowed, because the pages and Compose use them.
- **Alternatives:** No policy, as today: acceptable for a login that ends with the tab, less so for one of 30 days. A policy per path: two behaviours to keep in step.
- **Consequences:** A script smuggled in can't run or send anything out. A policy that is too strict would stop the app, so it goes to dev in a task of its own and the browser tests run against it there before prod.

## 5. Data model

### 5.1 Entities
None added or changed.

### 5.2 Storage design
On the server nothing changes. In the browser: the four keys of §3.1 in `localStorage`, in place of three in `sessionStorage`. The drafts (ARCH-005 [D-5](#d-5)) stay where they are, under the same address, so they survive the move.

### 5.3 Access patterns
| Query | Served by |
|---|---|
| Does this browser remember a login? | `fitness.auth.endsAt`, read by the home page's script and by the token storage |

## 6. API contract
No operation is added, changed or removed; `ARCH-007.openapi.yaml` has no paths. The app keeps using RevokeToken and the refresh of Cognito as today.

## 7. Business rule enforcement
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-007/BR-1](CP-007.md#br-1) | [COMP-8](#comp-8) | The home page's script ([D-2](#d-2)) |
| [CP-007/BR-2](CP-007.md#br-2) | [COMP-1](#comp-1), [COMP-4](#comp-4) | The end next to the token ([D-3](#d-3)); Cognito refuses the refresh token after 30 days, after a log-out and after a deletion |
| [CP-007/BR-3](CP-007.md#br-3) | [COMP-1](#comp-1), [COMP-3](#comp-3) | One set of keys per browser; tabs follow it ([D-4](#d-4)) |
| [CP-007/BR-4](CP-007.md#br-4) | [COMP-8](#comp-8) | One file for both addresses; the script acts only at `/` ([D-2](#d-2)) |
| [CP-004/BR-5](../social-sign-in/CP-004.md#br-5) (no data before the notice is accepted), which CP-007 cites and `check_architecture.py` reads as `CP-007/BR-5` | [COMP-2](#comp-2), [COMP-6 of ARCH-004](../social-sign-in/ARCH-004.md#comp-6) | The API refuses as today; the app shows the step ([D-5](#d-5)) |

## 8. Non-functional requirements
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-007/NFR-1](CP-007.md#nfr-1) | One HTML file, one font and three WebP pictures ([D-2](#d-2)) | Browser test that adds up the downloads and looks for files under `/app/` |
| [CP-007/NFR-2](CP-007.md#nfr-2) | Colours and type of the theme file; headings, text alternatives, visible focus | Accessibility scan of the page in the browser tests; the theme check; a screen-reader pass before release |
| [CP-007/NFR-3](CP-007.md#nfr-3) | No cookie, no other host; the policy of [D-8](#d-8) forbids one | Browser test that records cookies and requests |
| [CP-007/NFR-4](CP-007.md#nfr-4) | The token is sent only to Cognito, in the body of an HTTPS request; log-out revokes it; no log line holds it (as ARCH-001) | Browser tests of the page addresses and of a log-out followed by a refresh with the old token; log review; two review agents |
| [CP-007/NFR-5](CP-007.md#nfr-5) | Only features that all four browsers have had for years (`localStorage`, storage event, WebP); the redirect of [D-1](#d-1) | The browser matrix in Chromium, Firefox, WebKit and Edge; Safari and the previous versions by hand at release |
| [CP-007/NFR-6](CP-007.md#nfr-6) | No new service (§11.1); tests use the fixed accounts (§11.2) | §11; the monthly cost review |
| [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7) (accessibility) and [CP-001/NFR-8](../../archive/fitness-tracker/CP-001.md#nfr-8) (no secrets in logs), which CP-007 cites and `check_architecture.py` reads as `CP-007/NFR-7` and `CP-007/NFR-8` | As [CP-007/NFR-2](CP-007.md#nfr-2) and [CP-007/NFR-4](CP-007.md#nfr-4) | As there |

## 9. Security
- **What is new at risk:** the refresh token stays on disk in the browser profile for up to 30 days. Someone who uses the same profile is logged in, as on every site that remembers a login; "Log out" ends it. Someone who can run a script on fiare.app could take it: no script of others is on any page, text from users is drawn and never run, and [D-8](#d-8) closes the rest.
- **After a log-out** the refresh token is revoked at Cognito and removed from the browser. Without a connection it is only removed. An access token in memory is dropped; it would end within the hour.
- **No open redirect:** the script and the start page know only the fixed address `/app/`; the `/app` rule only adds the slash.
- **Addresses:** the return from Apple or Google carries a one-time code, never a token, and the app removes it from the address, as since ARCH-004.
- **Personal data:** the notice says what the browser keeps and for how long, with a new version date (§3.2). Accounts that accepted an earlier version are not asked again.

## 10. Environments and delivery
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and browser tests, shared with BRF-006 | The existing run: the stack first, then the web build |
| prod | Users | The same run after the tech lead's approval, started by the PM |

Order of the work: (1) the app's address as a setting ([D-7](#d-7)); (2) the remembered login, the tabs and the notice step, which work at the root too; (3) the security headers; (4) the home page's content and the privacy notice; (5) the move with the return address, last.

**During the move** the stack is updated some minutes before the web files are uploaded. In between, `/app/` is not found and the root shows the earlier `/about` page. This happens once on dev and once on prod. No setup by a human, no secret, no console step at Google or Apple. After prod, the PM looks at Google's branding page once ([CP-007/US-6.AC-3](CP-007.md#us-6-ac-3)).

BRF-006 also needs a new privacy notice version: whichever Brief reaches production second adds its text to the first one's, with a new date.

## 11. Cost estimate
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| CloudFront, S3 | 1,000 visits to the home page × 1 MB, inside the free 1 TB; the function runs on every request already; response headers are free | $0 |
| Cognito | A remembered login refreshes tokens; billed per active user, not per refresh | $0 |
| **Added** | | **$0**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11 and ARCH-005 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev) | Browser tests of the remembered login and of the provider sign-in | Monthly active user, 10,000 free on Lite | $0 | The fixed accounts and the stand-in's fixed Apple and Google accounts; no new sign-up. Day 30 and the deleted account are proven with a set clock and a faked Cognito |
| CloudFront (dev) | The same runs | Requests and data, inside the free allowance | $0 | None needed |

## 12. Acceptance criteria covered outside the API
| Acceptance criteria | Covered by |
|---|---|
| [CP-007/US-1.AC-1](CP-007.md#us-1-ac-1), [CP-007/US-1.AC-2](CP-007.md#us-1-ac-2), [CP-007/US-1.AC-3](CP-007.md#us-1-ac-3), [CP-007/US-1.AC-4](CP-007.md#us-1-ac-4), [CP-007/US-1.AC-5](CP-007.md#us-1-ac-5), [CP-007/US-1.AC-6](CP-007.md#us-1-ac-6) | [COMP-8](#comp-8): the home page ([D-1](#d-1), [D-2](#d-2)) |
| [CP-007/US-2.AC-1](CP-007.md#us-2-ac-1), [CP-007/US-2.AC-3](CP-007.md#us-2-ac-3) | [COMP-8](#comp-8): the one button, a link to `/app/`; [COMP-3](#comp-3): the login screen as it is |
| CP-007/US-2.AC-2 | Removed in CP-007 version 2; nothing to build |
| [CP-007/US-3.AC-1](CP-007.md#us-3-ac-1), [CP-007/US-3.AC-4](CP-007.md#us-3-ac-4), [CP-007/US-3.AC-6](CP-007.md#us-3-ac-6) | [COMP-8](#comp-8): the address rules ([D-1](#d-1)) |
| [CP-007/US-3.AC-2](CP-007.md#us-3-ac-2), [CP-007/US-3.AC-3](CP-007.md#us-3-ac-3), [CP-007/US-3.AC-5](CP-007.md#us-3-ac-5), [CP-007/US-3.AC-7](CP-007.md#us-3-ac-7) | [COMP-3](#comp-3): the app in its folder, which never leaves it; dev's own accounts as today |
| [CP-007/US-4.AC-1](CP-007.md#us-4-ac-1), [CP-007/US-4.AC-2](CP-007.md#us-4-ac-2), [CP-007/US-4.AC-3](CP-007.md#us-4-ac-3) | [COMP-1](#comp-1): the remembered login ([D-3](#d-3)); [COMP-8](#comp-8): the script ([D-2](#d-2)) |
| [CP-007/US-4.AC-4](CP-007.md#us-4-ac-4) | [COMP-1](#comp-1), [COMP-3](#comp-3): the storage event ([D-4](#d-4)) |
| [CP-007/US-4.AC-5](CP-007.md#us-4-ac-5) | [COMP-1](#comp-1): Cognito refuses the refresh, the storage is cleared and the session ends before any data is loaded; [COMP-2](#comp-2): the existing message |
| [CP-007/US-4.AC-6](CP-007.md#us-4-ac-6) | [COMP-2](#comp-2): the notice step ([D-5](#d-5)); the API's refusal of ARCH-004 [D-4](#d-4) |
| [CP-007/US-4.AC-7](CP-007.md#us-4-ac-7) | [COMP-8](#comp-8): the privacy notice (§3.2); [COMP-2](#comp-2): its version in the app |
| [CP-007/US-5.AC-1](CP-007.md#us-5-ac-1), [CP-007/US-5.AC-2](CP-007.md#us-5-ac-2) | [COMP-4](#comp-4), [COMP-3](#comp-3): the return address ([D-6](#d-6)) |
| [CP-007/US-5.AC-3](CP-007.md#us-5-ac-3) | [COMP-8](#comp-8): `/sign-in-start.html` and `/privacy` stay; [COMP-4](#comp-4): the mobile client is untouched |
| [CP-007/US-6.AC-1](CP-007.md#us-6-ac-1), [CP-007/US-6.AC-2](CP-007.md#us-6-ac-2), [CP-007/US-6.AC-3](CP-007.md#us-6-ac-3) | [COMP-8](#comp-8): the same file at `/about` ([D-2](#d-2)) |

## 13. Risks
| Risk | Impact | Mitigation |
|---|---|---|
| The content security policy blocks something the app needs in one browser | The app doesn't start there | A task of its own, before the move; the browser tests on dev and the matrix in four browsers before prod |
| The first deployment step and the upload are some minutes apart (§10) | The app can't be opened for those minutes, once | Few users so far; the PM starts the prod run at a quiet moment |
| BRF-006's tests use the root address after the move | Its dev runs fail | The setting of [D-7](#d-7) lands first; the runs take turns on dev |
| Tests that recognise the web app by a script in the page take the home page for it (`ProdAddressesE2eProdTest`) | A check passes for the wrong page | The move's task changes them to look for the login screen at the app's address |
| Google checks `/about` again and misses something | The sign-in page loses the name Fiare | The part about Google data and the link to the notice stay, held by a test |
| The app's pictures grow old when the screens change | The home page shows an earlier look | The ui test that takes them can be run again; a change of those screens names it in its Plan |

## 14. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| | None | | | | |

## 15. Approval checklist
- [x] Decisions accepted (tech lead)
- [x] Every Change proposal acceptance criterion covered (§6 operations + §12)
- [x] §3.2 Screen texts complete: every screen the stories need, every control a user sees or a test finds (UI products)
- [x] Every business rule and NFR has an implementation and verification (§7, §8)
- [x] Cost estimate within the Change proposal's cost NFR
- [x] §11.2 lists every paid service development and tests use, with its estimate and guard (PM approves the spend)
- [x] Data files approved by their owner (e.g. PM for product content)
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-12-28 | AI (Claude, project thread) | Initial draft from CP-007 v2 and UXD-007 v1. Approved by Tiberiu Gradinariu (tech lead) on a decision card in the project thread, 2026-12-28 |
