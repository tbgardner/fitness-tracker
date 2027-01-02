package io.github.tbgardner.fitness.app.ui

import io.github.tbgardner.fitness.shared.model.MuscleGroup

/** The words of the controls, as DES-001 §3.2 "Screen labels" gives them: tests find the controls by them. */
object ScreenLabels {
    const val EMAIL = "Email"
    const val PASSWORD = "Password"
    const val CODE = "Code"
    const val NEW_PASSWORD = "New password"
    const val SEND_RESET_CODE = "Send reset code"
    const val CHANGE_PASSWORD = "Change password"
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val PROFILE = "Profile"
    const val SIGN_UP = "Sign up"
    const val LOG_IN = "Log in"
    const val LOG_OUT = "Log out"

    /** The provider buttons and the divider under them (ARCH-004 §3.2). */
    const val CONTINUE_WITH_APPLE = "Continue with Apple"
    const val CONTINUE_WITH_GOOGLE = "Continue with Google"
    const val OR = "or"
    const val FORGOT_PASSWORD = "Forgot password"
    const val VERIFY = "Verify"
    const val VERIFY_YOUR_EMAIL = "Verify your email"
    const val BACK = "Back"
    const val LOG_WORKOUT = "Log workout"

    /** The title of the top bar of a saved workout (ARCH-010 §3.2). */
    const val EDIT_WORKOUT = "Edit workout"
    const val ADD_EXERCISE = "Add exercise"

    /** The text of a workout without exercises (ARCH-010 §3.2). */
    const val NO_EXERCISES_YET = "No exercises yet. Add the first one to start logging."
    const val SEARCH_EXERCISES = "Search exercises"
    const val SAVE_WORKOUT = "Save workout"

    /** The text of the hint about drop sets (ARCH-010 §3.2). */
    const val HINT_DROP = "Drop set. Links this set to the one above, when you go on with less weight and no rest."

    /** The texts of the other hints (ARCH-010 §3.2). */
    const val HINT_NEXT_FIELD = "Next field. From reps to weight, then on to the next set or exercise."
    const val HINT_ADD_SET = "Add set. Adds one more set to this exercise."
    const val HINT_SWIPE = "Swipe to remove. Pull a set to the left and it\u2019s gone."
    const val HINT_CLOSE_KEYBOARD = "Set done. Closes the keyboard and, with the rest timer on, starts your rest."

    /** The names of the icons of the keyboard bar (ARCH-010 §3.2). */
    const val KEYBOARD_ADD_SET = "Add set"
    const val KEYBOARD_NEXT_FIELD = "Next field"
    const val KEYBOARD_CLOSE = "Close keyboard"
    const val DATE_AND_TIME = "Date and time"

    /** The switch of the rest timer on a current workout (ARCH-006 §3.2). */
    const val REST_TIMER = "Rest timer"

    /** The explanation before the phone asks for notifications, and the lines on the "Rest timer" card (ARCH-006 §3.2). */
    const val EXPLANATION_HEADING = "Know when your rest is over"
    const val EXPLANATION_TEXT =
        "Fiare can send you a notification when a rest ends while your phone is locked or you use another app. " +
            "Your phone asks for permission next."
    const val NOTIFICATIONS_OFF = "Notifications are off, so there is no alert while the app is closed."
    const val OPEN_PHONE_SETTINGS = "Open phone settings"
    const val ALERTS_LATE = "Your phone may show the alert some minutes late."
    const val ALLOW_ALERTS_ON_TIME = "Allow alerts on time"
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME = "Name"
    const val MAIN_MUSCLE_GROUP = "Main muscle group"
    const val SECONDARY_MUSCLE_GROUP = "Secondary muscle group"
    const val SAVE = "Save"

    /**
     * Leaves the picker or the create-exercise form (SA-1, for DES-001 §3.2's next version). Not "Back": that is also a
     * muscle group, whose name these screens show.
     */
    const val CANCEL = "Cancel"

    /** Marks the user's own exercise on its card, after the groups (UXD-005 §5, ARCH-005 §3.2). */
    const val CUSTOM = "Custom"

