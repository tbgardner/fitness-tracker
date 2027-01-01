---
type: feature_spec
feature: product
title: "Product"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-002, CP-003, CP-004, CP-005, CP-007, CP-006]
---

# Product — Feature Spec

## 1. Purpose
What every feature shares: the theme and the API contract (theme.yaml, openapi.yaml in this folder), the domain `fiare.app` and the addresses on it, and the product-wide rules and requirements: speed, availability, cost, supported clients, accessibility, logging, data structure, language, and the dark theme every screen takes its colours from.

## 2. Stories and acceptance criteria

The stories below are about the product's addresses and domain; the requirements apply to every feature.

### Reach Fiare at fiare.app (CP-003/US-1)
As a lifter (web), I want to open Fiare at `fiare.app`, so that I can remember, bookmark and share its address.

- **CP-003/US-1.AC-2**: Given the prod deployment, when a visitor opens `http://fiare.app`, then the browser is redirected to `https://fiare.app` and nothing of the web app is served over HTTP.
- **CP-003/US-1.AC-4**: Given the prod deployment, when a visitor opens `https://www.fiare.app` or `http://www.fiare.app`, then the browser is redirected to `https://fiare.app`, with no certificate error.
- **CP-003/US-1.AC-5**: Given the prod deployment, when a visitor opens `https://www.fiare.app/privacy?from=link` or `http://www.fiare.app/privacy?from=link`, then the browser is redirected to `https://fiare.app/privacy?from=link`, the same path and query, with no certificate error.

### See what Fiare does at fiare.app (CP-007/US-1)
As a visitor, I want to see at fiare.app what Fiare does, so that I can decide whether to sign up without creating an account first.

- **CP-007/US-1.AC-1**: Given the prod deployment and a browser that remembers no login, when a visitor opens `https://fiare.app`, then the home page is shown, not the login screen, and the browser reports a valid certificate for `fiare.app`.

### Open the web app at its own address (CP-007/US-3)
As a lifter who uses the web app, I want an address that always opens the app, so that I can bookmark it.

- **CP-007/US-3.AC-1**: Given the prod deployment and a browser that remembers no login, when someone opens the app address, `https://fiare.app/app`, then the login screen is shown.
- **CP-007/US-3.AC-2**: Given a verified user on the login screen at the app address, when they log in, then the Calendar shows their workouts, as in [CP-001/US-2.AC-1](../../archive/fitness-tracker/CP-001.md#us-2-ac-1), and the address still begins with `https://fiare.app/app`.
- **CP-007/US-3.AC-3**: Given a user who is logged in on a browser, when they reload the page at the app address, or open it from a bookmark, then the calendar is shown and nobody is asked to log in.
- **CP-007/US-3.AC-4**: Given the prod deployment, when someone opens `https://fiare.app/app/`, `http://fiare.app/app` or `https://www.fiare.app/app`, then the web app is shown at `https://fiare.app/app`, with or without a slash at the end, and with no certificate error.
- **CP-007/US-3.AC-5**: Given a logged-in user in the web app, when they log out, then the login screen is shown at the app address, not the home page.
- **CP-007/US-3.AC-6**: Given the dev deployment and a browser that remembers no login, when someone opens `https://dev.fiare.app`, and then `https://dev.fiare.app/app`, then the first shows the home page and the second the dev web app, both with a valid certificate, and the dev web app uses dev accounts and data only.
- **CP-007/US-3.AC-7**: Given a prod account that does not exist in dev, when someone logs in with it at `https://dev.fiare.app/app`, then the login fails with the generic error of [CP-001/US-2.AC-2](../../archive/fitness-tracker/CP-001.md#us-2-ac-2).

### The domain stays ours and within budget (CP-003/US-5)
As the PM, I want the domain to renew and its cost to be watched, so that the address doesn't lapse or surprise me.

- **CP-003/US-5.AC-1**: Given the domain registered, when the PM looks at its registration in the product's AWS account, then the account holds the registration and the DNS, and auto-renew is on.
- **CP-003/US-5.AC-2**: Given the certificates of the web address, `www.fiare.app`, the dev address and the API addresses, when the PM looks at them in the AWS account, then each is issued for its address and eligible for automatic renewal.
- **CP-003/US-5.AC-3**: Given the existing cost alert ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)), when AWS charges for the domain, its DNS or email, then the charge counts towards that alert's amount.
- **CP-003/US-5.AC-4**: Given the domain registered, when the PM reads the runbook, then it states the domain's renewal date and yearly fee, and that the cost alert is expected to fire in the month the fee is billed.

