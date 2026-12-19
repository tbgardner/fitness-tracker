---
type: feature_spec
feature: platform
title: "Platform qualities"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001]
---

# Platform qualities — Feature Spec

## 1. Purpose
The qualities every feature shares: speed, availability, cost, supported clients, accessibility, logging, data structure and language.

## 2. Stories and acceptance criteria

No stories of its own: these requirements apply to every feature.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| — | No rule of its own | — |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-1** | API response time for all user operations (performance) | p95 < 500 ms at expected load: 100 users × 4 workouts/week ([CP-001/Q-4](../artifacts/fitness-tracker/CP-001.md#q-4)) | Load test |
| **CP-001/NFR-4** | AWS running cost (cost) | ≤ $10 / month at 100 users × 4 workouts/week ([CP-001/Q-4](../artifacts/fitness-tracker/CP-001.md#q-4)); budget alert at 80% | AWS Budgets + monthly Cost Explorer review |
| **CP-001/NFR-5** | Backend availability (availability) | ≥ 99.5% monthly | AWS monitoring |
| **CP-001/NFR-6** | Supported clients (compatibility) | Android 8.0+, iOS 16+; latest 2 versions of Chrome, Safari, Firefox, Edge | Device/browser test matrix |
| **CP-001/NFR-7** | Web app meets WCAG 2.1 AA; mobile touch targets ≥ 48 dp; calendar dots distinguishable without colour (legend + labels in day view) (accessibility) | WCAG 2.1 AA | Automated a11y scan + manual review |
| **CP-001/NFR-8** | Errors logged with request id and user id (no passwords or tokens in logs) (observability) | 100% of 5xx errors logged | Log review in test |
| **CP-001/NFR-9** | All workout data retrievable per user as structured JSON via the API (future AI service, BRF-001 §7) (data structure) | Contract covers every glossary entity | API contract review in Architecture |
| **CP-001/NFR-10** | UI in English; dates and times in the device's locale and time zone (localisation) | — | Manual test |

## 5. Out of scope
- AI suggestions, social features, nutrition or body tracking, wearables.

## 6. Interfaces
- Architecture: [ARCH-001](../artifacts/fitness-tracker/ARCH-001.md) §8 (NFRs) and §10 (environments and delivery).

## 7. Tests
- TST-001 strategy (load test, accessibility scan, device and browser matrix).

## 8. Change log
- 2026-12-19 CP-001 (BRF-001): performance, cost, availability, compatibility, accessibility, observability, data structure and localisation requirements.
