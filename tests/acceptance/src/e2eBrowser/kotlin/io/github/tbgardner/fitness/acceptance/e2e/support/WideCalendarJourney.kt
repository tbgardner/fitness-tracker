package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/*
 * How the browser e2e test of PLAN-002/TASK-8 (SPEC-002/US-6.AC-1) logs a workout of several exercises and reads where things are.
 * The words are DES-002 §3.2's: the group "Day panel", the sets as "<reps> × <weight>", the day cells' labels.
 */

/** The group of the wide layout that lists the selected day's workouts (DES-002 §3.2). */
const val DAY_PANEL = "Day panel"

/** One set of a workout of the case: [reps] × [weightKg]. */
data class WorkoutSet(val reps: Int, val weightKg: Int)

/**
 * Logs one workout dated [dateTime] ("yyyy-MM-dd HH:mm") with every one of [exercises], each with [sets], and saves it. The user is
 * on the signed-in screen. Each action waits for its visible result: the picker closes with the exercise's "Add set" button shown.
 */
fun Visitor.logWorkoutOf(dateTime: String, exercises: List<String>, sets: List<WorkoutSet>) {
    startNewWorkout()
    fill(ExerciseTexts.DATE_TIME, dateTime)
    exercises.forEach { exercise ->
        click(WorkoutTexts.ADD_EXERCISE)
        fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
        choose(exercise)
        // Attached, not visible: the button can be below the window, where Compose reports it hidden; click() scrolls to it.
        page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.addSet(exercise))).first()
            .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
        sets.forEachIndexed { index, set ->
            addSet(exercise)
            fill(WorkoutTexts.reps(exercise, index + 1), set.reps.toString())
            fill(WorkoutTexts.weight(exercise, index + 1), set.weightKg.toString())
        }
    }
    saveWorkout()
}

/** The size and place of the element on the page, in CSS pixels. */
private fun Locator.box() = checkNotNull(boundingBox()) { "the element ${toString()} has no place on the page" }

/** The element is inside the browser window of [width] × [height] px, as drawn now (no scrolling needed to see it). */
fun Locator.assertInsideWindow(what: String, width: Int, height: Int) {
    val box = box()
    assertTrue(
        box.x >= 0 && box.y >= 0 && box.x + box.width <= width && box.y + box.height <= height,
        "$what ($box) is inside the window of $width × $height px",
    )
}

/** The day cells of [days] ("yyyy-MM-dd") are all inside the window: the whole month is visible without scrolling. */
fun Visitor.assertMonthInsideWindow(days: List<String>, width: Int, height: Int) {
    days.forEach { dayCellOf(it).first().assertInsideWindow("the day cell of $it", width, height) }
}

/** The set text "<reps> × <weight>" of [set], as the day panel shows it (the weight may carry a ".0"). */
fun Visitor.setTexts(set: WorkoutSet): Locator = page.getByText(HistoryTexts.setPattern(set.reps, set.weightKg).toPattern())

/** The group "Day panel" of the wide layout (DES-002 §3.2). */
fun Visitor.dayPanel(): Locator = page.getByLabel(DAY_PANEL, Page.GetByLabelOptions().setExact(true)).first()

/** The month (all the day cells of [days]) is left of the day panel, and the two share some of their height. */
fun Visitor.assertMonthAndPanelSideBySide(days: List<String>) {
    val panel = dayPanel().box()
    val cells = days.map { dayCellOf(it).first().box() }
    val monthRight = cells.maxOf { it.x + it.width }
    val monthTop = cells.minOf { it.y }
    val monthBottom = cells.maxOf { it.y + it.height }
    assertTrue(panel.x >= monthRight - 1, "the day panel (x ${panel.x}) starts where the month ends (x $monthRight)")
    assertTrue(
        minOf(panel.y + panel.height, monthBottom) - maxOf(panel.y, monthTop) > 0,
        "the day panel and the month share some of their height",
    )
}

/** Each of the [exercises] is listed once in the day panel, and each of [sets] [exercises] times: the whole workout is shown. */
fun Visitor.assertWorkoutListedInPanel(exercises: List<String>, sets: List<WorkoutSet>, width: Int, height: Int) {
    exercises.forEach { exercise ->
        val names = page.getByText(exercise, Page.GetByTextOptions().setExact(true))
        names.first().waitFor()
        names.first().assertInsideWindow("the exercise $exercise", width, height)
    }
    sets.forEach { set ->
        val texts = setTexts(set)
        // The sets come with a later answer than the names: wait until they are shown before counting them (FLC-042).
        waitUntil("the set ${set.reps} × ${set.weightKg} is listed for every exercise") { texts.count() >= exercises.size }
        assertEquals(exercises.size, texts.count(), "\"${set.reps} × ${set.weightKg}\" is listed once per exercise")
        (0 until texts.count()).forEach { texts.nth(it).assertInsideWindow("the set ${set.reps} × ${set.weightKg} (#$it)", width, height) }
    }
}
