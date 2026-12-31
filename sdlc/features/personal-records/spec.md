---
type: feature_spec
feature: personal-records
title: "Personal records"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-005]
---

# Personal records — Feature Spec

## 1. Purpose
Lifters see their best set for each exercise on the PR dashboard, computed from their current workouts. A bodyweight exercise's record counts its added weight, and a record without added weight shows its reps only.

## 2. Stories and acceptance criteria

### PR dashboard (CP-001/US-9)
As a lifter, I want to see my PR for every exercise, so that I can track progress.

- **CP-001/US-9.AC-2**: Given a user's only sets of squat are 100 kg × 5 (score 500) and 80 kg × 8 (score 640), when the PR dashboard is shown, then the squat PR is 80 kg × 8 (640) ([CP-001/BR-2](../../archive/fitness-tracker/CP-001.md#br-2)).
- **CP-001/US-9.AC-4**: Given the PR set of an exercise is edited or its workout deleted, when the dashboard is next shown, then the PR is recalculated from the remaining data; an exercise with no remaining sets is not listed.
- **CP-001/US-9.AC-5**: Given the PR dashboard, when it opens, then exercises are sorted alphabetically and can be filtered by main muscle group.

### Log bodyweight exercises (CP-005/US-4)
As a lifter who trains with body weight, I want to log reps alone or with added weight, so that my history is true.

- **CP-005/US-4.AC-7**: Given a user whose only Pull-Up sets are 8 reps and 12 reps, both with added weight 0, when the PR dashboard is shown, then the Pull-Up PR is the set of 12 reps ([CP-005/BR-4](../../artifacts/logging-and-calendar/CP-005.md#br-4)).
- **CP-005/US-4.AC-8**: Given a user whose only Pull-Up sets are 12 reps with added weight 0 and 5 reps with added weight 10, when the PR dashboard is shown, then the Pull-Up PR is the set of 5 reps with 10 kg (score 50).
- **CP-005/US-4.AC-9**: Given two sets of an exercise with the same highest set score, when the PR is determined, then when that score is above 0, the earlier set is the PR (earliest workout date/time, then lowest set number); when it is 0, the set with more reps is the PR, and the earlier one if the reps are equal too ([CP-005/BR-4](../../artifacts/logging-and-calendar/CP-005.md#br-4)).
- **CP-005/US-4.AC-10**: Given a user who has logged at least one set of an exercise, when they open the PR dashboard, then the exercise is listed with its PR set: weight, reps, set score and workout date; when the set has added weight 0, it shows "12 reps" (for 12 reps) and the workout date, without a weight and a set score.

### Log drop sets (CP-005/US-5)
As a lifter who does drop sets, I want to link a drop to the set before it, so that my log shows what I did.

- **CP-005/US-5.AC-7**: Given a user whose only Lat Pulldown sets are 5 × 60 and its drop 10 × 40, when the PR dashboard is shown, then the PR is the drop, 10 × 40 (score 400).

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-001/BR-1** | Set score = weight (kg) × reps. | CP-001/US-9 |
| **CP-005/BR-4** | PR of an exercise = the user's set with the highest set score ([CP-001/BR-1](../../archive/fitness-tracker/CP-001.md#br-1)) for that exercise, over all their workouts, drops included; a bodyweight exercise's score uses the added weight. Ties: if the score is 0, most reps first; then earliest workout date/time, then lowest set number. | [CP-005/US-4](../../artifacts/logging-and-calendar/CP-005.md#us-4), [CP-005/US-5](../../artifacts/logging-and-calendar/CP-005.md#us-5) |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| — | No NFR of its own; see platform | — | — |

## 5. Out of scope
- The top-score card and the PR ranking from the BRF-003 mockups.
- Showing on the PR dashboard that a PR was a drop.

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): PR dashboard, one PR per exercise.
- 2026-12-31 CP-005 (BRF-005): the PRs of bodyweight exercises and drops, the tie order when the score is 0, and a record without added weight shown by its reps.
