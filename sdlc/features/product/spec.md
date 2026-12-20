---
type: feature_spec
feature: product
title: "Product"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001, CP-002]
---

# Product — Feature Spec

## 1. Purpose
What every feature shares: the theme and the API contract (theme.yaml, openapi.yaml in this folder), and the product-wide rules and requirements: speed, availability, cost, supported clients, accessibility, logging, data structure, language, and the dark theme every screen takes its colours from.

## 2. Stories and acceptance criteria

No stories of its own: these requirements apply to every feature.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-002/BR-1** | The muscle-group colours keep [CP-001/BR-5](../../artifacts/fitness-tracker/CP-001.md#br-5)'s order (chest, back, legs, shoulders, arms, core), one distinct colour each, and stay distinct from each other and from the dark background. | CP-002/US-1 |
| **CP-002/BR-2** | The app is dark only: there is no light theme and the device's light or dark setting is ignored. | CP-002/US-1 |
| **CP-002/BR-3** | Every colour of every screen comes from the theme; screen code writes no colour value of its own. | CP-002/US-1 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-1** | API response time for all user operations (performance) | p95 < 500 ms at expected load: 100 users × 4 workouts/week ([CP-001/Q-4](../../artifacts/fitness-tracker/CP-001.md#q-4)) | Load test |
| **CP-001/NFR-4** | AWS running cost (cost) | ≤ $10 / month at 100 users × 4 workouts/week ([CP-001/Q-4](../../artifacts/fitness-tracker/CP-001.md#q-4)); budget alert at 80% | AWS Budgets + monthly Cost Explorer review |
| **CP-001/NFR-5** | Backend availability (availability) | ≥ 99.5% monthly | AWS monitoring |
| **CP-001/NFR-6** | Supported clients (compatibility) | Android 8.0+, iOS 16+; latest 2 versions of Chrome, Safari, Firefox, Edge | Device/browser test matrix |
| **CP-001/NFR-7** | Web app meets WCAG 2.1 AA; mobile touch targets ≥ 48 dp; calendar dots distinguishable without colour (legend + labels in day view) (accessibility) | WCAG 2.1 AA | Automated a11y scan + manual review |
| **CP-001/NFR-8** | Errors logged with request id and user id (no passwords or tokens in logs) (observability) | 100% of 5xx errors logged | Log review in test |
| **CP-001/NFR-9** | All workout data retrievable per user as structured JSON via the API (future AI service, BRF-001 §7) (data structure) | Contract covers every glossary entity | API contract review in Architecture |
| **CP-001/NFR-10** | UI in English; dates and times in the device's locale and time zone (localisation) | — | Manual test |
| **CP-002/NFR-1** | The theme meets the accessibility baseline in the dark theme, the only one (accessibility) | Text contrast ≥ 4.5:1; controls, focus marks and meaningful graphics (muscle-group dots) ≥ 3:1 (WCAG 2.1) | Contrast computed by `check_ux.py` on the theme file |
| **CP-002/NFR-2** | The restyled screens keep [CP-001/NFR-7](../../artifacts/fitness-tracker/CP-001.md#nfr-7): WCAG 2.1 AA on the web, touch targets ≥ 48 dp, calendar dots distinguishable without colour (accessibility) | 0 violations found by the automated accessibility scan ([BRF-003/M-4](../../artifacts/visual-refresh/BRF-003.md#m-4)); every navigation bar entry ≥ 48 dp | Automated accessibility scan in every UI test run, as in TST-001, plus the manual screen-reader review before release |
| **CP-002/NFR-3** | No colour value is written in screen code outside the theme *(inferred)* (maintainability) | 0 colour values (baseline 21, `Color(0x…)`, `Color.White` and `Color.Black` in app/src/commonMain on 13 December 2026) | Check in the pipeline ([BRF-003/M-2](../../artifacts/visual-refresh/BRF-003.md#m-2)) |
| **CP-002/NFR-4** | The web app's download size after the restyle (performance) | At most 110% of its size before this Brief | Size of the web build measured before and after |

## 5. Out of scope
- AI suggestions, social features, nutrition or body tracking, wearables.
- A light theme, or following the device's light or dark setting.

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): performance, cost, availability, compatibility, accessibility, observability, data structure and localisation requirements.
- 2026-12-19 CP-002 (BRF-003): the dark theme (one theme, muscle-group colours, no colour outside it) and its accessibility, maintainability and download-size requirements.
