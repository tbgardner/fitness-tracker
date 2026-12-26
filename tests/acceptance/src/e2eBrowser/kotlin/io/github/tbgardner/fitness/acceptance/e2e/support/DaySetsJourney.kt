package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import java.time.LocalDate
import java.util.regex.Pattern
import kotlin.test.assertEquals

/*
 * How the browser e2e tests of PLAN-005/TASK-21 (TC-4.3.1, TC-5.2.1, TC-7.1.1) log a workout of one exercise with its sets and read
 * the sets of a day. The words are those of ARCH-005 §3.2; none is made up here.
 */

/** One set to log: [reps], the weight (added weight for a bodyweight exercise) and whether it is a drop of the set before it. */
data class SetToLog(val reps: Int, val weight: String, val drop: Boolean = false)

/** The date [days] days before today on the browser's clock (yyyy-MM-dd): the cases' dates, moved so none is in the future. */
fun Visitor.daysAgo(days: Long): String = LocalDate.parse(today()).minusDays(days).toString()

private fun weightLabel(exercise: String, n: Int, bodyweight: Boolean) =
    if (bodyweight) "$exercise set $n added weight (kg)" else WorkoutTexts.weight(exercise, n)

/**
 * Logs one workout with [exercise] and [sets], dated [dateTime] ("yyyy-MM-dd HH:mm") or now when null, and saves it. The user is on
 * the signed-in screen. A drop is switched on with the drop button of its set, which waits for its state.
 */
fun Visitor.logSets(exercise: String, sets: List<SetToLog>, dateTime: String? = null, bodyweight: Boolean = false) {
    startNewWorkout()
    if (dateTime != null) fill(ExerciseTexts.DATE_TIME, dateTime)
    click(WorkoutTexts.ADD_EXERCISE)
    fill(WorkoutTexts.SEARCH_EXERCISES, exercise)
    choose(exercise)
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(WorkoutTexts.addSet(exercise))).first()
        .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
    sets.forEachIndexed { index, set ->
        val n = index + 1
        addSet(exercise)
        fill(WorkoutTexts.reps(exercise, n), set.reps.toString())
        fill(weightLabel(exercise, n, bodyweight), set.weight)
        if (set.drop) pressDrop(exercise, n)
    }
    saveWorkout()
}

/** The texts of the sets inside the group [group], in the order shown ("<reps> × <weight>" or "<reps> reps"). */
fun Visitor.setTextsIn(group: Locator): List<String> =
    group.getByText(Pattern.compile("""^\d+ (×\s*[\d.]+|reps?)$""")).allTextContents().map { it.trim() }

/** Waits until the group [group] shows exactly [expected] as its sets, in this order; fails with what is shown otherwise. */
fun Visitor.seeSetsInOrder(group: Locator, expected: List<String>) {
    waitUntil("the sets $expected are shown in this order") { setTextsIn(group).map { it.replace(Regex("""\.0+$"""), "") } == expected }
    assertEquals(expected, setTextsIn(group), "the sets, in order")
}

/** The groups "Drop set" of the selected day. */
fun Visitor.dropSetsOfSelectedDay(): Locator =
    workoutOfSelectedDay().getByLabel(DraftTexts.DROP_SET, Locator.GetByLabelOptions().setExact(true))