    /** The choice that leaves the optional secondary muscle group unset (SA-1, for DES-001 §3.2's next version). */
    const val NO_MUSCLE_GROUP = "None"

    const val DELETE_WORKOUT = "Delete workout"

    /** The start button of Calendar while a new workout is unfinished (UXD-005 §5, ARCH-005 §3.2). */
    const val CONTINUE_WORKOUT = "Continue workout"

    /** The words of a workout that is being saved or was not saved (UXD-005 §5, ARCH-005 §3.2). */
    const val SAVING_WORKOUT = "Saving workout…"
    const val NOT_SAVED = "Not saved"
    const val TRY_AGAIN = "Try again"
    const val OPEN_WORKOUT = "Open workout"

    /** The parts a day cell's label gets after its dots, and before ", Today" (ARCH-005 §3.2). */
    const val CELL_SAVING = "Saving"

    /** The part of a day cell's label, and the text on the card, of a saved workout with unsaved changes (UXD-005 §5, ARCH-005 §3.2). */
    const val UNSAVED_CHANGES = "Unsaved changes"

    /** The line at the top of a saved workout with unsaved changes, and its button, above "Delete workout" (UXD-005 §5). */
    const val THIS_WORKOUT_HAS_UNSAVED_CHANGES = "This workout has unsaved changes."
    const val DISCARD_CHANGES = "Discard changes"

    /** The confirmation of "Discard changes": its heading and the line under it (UXD-005 §5, ARCH-005 §3.2). */
    const val DISCARD_YOUR_CHANGES = "Discard your changes?"
    const val DISCARD_CHANGES_WARNING = "The workout stays as it was last saved. You can’t undo this."

    /** The confirmation of "Log out" with a workout that isn't saved: its heading, the line under it and its button (UXD-005 §5). */
    const val LOG_OUT_AND_DISCARD_HEADING = "Log out and discard your workout?"
    const val LOG_OUT_WARNING = "You have a workout that isn’t saved. It is removed from this device when you log out."
    const val LOG_OUT_AND_DISCARD = "Log out and discard"

    /** The question of a first change in a second saved workout, and its button (UXD-005 §5, ARCH-005 §3.2). */
    const val SAVE_OTHER_CHANGES_FIRST = "Save your other changes first?"
    const val SAVE_CHANGES = "Save changes"

    /** "You have unsaved changes in your workout of 8 December." (UXD-005 §5). */
    fun otherChangesIn(day: Int, month: String) = "You have unsaved changes in your workout of $day $month."

    /** The button of an unfinished new workout, and the confirmation's button (UXD-005 §5, ARCH-005 §3.2). */
    const val DISCARD_WORKOUT = "Discard workout"

    /** The heading of the discard confirmation (ARCH-005 §3.2). */
    const val DISCARD_THIS_WORKOUT = "Discard this workout?"

    /** The line under that heading (UXD-005 §5). */
    const val DISCARD_WARNING = "Everything you entered in it is removed from this device. You can’t undo this."

    /** The button of every alert (ARCH-010 §3.2). A constant, not a resource: a resource loads a moment after the alert is shown. */
    const val OK = "OK"

    /** The offer shown when saving is blocked because the last exercise was removed (DES-001 §3.2). */
    const val DELETE_WORKOUT_INSTEAD = "Delete workout instead"

    /** The heading of the workout deletion confirmation (SA-1, for DES-001 §3.2's next version). */
    const val DELETE_THIS_WORKOUT = "Delete this workout"

    /** The menu icon next to an open exercise's name (ARCH-010 §3.2). */
    fun moreFor(exerciseName: String) = "More for $exerciseName"

    /** The entries of an exercise's menu, and the check mark that ends "Remove sets" (ARCH-010 §3.2). */
    const val REMOVE_SETS = "Remove sets"
    const val REMOVE_EXERCISE = "Remove exercise"
    const val DONE = "Done"

    /** Removes a set while editing (SA-1, for DES-001 §3.2's next version). */
    fun removeSet(exerciseName: String, set: Int) = "Remove $exerciseName set $set"

