@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui tests of PLAN-005/TASK-20 (CP-005/US-7, US-8, TC-3.9.1, TC-4.4.1, TC-4.10.1; TST-005 strategy ui) find things, from
 * ARCH-005 §3.2:
 * - the workout of a selected day, on every layout: a group "Workout <HH:mm>" that opens the workout and holds the time, each
 *   exercise's name and each set's text ("5 × 105", or "8 reps" with added weight 0);
 * - the month header "<Month> <yyyy>" between two buttons with the accessibility labels "Previous month" and "Next month"; the
 *   words are not drawn;
 * - the one "Log workout" button, in the empty month and in the day panel without a button of its own;
 * - the message of an empty month ("No workouts this month") and of an empty day in the wide layout ("No workouts on this day").
 */

object DayTexts {
    const val EMPTY_DAY = "No workouts on this day" // ARCH-005 §3.2, Calendar, wide layout, Day panel
    const val LOG_WORKOUT = NavigationTexts.LOG_WORKOUT

    /** The label of the group of a workout, "Workout <HH:mm>". */
    fun workout(time: String) = "Workout $time"
}

private fun Rect.overlapsVertically(other: Rect) = minOf(bottom, other.bottom) - maxOf(top, other.top) > 0f

private fun SemanticsNode.ownTexts(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

private fun SemanticsNode.ownLabels(): List<String> = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

/** The texts of the node and of everything below it in the tree it comes from. */
private fun SemanticsNode.allTexts(): List<String> = ownTexts() + children.flatMap { it.allTexts() }

// ---- Workouts of the cases -------------------------------------------------------------------------------------------

/**
 * A workout of the fake API on [date] at 08:00 (UTC+2) with the 40 numbered exercises of the fake, each with three sets whose
 * texts differ from every other set's: exercise n has n × 100, n × 105 and n × 110. So a test can tell, by its text, that
 * every set was reached.
 */
fun workoutOfFortyExercises(id: Int, date: String): WorkoutDto {
    val performedAt = PerformedAt.parse("${date}T08:00:00+02:00")
    return WorkoutDto(
        id = "00000000-0000-4000-8000-${id.toString().padStart(12, '0')}",
        performedAt = performedAt,
        localDate = performedAt.localDate,
        exercises = (1..40).map { n ->
            WorkoutExerciseDto(
                "exercise-${n.toString().padStart(2, '0')}",
                listOf(SetDto(n, 100.0), SetDto(n, 105.0), SetDto(n, 110.0)),
                FakeExercises.numbered(n),
                MuscleGroup.CORE,
            )
        },
        createdAt = performedAt.instant,
        updatedAt = performedAt.instant,
    )
}

/** The text of every set of [workoutOfFortyExercises], "<n> × 100", "<n> × 105" and "<n> × 110" for n from 1 to 40. */
val FORTY_EXERCISE_SET_TEXTS: List<String> = (1..40).flatMap { n -> listOf(100, 105, 110).map { "$n × $it" } }

val FORTY_EXERCISE_NAMES: List<String> = (1..40).map(FakeExercises::numbered)

// ---- The workouts of the selected day --------------------------------------------------------------------------------

/** The texts and labels shown by the group "Workout <time>" and everything in it, or null when the screen has no such group. */
fun ComposeUiTest.workoutGroupReading(time: String): List<String>? {
    val groups = onAllNodes(hasContentDescription(DayTexts.workout(time)), useUnmergedTree = true).fetchSemanticsNodes()
    if (groups.isEmpty()) return null
    return groups.flatMap { it.allTexts() + it.ownLabels() }
}

/** Waits until the group "Workout <time>" shows [text]: the sets of the workout are loaded. */
fun ComposeUiTest.waitForWorkoutGroupText(time: String, text: String) {
    waitUntil("the group \"${DayTexts.workout(time)}\" shows \"$text\"", 5_000) {
        workoutGroupReading(time)?.any { it == text } == true
    }
}

/** Waits until the group "Workout <time>" is listed. */
fun ComposeUiTest.waitForWorkoutGroup(time: String) {
    waitUntil("the group \"${DayTexts.workout(time)}\" is listed", 5_000) { workoutGroupReading(time) != null }
}

/** Opens the workout of the group "Workout <time>" by pressing the group. */
fun ComposeUiTest.openWorkoutGroup(time: String) {
    waitForWorkoutGroup(time)
    onAllNodes(hasContentDescription(DayTexts.workout(time)), useUnmergedTree = true)[0].performClick()
    waitForIdle()
}

// ---- The month header ------------------------------------------------------------------------------------------------

/** Whether a drawn text, not a label, says [text]: a node with that text. */
fun ComposeUiTest.textDrawn(text: String): Boolean = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** The button with the accessibility label [label], in the merged tree, as a screen reader reaches it. */
fun ComposeUiTest.arrowButtons(label: String): List<SemanticsNode> =
    onAllNodes(hasContentDescription(label) and hasClickAction()).fetchSemanticsNodes()

/**
 * "<Month> <yyyy>" stands between the two arrow buttons: the previous arrow ends where the title starts and the next arrow
 * starts where the title ends, all on one row.
 */
fun ComposeUiTest.assertTitleBetweenArrows(title: String) {
    val previous = arrowButtons(HistoryTexts.PREVIOUS_MONTH)
    val next = arrowButtons(HistoryTexts.NEXT_MONTH)
    assertEquals(1, previous.size, "one button is labelled \"${HistoryTexts.PREVIOUS_MONTH}\"")
    assertEquals(1, next.size, "one button is labelled \"${HistoryTexts.NEXT_MONTH}\"")
    val titles = onAllNodes(hasText(title), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, titles.size, "\"$title\" is shown once")
    val left = previous.single().boundsInRoot
    val middle = titles.single().boundsInRoot
    val right = next.single().boundsInRoot
    assertTrue(left.right <= middle.left + 0.5f, "the previous arrow ($left) is left of \"$title\" ($middle)")
    assertTrue(middle.right <= right.left + 0.5f, "the next arrow ($right) is right of \"$title\" ($middle)")
    assertTrue(left.overlapsVertically(middle) && right.overlapsVertically(middle), "the arrows and \"$title\" are on one row")
}

// ---- The one "Log workout" button ------------------------------------------------------------------------------------

private fun logWorkoutButton() = (hasText(DayTexts.LOG_WORKOUT) or hasContentDescription(DayTexts.LOG_WORKOUT)) and hasClickAction()

fun ComposeUiTest.logWorkoutButtons(): List<SemanticsNode> = onAllNodes(logWorkoutButton()).fetchSemanticsNodes()

fun ComposeUiTest.assertExactlyOneLogWorkoutButton(where: String = "the screen") {
    assertEquals(1, logWorkoutButtons().size, "$where has exactly one \"${DayTexts.LOG_WORKOUT}\" button")
}

/** The clickable nodes inside the group [group], in the tree of the single nodes: the buttons of its own. */
fun ComposeUiTest.buttonsInside(group: String): List<SemanticsNode> =
    onAllNodes(hasClickAction() and hasAnyAncestor(hasContentDescription(group)), useUnmergedTree = true).fetchSemanticsNodes()

// ---- The button at the bottom right while the content scrolls ----------------------------------------------------------

/**
 * The one "Log workout" button is fully inside the window and at its bottom right: its centre is in the right 40% and in the
 * bottom 25% of the window of the test.
 */
fun ComposeUiTest.assertLogWorkoutAtBottomRight(where: String) {
    val buttons = logWorkoutButtons()
    assertEquals(1, buttons.size, "$where: one \"${DayTexts.LOG_WORKOUT}\" button is shown")
    val button = buttons.single().boundsInRoot
    val window = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot
    val slack = 0.5f
    assertTrue(
        button.left >= window.left - slack &&
            button.right <= window.right + slack &&
            button.top >= window.top - slack &&
            button.bottom <= window.bottom + slack,
        "$where: \"${DayTexts.LOG_WORKOUT}\" ($button) is inside the window ($window)",
    )
    val centre = button.center
    assertTrue(
        centre.x >= window.left + window.width * 0.6f && centre.y >= window.top + window.height * 0.75f,
        "$where: \"${DayTexts.LOG_WORKOUT}\" ($button) is at the bottom right of the window ($window)",
    )
}

/**
 * The line [text] is shown inside the window and does not overlap the "Log workout" button: the end of the content is scrolled
 * clear of it.
 */
fun ComposeUiTest.assertLineClearOfLogWorkout(text: String) {
    val lines = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, lines.size, "\"$text\" is shown once")
    val line = lines.single().boundsInRoot
    val window = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot
    assertTrue(
        line.top >= window.top - 0.5f && line.bottom <= window.bottom + 0.5f,
        "the last line \"$text\" ($line) is inside the window ($window)",
    )
    val button = logWorkoutButtons().single().boundsInRoot
    assertTrue(!line.overlaps(button), "the last line \"$text\" ($line) is clear of \"${DayTexts.LOG_WORKOUT}\" ($button)")
}

