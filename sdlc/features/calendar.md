---
type: feature_spec
feature: calendar
title: "Workout calendar"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001, CP-002]
---

# Workout calendar — Feature Spec

## 1. Purpose
Lifters see their workouts on a month calendar, marked by main muscle group, with today and an empty month marked, a button that starts a workout, and on a wide web window the selected day's workout beside the month.

## 2. Stories and acceptance criteria

### Workout calendar (CP-001/US-8)
As a lifter, I want a calendar coloured by muscle group, so that I see what I trained and when.

- **CP-001/US-8.AC-1**: Given a day with one or more workouts, when the user views the month containing it, then the day shows one dot per distinct main muscle group trained that day, in the colours and order of [CP-001/BR-5](../artifacts/fitness-tracker/CP-001.md#br-5).
- **CP-001/US-8.AC-2**: Given a day with a chest-and-back workout (bench press main = chest, row main = back), when the month is shown, then that day shows exactly two dots: chest and back; secondary muscle groups produce no dots.
- **CP-001/US-8.AC-3**: Given the calendar screen, when it opens, then it shows the current month, weeks starting on Monday, with controls for previous/next month and a colour legend.
- **CP-001/US-8.AC-4**: Given a day with workouts, when the user taps/clicks the day, then the workouts of that day are listed with their exercises, and each can be opened to view or edit ([CP-001/US-10](../artifacts/fitness-tracker/CP-001.md#us-10)).
- **CP-001/US-8.AC-5**: Given a workout is edited or deleted ([CP-001/US-10](../artifacts/fitness-tracker/CP-001.md#us-10), [CP-001/US-11](../artifacts/fitness-tracker/CP-001.md#us-11)), when the calendar is next shown, then its dots reflect the current data.

### A button that starts a workout stays visible on the calendar (CP-002/US-3)
As a lifter, I want to start logging from a button that is always in view on the calendar, so that I don't have to look for it.

- **CP-002/US-3.AC-1**: Given a logged-in user on Calendar in a month whose days list workouts so that the screen needs scrolling, when they scroll to the end of the screen and back to the start, then a "Log workout" button is fully visible at every scroll position.
- **CP-002/US-3.AC-2**: Given a logged-in user on Calendar, when they choose "Log workout", then a new workout opens, as [CP-001/US-4.AC-2](../artifacts/fitness-tracker/CP-001.md#us-4-ac-2) describes, with the date and time of now.

### Today and an empty month on the calendar (CP-002/US-5)
As a lifter, I want to see which day is today and an invitation when a month has no workout, so that I find my place and start logging.

- **CP-002/US-5.AC-1**: Given today is 2026-12-15 in the user's time zone, when the Calendar shows December 2026, then the day cell of 15 December is marked as today, in a way that does not rely on colour alone.
- **CP-002/US-5.AC-2**: Given today is 2026-12-15, when the Calendar shows November 2026 or January 2027, then no day cell is marked as today.
- **CP-002/US-5.AC-3**: Given the user has no workout in March 2027, when the Calendar shows March 2027, then the message "No workouts this month" is shown, with a "Log workout" button next to it.
- **CP-002/US-5.AC-4**: Given the user has at least one workout in December 2026, when the Calendar shows December 2026, then the message "No workouts this month" is not shown.
- **CP-002/US-5.AC-5**: Given the user has no workout in March 2027, when the Calendar shows March 2027, then the month's days, the weekday headers, "Previous month", "Next month" and the legend are still shown, as [CP-001/US-8.AC-3](../artifacts/fitness-tracker/CP-001.md#us-8-ac-3) requires.

### Month and day side by side in a wide browser window (CP-002/US-6)
As a lifter on a desktop browser, I want the calendar month and the selected day's workout side by side, so that I don't scroll to see them.

- **CP-002/US-6.AC-1**: Given a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 5 exercises of 3 sets each, and the user has selected 2026-03-08, when march 2026 is shown, then the whole month and the whole workout of 2026-03-08 are visible side by side without scrolling ([BRF-003/M-3](../artifacts/visual-refresh/BRF-003.md#m-3), [CP-002/BR-4](../artifacts/visual-refresh/CP-002.md#br-4)).
- **CP-002/US-6.AC-2**: Given the wide layout with March 2026 shown and workouts on 2026-03-08 and 2026-03-10, when the user clicks 2026-03-10, then the workouts of that day are listed next to the month, and each can be opened to view or edit, as [CP-001/US-8.AC-4](../artifacts/fitness-tracker/CP-001.md#us-8-ac-4) requires.
- **CP-002/US-6.AC-3**: Given a logged-in user in a browser window 400 px wide, on Calendar, when the screen is shown, then the phone layout is used: the month and the selected day's workout are not side by side ([CP-002/BR-4](../artifacts/visual-refresh/CP-002.md#br-4)).
- **CP-002/US-6.AC-4**: Given a logged-in user in the wide layout, today is 2026-12-15, and the user has just opened Calendar, when the screen is shown, then december 2026 is shown with 2026-12-15 selected, and the day panel shows that day's workouts.
- **CP-002/US-6.AC-5**: Given a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 40 exercises ([CP-001/BR-11](../artifacts/fitness-tracker/CP-001.md#br-11)), and the user has selected 2026-03-08, when march 2026 is shown, then the month stays fully visible and the day panel scrolls to show the whole workout; the rule "fully visible without scrolling" of [CP-002/US-6.AC-1](../artifacts/visual-refresh/CP-002.md#us-6-ac-1) applies only to a workout of up to 5 exercises of 3 sets each.
- **CP-002/US-6.AC-6**: Given a logged-in user in the wide layout with 2026-03-12 selected, a day on which they have no workout, when the day panel is shown, then it shows a "Log workout" button and no other new text.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-001/BR-5** | Calendar colours and dot order (fixed): chest, back, legs, shoulders, arms, core — one distinct colour each, colour-blind-safe palette chosen in Architecture. | CP-001/US-8 |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| — | No NFR of its own; see platform | — | — |

## 5. Out of scope
- The month's workout count and "muscle groups this week" from the mockups.

## 6. Interfaces
- ARCH-001 API ([ARCH-001.openapi.yaml](../artifacts/fitness-tracker/ARCH-001.openapi.yaml)): `GET /workouts` (listWorkouts), `GET /workouts/{workoutId}` (getWorkout).
- Calendar screens: [UXD-002](../artifacts/visual-refresh/UXD-002.md) §3 (Calendar, Calendar empty month, Web calendar), [ARCH-002 D-4](../artifacts/visual-refresh/ARCH-002.md#d-4) and [D-6](../artifacts/visual-refresh/ARCH-002.md#d-6).

## 7. Tests
- TST-001: TC-8.1.1, TC-8.1.2, TC-8.1.3, TC-8.2.1, TC-8.3.1, TC-8.4.1, TC-8.5.1, TC-8.5.2
- TST-002: TC-3.1.1, TC-3.2.1, TC-5.1.1, TC-5.1.2, TC-5.1.3, TC-5.2.1, TC-5.3.1, TC-5.3.2, TC-5.4.1, TC-5.4.2, TC-5.5.1, TC-6.1.1, TC-6.1.2, TC-6.2.1, TC-6.3.1, TC-6.3.2, TC-6.4.1, TC-6.5.1, TC-6.6.1

## 8. Change log
- 2026-12-19 CP-001 (BRF-001): month calendar with muscle-group dots and a day view.
- 2026-12-19 CP-002 (BRF-003): start-workout button, today mark, empty month, wide web layout.
