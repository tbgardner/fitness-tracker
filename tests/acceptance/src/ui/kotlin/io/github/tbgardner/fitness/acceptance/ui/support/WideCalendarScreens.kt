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
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui tests of PLAN-002/TASK-8 (SPEC-002/US-6) find things, from DES-002 §3.2 "Calendar, wide layout":
 * - the group "Day panel", next to the month; for a day with workouts it holds the exercise names and the sets as
 *   "<reps> × <weight>"; for a day with no workout it holds only a button "Log workout" and no other text;
 * - the day cells ("Calendar day <yyyy-MM-dd>, ...") report the selected state in the accessibility tree;
 * - the layout is chosen from the window width, with the web entry point's allowWide flag set (D-4), so the same flag is set for
 *   the phone widths 400 and 1023: only the width decides.
 * "Side by side" is read from the bounds of the day cells (the month) and of the group "Day panel".
 */

private const val SLACK = 0.5f

/** The day the wide cases show: March 2026 is the month of the cases, so the fixed clock is set inside it (D-6). */
val MARCH_2026_NOW: Instant = FixedTime.noonOf(LocalDate(2026, 3, 20))

/**
 * Starts the app signed in on Calendar in a window of [widthDp] × [heightDp] with the web entry point's allowWide flag set (D-4),
 * the fixed clock [now] and the time zone [zone].
 */
suspend fun ComposeUiTest.startWideCalendarApp(
    api: FakeHistoryApi,
    widthDp: Int,
    heightDp: Int = 800,
    now: Instant = FixedTime.noonOf(FixedTime.TODAY),
    zone: TimeZone = FixedTime.UTC_PLUS_2,
): FakeCognitoClient {
    loadAppMessages()
    val cognito = FakeCognitoClient()
    setAppContent(
        cognito,
        api.client(),
        widthDp = widthDp,
        allowWide = true,
        clock = FixedTime.clock(now),
        timeZone = zone,
        heightDp = heightDp,
    )
    logInAs("user@example.com", "Lift2026")
    return cognito
}

// ---- Workouts of the cases -------------------------------------------------------------------------------------------

/** The n-th numbered exercise of the fake API (FakeExercises.numbered), a stand-in for one of the 40 exercises of TC-6.5.1. */
fun numberedExercise(n: Int) = Triple("exercise-${n.toString().padStart(2, '0')}", FakeExercises.numbered(n), MuscleGroup.CORE)

/** The three sets of TC-6.1.x: 10 × 60, 8 × 65 and 6 × 70 (as TC-4.1.1). */
val THREE_SETS = listOf(SetDto(reps = 10, weightKg = 60.0), SetDto(reps = 8, weightKg = 65.0), SetDto(reps = 6, weightKg = 70.0))

/** A workout of the fake API on [date] at 08:00 (UTC+2) with [exercises], each with [sets]. */
fun workoutWithSets(
    id: Int,
    date: String,
    exercises: List<Triple<String, String, MuscleGroup>>,
    sets: List<SetDto> = THREE_SETS,
): WorkoutDto = savedWorkout(
    "00000000-0000-4000-8000-${id.toString().padStart(12, '0')}",
    "${date}T08:00:00+02:00",
    *exercises.toTypedArray(),
    sets = sets,
)

// ---- The month and the selected day ----------------------------------------------------------------------------------

private fun ComposeUiTest.dayCellNodes(): List<SemanticsNode> =
    onAllNodes(hasClickAction() and hasContentDescription(CalendarTexts.CELL_PREFIX, substring = true)).fetchSemanticsNodes()

private fun ComposeUiTest.windowBounds(): Rect = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot

private fun Rect.within(outer: Rect) =
    left >= outer.left - SLACK && right <= outer.right + SLACK && top >= outer.top - SLACK && bottom <= outer.bottom + SLACK

/** Selects the day [isoDate] by pressing its cell; with [byAction] the cell's click action is invoked, not a touch at its position. */
fun ComposeUiTest.selectDay(isoDate: String, byAction: Boolean = false) {
    val cell = dayCellMatcher(isoDate) and hasClickAction()
    waitUntil("the cell of $isoDate is shown", 5_000) { onAllNodes(cell).fetchSemanticsNodes().isNotEmpty() }
    if (byAction) {
        onNode(cell).performSemanticsAction(SemanticsActions.OnClick) { it() }
    } else {
        onNode(cell).performClick()
    }
    waitForIdle()
    scanAccessibility()
}

/** The dates of the day cells that report the selected state. */
fun ComposeUiTest.selectedDays(): List<String> = dayCellNodes().filter { it.config.getOrNull(SemanticsProperties.Selected) == true }
    .map {
        it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(", ").split(", ").first()
            .removePrefix(CalendarTexts.CELL_PREFIX)
    }.sorted()

/** The whole month is visible: its day cells (all [days] of them) lie inside the window of the test. */
fun ComposeUiTest.monthFullyVisible(days: Int): Boolean {
    val window = windowBounds()
    val cells = dayCellNodes()
    return cells.size == days && cells.all { it.boundsInRoot.within(window) }
}

// ---- The day panel ---------------------------------------------------------------------------------------------------

private fun inDayPanel() = hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL))

