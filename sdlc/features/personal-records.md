---
type: feature_spec
feature: personal-records
title: "Personal records"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001]
---

# Personal records — Feature Spec

## 1. Purpose
Lifters see their best set for each exercise on the PR dashboard, computed from their current workouts.

## 2. Stories and acceptance criteria

### PR dashboard (CP-001/US-9)
As a lifter, I want to see my PR for every exercise, so that I can track progress.

- **CP-001/US-9.AC-1**: Given a user who has logged at least one set of an exercise, when they open the PR dashboard, then the exercise is listed with its PR set: weight, reps, set score and workout date.
- **CP-001/US-9.AC-2**: Given a user's only sets of squat are 100 kg × 5 (score 500) and 80 kg × 8 (score 640), when the PR dashboard is shown, then the squat PR is 80 kg × 8 (640) ([CP-001/BR-2](../artifacts/fitness-tracker/CP-001.md#br-2)).
- **CP-001/US-9.AC-3**: Given two sets with the same highest set score, when the PR is determined, then the earlier set is the PR (earliest workout date/time, then lowest set number) ([CP-001/BR-2](../artifacts/fitness-tracker/CP-001.md#br-2)).
- **CP-001/US-9.AC-4**: Given the PR set of an exercise is edited or its workout deleted, when the dashboard is next shown, then the PR is recalculated from the remaining data; an exercise with no remaining sets is not listed.
- **CP-001/US-9.AC-5**: Given the PR dashboard, when it opens, then exercises are sorted alphabetically and can be filtered by main muscle group.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-001/BR-1** | Set score = weight (kg) × reps. | CP-001/US-9 |
| **CP-001/BR-2** | PR of an exercise = the user's set with the highest set score for that exercise, over all their workouts. Ties: earliest workout date/time, then lowest set number. | CP-001/US-9 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| — | No NFR of its own; see platform | — | — |

## 5. Out of scope
- The top-score card and the PR ranking from the BRF-003 mockups.

## 6. Interfaces
- ARCH-001 API ([ARCH-001.openapi.yaml](../artifacts/fitness-tracker/ARCH-001.openapi.yaml)): `GET /personal-records` (listPersonalRecords).
- PRs screen: [UXD-002](../artifacts/visual-refresh/UXD-002.md) §3.

## 7. Tests
- TST-001: TC-9.1.1, TC-9.2.1, TC-9.2.2, TC-9.3.1, TC-9.3.2, TC-9.4.1, TC-9.4.2, TC-9.5.1

## 8. Change log
- 2026-12-19 CP-001 (BRF-001): PR dashboard, one PR per exercise.