### Dev has its own address (CP-003/US-6)
As the PM, I want dev at its own address on the domain, so that I can check a domain change there before prod and never mistake dev for prod.

- **CP-003/US-6.AC-3**: Given a change to the domain's addresses or records that dev also has, when it is about to be deployed to prod, then the dev end-to-end tests have passed at the dev address with that change.

### The apps use addresses on the domain (CP-003/US-7)
As the PM, I want the apps and documents to name only addresses on the domain, so that re-creating an AWS resource breaks no link or installed app.

- **CP-003/US-7.AC-1**: Given prod builds of the Android app, the iOS app and the web app, when a logged-in user saves a workout, then every API request goes to the prod API address over HTTPS, and the workout is shown in the Calendar.
- **CP-003/US-7.AC-2**: Given dev builds of the Android app, the iOS app and the web app, when a logged-in user saves a workout, then every API request goes to the dev API address over HTTPS, and the workout is shown in the Calendar.
- **CP-003/US-7.AC-3**: Given the repository's files that configure, build, publish or document the product (tests and `sdlc/` records not counted), and the two store consoles, when they are searched at acceptance for an address the apps or users are given, then 0 generated addresses are found, and the README names `https://fiare.app`.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-002/BR-1** | The muscle-group colours keep [CP-001/BR-5](../../archive/fitness-tracker/CP-001.md#br-5)'s order (chest, back, legs, shoulders, arms, core), one distinct colour each, and stay distinct from each other and from the dark background. | CP-002/US-1 |
| **CP-002/BR-2** | The app is dark only: there is no light theme and the device's light or dark setting is ignored. | CP-002/US-1 |
| **CP-002/BR-3** | Every colour of every screen comes from the theme; screen code writes no colour value of its own. | CP-002/US-1 |
| **CP-003/BR-1** | Every address given to users, store listings and app builds is on the domain, never a generated address. | [CP-003/US-1](../../artifacts/custom-domain/CP-003.md#us-1), [CP-003/US-2](../../artifacts/custom-domain/CP-003.md#us-2), [CP-003/US-7](../../artifacts/custom-domain/CP-003.md#us-7) |
| **CP-003/BR-2** | Dev and prod have different addresses, and each serves only its own environment's accounts and data. | [CP-003/US-6](../../artifacts/custom-domain/CP-003.md#us-6), [CP-003/US-7](../../artifacts/custom-domain/CP-003.md#us-7) |
| **CP-003/BR-3** | A change to the domain's addresses or records that dev also has reaches prod only after it passed on dev. | [CP-003/US-6](../../artifacts/custom-domain/CP-003.md#us-6) |
| **CP-007/BR-1** | `https://fiare.app` leads to the app when the browser has a remembered login, and shows the home page otherwise. | [CP-007/US-1](../../artifacts/public-home-page/CP-007.md#us-1), [CP-007/US-4](../../artifacts/public-home-page/CP-007.md#us-4) |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-1** | API response time for all user operations (performance) | p95 < 500 ms at expected load: 100 users × 4 workouts/week ([CP-001/Q-4](../../archive/fitness-tracker/CP-001.md#q-4)) | Load test |
| **CP-001/NFR-4** | AWS running cost (cost) | ≤ $10 / month at 100 users × 4 workouts/week ([CP-001/Q-4](../../archive/fitness-tracker/CP-001.md#q-4)); budget alert at 80% | AWS Budgets + monthly Cost Explorer review |
| **CP-001/NFR-5** | Backend availability (availability) | ≥ 99.5% monthly | AWS monitoring |
| **CP-001/NFR-6** | Supported clients (compatibility) | Android 8.0+, iOS 16+; latest 2 versions of Chrome, Safari, Firefox, Edge | Device/browser test matrix |
| **CP-001/NFR-7** | Web app meets WCAG 2.1 AA; mobile touch targets ≥ 48 dp; calendar dots distinguishable without colour (legend + labels in day view) (accessibility) | WCAG 2.1 AA | Automated a11y scan + manual review |
| **CP-001/NFR-8** | Errors logged with request id and user id (no passwords or tokens in logs) (observability) | 100% of 5xx errors logged | Log review in test |
| **CP-001/NFR-9** | All workout data retrievable per user as structured JSON via the API (future AI service, BRF-001 §7) (data structure) | Contract covers every glossary entity | API contract review in Architecture |
| **CP-001/NFR-10** | UI in English; dates and times in the device's locale and time zone (localisation) | — | Manual test |
| **CP-002/NFR-1** | The theme meets the accessibility baseline in the dark theme, the only one (accessibility) | Text contrast ≥ 4.5:1; controls, focus marks and meaningful graphics (muscle-group dots) ≥ 3:1 (WCAG 2.1) | Contrast computed by `check_ux.py` on the theme file |
| **CP-002/NFR-2** | The restyled screens keep [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7): WCAG 2.1 AA on the web, touch targets ≥ 48 dp, calendar dots distinguishable without colour (accessibility) | 0 violations found by the automated accessibility scan ([BRF-003/M-4](../../archive/visual-refresh/BRF-003.md#m-4)); every navigation bar entry ≥ 48 dp | Automated accessibility scan in every UI test run, as in TST-001, plus the manual screen-reader review before release |
| **CP-002/NFR-3** | No colour value is written in screen code outside the theme *(inferred)* (maintainability) | 0 colour values (baseline 21, `Color(0x…)`, `Color.White` and `Color.Black` in app/src/commonMain on 13 December 2026) | Check in the pipeline ([BRF-003/M-2](../../archive/visual-refresh/BRF-003.md#m-2)) |
| **CP-002/NFR-4** | The web app's download size after the restyle (performance) | At most 110% of its size before this Brief | Size of the web build measured before and after |
| **CP-003/NFR-1** | The web address, dev address, API addresses, privacy-notice address and `www.fiare.app` (`source: answer:Q-3`) are served over HTTPS with a valid certificate (security) | 0 successful requests served over plain HTTP; 0 certificate errors | Automated test against dev and prod |
| **CP-003/NFR-3** | Added running cost of the domain, DNS and email, with the yearly fee spread over 12 months ([BRF-002/M-6](../../artifacts/custom-domain/BRF-002.md#m-6)); the total stays within [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4), also judged with the fee spread over 12 months, so the cost alert in the month the fee is billed is expected (`source: answer:Q-6`) (performance) | ≤ $3 / month | AWS bill review |
| **CP-003/NFR-6** | Cost added by automated tests of this change (performance) | $0 | Review of the Architecture's §11.2 |
| **CP-004/NFR-1** | Provider sign-in adds no cost beyond the product budget, and automated tests add none ([BRF-004 §7](../../artifacts/social-sign-in/BRF-004.md)) (cost) | AWS running cost ≤ $10 / month in total ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); $0 of identity-service charges per test run | Cost estimate in the Architecture, Cost Explorer review, review of the tests' accounts |
| **CP-004/NFR-2** | Provider keys and secrets are never in the repository or in logs; tokens and codes are never logged ([CP-001/NFR-8](../../archive/fitness-tracker/CP-001.md#nfr-8)) (security) | 0 secrets, tokens or codes found in the repository, pipeline logs and application logs | Secret scan in the pipeline, log review in the tests, review by two review agents |
| **CP-004/NFR-7** | Sign-in with Apple and with Google works on every client of [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6) (compatibility) | Android 8.0+, iOS 16+, latest 2 versions of Chrome, Safari, Firefox and Edge: every AC of [CP-004/US-1](../../artifacts/social-sign-in/CP-004.md#us-1) and [CP-004/US-2](../../artifacts/social-sign-in/CP-004.md#us-2) passes | Device and browser test matrix |
| **CP-005/NFR-5** | The changed screens keep [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7); drops, saving, "Not saved" and muscles are never shown by colour alone (accessibility) | 0 violations in the automated accessibility scan (WCAG 2.1 AA); touch targets ≥ 48 dp | Automated accessibility scan in every UI test run, manual screen-reader review before release |
| **CP-005/NFR-6** | The product stays inside its budget, and automated tests add no cost ([BRF-005 §7](../../artifacts/logging-and-calendar/BRF-005.md)) (cost) | AWS running cost ≤ $10 / month in total ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); $0 of identity-service charges per test run | Cost estimate in the Architecture, Cost Explorer review |
| **CP-007/NFR-1** | Data a browser downloads to show the whole home page on a first visit, app pictures included ([BRF-007/M-2](../../artifacts/public-home-page/BRF-007.md#m-2)) (performance) | ≤ 1 MB, and no file of the web app | Browser test that adds up the downloads |
| **CP-007/NFR-2** | The home page meets the baseline of [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7) and takes its colours and type from the approved theme ([CP-002/BR-3](../../archive/visual-refresh/CP-002.md#br-3)) (accessibility) | 0 violations in the automated accessibility scan (WCAG 2.1 AA) | Automated scan in the UI tests, manual screen-reader review before release |
| **CP-007/NFR-3** | The home page and `/about` track nobody (privacy) | 0 cookies set and 0 requests to other hosts | Browser test that records cookies and requests |
| **CP-007/NFR-4** | The remembered login never leaves the browser except to the sign-in service and the API over HTTPS, and never shows up in an address or a log ([CP-001/NFR-8](../../archive/fitness-tracker/CP-001.md#nfr-8)) (security) | 0 tokens in page addresses and in application logs; after a log-out the old login is refused | Tests of the addresses and of a log-out, log review, review by two review agents |
| **CP-007/NFR-5** | The home page, the app address and the remembered login work in every browser of [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6) (compatibility) | Every AC of [US-1](../../artifacts/public-home-page/CP-007.md#us-1) to [US-4](../../artifacts/public-home-page/CP-007.md#us-4) passes in the latest 2 versions of Chrome, Safari, Firefox and Edge | Browser test matrix |
| **CP-007/NFR-6** | The change adds no running cost beyond the product budget, and automated tests add none (cost) | AWS running cost ≤ $10 / month in total ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); $0 of identity-service charges per test run | Cost estimate in the Architecture, Cost Explorer review |
| **CP-006/NFR-3** | The changed screens keep [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7); the end of a rest is never shown by colour or movement alone (accessibility) | 0 violations in the automated accessibility scan (WCAG 2.1 AA); touch targets ≥ 48 dp; ≤ 3 flashes a second | Automated accessibility scan in every UI test run, UI test of the flash, manual screen-reader review before release |
| **CP-006/NFR-6** | The product stays inside its budget, and the rest alert uses no server (cost) | AWS running cost ≤ $10 / month in total ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); 0 requests to a server for a rest alert | Cost estimate in the Architecture, Cost Explorer review |

## 5. Out of scope
- AI suggestions, social features, nutrition or body tracking, wearables.
- A light theme, or following the device's light or dark setting.
- Publishing to Google Play or the App Store, and any change to the store listings other than the privacy-policy URL and the contact email.
- Visitor statistics, cookies or a cookie banner; a blog, a price list, a contact form or a second language ([CP-007](../../artifacts/public-home-page/CP-007.md)).
- Links to the App Store and Google Play: a roadmap item of its own, for once the apps are published.
- A page of its own for addresses that do not exist.
- Hints about the new address of the web app, and keeping what browsers hold from before the move to it.
- A redirect from, or other work on, the old `cloudfront.net` address.
- Keeping builds installed before the move working: the old API address may stop answering, and testers install a new build.
- Timed exercises, scheduling, reminders, recaps, leaderboards, and importing from photos.
- Progress on the login screens (a roadmap item of its own), and a store release (REL).

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): performance, cost, availability, compatibility, accessibility, observability, data structure and localisation requirements.
- 2026-12-19 CP-002 (BRF-003): the dark theme (one theme, muscle-group colours, no colour outside it) and its accessibility, maintainability and download-size requirements.
- 2026-12-31 CP-003 (BRF-002): the domain `fiare.app` for the web app, the privacy notice and the API, dev at its own address, the domain's cost and certificates, and the HTTPS and cost requirements.
- 2026-12-31 CP-004 (BRF-004): the cost, secrets and compatibility requirements of sign-in with Apple and Google.
- 2026-12-31 CP-005 (BRF-005): the accessibility and cost requirements of quicker logging and the clearer calendar.
- 2026-12-31 CP-007 (BRF-007): the home page at `https://fiare.app` and the web app at its own address, `https://fiare.app/app` (replaces CP-003/US-1.AC-1, CP-003/US-1.AC-3, CP-003/US-6.AC-1 and CP-003/US-6.AC-2), and its performance, accessibility, privacy, security, compatibility and cost requirements.
- 2026-12-31 CP-006 (BRF-006): the accessibility and cost requirements of the rest timer.
- 2026-12-31 FLC-166: the API contract's texts about the sign-in token, the privacy notice, `getWorkout` and `updateWorkout` say again what the consolidations dropped, and the empty month and the empty day have no button in the design's older text either; no behaviour changes.
