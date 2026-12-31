---
type: feature_spec
feature: calendar
title: "Workout calendar"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-002, CP-005]
---

# Workout calendar — Feature Spec

## 1. Purpose
Lifters see their workouts on a month calendar, marked by main muscle group, with today and an empty month marked, one "Log workout" button that starts a workout, the state of a save on its day, the selected day's sets on every platform, and on a wide web window the selected day beside the month.

## 2. Stories and acceptance criteria

### Workout calendar (CP-001/US-8)
As a lifter, I want a calendar coloured by muscle group, so that I see what I trained and when.

- **CP-001/US-8.AC-1**: Given a day with one or more workouts, when the user views the month containing it, then the day shows one dot per distinct main muscle group trained that day, in the colours and order of [CP-001/BR-5](../../archive/fitness-tracker/CP-001.md#br-5).
- **CP-001/US-8.AC-2**: Given a day with a chest-and-back workout (bench press main = chest, row main = back), when the month is shown, then that day shows exactly two dots: chest and back; secondary muscle groups produce no dots.
- **CP-001/US-8.AC-5**: Given a workout is edited or deleted ([CP-001/US-10](../../archive/fitness-tracker/CP-001.md#us-10), [CP-001/US-11](../../archive/fitness-tracker/CP-001.md#us-11)), when the calendar is next shown, then its dots reflect the current data.

### A button that starts a workout stays visible on the calendar (CP-002/US-3)
As a lifter, I want to start logging from a button that is always in view on the calendar, so that I don't have to look for it.

- **CP-002/US-3.AC-1**: Given a logged-in user on Calendar in a month whose days list workouts so that the screen needs scrolling, when they scroll to the end of the screen and back to the start, then a "Log workout" button is fully visible at every scroll position.

### Today and an empty month on the calendar (CP-002/US-5)
As a lifter, I want to see which day is today and an invitation when a month has no workout, so that I find my place and start logging.

- **CP-002/US-5.AC-1**: Given today is 2026-12-15 in the user's time zone, when the Calendar shows December 2026, then the day cell of 15 December is marked as today, in a way that does not rely on colour alone.
- **CP-002/US-5.AC-2**: Given today is 2026-12-15, when the Calendar shows November 2026 or January 2027, then no day cell is marked as today.
- **CP-002/US-5.AC-4**: Given the user has at least one workout in December 2026, when the Calendar shows December 2026, then the message "No workouts this month" is not shown.

### Month and day side by side in a wide browser window (CP-002/US-6)
As a lifter on a desktop browser, I want the calendar month and the selected day's workout side by side, so that I don't scroll to see them.

- **CP-002/US-6.AC-1**: Given a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 5 exercises of 3 sets each, and the user has selected 2026-03-08, when march 2026 is shown, then the whole month and the whole workout of 2026-03-08 are visible side by side without scrolling ([BRF-003/M-3](../../archive/visual-refresh/BRF-003.md#m-3), [CP-002/BR-4](../../archive/visual-refresh/CP-002.md#br-4)).
- **CP-002/US-6.AC-2**: Given the wide layout with March 2026 shown and workouts on 2026-03-08 and 2026-03-10, when the user clicks 2026-03-10, then the workouts of that day are listed next to the month, and each can be opened to view or edit, as [CP-001/US-8.AC-4](../../archive/fitness-tracker/CP-001.md#us-8-ac-4) requires.
- **CP-002/US-6.AC-3**: Given a logged-in user in a browser window 400 px wide, on Calendar, when the screen is shown, then the phone layout is used: the month and the selected day's workout are not side by side ([CP-002/BR-4](../../archive/visual-refresh/CP-002.md#br-4)).
- **CP-002/US-6.AC-4**: Given a logged-in user in the wide layout, today is 2026-12-15, and the user has just opened Calendar, when the screen is shown, then december 2026 is shown with 2026-12-15 selected, and the day panel shows that day's workouts.
- **CP-002/US-6.AC-5**: Given a logged-in user in a browser window of 1280 × 800 px, on Calendar, with a workout on 2026-03-08 that has 40 exercises ([CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11)), and the user has selected 2026-03-08, when march 2026 is shown, then the month stays fully visible and the day panel scrolls to show the whole workout; the rule "fully visible without scrolling" of [CP-002/US-6.AC-1](../../archive/visual-refresh/CP-002.md#us-6-ac-1) applies only to a workout of up to 5 exercises of 3 sets each.

### Keep a workout that isn't saved yet (CP-005/US-1)
As a lifter logging during training, I want to find my workout as I left it, so that I never enter it twice.

- **CP-005/US-1.AC-2**: Given a logged-in user on Calendar, when they choose the "Log workout" or "Continue workout" button, then without an unfinished workout, a new workout opens as [CP-001/US-4.AC-2](../../archive/fitness-tracker/CP-001.md#us-4-ac-2) describes, with the date and time of now, or, when a past day is selected in the month shown, with the date of that day and the time of now; with an unfinished workout, that workout opens with its own date and time, whichever day is selected.

### Save in the background (CP-005/US-3)
As a lifter, I want to be back on the calendar as soon as I save and to see how the save went, so that I'm not left waiting or guessing.

- **CP-005/US-3.AC-9**: Given a user who opens Calendar, or who is returned to it after saving a workout dated 2026-11-20 while the current month is December 2026, when the calendar is shown, then when it is opened, it shows the current month; after the save, it shows November 2026 with 2026-11-20 selected and the state of the save on that day. In both cases weeks start on Monday, with controls for the previous and next month and a colour legend.

### A day's sets on the calendar (CP-005/US-7)
As a lifter, I want to see a day's sets when I select it, so that I don't have to open the workout.

- **CP-005/US-7.AC-1**: Given a day with a workout of Back Squat, 5 × 100 and 5 × 105, on the Android app, the iOS app or the web app at any width, when the user selects the day, then the workouts of that day are listed, each with its time, its exercises and every set as reps × weight in order, and each can be opened to view or edit ([CP-001/US-10](../../archive/fitness-tracker/CP-001.md#us-10)).
- **CP-005/US-7.AC-2**: Given a selected day whose sets cannot be loaded, when the day is shown, then the workouts are listed with their exercises, an error message is shown, and each workout can still be opened.

### A calmer calendar header and one button (CP-005/US-8)
As a lifter, I want the month between two arrows and one button to start, so that the calendar is easy to read.

- **CP-005/US-8.AC-1**: Given the calendar shows December 2026, when the user looks at the header, then "December 2026" stands between two arrow buttons without the words "Previous month" and "Next month"; the arrows open November 2026 and January 2027, and a screen reader calls them "Previous month" and "Next month".
- **CP-005/US-8.AC-2**: Given the user has no workout in March 2027, when the calendar shows March 2027, then the message "No workouts this month" is shown without a button of its own, and the screen has exactly one "Log workout" button.
- **CP-005/US-8.AC-3**: Given the user has no workout in March 2027, when the calendar shows March 2027, then the month's days, the weekday headers, the month and year, the two arrow buttons and the legend are still shown, as [CP-005/US-3.AC-9](../../artifacts/logging-and-calendar/CP-005.md#us-3-ac-9) requires.
- **CP-005/US-8.AC-4**: Given a logged-in user in the wide layout with 2026-03-12 selected, a day on which they have no workout, when the day panel is shown, then it says that the day has no workout, without a button of its own, and the screen has exactly one "Log workout" button.
- **CP-005/US-8.AC-5**: Given the calendar on a phone or in the wide layout, when it is shown, at any scroll position, then the one "Log workout" button is at the bottom right, and the last line of the content can be scrolled clear of it.

### Use the width of a desktop window (CP-005/US-9)
As a lifter on a desktop browser, I want the workout screen to use my window, so that I see more of the workout at once.

- **CP-005/US-9.AC-2**: Given a browser window of 1280 × 800 px on Calendar, when a day with a workout is selected, then the month and the day panel together use the width next to the navigation, with no empty column beside them wider than 80 px, and [CP-002/US-6.AC-1](../../archive/visual-refresh/CP-002.md#us-6-ac-1) still holds.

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

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): month calendar with muscle-group dots and a day view.
- 2026-12-19 CP-002 (BRF-003): start-workout button, today mark, empty month, wide web layout.
- 2026-12-23 FLC-064: a new workout opened with a past day selected on the calendar is dated that day (CP-001 v8, CP-002 v5).
- 2026-12-31 CP-005 (BRF-005): the "Log workout" and "Continue workout" button, the state of a save on its day, the month after a save, the selected day's sets on every platform, the month between two arrows, the empty month and day without a button of their own, the wide calendar using the window's width.
