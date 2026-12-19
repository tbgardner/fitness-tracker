---
type: feature_spec
feature: workout-logging
title: "Workout logging"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001, CP-002]
---

# Workout logging — Feature Spec

## 1. Purpose
Lifters log a workout set by set, pick catalogue or custom exercises, see what they lifted last time while logging, and edit or delete past workouts. Every derived view (calendar, PRs, previous performance) follows the current data.

## 2. Stories and acceptance criteria

### Log a workout (CP-001/US-4)
As a lifter, I want to record a workout with every set, so that I have an accurate history.

- **CP-001/US-4.AC-1**: Given a logged-in user, when they create a workout with a date/time and at least one exercise with at least one set (reps, weight), and save, then the workout is stored and appears on the calendar on that date ([CP-001/US-8](../artifacts/fitness-tracker/CP-001.md#us-8)).
- **CP-001/US-4.AC-2**: Given a new workout, when the user opens it, then its date/time defaults to the current date and time in the user's time zone.
- **CP-001/US-4.AC-3**: Given a workout exercise with several sets, when the workout is saved and reopened, then the sets are shown numbered 1…n in the order they were entered.
- **CP-001/US-4.AC-4**: Given a set being entered, when reps is not a whole number from 1 to 100, or weight is not a number greater than 0 and at most 1000 kg with up to 2 decimals ([CP-001/BR-4](../artifacts/fitness-tracker/CP-001.md#br-4)), then the field shows an error and the workout cannot be saved.
- **CP-001/US-4.AC-5**: Given a workout with no exercises, or an exercise with no sets, when the user tries to save, then saving is blocked with a message naming what is missing ([CP-001/BR-7](../artifacts/fitness-tracker/CP-001.md#br-7)).
- **CP-001/US-4.AC-6**: Given a workout that already contains exercise X, when the user adds X again, then no second entry is created and the existing X entry is opened for adding sets ([CP-001/BR-8](../artifacts/fitness-tracker/CP-001.md#br-8)).
- **CP-001/US-4.AC-7**: Given the device has no connection (online-only, [BRF-001/Q-14](../artifacts/fitness-tracker/BRF-001.md#q-14)), when the user saves a workout, then an error says the workout was not saved, and everything entered stays on screen so the user can retry.
- **CP-001/US-4.AC-8**: Given a new workout, when the user sets its date/time to any moment in the past and saves, then it is saved and shown on the calendar on that past date.
- **CP-001/US-4.AC-9**: Given a new or edited workout, when the user sets its date/time later than the current time, then saving is blocked with "Workouts can't be dated in the future" ([CP-001/BR-10](../artifacts/fitness-tracker/CP-001.md#br-10)).
- **CP-001/US-4.AC-10**: Given a workout that already has 40 exercises, when the user tries to add another exercise, then it is not added and the message "A workout can have at most 40 exercises" is shown ([CP-001/BR-11](../artifacts/fitness-tracker/CP-001.md#br-11)).
- **CP-001/US-4.AC-11**: Given a workout exercise that already has 50 sets, when the user tries to add another set, then it is not added and the message "An exercise can have at most 50 sets" is shown ([CP-001/BR-11](../artifacts/fitness-tracker/CP-001.md#br-11)).

### See previous performance while logging (CP-001/US-5)
As a lifter, I want to see what I did last time on an exercise while I log it, so that I can decide whether to add weight or reps.

- **CP-001/US-5.AC-1**: Given the user has earlier workouts that include exercise X, when they add X to a workout, then the date and sets (set number, reps × weight) of the previous performance ([CP-001/BR-3](../artifacts/fitness-tracker/CP-001.md#br-3)) are shown side by side with the sets being entered.
- **CP-001/US-5.AC-2**: Given previous performance has 3 sets and the user enters 4, when the side-by-side view is shown, then rows are aligned by set number and set 4 has an empty previous-performance cell.
- **CP-001/US-5.AC-3**: Given the user has never logged exercise X before the workout's date, when they add X, then the previous-performance column shows "First time logging this exercise".
- **CP-001/US-5.AC-4**: Given the user edits a past workout dated D, when previous performance is shown, then it comes from the most recent workout before D that includes the exercise, not from later workouts ([CP-001/BR-3](../artifacts/fitness-tracker/CP-001.md#br-3)).

### Choose an exercise (CP-001/US-6)
As a lifter, I want to pick exercises quickly from a list, so that logging is fast.

- **CP-001/US-6.AC-1**: Given a user adding an exercise to a workout, when the exercise picker opens, then it lists all catalogue exercises and the user's own custom exercises, each with its main muscle group.
- **CP-001/US-6.AC-2**: Given the exercise picker, when the user types text or selects a muscle group filter, then only exercises whose name contains the text (case-insensitive) and whose main muscle group matches the filter are listed.
- **CP-001/US-6.AC-3**: Given any exercise, when the user views its details, then its main muscle group and, if set, its secondary muscle group are shown.
- **CP-001/US-6.AC-4**: Given the exercise catalogue approved by the PM in the Architecture step (about 60 exercises, drafted by AI), when any user opens the exercise picker, then exactly those catalogue exercises are listed, with at least one exercise for each of the six main muscle groups.

### Create a custom exercise (CP-001/US-7)
As a lifter, I want to add exercises that are not in the catalogue, so that I can log everything I do.

- **CP-001/US-7.AC-1**: Given a logged-in user, when they create an exercise with a name, a main muscle group and a secondary muscle group, then it is saved and immediately available in their exercise picker.
- **CP-001/US-7.AC-5**: Given a logged-in user, when they create an exercise with a name and a main muscle group but no secondary muscle group, then it is saved and immediately available in their exercise picker.
- **CP-001/US-7.AC-2**: Given user A created custom exercise X, when user B opens the exercise picker or requests X through the API, then X is not listed or returned ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-3**: Given a catalogue or own custom exercise named "Bench Press", when the user creates a custom exercise named "bench press", then creation is blocked with "An exercise with this name already exists" ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-4**: Given the create-exercise form, when a secondary muscle group is set and it is the same as the main muscle group, then creation is blocked with "Secondary muscle group must differ from the main one".
- **CP-001/US-7.AC-6**: Given a catalogue or own custom exercise named "Bench Press", when the user creates a custom exercise named " bench press " (one space before and one after), then creation is blocked with "An exercise with this name already exists" ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-7**: Given a catalogue or own custom exercise named "Bench Press", and no exercise named "Bench  Press", when the user creates a custom exercise named "Bench  Press" (two spaces between the words), then it is saved and immediately available in their exercise picker ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-8**: Given a logged-in user with no exercise named "Landmine Press", when they create a custom exercise named " Landmine Press " (one space before and one after) with a main muscle group, then it is saved, and their exercise picker lists it as "Landmine Press" ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-9**: Given the create-exercise form, when the name is empty or only whitespace (for example three spaces, or one tab), then creation is blocked with a message naming what is missing ([CP-001/BR-6](../artifacts/fitness-tracker/CP-001.md#br-6)).

### Edit a past workout (CP-001/US-10)
As a lifter, I want to correct a workout I logged, so that typos don't corrupt my history and PRs.

- **CP-001/US-10.AC-1**: Given a saved workout, when the user changes its date/time, adds or removes exercises, or adds, removes or changes sets, and saves, then the changes are stored, with the same validation as [CP-001/US-4.AC-4](../artifacts/fitness-tracker/CP-001.md#us-4-ac-4) to [CP-001/US-4.AC-6](../artifacts/fitness-tracker/CP-001.md#us-4-ac-6) [CP-001/US-4.AC-9](../artifacts/fitness-tracker/CP-001.md#us-4-ac-9), [CP-001/US-4.AC-10](../artifacts/fitness-tracker/CP-001.md#us-4-ac-10) and [CP-001/US-4.AC-11](../artifacts/fitness-tracker/CP-001.md#us-4-ac-11).
- **CP-001/US-10.AC-2**: Given an edited workout is saved, when the calendar, PR dashboard or previous performance is next shown, then they reflect the edited data ([CP-001/US-8.AC-5](../artifacts/fitness-tracker/CP-001.md#us-8-ac-5), [CP-001/US-9.AC-4](../artifacts/fitness-tracker/CP-001.md#us-9-ac-4)).
- **CP-001/US-10.AC-3**: Given a workout being edited, when the user removes its last exercise, then saving is blocked and the user is offered to delete the workout instead ([CP-001/US-11](../artifacts/fitness-tracker/CP-001.md#us-11)).

### Delete a workout (CP-001/US-11)
As a lifter, I want to delete a workout logged by mistake, so that it doesn't affect my history.

- **CP-001/US-11.AC-1**: Given a saved workout, when the user confirms deletion, then it no longer appears anywhere: calendar, workout lists, PRs, previous performance.
- **CP-001/US-11.AC-2**: Given the user chooses "Delete workout", when the action is triggered, then a confirmation dialog showing the workout's date is required before deletion.

### Previous performance in its own column (CP-002/US-4)
As a lifter, I want each set's previous performance in its own column next to the reps and weight I enter, so that I can compare at a glance.

- **CP-002/US-4.AC-1**: Given the user's most recent earlier workout has Barbell Bench Press set 1 of 5 reps × 105 kg and set 2 of 5 reps × 100 kg, when they add Barbell Bench Press to a new workout, then each set row has three separate columns: previous performance, reps and weight; set 1 shows "5 × 105" and set 2 shows "5 × 100" in the previous-performance column, and the previous workout's date is shown, as [CP-001/US-5.AC-1](../artifacts/fitness-tracker/CP-001.md#us-5-ac-1) requires.
- **CP-002/US-4.AC-2**: Given previous performance has 3 sets and the user enters 4, when the sets are shown, then the rows are aligned by set number and set 4 has an empty cell in the previous-performance column, as [CP-001/US-5.AC-2](../artifacts/fitness-tracker/CP-001.md#us-5-ac-2) requires.
- **CP-002/US-4.AC-3**: Given the user has never logged an exercise before the workout's date, when they add it, then the previous-performance column shows "First time logging this exercise", as [CP-001/US-5.AC-3](../artifacts/fitness-tracker/CP-001.md#us-5-ac-3) requires.
- **CP-002/US-4.AC-4**: Given a phone 360 dp wide and a set row with previous performance "5 × 105", when the log-workout screen is shown, then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-001/BR-3** | Previous performance of exercise X for a workout dated D = the sets of X in the user's latest workout dated before D that contains X, excluding the workout itself. | CP-001/US-5 |
| **CP-001/BR-4** | Reps: whole number 1–100. Weight: number > 0 and ≤ 1000 kg, max 2 decimals. *(proposed)* | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-6** | A custom exercise is visible only to its creator. Exercise names are unique per user across catalogue + that user's custom exercises. Two names are the same if they are equal after removing leading and trailing whitespace and ignoring letter case; whitespace inside a name is compared as it is (not collapsed). A custom exercise's name is saved and shown without leading and trailing whitespace; a name that is empty after that counts as missing. | CP-001/US-6, CP-001/US-7 |
| **CP-001/BR-7** | A workout has ≥ 1 workout exercise; a workout exercise has ≥ 1 set. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-8** | An exercise appears at most once per workout. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-9** | Calendar, PRs and previous performance are always derived from current workout data, never from stored snapshots. | CP-001/US-5, CP-001/US-8, CP-001/US-9 |
| **CP-001/BR-10** | A workout's date/time may be any moment up to the current time; never in the future. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-11** | A workout has at most 40 workout exercises; a workout exercise has at most 50 sets. | CP-001/US-4, CP-001/US-10 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| — | No NFR of its own; see platform | — | — |

## 5. Out of scope
- Units other than kg.
- Editing or deleting custom exercises after creation.
- Routines or templates, cardio, timed or bodyweight-only exercises, offline logging.

## 6. Interfaces
- ARCH-001 API ([ARCH-001.openapi.yaml](../artifacts/fitness-tracker/ARCH-001.openapi.yaml)): `GET /exercises` (listExercises), `POST /exercises` (createExercise), `GET /exercises/{exerciseId}/previous-performance` (getPreviousPerformance), `GET /workouts` (listWorkouts), `POST /workouts` (createWorkout), `GET /workouts/{workoutId}` (getWorkout), `PUT /workouts/{workoutId}` (updateWorkout), `DELETE /workouts/{workoutId}` (deleteWorkout).
- Exercise catalogue: [ARCH-001-catalogue.yaml](../artifacts/fitness-tracker/ARCH-001-catalogue.yaml).
- Log workout screen and its previous-performance column: [UXD-002](../artifacts/visual-refresh/UXD-002.md) §3, [ARCH-002 D-8](../artifacts/visual-refresh/ARCH-002.md#d-8).

## 7. Tests
- TST-001: TC-4.1.1, TC-4.2.1, TC-4.3.1, TC-4.4.1, TC-4.4.2, TC-4.4.3, TC-4.5.1, TC-4.6.1, TC-4.6.2, TC-4.7.1, TC-4.8.1, TC-4.9.1, TC-4.9.2, TC-4.9.3, TC-4.10.1, TC-4.10.2, TC-4.11.1, TC-4.11.2, TC-5.1.1, TC-5.2.1, TC-5.3.1, TC-5.3.2, TC-5.4.1, TC-6.1.1, TC-6.2.1, TC-6.2.2, TC-6.3.1, TC-6.4.1, TC-7.1.1, TC-7.2.1, TC-7.3.1, TC-7.3.2, TC-7.3.3, TC-7.4.1, TC-7.5.1, TC-7.6.1, TC-7.6.2, TC-7.6.3, TC-7.6.4, TC-7.7.1, TC-7.8.1, TC-7.9.1, TC-7.9.2, TC-10.1.1, TC-10.1.2, TC-10.2.1, TC-10.3.1, TC-11.1.1, TC-11.2.1
- TST-002: TC-4.1.1, TC-4.2.1, TC-4.3.1, TC-4.4.1, TC-4.4.2

## 8. Change log
- 2026-12-19 CP-001 (BRF-001): logging, previous performance, exercise picker, custom exercises, editing and deleting workouts.
- 2026-12-19 CP-002 (BRF-003): previous performance in its own column while logging.
