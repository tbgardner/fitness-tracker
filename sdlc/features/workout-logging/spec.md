---
type: feature_spec
feature: workout-logging
title: "Workout logging"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-002, CP-005, CP-006]
---

# Workout logging — Feature Spec

## 1. Purpose
Lifters log a workout set by set, pick catalogue or custom exercises, see what they lifted last time while logging, and edit or delete past workouts. Every derived view (calendar, PRs, previous performance) follows the current data. What a user enters is kept on the device until it is saved or discarded, the next set appears by itself, a save runs behind the calendar, bodyweight exercises and drop sets can be logged, exercises are picked from cards with a muscle picture, and a wide browser window has a workout screen of its own. In a new workout, an optional rest timer starts a countdown with the exercise's rest time when a set is finished, and tells the user when it is over, in the app and, on a phone, with a rest alert; every exercise has a rest time, and a time the user changes is kept with their account. A saved workout shows the time since the set before.

## 2. Stories and acceptance criteria

### Log a workout (CP-001/US-4)
As a lifter, I want to record a workout with every set, so that I have an accurate history.

- **CP-001/US-4.AC-1**: Given a logged-in user, when they create a workout with a date/time and at least one exercise with at least one set (reps, weight), and save, then the workout is stored and appears on the calendar on that date ([CP-001/US-8](../../archive/fitness-tracker/CP-001.md#us-8)).
- **CP-001/US-4.AC-2**: Given a new workout, when the user opens it, then its date/time defaults to the current date and time in the user's time zone, or, when it is opened from the calendar with a past day selected in the month shown ([CP-001/US-8](../../archive/fitness-tracker/CP-001.md#us-8)), to that day at the current time.
- **CP-001/US-4.AC-3**: Given a workout exercise with several sets, when the workout is saved and reopened, then the sets are shown numbered 1…n in the order they were entered.
- **CP-001/US-4.AC-5**: Given a workout with no exercises, or an exercise with no sets, when the user tries to save, then saving is blocked with a message naming what is missing ([CP-001/BR-7](../../archive/fitness-tracker/CP-001.md#br-7)).
- **CP-001/US-4.AC-6**: Given a workout that already contains exercise X, when the user adds X again, then no second entry is created and the existing X entry is opened for adding sets ([CP-001/BR-8](../../archive/fitness-tracker/CP-001.md#br-8)).
- **CP-001/US-4.AC-8**: Given a new workout, when the user sets its date/time to any moment in the past and saves, then it is saved and shown on the calendar on that past date.
- **CP-001/US-4.AC-9**: Given a new or edited workout, when the user sets its date/time later than the current time, then saving is blocked with "Workouts can't be dated in the future" ([CP-001/BR-10](../../archive/fitness-tracker/CP-001.md#br-10)).
- **CP-001/US-4.AC-10**: Given a workout that already has 40 exercises, when the user tries to add another exercise, then it is not added and the message "A workout can have at most 40 exercises" is shown ([CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11)).
- **CP-001/US-4.AC-11**: Given a workout exercise that already has 50 sets, when the user tries to add another set, then it is not added and the message "An exercise can have at most 50 sets" is shown ([CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11)).

### See previous performance while logging (CP-001/US-5)
As a lifter, I want to see what I did last time on an exercise while I log it, so that I can decide whether to add weight or reps.

- **CP-001/US-5.AC-1**: Given the user has earlier workouts that include exercise X, when they add X to a workout, then the date and sets (set number, reps × weight) of the previous performance ([CP-001/BR-3](../../archive/fitness-tracker/CP-001.md#br-3)) are shown side by side with the sets being entered.
- **CP-001/US-5.AC-2**: Given previous performance has 3 sets and the user enters 4, when the side-by-side view is shown, then rows are aligned by set number and set 4 has an empty previous-performance cell.
- **CP-001/US-5.AC-3**: Given the user has never logged exercise X before the workout's date, when they add X, then the previous-performance column shows "First time logging this exercise".
- **CP-001/US-5.AC-4**: Given the user edits a past workout dated D, when previous performance is shown, then it comes from the most recent workout before D that includes the exercise, not from later workouts ([CP-001/BR-3](../../archive/fitness-tracker/CP-001.md#br-3)).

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
- **CP-001/US-7.AC-2**: Given user A created custom exercise X, when user B opens the exercise picker or requests X through the API, then X is not listed or returned ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-3**: Given a catalogue or own custom exercise named "Bench Press", when the user creates a custom exercise named "bench press", then creation is blocked with "An exercise with this name already exists" ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-4**: Given the create-exercise form, when a secondary muscle group is set and it is the same as the main muscle group, then creation is blocked with "Secondary muscle group must differ from the main one".
- **CP-001/US-7.AC-6**: Given a catalogue or own custom exercise named "Bench Press", when the user creates a custom exercise named " bench press " (one space before and one after), then creation is blocked with "An exercise with this name already exists" ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-7**: Given a catalogue or own custom exercise named "Bench Press", and no exercise named "Bench  Press", when the user creates a custom exercise named "Bench  Press" (two spaces between the words), then it is saved and immediately available in their exercise picker ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-8**: Given a logged-in user with no exercise named "Landmine Press", when they create a custom exercise named " Landmine Press " (one space before and one after) with a main muscle group, then it is saved, and their exercise picker lists it as "Landmine Press" ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).
- **CP-001/US-7.AC-9**: Given the create-exercise form, when the name is empty or only whitespace (for example three spaces, or one tab), then creation is blocked with a message naming what is missing ([CP-001/BR-6](../../archive/fitness-tracker/CP-001.md#br-6)).

### Edit a past workout (CP-001/US-10)
As a lifter, I want to correct a workout I logged, so that typos don't corrupt my history and PRs.

- **CP-001/US-10.AC-1**: Given a saved workout, when the user changes its date/time, adds or removes exercises, or adds, removes or changes sets, and saves, then the changes are stored, with the same validation as [CP-001/US-4.AC-4](../../archive/fitness-tracker/CP-001.md#us-4-ac-4) to [CP-001/US-4.AC-6](../../archive/fitness-tracker/CP-001.md#us-4-ac-6) [CP-001/US-4.AC-9](../../archive/fitness-tracker/CP-001.md#us-4-ac-9), [CP-001/US-4.AC-10](../../archive/fitness-tracker/CP-001.md#us-4-ac-10) and [CP-001/US-4.AC-11](../../archive/fitness-tracker/CP-001.md#us-4-ac-11).
- **CP-001/US-10.AC-2**: Given an edited workout is saved, when the calendar, PR dashboard or previous performance is next shown, then they reflect the edited data ([CP-001/US-8.AC-5](../../archive/fitness-tracker/CP-001.md#us-8-ac-5), [CP-001/US-9.AC-4](../../archive/fitness-tracker/CP-001.md#us-9-ac-4)).
- **CP-001/US-10.AC-3**: Given a workout being edited, when the user removes its last exercise, then saving is blocked and the user is offered to delete the workout instead ([CP-001/US-11](../../archive/fitness-tracker/CP-001.md#us-11)).

### Delete a workout (CP-001/US-11)
As a lifter, I want to delete a workout logged by mistake, so that it doesn't affect my history.

- **CP-001/US-11.AC-1**: Given a saved workout, when the user confirms deletion, then it no longer appears anywhere: calendar, workout lists, PRs, previous performance.
- **CP-001/US-11.AC-2**: Given the user chooses "Delete workout", when the action is triggered, then a confirmation dialog showing the workout's date is required before deletion.

### Previous performance in its own column (CP-002/US-4)
As a lifter, I want each set's previous performance in its own column next to the reps and weight I enter, so that I can compare at a glance.

- **CP-002/US-4.AC-1**: Given the user's most recent earlier workout has Barbell Bench Press set 1 of 5 reps × 105 kg and set 2 of 5 reps × 100 kg, when they add Barbell Bench Press to a new workout, then each set row has three separate columns: previous performance, reps and weight; set 1 shows "5 × 105" and set 2 shows "5 × 100" in the previous-performance column, and the previous workout's date is shown, as [CP-001/US-5.AC-1](../../archive/fitness-tracker/CP-001.md#us-5-ac-1) requires.
- **CP-002/US-4.AC-2**: Given previous performance has 3 sets and the user enters 4, when the sets are shown, then the rows are aligned by set number and set 4 has an empty cell in the previous-performance column, as [CP-001/US-5.AC-2](../../archive/fitness-tracker/CP-001.md#us-5-ac-2) requires.
- **CP-002/US-4.AC-3**: Given the user has never logged an exercise before the workout's date, when they add it, then the previous-performance column shows "First time logging this exercise", as [CP-001/US-5.AC-3](../../archive/fitness-tracker/CP-001.md#us-5-ac-3) requires.
- **CP-002/US-4.AC-4**: Given a phone 360 dp wide and a set row with previous performance "5 × 105", when the log-workout screen is shown, then the previous-performance, reps and weight columns of every set row are fully visible without scrolling sideways.

### Keep a workout that isn't saved yet (CP-005/US-1)
As a lifter logging during training, I want to find my workout as I left it, so that I never enter it twice.

- **CP-005/US-1.AC-1**: Given a new workout with Back Squat and the sets 5 × 100 and 5 × 105, not saved, when the user opens PRs in the navigation, or closes the app or the browser tab, and returns to the calendar on the same device, then the button that says "Log workout" says "Continue workout"; choosing it opens the workout with the same date and time, exercise and sets.
- **CP-005/US-1.AC-3**: Given a new workout opened from "Log workout", in which nothing was entered or changed, when the user leaves it, then nothing is kept, and the calendar says "Log workout".
- **CP-005/US-1.AC-4**: Given an unfinished workout that is open, when the user chooses "Discard workout" and confirms, then it is removed from the device, nothing is stored on the server, and the calendar says "Log workout"; when they cancel the confirmation, the workout stays as it was.
- **CP-005/US-1.AC-5**: Given a saved workout of 2026-12-08 in which the user changed a set from 5 × 100 to 5 × 105 without saving, when they leave it and select 2026-12-08 on the calendar, then the day still shows the saved 5 × 100 and says that the workout has unsaved changes; opening it shows 5 × 105 with "Save workout" and "Discard changes".
- **CP-005/US-1.AC-6**: Given a logged-in user with an unfinished workout or unsaved changes, when they choose "Log out", then they are asked to confirm that it will be discarded; confirming logs them out and removes it from the device, and cancelling keeps them logged in with everything kept.
- **CP-005/US-1.AC-7**: Given an unfinished workout of user A, whose session ended without "Log out", when user B logs in on the same device, and later user A logs in there again, then user B is never shown the workout, and user A finds it as they left it.
- **CP-005/US-1.AC-8**: Given a user with an unfinished workout, when they delete their account on that device, then the unfinished workout and any unsaved changes are removed from the device.
- **CP-005/US-1.AC-9**: Given an unfinished workout, and a saved workout of 2026-12-08, when the user changes a set of the saved workout and leaves it without saving, then both are kept: "Continue workout" opens the unfinished workout, and 2026-12-08 says that its workout has unsaved changes.
- **CP-005/US-1.AC-10**: Given unsaved changes to the workout of 2026-12-08, when the user makes a first change in another saved workout, then they are asked to save or discard the changes to the workout of 2026-12-08 first; until they choose, both workouts stay as they are.

### The next set appears by itself (CP-005/US-2)
As a lifter, I want the next set ready when I finish one, so that I don't tap "Add set" every time.

- **CP-005/US-2.AC-1**: Given Back Squat with one set, whose reps field holds 5 and whose weight field the user is typing 100 in, when they leave the weight field, then an empty set 2 appears below it, with no value copied from set 1.
- **CP-005/US-2.AC-2**: Given Pull-Up with one set, whose reps field the user is typing 8 in, when they leave the reps field, then an empty set 2 appears below it, and set 1 has added weight 0.
- **CP-005/US-2.AC-3**: Given the last set of an exercise has reps 5 and an empty weight, or reps 0, when the user leaves the field, then no set appears.
- **CP-005/US-2.AC-4**: Given an exercise with sets 1, 2 and 3 filled in and an empty set 4, when the user corrects set 1 and leaves the field, then no further set appears, as the last set is still empty.
- **CP-005/US-2.AC-5**: Given an exercise with 50 sets ([CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11)), when the user fills in set 50 and leaves the field, then no set appears and no message is shown.
- **CP-005/US-2.AC-6**: Given a set being entered that is not an empty set, when reps is not a whole number from 1 to 100, or the weight is not one that [CP-005/BR-2](../../artifacts/logging-and-calendar/CP-005.md#br-2) allows, then the field shows an error and the workout cannot be saved.
- **CP-005/US-2.AC-7**: Given an exercise with the sets 5 × 100 and 5 × 105, then an empty set, when the user saves the workout, then the workout is saved with two sets, and no error is shown for the empty one.
- **CP-005/US-2.AC-8**: Given an exercise that holds only empty sets, when the user saves the workout, then saving is blocked with the message for an exercise with no sets ([CP-001/US-4.AC-5](../../archive/fitness-tracker/CP-001.md#us-4-ac-5)).
- **CP-005/US-2.AC-9**: Given a workout with an exercise, when the log-workout screen is shown, then "Add set" and "Add exercise" each have a plus icon and the shape of a button, and "Add set" still adds an empty set.

### Save in the background (CP-005/US-3)
As a lifter, I want to be back on the calendar as soon as I save and to see how the save went, so that I'm not left waiting or guessing.

- **CP-005/US-3.AC-1**: Given a valid workout dated today, when the user chooses "Save workout", then the calendar is shown without waiting for the server, and today's cell shows that a workout is being saved, in a way that does not rely on colour alone.
- **CP-005/US-3.AC-2**: Given a workout that is being saved, when the server confirms it, then the saving mark goes, the day shows the workout's dots and its sets, and nothing of it is kept on the device as unfinished.
- **CP-005/US-3.AC-3**: Given the device has no connection, or the server answers with an error, when the user saves a workout, then the calendar shows the workout's day as "Not saved", with "Try again" and "Open workout"; everything entered stays on the device, and "Open workout" shows it with a message that says it was not saved.
- **CP-005/US-3.AC-4**: Given a workout that is "Not saved", and the connection is back, when the user chooses "Try again", then the day shows that it is being saved, and then the saved workout.
- **CP-005/US-3.AC-5**: Given a save that reached the server while its answer was lost, when the user chooses "Try again", then the workout exists once on the calendar and counts once in the PRs.
- **CP-005/US-3.AC-6**: Given a workout that is being saved, when the app or the browser tab is closed before the answer, and opened again, then the workout is shown either as saved or as "Not saved" with everything entered; it is never missing.
- **CP-005/US-3.AC-7**: Given a workout that is being saved, when the user looks for "Log workout", then the button is disabled until the save has ended; after a failed save it says "Continue workout" and opens the workout that is "Not saved".
- **CP-005/US-3.AC-8**: Given changes to a saved workout that the user saves without a connection, when the save fails, then the day still shows the workout as last saved, marked "Not saved", with "Try again" and "Open workout".

### Log bodyweight exercises (CP-005/US-4)
As a lifter who trains with body weight, I want to log reps alone or with added weight, so that my history is true.

- **CP-005/US-4.AC-1**: Given any user, when they open the exercise picker, then Pull-Up, Chin-Up, Dip and Push-Up are listed, and Weighted Pull-Up, Weighted Chin-Up and Weighted Dip are not.
- **CP-005/US-4.AC-2**: Given a new workout with Pull-Up, when the user enters 8 reps, leaves added weight as it is, and saves, then the workout is saved with one set of 8 reps and added weight 0.
- **CP-005/US-4.AC-3**: Given a new workout with Pull-Up, when the user enters 6 reps with added weight 10, and saves, then the set is saved and shown as "6 × 10".
- **CP-005/US-4.AC-4**: Given a saved Pull-Up set of 8 reps with added weight 0, when it is shown on the calendar or as previous performance, or its workout is opened, then on the calendar and as previous performance it reads "8 reps", with no weight; in the opened workout its reps field holds 8 and its added-weight field holds 0.
- **CP-005/US-4.AC-5**: Given a user who logged Weighted Pull-Up with 5 × 20 before this change, when they open that workout, or add Pull-Up to a new one, then the earlier set is unchanged and belongs to Pull-Up, also as previous performance and as PR.
- **CP-005/US-4.AC-6**: Given Back Squat or a custom exercise, when the user enters 5 reps and weight 0, and saves, then the weight field shows an error and the workout is not saved ([CP-005/BR-2](../../artifacts/logging-and-calendar/CP-005.md#br-2)).
- **CP-005/US-4.AC-11**: Given a user who made a custom exercise "Pull-Up" with logged sets before this change, when they open the exercise picker, then both their own Pull-Up and the catalogue's Pull-Up are listed and can be told apart, and each keeps its own history and PR.

### Log drop sets (CP-005/US-5)
As a lifter who does drop sets, I want to link a drop to the set before it, so that my log shows what I did.

- **CP-005/US-5.AC-1**: Given an exercise with the sets 8 × 60 and 6 × 40, when the user marks set 2 as a drop, then the two sets are shown together as a drop set, and stay numbered 1 and 2.
- **CP-005/US-5.AC-2**: Given a drop set of 8 × 60, 6 × 40 and 5 × 30, when the workout is saved and opened again, or its day is selected on the calendar, then the three sets are shown together as a drop set, in the same order.
- **CP-005/US-5.AC-3**: Given a set marked as a drop, when the user takes the mark off, then it is a set of its own again, with its reps and weight unchanged.
- **CP-005/US-5.AC-4**: Given the first set of an exercise, when it is shown, then it can't be marked as a drop.
- **CP-005/US-5.AC-5**: Given a drop set of sets 1, 2 and 3, when the user removes set 2, then the former set 3 is set 2 and a drop of set 1.
- **CP-005/US-5.AC-6**: Given a drop set of sets 1, 2 and 3, when the user removes set 1, then the former set 2 is set 1 and no drop, and the former set 3 is a drop of it.
- **CP-005/US-5.AC-8**: Given a set of 8 × 60, when the user marks the next set, 6 × 70, as a drop, then it is accepted: a drop may have any weight that [CP-005/BR-2](../../artifacts/logging-and-calendar/CP-005.md#br-2) allows.

### Exercise cards with a muscle picture (CP-005/US-6)
As a lifter, I want to see which muscles an exercise works while I pick it, so that a name I don't know still tells me something.

- **CP-005/US-6.AC-1**: Given the exercise picker, when it opens, then each exercise is a card with its name, its main muscle group in words, and a muscle picture with the main muscle group filled in and the secondary one, if set, lighter.
- **CP-005/US-6.AC-2**: Given a custom exercise with main muscle group back and secondary muscle group arms, when the exercise picker lists it, then its card has the muscle picture for back and arms.
- **CP-005/US-6.AC-3**: Given the cards, when the user searches for text or chooses a muscle group filter, then the cards are filtered as [CP-001/US-6.AC-2](../../archive/fitness-tracker/CP-001.md#us-6-ac-2) describes.
- **CP-005/US-6.AC-4**: Given a user with a screen reader, when they reach a card, then it reads the exercise's name, its main muscle group and, if set, its secondary muscle group; the picture adds no other text.

### Use the width of a desktop window (CP-005/US-9)
As a lifter on a desktop browser, I want the workout screen to use my window, so that I see more of the workout at once.

- **CP-005/US-9.AC-1**: Given a browser window of 1280 × 800 px and a workout with 2 exercises of 3 sets each, when the user opens it, then both exercises with all their sets are visible without scrolling, in the wide layout for workouts of the approved UX design.
- **CP-005/US-9.AC-3**: Given a workout being entered in a window of 1280 px, when the user makes the window 400 px wide, then the phone layout is shown and everything entered is still there.

### Turn the rest timer on or off (CP-006/US-1)
As a lifter, I want to choose whether a workout has a rest timer, so that it helps me while I train and stays out of the way when I enter a workout afterwards.

- **CP-006/US-1.AC-1**: Given a user who has never turned the rest timer on, when they open a new workout, then the rest timer is off, it can be turned on there, and finishing a set starts no rest.
- **CP-006/US-1.AC-2**: Given a user who turned the rest timer on in a workout on their phone and saved it, when they open their next new workout, on the phone or in the web app, then the rest timer is on; after they turn it off there, it is off in the new workout after that.
- **CP-006/US-1.AC-3**: Given a user whose rest timer was on in their last workout, when they open a saved workout, or a new workout from a day of last week on the calendar, then the rest timer is not offered, and finishing a set there starts no rest and records no set time ([CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1)).
- **CP-006/US-1.AC-4**: Given a current workout with the rest timer on and a rest running, when the user turns the rest timer off, then the rest ends without a flash and without a rest alert, and the set times recorded so far stay.
- **CP-006/US-1.AC-5**: Given a current workout with two finished sets and the rest timer off, when the user turns the rest timer on, then no rest starts for those two sets and they keep the set times they got when they were finished; the next set they finish starts a rest.
- **CP-006/US-1.AC-6**: Given a current workout with set times and a rest running, when the user changes its date to the day before yesterday and saves it, then the rest ends when the date is changed, and the workout is saved without set times ([CP-006/BR-1](../../artifacts/rest-timer/CP-006.md#br-1)).

### The rest starts by itself (CP-006/US-2)
As a lifter, I want the rest to start when I finish a set, so that I don't have to tap anything.

- **CP-006/US-2.AC-1**: Given a current workout with the rest timer on, and Back Squat with a rest time of 3:00, whose set 1 has 5 reps and whose weight field the user is typing 100 in, when they leave the weight field, then a rest of 3:00 starts and counts down, without a further tap; it didn't start at the "1" or the "10".
- **CP-006/US-2.AC-2**: Given the same workout, with 5 and 100 entered and the cursor still in the weight field, when the user locks the phone or switches to another app, then the rest starts at that moment.
- **CP-006/US-2.AC-3**: Given a rest of 3:00 that has run for 1 minute after set 2, when the user corrects the weight of set 1 or set 2 and leaves the field, then the rest goes on with 2:00 left, and no other rest starts.
- **CP-006/US-2.AC-4**: Given Pull-Up with an empty set, when the user enters 8 reps and leaves the reps field, and then enters 10 as added weight, then the rest starts when they leave the reps field, and entering the added weight doesn't start it again.
- **CP-006/US-2.AC-5**: Given a set with 5 reps and no weight, or with 0 reps, when the user leaves the field, then no rest starts.
- **CP-006/US-2.AC-6**: Given a rest of Back Squat with 1:10 left, when the user finishes a set of Dumbbell Fly, whose rest time is 1:00, then a rest of 1:00 replaces it, and only one rest alert comes, for the new rest ([CP-006/BR-2](../../artifacts/rest-timer/CP-006.md#br-2)).
- **CP-006/US-2.AC-7**: Given a rest running after set 1 of Lat Pulldown, and an empty set 2, when the user marks set 2 as a drop, and then finishes it, then the rest stops when set 2 is marked, without a flash or a rest alert, and a new rest starts when set 2 is finished.
- **CP-006/US-2.AC-8**: Given a rest running, when the user saves the workout, discards it or logs out, then the rest ends without a flash and without a rest alert.

### See and change the running rest (CP-006/US-3)
As a lifter, I want to see the time left and change this rest, so that I can go on sooner or rest longer when I need to.

- **CP-006/US-3.AC-1**: Given a rest running in a current workout, when the workout screen is shown, at any scroll position, on a phone 360 dp wide or in the wide layout, then the time left is visible in minutes and seconds and goes down every second, with "Skip", "Restart", "−15 s" and "+15 s"; the user can enter sets meanwhile, and the columns of every set row stay visible as [CP-002/US-4.AC-4](../../archive/visual-refresh/CP-002.md#us-4-ac-4) requires.
- **CP-006/US-3.AC-2**: Given a rest running with 1:20 left, when the user chooses "Skip", then the rest ends, the countdown goes, and there is no flash and no rest alert.
- **CP-006/US-3.AC-3**: Given Back Squat with a rest time of 3:00 and a rest with 1:20 left, or a rest that is over, when the user chooses "Restart", then a rest of 3:00 starts.
- **CP-006/US-3.AC-4**: Given Back Squat with a rest time of 3:00 and a rest with 1:20 left, when the user chooses "+15 s", and after that finishes the next set of Back Squat, then the first rest has 1:35 left, and the next rest is 3:00 again.
- **CP-006/US-3.AC-5**: Given a rest with 0:10 left, when the user chooses "−15 s", then the rest ends as with "Skip".
- **CP-006/US-3.AC-6**: Given a rest of 3:00 in a current workout, when the user closes the app or the browser tab after 30 seconds, and opens the workout again 1 minute later, then the rest is running with 1:30 left; if they return after 3 minutes instead, it is shown as over.

### Notice the end of the rest in the app (CP-006/US-4)
As a lifter with the app open, I want the screen to catch my eye when the rest is over, so that I start the next set on time.

- **CP-006/US-4.AC-1**: Given a rest that reaches 0:00 while the app is on screen, on Android, iOS or in the web app, when it is over, then the text "Rest over" takes the place of the countdown, that part of the screen flashes for at most 3 seconds and at most 3 times a second while the rest of the screen stays as it is, a phone vibrates once, no sound is played, and the phone shows no rest alert.
- **CP-006/US-4.AC-2**: Given a rest running, and the user on Calendar, PRs or Profile, when the rest is over, then "Rest over" is shown and flashes there too, and choosing it opens the workout.
- **CP-006/US-4.AC-3**: Given a device set to reduce motion, when a rest is over, then nothing flashes; "Rest over" is shown and a phone vibrates.
- **CP-006/US-4.AC-4**: Given a user with a screen reader, when a rest is over, then the screen reader says "Rest over"; while the rest runs, it reads the time left only when the user moves to it.
- **CP-006/US-4.AC-5**: Given a rest that is over, when the user finishes the next set, then "Rest over" goes and the new rest is shown.

### Notice the end of the rest with the phone locked (CP-006/US-5)
As a lifter who puts the phone down, I want the phone to tell me when the rest is over, so that I don't have to keep the app open.

- **CP-006/US-5.AC-1**: Given a rest running after set 2 of Back Squat, notifications allowed, and the phone locked, another app in use or Fiare closed, when the rest is over, with or without a connection, then the phone shows a rest alert that says "Rest over" and "Back Squat", with the sound and vibration that the phone's settings give it.
- **CP-006/US-5.AC-2**: Given a rest alert, when the user taps it, then the app opens the workout; a rest alert that wasn't tapped goes when the user opens the app or when the next rest starts.
- **CP-006/US-5.AC-3**: Given a phone on which Fiare has not asked for notifications yet, when the user turns the rest timer on, or opens a new workout in which it is already on, then the app says what the notifications are for, and the phone asks for permission; it never asks at another moment.
- **CP-006/US-5.AC-4**: Given a phone on which the user refused notifications, when a current workout with the rest timer on is shown, then the countdown and [CP-006/US-4](../../artifacts/rest-timer/CP-006.md#us-4) work, a line says that there is no alert while the app is closed, and it links to the phone's settings.
- **CP-006/US-5.AC-5**: Given the web app with a rest running, when the user turns to another tab and returns, then no notification was asked for or shown, and the countdown shows the right time left, or "Rest over" if it has passed.

### A rest time for each exercise (CP-006/US-6)
As a lifter, I want each exercise to have its own rest time that remembers my change, so that I set it once and not in every workout.

- **CP-006/US-6.AC-1**: Given a user without own rest times, in a current workout with the rest timer on, when they add Back Squat, Lat Pulldown and Dumbbell Fly, then the rest times next to them are 3:00, 2:00 and 1:00; every exercise of the catalogue has 3:00, 2:00 or 1:00, exactly as in the list that the PM approves in the Architecture.
- **CP-006/US-6.AC-2**: Given a custom exercise, made before or after this change, when the user adds it to a current workout with the rest timer on, then its rest time is 1:00.
- **CP-006/US-6.AC-3**: Given Back Squat with the predefined rest time of 3:00, when the user changes it to 2:00 next to the exercise, saves the workout, and adds Back Squat to a new workout, then its rest time is 2:00 there, and the rest times of other exercises are unchanged.
- **CP-006/US-6.AC-4**: Given a user who changed Back Squat to 2:00 on their phone, when they open the web app or a second phone with the same account and add Back Squat to a new workout, then its rest time is 2:00.
- **CP-006/US-6.AC-5**: Given an exercise with a rest time of 0:15, and another with 10:00, when the user changes them, then each change is 0:15, the first can't go lower and the second can't go higher ([CP-006/BR-3](../../artifacts/rest-timer/CP-006.md#br-3)).
- **CP-006/US-6.AC-6**: Given a phone without a connection, when the user changes Back Squat to 2:00, finishes a set, and later has a connection again with the app open, then the rest is 2:00, no error is shown, and the change is then kept with the account.
- **CP-006/US-6.AC-7**: Given user A with an own rest time of 2:00 for Back Squat, and user B without one, when the predefined rest time of Back Squat is changed from 3:00 to 2:30 on the server, and both open the app again without updating it, then user A has 2:00 and user B has 2:30 ([CP-006/BR-4](../../artifacts/rest-timer/CP-006.md#br-4)).
- **CP-006/US-6.AC-8**: Given a rest of Back Squat with 1:20 left, when the user changes the rest time next to Back Squat, then the running rest is unchanged, and the new rest time counts from the next rest.
- **CP-006/US-6.AC-9**: Given a workout in which the rest timer is off or not offered, when it is shown, then no rest times are shown next to the exercises.

### See the time between sets afterwards (CP-006/US-7)
As a lifter, I want to see in a saved workout how long I took between sets, so that I can compare it with what I planned.

- **CP-006/US-7.AC-1**: Given a current workout with the rest timer on, in which the user finished set 1 of Back Squat at 18:00:00, set 2 at 18:03:20 and set 3 at 18:06:50, when they save the workout and open it again, on Android, iOS or the web, then set 2 says "3:20 since set 1" and set 3 says "3:30 since set 2", and set 1 says nothing ([CP-006/Q-1](../../artifacts/rest-timer/CP-006.md#q-1), [CP-006/BR-5](../../artifacts/rest-timer/CP-006.md#br-5)).
- **CP-006/US-7.AC-2**: Given a workout whose sets have no set times, such as one saved before set times were recorded, when it is opened, then it looks as it does today, without times between sets.
- **CP-006/US-7.AC-3**: Given a set finished at 18:03:20, when the user corrects its weight at 18:05:00 and saves the workout, then its set time is still 18:03:20.
- **CP-006/US-7.AC-4**: Given the last set of Back Squat finished at 18:06:50 and the first set of Dumbbell Fly at 18:10:00, when the saved workout is opened, then the first set of Dumbbell Fly shows 3:10 and says that it is since the last set of Back Squat.
- **CP-006/US-7.AC-5**: Given a drop, and a set finished 75 minutes after the set before, when the saved workout is opened, then neither shows a time ([CP-006/BR-5](../../artifacts/rest-timer/CP-006.md#br-5)).
- **CP-006/US-7.AC-6**: Given a saved workout with set times, when the user changes a set's weight, adds a set and saves, then the earlier sets keep their set times, and the added set has none.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-001/BR-3** | Previous performance of exercise X for a workout dated D = the sets of X in the user's latest workout dated before D that contains X, excluding the workout itself. | CP-001/US-5 |
| **CP-001/BR-6** | A custom exercise is visible only to its creator. Exercise names are unique per user across catalogue + that user's custom exercises. Two names are the same if they are equal after removing leading and trailing whitespace and ignoring letter case; whitespace inside a name is compared as it is (not collapsed). A custom exercise's name is saved and shown without leading and trailing whitespace; a name that is empty after that counts as missing. | CP-001/US-6, CP-001/US-7 |
| **CP-001/BR-7** | A workout has ≥ 1 workout exercise; a workout exercise has ≥ 1 set. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-8** | An exercise appears at most once per workout. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-9** | Calendar, PRs and previous performance are always derived from current workout data, never from stored snapshots. | CP-001/US-5, CP-001/US-8, CP-001/US-9 |
| **CP-001/BR-10** | A workout's date/time may be any moment up to the current time; never in the future. | CP-001/US-4, CP-001/US-10 |
| **CP-001/BR-11** | A workout has at most 40 workout exercises; a workout exercise has at most 50 sets. | CP-001/US-4, CP-001/US-10 |
| **CP-005/BR-1** | What a user enters in a workout is kept on the device, for that account only, from the first entry until it is saved, discarded, or removed by "Log out", by deleting the account or by deleting the workout. Per account and device there is at most one unfinished workout and, next to it, the unsaved changes of at most one saved workout. Neither shows in the calendar's dots, the PRs or the previous performance. | [CP-005/US-1](../../artifacts/logging-and-calendar/CP-005.md#us-1), [CP-005/US-3](../../artifacts/logging-and-calendar/CP-005.md#us-3) |
| **CP-005/BR-2** | Reps: whole number 1–100. Weight: number > 0 and ≤ 1000 kg, max 2 decimals; for a bodyweight exercise, added weight: number ≥ 0 and ≤ 1000 kg, max 2 decimals. | [CP-005/US-2](../../artifacts/logging-and-calendar/CP-005.md#us-2), [CP-005/US-4](../../artifacts/logging-and-calendar/CP-005.md#us-4), [CP-005/US-5](../../artifacts/logging-and-calendar/CP-005.md#us-5) |
| **CP-005/BR-3** | Empty sets are left out when a workout is saved, and the other sets are numbered 1…n in the order shown. An exercise still needs at least one set that is not empty ([CP-001/BR-7](../../archive/fitness-tracker/CP-001.md#br-7)). | [CP-005/US-2](../../artifacts/logging-and-calendar/CP-005.md#us-2) |
| **CP-005/BR-5** | A drop is a set of its own with its own number, reps and weight, and counts towards the 50 sets of [CP-001/BR-11](../../archive/fitness-tracker/CP-001.md#br-11). It belongs to the set directly before it. The first set of an exercise is never a drop. | [CP-005/US-5](../../artifacts/logging-and-calendar/CP-005.md#us-5) |
| **CP-005/BR-6** | Saving the same workout again after an unclear or failed answer never creates a second workout. | [CP-005/US-3](../../artifacts/logging-and-calendar/CP-005.md#us-3) |
| **CP-006/BR-1** | The rest timer exists only in a current workout: new, not saved, and dated at most 12 hours in the past *(inferred)*. Only there do finished sets start rests and get set times: every finished set gets its set time, a rest starts only with the rest timer on. A workout whose date is moved further back loses its set times when it is saved. | [CP-006/US-1](../../artifacts/rest-timer/CP-006.md#us-1), [CP-006/US-7](../../artifacts/rest-timer/CP-006.md#us-7) |
| **CP-006/BR-2** | At most one rest runs per account and device. It has the rest time of the exercise whose set started it. A newly finished set replaces it. | [CP-006/US-2](../../artifacts/rest-timer/CP-006.md#us-2), [CP-006/US-3](../../artifacts/rest-timer/CP-006.md#us-3) |
| **CP-006/BR-3** | A rest time is a multiple of 0:15, from 0:15 to 10:00. | [CP-006/US-6](../../artifacts/rest-timer/CP-006.md#us-6) |
| **CP-006/BR-4** | The rest time of an exercise is the user's own one if they ever set one, otherwise the predefined one: 3:00, 2:00 or 1:00 for a catalogue exercise, 1:00 for a custom one. Changing a predefined rest time needs no new app version and never changes an own rest time. | [CP-006/US-6](../../artifacts/rest-timer/CP-006.md#us-6) |
| **CP-006/BR-5** | The time shown at a set is its set time minus the latest earlier set time in the same workout, over all exercises. It is not shown for the first set, for a drop, or when it is more than 60 minutes *(inferred)*. | [CP-006/US-7](../../artifacts/rest-timer/CP-006.md#us-7) |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-005/NFR-1** | Time to log one exercise with 3 sets on a phone ([BRF-005/M-2](../../artifacts/logging-and-calendar/BRF-005.md#m-2)) (performance) | ≤ 45 s | Timed manual test, before the first task and at acceptance |
| **CP-005/NFR-2** | Time from "Save workout" to the calendar, also while the server doesn't answer (performance) | ≤ 1 s *(inferred)* | UI test with a server that doesn't answer |
| **CP-005/NFR-3** | Workouts stored before this change keep their date, exercises, reps and weights (reliability) | 0 differences between the stored sets before and after | Test that reads workouts written in the old form |
| **CP-005/NFR-4** | An unfinished workout stays on the device until it is saved, and is not readable from another account in the app (privacy) | 0 requests that send an unsaved workout before "Save workout"; 0 left on the device after "Log out" or account deletion | UI and integration tests |
| **CP-006/NFR-1** | Delay between the end of a 60-second rest and the rest alert, on an Android phone and an iPhone with the screen locked and the permissions given ([BRF-006/M-2](../../artifacts/rest-timer/BRF-006.md#m-2)) (performance) | ≤ 2 s in 10 of 10 rests on each | Timed manual test |
| **CP-006/NFR-2** | Time to log one exercise with 3 sets on a phone with the rest timer on, the rests left out ([BRF-006/M-4](../../artifacts/rest-timer/BRF-006.md#m-4)) (performance) | ≤ 45 s | Timed manual test at acceptance |
| **CP-006/NFR-5** | Workouts saved before this change keep their date, exercises, sets, reps, weights and drops (reliability) | 0 differences between the stored sets before and after | Test that reads workouts written in the old form |

## 5. Out of scope
- Units other than kg.
- Editing or deleting custom exercises after creation.
- Routines or templates, cardio, timed exercises, offline logging.
- Continuing an unfinished workout on another device, saving without a connection, and saving by itself when the connection returns.
- Two tabs of one browser with the same unfinished workout: the last change is the one kept.
- Custom bodyweight exercises, the user's body weight, and cardio or timed exercises.
- A picture of how an exercise is done.
- Copying the last set's weight into the next set.
- The workout and the countdown on the lock screen, as a Live Activity or a Live Update: the next roadmap item.
- Notifications sent by a server, and notifications in the web app.
- A pause, a sound with the app open, and a choice of sounds.
- A settings screen, a list of all own rest times, and setting them back to the predefined ones.
- Rest times that adapt by themselves, and statistics about rests.
- How long a set itself takes.
- The same rest on two devices: it runs on the device on which the set was entered.
- A rest that survives a restart of the phone, an app stopped by force in the phone's settings, or a change of the phone's clock.
- Keeping set times when a workout is edited with an app version from before this change: the apps haven't launched.

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): logging, previous performance, exercise picker, custom exercises, editing and deleting workouts.
- 2026-12-19 CP-002 (BRF-003): previous performance in its own column while logging.
- 2026-12-23 FLC-064: a new workout opened with a past day selected on the calendar is dated that day (CP-001 v8, CP-002 v5).
- 2026-12-31 CP-005 (BRF-005): an unfinished workout and unsaved changes kept on the device, the next set by itself, saving behind the calendar, bodyweight exercises and drop sets, exercise cards with a muscle picture, the wide workout screen; added weight and drops in the weight and reps rules.
- 2026-12-31 CP-006 (BRF-006): the rest timer of a current workout, the rest that starts when a set is finished and its alert, a rest time for each exercise kept with the account, and the time between sets in a saved workout.
- 2027-01-01 FLC-169: a set finished in a current workout gets its set time also with the rest timer off (CP-006/US-1.AC-5, CP-006/US-7.AC-2, CP-006/BR-1).
