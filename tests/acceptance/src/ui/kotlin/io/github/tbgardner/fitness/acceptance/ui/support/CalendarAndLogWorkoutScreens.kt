@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import kotlinx.datetime.TimeZone
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * What the ui cases of SPEC-002/US-1.AC-3, US-3, US-4 and US-5 (PLAN-002/TASK-7) share. Every word is DES-002 §3.2's: the day
 * cell's label "Calendar day <yyyy-MM-dd>, <Muscle group> dot, ..., Today", the group "Empty month" with the message "No workouts
 * this month" and its "Log workout" button, and "Previous performance set <n>" with the text "<reps> × <weight>". The words
 * DES-001 §3.2 gives and DES-002 §3.2 leaves unchanged come from WorkoutTexts, HistoryTexts and ExerciseTexts.
 */
object CalendarTexts {
    const val NO_WORKOUTS = "No workouts this month" // SPEC-002/US-5.AC-3
    const val FIRST_TIME = "First time logging this exercise" // SPEC-001/US-5.AC-3, DES-002 §3.2
    const val DAY_CELL_PREFIX = "Calendar day "
    const val TODAY_SUFFIX = ", Today" // DES-002 §3.2, D-6

    /** The label of a day cell with these dots, in this order, and the today mark when [today]. */
    fun dayLabel(isoDate: String, dots: List<String> = emptyList(), today: Boolean = false) =
        HistoryTexts.dayCell(isoDate) + dots.joinToString("") { ", $it dot" } + if (today) TODAY_SUFFIX else ""
}

/** The date of the fixed clock's today (TST-002 test_data) as the day cells write it. */
const val TODAY_ISO = "2026-12-15"

/**
 * Starts the app at [widthDp] with the faked clients and the fixed clock, logs in, and waits until the calendar's day cells are
 * shown. [now] is the moment of the clock and [zone] the user's time zone (default: 12:00 on 2026-12-15 in UTC+2, TST-002).
 */
suspend fun ComposeUiTest.startCalendar(
    api: FakeHistoryApi,
    now: Instant = FixedTime.noonOf(FixedTime.TODAY, FixedTime.UTC_PLUS_2),
    zone: TimeZone = FixedTime.UTC_PLUS_2,
    widthDp: Int = WindowWidth.PHONE,
    heightDp: Int? = null,
): FakeCognitoClient {
    loadAppMessages()
    val cognito = FakeCognitoClient()
    setAppContent(cognito, api.client(), widthDp = widthDp, heightDp = heightDp, clock = FixedTime.clock(now), timeZone = zone)
    logInAs("user@example.com", "Lift2026")
    waitUntil("the calendar's day cells are shown", 5_000) { dayCellLabels().isNotEmpty() }
    return cognito
}

/**
 * The label of every day cell shown, by date: the first accessibility label of the cell that starts with "Calendar day "
 * (DES-002 §3.2: one label with the date, the dots and the today mark).
 */
fun ComposeUiTest.dayCellLabels(): Map<String, String> {
    val labels = linkedMapOf<String, String>()
    onAllNodes(
        hasContentDescription(CalendarTexts.DAY_CELL_PREFIX, substring = true) and hasClickAction(),
    ).fetchSemanticsNodes().forEach { node ->
        val label = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().firstOrNull {
            it.startsWith(CalendarTexts.DAY_CELL_PREFIX)
        }
        if (label != null) labels[label.removePrefix(CalendarTexts.DAY_CELL_PREFIX).substringBefore(',')] = label
    }
    return labels
}

/** Waits until the day cell of [isoDate] is shown (the month's workouts are loaded when the cells are drawn). */
fun ComposeUiTest.waitForDayCell(isoDate: String) {
    waitUntil("the day cell of $isoDate is shown", 5_000) { isoDate in dayCellLabels() }
}