// ---- Scrolling the phone's screen -------------------------------------------------------------------------------------

private val scrollsVertically = SemanticsMatcher("scrolls vertically") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }

/** Every text that a node of the screen shows at least in part inside the window of the test now. */
fun ComposeUiTest.textsInWindow(): Set<String> {
    val window = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot
    return onAllNodes(SemanticsMatcher("shows a text") { it.config.contains(SemanticsProperties.Text) }, useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.boundsInRoot.overlaps(window) }.flatMap { it.ownTexts() }.toSet()
}

/**
 * Scrolls the screen's vertical scroll area (the first one with content beyond its window) from its start to its end, in steps
 * by the scroll action, and calls [check] at the start and after each step. Fails when the screen has none, as the given of
 * the cases is a selected day with so much content that the screen scrolls.
 */
fun ComposeUiTest.scrollScreenToEnd(check: (where: String) -> Unit) {
    fun scrollers() = onAllNodes(scrollsVertically, useUnmergedTree = true).fetchSemanticsNodes()
        .filter { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() > 0f }
    val first = scrollers().firstOrNull()
    assertTrue(first != null, "the screen scrolls: a vertical scroll area has content beyond its window")
    val id = first.id
    fun node() = onAllNodes(SemanticsMatcher("node $id") { it.id == id }, useUnmergedTree = true)
    fun position() = node().fetchSemanticsNodes().single().config[SemanticsProperties.VerticalScrollAxisRange].let {
        it.value() to
            it.maxValue()
    }
    check("at the start")
    var steps = 0
    while (position().let { it.first < it.second } && steps++ < 200) {
        node()[0].performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 300f) }
        waitForIdle()
        check("after scrolling step $steps")
    }
    assertEquals(position().second, position().first, "the screen was scrolled to its end")
}

// ---- A PR's row ------------------------------------------------------------------------------------------------------

/**
 * The texts of the row of the PR of [exercise] on the PR dashboard: those shown from the row's name down to the name of the
 * next row ([next], or the end of the screen).
 */
fun ComposeUiTest.prRowTexts(exercise: String, next: String? = null): List<String> {
    fun top(name: String): Float {
        val nodes = onAllNodes(hasText(name), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.isNotEmpty(), "\"$name\" is shown on the PR dashboard")
        return nodes.first().boundsInRoot.top
    }
    val from = top(exercise)
    val to = next?.let { top(it) } ?: Float.MAX_VALUE
    return onAllNodes(SemanticsMatcher("shows a text") { it.config.contains(SemanticsProperties.Text) }, useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.boundsInRoot.top >= from - 0.5f && it.boundsInRoot.top < to - 0.5f }.flatMap { it.ownTexts() }
}
