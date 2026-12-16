@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui tests of PLAN-002/TASK-7 (SPEC-002/US-1.AC-3, US-3, US-4, US-5) find things, from DES-002 §3.2:
 * - the day cell: one clickable node whose label is "Calendar day <yyyy-MM-dd>", then ", <Muscle group> dot" per dot, then, for
 *   today's cell only, ", Today". The label is read as the parts of the node's accessibility labels joined with ", ", so that
 *   one string and a list of labels (the merged labels of the cell's own dots) read the same;
 * - the group "Empty month" with the message "No workouts this month" and its own "Log workout" button;
 * - the set row's three columns: "Previous performance set <n>", "<exercise> set <n> reps", "<exercise> set <n> weight (kg)";
 * - "Log workout" outside the scrolling area.
 */

object CalendarTexts {
    const val EMPTY_MONTH_MESSAGE = "No workouts this month" // SPEC-002/US-5.AC-3
    const val TODAY = "Today" // DES-002 §3.2, D-6: the last part of today's cell label
    const val FIRST_TIME = "First time logging this exercise" // SPEC-001/US-5.AC-3
    const val CELL_PREFIX = "Calendar day "

    fun dot(group: MuscleGroup) = "${ExerciseTexts.group(group)} dot"
}

/** Starts the app signed in on Calendar with the fixed clock of TST-002 and the time zone [zone], at [widthDp] x [heightDp]. */
suspend fun ComposeUiTest.startCalendarApp(
    api: FakeHistoryApi,
    now: Instant = FixedTime.noonOf(FixedTime.TODAY),
    zone: TimeZone = FixedTime.UTC_PLUS_2,
    widthDp: Int = WindowWidth.PHONE,
    heightDp: Int? = null,
): FakeCognitoClient {
    loadAppMessages()
    val cognito = FakeCognitoClient()
    setAppContent(cognito, api.client(), widthDp = widthDp, clock = FixedTime.clock(now), timeZone = zone, heightDp = heightDp)
    logInAs("user@example.com", "Lift2026")
    return cognito
}

/** A workout of the fake API on [date] with the given [exercises] (id, name from the catalogue, main muscle group), one set each. */
fun workoutOn(id: Int, date: String, vararg exercises: Triple<String, String, MuscleGroup>): WorkoutDto = savedWorkout(
    "00000000-0000-4000-8000-${id.toString().padStart(12, '0')}",
    "${date}T08:00:00+02:00",
    *exercises,
    sets = listOf(SetDto(reps = 5, weightKg = 100.0)),
)

val BENCH = Triple("barbell-bench-press", FakeExercises.BENCH_PRESS, MuscleGroup.CHEST)
val ROW = Triple("barbell-row", FakeExercises.BARBELL_ROW, MuscleGroup.BACK)
val SQUAT = Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS)

// ---- Day cells -------------------------------------------------------------------------------------------------------

/** The parts of the label of every day cell shown, by date: ["Calendar day 2026-12-15", "Chest dot", "Today"]. */
fun ComposeUiTest.dayCellParts(): Map<String, List<String>> =
    onAllNodes(hasClickAction() and hasContentDescription(CalendarTexts.CELL_PREFIX, substring = true))
        .fetchSemanticsNodes()
        .map { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(", ").split(", ")
        }.filter { it.first().startsWith(CalendarTexts.CELL_PREFIX) }
        .associateBy { it.first().removePrefix(CalendarTexts.CELL_PREFIX) }

/** The dates of the day cells that are marked as today. */
fun ComposeUiTest.todayCells(): List<String> = dayCellParts().filterValues { it.drop(1).lastOrNull() == CalendarTexts.TODAY }.keys.sorted()

/**
 * Waits for the month to be shown with its day cells: the title [title] and the cell of the month's first day ([isoPrefix] is
 * "2026-12"), which a month that is still loading doesn't have (UXD-002 §5: a grey shape stands in for the days).
 */
fun ComposeUiTest.waitForMonth(title: String, isoPrefix: String) {
    waitUntil("the month $title is shown with its day cells", 5_000) {
        shown(title) && "$isoPrefix-01" in dayCellParts()
    }
}

/** Waits until the cell of [isoDate] shows [dot]: the month's workouts are loaded. */
fun ComposeUiTest.waitForDot(isoDate: String, group: MuscleGroup) {
    waitUntil("the cell of $isoDate shows the ${CalendarTexts.dot(group)}", 5_000) {
        dayCellParts()[isoDate]?.contains(CalendarTexts.dot(group)) == true
    }
}