/** Waits until the day cell of [isoDate] shows a dot, that is, until the month's workouts are in the cells. */
fun ComposeUiTest.waitForDots(isoDate: String) {
    waitUntil("the day cell of $isoDate shows its dots", 5_000) { dayCellLabels()[isoDate]?.contains(" dot") == true }
}

fun ComposeUiTest.nextMonth() = pressControl(HistoryTexts.NEXT_MONTH)

fun ComposeUiTest.previousMonth() = pressControl(HistoryTexts.PREVIOUS_MONTH)

/** The dates of the day cells that are marked as today: those whose label ends with ", Today" (DES-002 §3.2). */
fun ComposeUiTest.cellsMarkedToday(): List<String> = dayCellLabels().filterValues { it.endsWith(CalendarTexts.TODAY_SUFFIX) }.keys.toList()

/** Whether a node shows exactly [text], as text or as accessibility label. */
fun ComposeUiTest.shownExactly(text: String): Boolean =
    onAllNodes(hasText(text) or hasContentDescription(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

fun ComposeUiTest.assertNoWorkoutsMessageShown() =
    assertTrue(shownExactly(CalendarTexts.NO_WORKOUTS), "\"${CalendarTexts.NO_WORKOUTS}\" is shown")

fun ComposeUiTest.assertNoWorkoutsMessageNotShown() =
    assertTrue(!shownExactly(CalendarTexts.NO_WORKOUTS), "\"${CalendarTexts.NO_WORKOUTS}\" is not shown")

private fun emptyMonthGroup() = hasContentDescription(NavigationTexts.EMPTY_MONTH)

/** The message and a "Log workout" button are inside the group "Empty month" (DES-002 §3.2), so the button is next to the message. */
fun ComposeUiTest.assertEmptyMonthHoldsMessageAndButton() {
    val message = onAllNodes(hasText(CalendarTexts.NO_WORKOUTS) and hasAnyAncestor(emptyMonthGroup()), useUnmergedTree = true)
    assertTrue(
        message.fetchSemanticsNodes().isNotEmpty(),
        "the group \"${NavigationTexts.EMPTY_MONTH}\" holds \"${CalendarTexts.NO_WORKOUTS}\"",
    )
    val button = onAllNodes(
        hasClickAction() and (hasText(NavigationTexts.LOG_WORKOUT) or hasAnyDescendant(hasText(NavigationTexts.LOG_WORKOUT))) and
            hasAnyAncestor(emptyMonthGroup()),
        useUnmergedTree = true,
    )
    assertTrue(
        button.fetchSemanticsNodes().isNotEmpty(),
        "the group \"${NavigationTexts.EMPTY_MONTH}\" holds a \"${NavigationTexts.LOG_WORKOUT}\" button",
    )
}

/** The calendar's own "Log workout" button: the one that is not inside the group "Empty month" (DES-002 §3.2). */
private fun calendarStartButton() = hasText(NavigationTexts.LOG_WORKOUT) and hasClickAction() and !hasAnyAncestor(emptyMonthGroup())

/** On Calendar: starts a new workout with the calendar's own "Log workout" button (an empty month has a second one). */
fun ComposeUiTest.startNewWorkoutFromCalendar() {
    waitUntil("the calendar's \"${NavigationTexts.LOG_WORKOUT}\" button is shown", 5_000) {
        onAllNodes(calendarStartButton()).fetchSemanticsNodes().isNotEmpty()
    }
    onAllNodes(calendarStartButton()).onFirst().performClick()
    waitForIdle()
    scanAccessibility()
}

/** The weekday headers, the legend and the two month buttons, for TC-5.5.1. */
fun ComposeUiTest.assertWeekdayHeadersShown() {
    HistoryTexts.WEEKDAYS.forEach { assertTrue(shownExactly(it), "the weekday header \"$it\" is shown") }
}

fun ComposeUiTest.assertLegendShown() {
    assertTrue(shownExactly(HistoryTexts.LEGEND), "the legend is shown")
    val inLegend = hasAnyAncestor(hasContentDescription(HistoryTexts.LEGEND) or hasText(HistoryTexts.LEGEND))
    io.github.tbgardner.fitness.shared.model.MuscleGroup.entries.forEach { group ->
        val entries = onAllNodes(hasText(HistoryTexts.group(group)) and inLegend, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(entries.isNotEmpty(), "the legend has an entry for ${HistoryTexts.group(group)}")
    }
}

// ---- Colour and contrast, on the theme tokens (TST-002 strategy ui) ---------------------------------------------------

/** WCAG 2.1 relative luminance of an sRGB colour. */
private fun luminance(c: Color): Double {
    fun channel(v: Float): Double = v.toDouble().let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
}

/** WCAG 2.1 contrast ratio of two opaque colours. */
fun contrastRatio(a: Color, b: Color): Double {
    val la = luminance(a)
    val lb = luminance(b)
    return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
}

// ---- Scrolling (TC-3.1.1) ----------------------------------------------------------------------------------------------

/** The screen's vertical scroll position and range: the scrollable node with the longest range, or null when none scrolls. */
private fun ComposeUiTest.verticalScroll(): Pair<Float, Float>? =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
        .fetchSemanticsNodes().mapNotNull { node -> node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) }
        .map { it.value() to it.maxValue() }.maxByOrNull { it.second }

/** The length the screen can scroll, in pixels (0 when it does not scroll). */
fun ComposeUiTest.scrollRange(): Float = verticalScroll()?.second ?: 0f

/** Scrolls the screen by [dy] pixels, as a swipe does, and waits for it to settle. Returns the position after it. */
fun ComposeUiTest.scrollScreenBy(dy: Float): Float {
    val scrollable = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes()
        .maxByOrNull { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() }
    assertTrue(scrollable != null, "the screen scrolls vertically")
    scrollable.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, dy)
        ?: error("the screen's scroll container offers no scroll action")
    waitForIdle()
    return verticalScroll()?.first ?: 0f
}

/**
 * The node's own place and size, not clipped by any scroll container: `boundsInRoot` is clipped, so a part hidden under an edge
 * is missing from it and a half-hidden node would look as if it fitted. Fails when the clipped bounds are smaller than the node.
 */
private fun SemanticsNode.unclippedBounds(what: String): Rect {
    val own = Rect(positionInRoot, size.toSize())
    val shown = boundsInRoot
    assertTrue(
        kotlin.math.abs(shown.width - own.width) <= 1f && kotlin.math.abs(shown.height - own.height) <= 1f,
        "$what is not cut off by its container: shown $shown of $own",
    )
    return own
}

/** The bounds of the calendar's "Log workout" button, which must be one node (not hidden or doubled). */
private fun ComposeUiTest.logWorkoutBounds(): Rect {
    val nodes = onAllNodes(calendarStartButton()).fetchSemanticsNodes()
    assertEquals(1, nodes.size, "there is one \"${NavigationTexts.LOG_WORKOUT}\" button on Calendar")
    return nodes.single().unclippedBounds("the \"${NavigationTexts.LOG_WORKOUT}\" button")
}

/** The "Log workout" button is inside the window of the test, in every part: not cut off at any edge. */
fun ComposeUiTest.assertLogWorkoutFullyVisible(where: String) {
    val bounds = logWorkoutBounds()
    val root = windowBounds()
    assertTrue(
        bounds.width > 0f &&
            bounds.height > 0f &&
            bounds.left >= root.left &&
            bounds.right <= root.right &&
            bounds.top >= root.top &&
            bounds.bottom <= root.bottom,
        "\"${NavigationTexts.LOG_WORKOUT}\" is fully visible $where: button $bounds, window $root",
    )
}

// ---- The log-workout screen's set rows (TC-4.x) --------------------------------------------------------------------------

/** Starts the log-workout screen at [widthDp] with the previous performance of [api], on a new workout from Calendar. */
suspend fun ComposeUiTest.startLogWorkoutWith(api: FakeApi, widthDp: Int): FakeCognitoClient {
    loadAppMessages()
    val cognito = FakeCognitoClient()
    setAppContent(
        cognito,
        api.client,
        widthDp = widthDp,
        clock = FixedTime.clock(FixedTime.noonOf(FixedTime.TODAY, FixedTime.UTC_PLUS_2)),
        timeZone = FixedTime.UTC_PLUS_2,
    )
    logInAs("user@example.com", "Lift2026")
    startNewWorkoutFromCalendar()
    return cognito
}

private fun previousCell(number: Int) = hasContentDescription(ExerciseTexts.previousOfSet(number))

private fun entryField(label: String) = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** The bounds of the previous-performance cell of set [number] (one node), found by its label "Previous performance set <n>". */
fun ComposeUiTest.previousCellBounds(number: Int): Rect {
    val nodes = onAllNodes(previousCell(number), useUnmergedTree = true).fetchSemanticsNodes()
    assertEquals(1, nodes.size, "there is one previous-performance cell for set $number")
    return nodes.single().unclippedBounds("the previous-performance cell of set $number")
}

private fun ComposeUiTest.fieldBounds(label: String): Rect {
    val nodes = onAllNodes(entryField(label)).fetchSemanticsNodes()
    assertEquals(1, nodes.size, "there is one field \"$label\"")
    return nodes.single().unclippedBounds("the field \"$label\"")
}

private fun ComposeUiTest.windowBounds(): Rect = onAllNodes(hasTestTag(TEST_WINDOW_TAG)).fetchSemanticsNodes().single().boundsInRoot

private fun hasTestTag(tag: String) = SemanticsMatcher.expectValue(SemanticsProperties.TestTag, tag)

/** The text a previous-performance cell shows, "" when it shows none. */
fun ComposeUiTest.previousText(number: Int): String = textOfLabelled(ExerciseTexts.previousOfSet(number))

/**
 * Asserts that set [number] of [exercise] is a row of three separate columns, in the order previous performance, reps, weight:
 * the three cells are side by side on one line of the row (their vertical spans overlap), in that order, with no overlap.
 */
fun ComposeUiTest.assertThreeSeparateColumns(exercise: String, number: Int) {
    val previous = previousCellBounds(number)
    val reps = fieldBounds(WorkoutTexts.reps(exercise, number))
    val weight = fieldBounds(WorkoutTexts.weight(exercise, number))
    assertTrue(previous.right <= reps.left, "set $number: the previous-performance column ($previous) is left of the reps column ($reps)")
    assertTrue(reps.right <= weight.left, "set $number: the reps column ($reps) is left of the weight column ($weight)")
    assertTrue(
        previous.top < reps.bottom && reps.top < previous.bottom && reps.top < weight.bottom && weight.top < reps.bottom,
        "set $number: the three columns are in one row (previous $previous, reps $reps, weight $weight)",
    )
}

/** The previous-performance cell shows "<reps> × <weight>" (a unit "kg" may follow, DES-001 §3.2), and nothing else. */
fun ComposeUiTest.assertPreviousShows(number: Int, reps: Int, weight: Int) {
    val text = previousText(number)
    assertTrue(
        Regex("""$reps × $weight(\.0+)?( ?kg)?""").matches(text.trim()),
        "the previous-performance cell of set $number shows \"$reps × $weight\", but shows \"$text\"",
    )
}

/**
 * The three columns of set [number] of [exercise] are fully visible at the width of the window, without scrolling sideways: each
 * is inside the window, none overflows (text that does not fit wraps, it is not clipped), and no node scrolls sideways.
 */
fun ComposeUiTest.assertColumnsFullyVisible(exercise: String, number: Int) {
    val window = windowBounds()
    assertEquals(WindowWidth.NARROW.dp, windowWidth(), "the window is ${WindowWidth.NARROW} dp wide")
    listOf(
        "previous performance" to previousCellBounds(number),
        "reps" to fieldBounds(WorkoutTexts.reps(exercise, number)),
        "weight" to fieldBounds(WorkoutTexts.weight(exercise, number)),
    ).forEach { (column, bounds) ->
        assertTrue(
            bounds.width > 0f && bounds.height > 0f && bounds.left >= window.left && bounds.right <= window.right,
            "set $number: the $column column is fully inside the window ($bounds, window $window)",
        )
    }
    // The previous-performance text is not clipped, ellipsised or cut off.
    val cell = onAllNodes(previousCell(number), useUnmergedTree = true).fetchSemanticsNodes().single()
    val layouts = mutableListOf<TextLayoutResult>()
    cell.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    layouts.forEach { layout ->
        assertTrue(!layout.didOverflowWidth && !layout.didOverflowHeight, "set $number: the previous-performance text is not clipped")
    }
    val sideways = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.HorizontalScrollAxisRange), useUnmergedTree = true)
        .fetchSemanticsNodes().filter { it.config[SemanticsProperties.HorizontalScrollAxisRange].maxValue() > 0f }
    assertTrue(sideways.isEmpty(), "nothing on the screen scrolls sideways")
}

