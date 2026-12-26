package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import kotlin.test.assertEquals

/*
 * How the browser e2e tests of PLAN-005/TASK-28 (TC-1.1.1, TC-3.2.1) enter a workout without saving it, come back to it and watch a
 * save end. The words are those of ARCH-005 §3.2 (Screen texts); none is made up here.
 */
object ComeBackTexts {
    const val CONTINUE_WORKOUT = "Continue workout"
    const val SAVING = "Saving"
    const val NOT_SAVED = "Not saved"
    const val SAVING_WORKOUT = "Saving workout…"
}

/** Enters a new workout dated [dateTime] ("yyyy-MM-dd HH:mm") with [exercise] and [sets], and does not save it. */
fun Visitor.enterUnsavedWorkout(exercise: String, sets: List<SetToLog>, dateTime: String) {
    startNewWorkout()
    fill(ExerciseTexts.DATE_TIME, dateTime)
    click(WorkoutTexts.ADD_EXERCISE)
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    choose(exercise)
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.addSet(exercise))).first()
        .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
    sets.forEachIndexed { index, set ->
        val n = index + 1
        addSet(exercise)
        fill(WorkoutTexts.reps(exercise, n), set.reps.toString())
        fill(WorkoutTexts.weight(exercise, n), set.weight)
    }
}

/** "The user opens PRs in the navigation" and returns to the calendar. */
fun Visitor.openPrsAndReturnToCalendar() {
    choose(Texts.PRS)
    choose(Texts.CALENDAR)
    seeCalendarMonth()
}

/** The calendar's start button, named exactly [name]. */
fun Visitor.startButton(name: String): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(name).setExact(true))

/** The start button says [name] (waits for it), and no start button says the other word. */
fun Visitor.seeStartButton(name: String) {
    startButton(name).first().waitFor()
    val other = if (name == ComeBackTexts.CONTINUE_WORKOUT) WorkoutTexts.LOG_WORKOUT else ComeBackTexts.CONTINUE_WORKOUT
    assertEquals(0, startButton(other).count(), "no button says \"$other\"")
}

/** Chooses "Continue workout" and waits for the workout's screen. */
fun Visitor.continueWorkout() {
    startButton(ComeBackTexts.CONTINUE_WORKOUT).last().clickByMouse()
    field(WorkoutTexts.reps("Back Squat", 1)).waitFor()
}

/** The label of the day cell of [isoDate]. */
fun Visitor.dayCellLabel(isoDate: String): String = dayCellOf(isoDate).first().getAttribute("aria-label") ?: ""

/** Waits until the day cell of [isoDate] carries no ", Saving" and no ", Not saved" part. Returns whether ", Saving" was seen meanwhile. */
fun Visitor.waitUntilSaveEnded(isoDate: String): Boolean {
    var sawSaving = false
    waitUntil("the day cell of $isoDate has no saving mark") {
        val label = dayCellLabel(isoDate)
        if (label.contains(", ${ComeBackTexts.SAVING}")) sawSaving = true
        label.isNotEmpty() && !label.contains(", ${ComeBackTexts.SAVING}") && !label.contains(", ${ComeBackTexts.NOT_SAVED}")
    }
    return sawSaving
}