// ---- The empty month -------------------------------------------------------------------------------------------------

private fun inEmptyMonth() = hasAnyAncestor(hasContentDescription(NavigationTexts.EMPTY_MONTH))

/** The message of the group "Empty month" is shown inside it (the group's own text, not a text elsewhere). */
fun ComposeUiTest.emptyMonthMessageShown(): Boolean =
    onAllNodes(hasText(CalendarTexts.EMPTY_MONTH_MESSAGE) and inEmptyMonth(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** The group "Empty month" holds a button "Log workout" (the node that can be clicked and shows that text). */
fun ComposeUiTest.emptyMonthButtonShown(): Boolean = onAllNodes(
    hasClickAction() and (
        hasText(
            NavigationTexts.LOG_WORKOUT,
        ) or hasAnyDescendant(hasText(NavigationTexts.LOG_WORKOUT))
        ) and inEmptyMonth(),
    useUnmergedTree = true,
).fetchSemanticsNodes().isNotEmpty()

// ---- A button that stays in view -------------------------------------------------------------------------------------

private val verticallyScrollable = SemanticsMatcher("a vertically scrollable node") {
    it.config.contains(SemanticsProperties.VerticalScrollAxisRange)
}

private fun SemanticsNode.scrollPosition(): Pair<Float, Float> {
    val range = config[SemanticsProperties.VerticalScrollAxisRange]
    return range.value() to range.maxValue()
}

/**
 * "Log workout" is fully visible now: its bounds lie inside the window of the test and don't touch the navigation bar. In the
 * month of this case (with workouts) the calendar's own button is the only one with the text.
 */
fun ComposeUiTest.assertLogWorkoutFullyVisible(where: String) {
    val buttons = onAllNodes(hasText(NavigationTexts.LOG_WORKOUT) and hasClickAction())
    assertEquals(1, buttons.fetchSemanticsNodes().size, "$where: one \"${NavigationTexts.LOG_WORKOUT}\" button is shown")
    val button = buttons[0].getBoundsInRoot()
    val window = onNodeWithTag(TEST_WINDOW_TAG).getBoundsInRoot()
    val slack = 0.5.dp
    assertTrue(
        button.left >= window.left - slack &&
            button.right <= window.right + slack &&
            button.top >= window.top - slack &&
            button.bottom <= window.bottom + slack,
        "$where: \"${NavigationTexts.LOG_WORKOUT}\" ($button) is fully inside the window ($window)",
    )
    if (navigationBarShown()) {
        val bar = navigationBar().getBoundsInRoot()
        val apart = button.bottom <= bar.top + slack ||
            button.top >= bar.bottom - slack ||
            button.right <= bar.left + slack ||
            button.left >= bar.right - slack
        assertTrue(apart, "$where: \"${NavigationTexts.LOG_WORKOUT}\" ($button) is not covered by the navigation bar ($bar)")
    }
}

/**
 * Scrolls the screen to its end and back to its start, in swipes, and checks [check] before the first, after each, and at both ends.
 * Fails when the screen doesn't scroll at all, since the case's given is a screen that needs scrolling.
 */
fun ComposeUiTest.scrollToEndAndBack(check: (where: String) -> Unit) {
    val scrollers = onAllNodes(verticallyScrollable)
    val index = scrollers.fetchSemanticsNodes().indexOfFirst { it.scrollPosition().second > 0f }
    assertTrue(index >= 0, "the screen needs scrolling (a vertical scroll area with content beyond the window)")
    check("at the start")
    var swipes = 0
    while (scrollers[index].fetchSemanticsNode().scrollPosition().let { it.first < it.second } && swipes++ < 40) {
        scrollers[index].performTouchInput { swipeUp() }
        waitForIdle()
        check("scrolling down, after swipe $swipes")
    }
    val atEnd = scrollers[index].fetchSemanticsNode().scrollPosition()
    assertTrue(atEnd.first >= atEnd.second, "the screen was scrolled to its end ($atEnd)")
    check("at the end")
    swipes = 0
    while (scrollers[index].fetchSemanticsNode().scrollPosition().first > 0f && swipes++ < 40) {
        scrollers[index].performTouchInput { swipeDown() }
        waitForIdle()
        check("scrolling up, after swipe $swipes")
    }
    assertEquals(0f, scrollers[index].fetchSemanticsNode().scrollPosition().first, "the screen was scrolled back to its start")
    check("back at the start")
}

// ---- The set row's columns -------------------------------------------------------------------------------------------

/** The three cells of set [number] of [exercise], left to right as they are drawn: previous performance, reps, weight. */
class SetRowCells(val previous: SemanticsNode, val reps: SemanticsNode, val weight: SemanticsNode) {
    val all get() = listOf(previous, reps, weight)
}

fun ComposeUiTest.setRowCells(exercise: String, number: Int): SetRowCells {
    fun cell(label: String): SemanticsNode {
        val nodes = onAllNodes(hasContentDescription(label), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(1, nodes.size, "one cell is labelled \"$label\"")
        return nodes.single()
    }
    return SetRowCells(
        cell(ExerciseTexts.previousOfSet(number)),
        cell(WorkoutTexts.reps(exercise, number)),
        cell(WorkoutTexts.weight(exercise, number)),
    )
}

/** Whether the text shown by [node] overflows its box (clipped or ellipsised), as the node's text layout reports it. */
private fun SemanticsNode.textOverflows(): Boolean {
    val results = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
    return results.any { it.didOverflowWidth || it.didOverflowHeight }
}

/**
 * The previous-performance, reps and weight cells of set [number] of [exercise] are three separate columns, in that order from
 * left to right (DES-002 §3.2 "Set row"): no cell overlaps the next.
 */
fun ComposeUiTest.assertThreeColumns(exercise: String, number: Int) {
    val cells = setRowCells(exercise, number)
    assertTrue(
        cells.previous.boundsInRoot.right <= cells.reps.boundsInRoot.left + 0.5f &&
            cells.reps.boundsInRoot.right <= cells.weight.boundsInRoot.left + 0.5f,
        "set $number: previous performance, reps and weight are three separate columns, in that order from left to right",
    )
}

/**
 * The line [text] is in the previous-performance column of set [number] of [exercise]: its horizontal bounds lie from the left of
 * the cell "Previous performance set <n>" to the left of the reps cell (DES-002 §3.2: the line stays above the set rows, in that column).
 */
fun ComposeUiTest.assertLineInPreviousColumn(text: String, exercise: String, number: Int) {
    val cells = setRowCells(exercise, number)
    val lines = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, lines.size, "\"$text\" is shown once")
    val line = lines.single().boundsInRoot
    assertTrue(
        line.left >= cells.previous.boundsInRoot.left - 0.5f && line.right <= cells.reps.boundsInRoot.left + 0.5f,
        "\"$text\" ($line) is in the previous-performance column, from ${cells.previous.boundsInRoot.left} to ${cells.reps.boundsInRoot.left}",
    )
}

/**
 * The three cells of set [number] of [exercise] are fully visible without scrolling sideways: each lies inside the window's width,
 * no text of them is clipped or ellipsised (DES-002 D-8), and nothing on the screen scrolls sideways.
 */
fun ComposeUiTest.assertColumnsFullyVisible(exercise: String, number: Int) {
    val window = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot
    val names = listOf("previous performance", "reps", "weight")
    setRowCells(exercise, number).all.forEachIndexed { index, node ->
        val bounds = node.boundsInRoot
        assertTrue(
            bounds.left >= window.left - 0.5f && bounds.right <= window.right + 0.5f,
            "set $number: the ${names[index]} column ($bounds) is fully inside the window width ($window)",
        )
        assertTrue(bounds.width > 0f && bounds.height > 0f, "set $number: the ${names[index]} column has a size")
        assertTrue(!node.textOverflows(), "set $number: the text of the ${names[index]} column is not clipped")
    }
    val sideways = onAllNodes(
        SemanticsMatcher("a horizontally scrollable node") {
            it.config.contains(SemanticsProperties.HorizontalScrollAxisRange)
        },
    )
        .fetchSemanticsNodes().filter { it.config[SemanticsProperties.HorizontalScrollAxisRange].maxValue() > 0f }
    assertTrue(sideways.isEmpty(), "set $number: nothing on the screen scrolls sideways")
}

/** From Calendar, in a month that has a workout (one "Log workout" button), to a new workout with [exercise] added. */
fun ComposeUiTest.startWorkoutWithExercise(exercise: String) {
    startNewWorkout()
    addExercise(exercise)
}