/** The line "First time logging this exercise" is shown above the set rows and starts in the previous-performance column. */
fun ComposeUiTest.assertFirstTimeLineInPreviousColumn(exercise: String) {
    val nodes = onAllNodes(hasText(CalendarTexts.FIRST_TIME), useUnmergedTree = true).fetchSemanticsNodes()
    assertTrue(nodes.isNotEmpty(), "\"${CalendarTexts.FIRST_TIME}\" is shown")
    val line = nodes.first().boundsInRoot
    val previous = previousCellBounds(1)
    val reps = fieldBounds(WorkoutTexts.reps(exercise, 1))
    assertTrue(line.bottom <= previous.top + 1f, "\"${CalendarTexts.FIRST_TIME}\" is above the set rows (line $line, first row $previous)")
    assertTrue(
        line.left >= previous.left - 1f && line.left < reps.left,
        "\"${CalendarTexts.FIRST_TIME}\" is in the previous-performance column (line $line, column $previous, reps column $reps)",
    )
}

/** Scrolls the log-workout screen to the control with [label], so a set row below the window can be measured. */
fun ComposeUiTest.scrollTo(label: String) {
    onAllNodes(hasText(label) or hasContentDescription(label)).onFirst().performScrollTo()
    waitForIdle()
}

/** Rows aligned by set number: the previous cell of set n is on the line of the reps field of set n, and rows run top to bottom. */
fun ComposeUiTest.assertRowsAlignedBySetNumber(exercise: String, sets: Int) {
    var lastTop = Float.NEGATIVE_INFINITY
    (1..sets).forEach { n ->
        val previous = previousCellBounds(n)
        val reps = fieldBounds(WorkoutTexts.reps(exercise, n))
        assertTrue(
            previous.top < reps.bottom && reps.top < previous.bottom,
            "set $n: its previous-performance cell is on the row of its reps field",
        )
        assertTrue(reps.top > lastTop, "set $n is below set ${n - 1}")
        lastTop = reps.top
    }
}

/** A saved workout of the fake API on [at] ("yyyy-MM-ddTHH:mm:ss+02:00") with one exercise of each [groups] entry. */
fun workoutWithGroups(
    id: String,
    at: String,
    groups: List<Pair<String, io.github.tbgardner.fitness.shared.model.MuscleGroup>>,
): WorkoutDto = savedWorkout(
    id,
    at,
    *groups.map { (name, group) -> Triple(name.lowercase().replace(' ', '-'), name, group) }.toTypedArray(),
    sets = listOf(io.github.tbgardner.fitness.shared.api.SetDto(reps = 5, weightKg = 100.0)),
)