/** The bounds of the group "Day panel", or null when the screen has none. */
fun ComposeUiTest.dayPanelBounds(): Rect? =
    onAllNodes(hasContentDescription(NavigationTexts.DAY_PANEL), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot

/** Every text shown inside the group "Day panel", in the order of the tree. */
fun ComposeUiTest.dayPanelTexts(): List<String> = onAllNodes(inDayPanel(), useUnmergedTree = true).fetchSemanticsNodes()
    .flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

fun ComposeUiTest.dayPanelShows(text: String): Boolean = text in dayPanelTexts()

/** Waits until the group "Day panel" shows [text]: the day's workout is loaded. */
fun ComposeUiTest.waitForDayPanelText(text: String) {
    waitUntil("the day panel shows \"$text\"", 5_000) { dayPanelShows(text) }
}

/** The group "Day panel" holds a button with the text [text] (the node that can be clicked and shows that text). */
fun ComposeUiTest.dayPanelButtonShown(text: String): Boolean = onAllNodes(
    hasClickAction() and (hasText(text) or hasAnyDescendant(hasText(text))) and inDayPanel(),
    useUnmergedTree = true,
).fetchSemanticsNodes().isNotEmpty()

/** Presses the day panel's own "Log workout" by its click action (a touch could land outside the test root, as in [selectDay]). */
fun ComposeUiTest.pressLogWorkoutInDayPanel() {
    val button = hasText(NavigationTexts.LOG_WORKOUT) and hasClickAction() and inDayPanel()
    waitUntil("the day panel's button is shown", 5_000) { onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
    onNode(button).performSemanticsAction(SemanticsActions.OnClick) { it() }
    waitForIdle()
}

/** Opens the workout listed in the day panel whose row shows [exerciseName] (DES-002 §3.2: choosing a workout opens it). */
fun ComposeUiTest.openWorkoutInDayPanel(exerciseName: String) {
    val named = hasText(exerciseName, substring = true)
    val row = hasClickAction() and (named or hasAnyDescendant(named)) and inDayPanel()
    waitUntil("the workout with $exerciseName is listed in the day panel", 5_000) {
        onAllNodes(row, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }
    onAllNodes(row, useUnmergedTree = true)[0].performClick()
    waitForIdle()
}

/**
 * The month and the day panel are side by side: the group "Day panel" starts where the month's day cells end, and the two share
 * some of their height. False when the screen has no group "Day panel" (the phone layout has none, D-4).
 */
fun ComposeUiTest.monthAndPanelSideBySide(): Boolean {
    val panel = dayPanelBounds() ?: return false
    val cells = dayCellNodes().map { it.boundsInRoot }
    if (cells.isEmpty()) return false
    val monthRight = cells.maxOf { it.right }
    val monthTop = cells.minOf { it.top }
    val monthBottom = cells.maxOf { it.bottom }
    return panel.left >= monthRight - SLACK && minOf(panel.bottom, monthBottom) - maxOf(panel.top, monthTop) > 0f
}

// ---- A day panel that scrolls ----------------------------------------------------------------------------------------

private val scrollsVertically = SemanticsMatcher("scrolls vertically") { it.config.contains(SemanticsProperties.VerticalScrollAxisRange) }

/**
 * Scrolls the day panel's scroll area from its start to its end, in steps by the scroll action (a touch swipe at the panel's
 * position could land outside the test root in a window wider than it), and calls [check] at the start and after each step.
 * The scroll area is the vertical one that overlaps the group "Day panel" and holds none of the month's day cells; it fails when
 * there is none, or when it has nothing beyond its window to scroll to.
 */
fun ComposeUiTest.scrollDayPanelToEnd(check: (where: String) -> Unit) {
    val panel = dayPanelBounds()
    assertTrue(panel != null, "the screen has a group \"${NavigationTexts.DAY_PANEL}\"")
    val cellCentres = dayCellNodes().map { it.boundsInRoot.center }
    val scroller = onAllNodes(scrollsVertically, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { node ->
        node.boundsInRoot.overlaps(panel) && cellCentres.none { node.boundsInRoot.contains(it) }
    }
    assertTrue(scroller != null, "the day panel has a vertical scroll area that does not hold the month")
    val id = scroller.id
    fun position() = onAllNodes(SemanticsMatcher("node $id") { it.id == id }, useUnmergedTree = true).fetchSemanticsNodes().single()
        .config[SemanticsProperties.VerticalScrollAxisRange].let { it.value() to it.maxValue() }
    assertTrue(position().second > 0f, "the day panel's workout is taller than the panel: its scroll area has content beyond its window")
    check("at the start")
    var steps = 0
    while (position().let { it.first < it.second } && steps++ < 100) {
        onAllNodes(SemanticsMatcher("node $id") { it.id == id }, useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 300f) }
        waitForIdle()
        check("after scrolling step $steps")
    }
    assertEquals(position().second, position().first, "the day panel was scrolled to its end")
}

/** The texts of [names] that are shown inside the panel's window now: their bounds lie between the panel's top and bottom. */
fun ComposeUiTest.exercisesVisibleInPanel(names: Collection<String>): Set<String> {
    val panel = dayPanelBounds() ?: return emptySet()
    return names.filter { name ->
        onAllNodes(hasText(name) and inDayPanel(), useUnmergedTree = true).fetchSemanticsNodes().any {
            it.boundsInRoot.top >= panel.top - SLACK && it.boundsInRoot.bottom <= panel.bottom + SLACK
        }
    }.toSet()
}