    const val PREVIOUS_MONTH = "Previous month"
    const val NEXT_MONTH = "Next month"
    const val LEGEND = "Legend"

    fun calendarDay(isoDate: String) = "Calendar day $isoDate"

    /** The ring's label, the last part of today's day cell label: "Calendar day <date>", the dots, then "Today" (DES-002 D-6). */
    const val TODAY = "Today"

    /** The group of the wide layout that lists the selected day's workouts (DES-002 §3.2, SA-1). */
    const val DAY_PANEL = "Day panel"

    /** The group of a workout of the selected day, "Workout <HH:mm>", that opens it (ARCH-005 §3.2). */
    fun workoutGroup(time: String) = "Workout $time"

    /** The group around a set and its drops on the selected day (ARCH-005 §3.2). */
    const val DROP_SET = "Drop set"

    /** The group that holds the empty month's message and button (DES-002 §3.2, SA-1). */
    const val EMPTY_MONTH = "Empty month"

    /** The message of an empty month (SPEC-002/US-5.AC-3). */
    const val NO_WORKOUTS_THIS_MONTH = "No workouts this month"

    /** The wide layout's day panel for a day without a workout (ARCH-005 §3.2, UXD-005 §5). */
    const val NO_WORKOUTS_ON_THIS_DAY = "No workouts on this day"

    fun dot(group: MuscleGroup) = "${muscleGroup(group)} dot"

    fun addSet(exerciseName: String) = "Add set to $exerciseName"

    fun reps(exerciseName: String, set: Int) = "$exerciseName set $set reps"

    fun weight(exerciseName: String, set: Int) = "$exerciseName set $set weight (kg)"

    fun addedWeight(exerciseName: String, set: Int) = "$exerciseName set $set added weight (kg)"

    /** The drop button of set [set], from 2 on (ARCH-005 §3.2). */
    fun dropOf(exerciseName: String, set: Int) = "$exerciseName set $set is a drop of set ${set - 1}"

    fun previousOfSet(set: Int) = "Previous performance set $set"

    fun filter(group: MuscleGroup) = "${muscleGroup(group)} filter"

    fun detailsOf(exerciseName: String) = "Details of $exerciseName"

    /** The line under an exercise card's name: "<Main>, <secondary>", followed by " · Custom" for the user's own (ARCH-005 §3.2). */
    fun cardGroups(main: MuscleGroup, secondary: MuscleGroup?, custom: Boolean): String {
        val groups = muscleGroup(main) + (secondary?.let { ", " + muscleGroup(it).lowercase() } ?: "")
        return if (custom) "$groups · $CUSTOM" else groups
    }

    /** The muscle group's name in title case, as the lists and lines show it. */
    fun muscleGroup(group: MuscleGroup) = group.name.lowercase().replaceFirstChar { it.uppercase() }

    const val DELETE_ACCOUNT = "Delete account"

    /** The field of the deletion confirmation (ARCH-004 §3.2; replaces "Confirm your email"). */
    const val TYPE_DELETE_TO_CONFIRM = "Type DELETE to confirm"
    const val CONFIRM_DELETION = "Confirm deletion"

    /** The heading of the deletion confirmation (SA-1, for DES-001 §3.2's next version). */
    const val DELETE_YOUR_ACCOUNT = "Delete your account"

    /** The Signing in screen's heading and the notice step's words (ARCH-004 §3.2). */
    const val SIGNING_YOU_IN = "Signing you in"
    const val ONE_MORE_STEP = "One more step"
    const val CONTINUE = "Continue"
    const val LOG_IN_WITH_YOUR_EMAIL = "Already have an account? Log in with your email"

    const val PRIVACY_NOTICE_CHECKBOX = "I accept the privacy notice"

    /**
     * The link to the published notice under the checkbox (FLC-009, PLAN-001/TASK-33 Q-TASK-33-4; standing answer SA-1, for
     * DES-001 §3.2's next version). It must not contain "privacy notice": every test level finds the checkbox by that text.
     */
    const val READ_THE_NOTICE = "Read the notice"
}
