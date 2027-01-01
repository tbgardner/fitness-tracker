@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import org.jetbrains.compose.resources.getString
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of the wide window (CP-005/US-9; TST-005 TC-9.1.1, TC-9.2.1, TC-9.3.1) find things, from ARCH-005 §3.2 and D-9:
 * - the wide workout screen has the exercise cards in two columns and the exercise picker as a column at the right, always
 *   shown: its field "Search exercises" is on the screen with the sets. The phone layout has the picker only after "Add exercise";
 * - the day panel of Calendar holds the day's workout, with each exercise's name and each set's text "<reps> × <weight>";
 * - "visible without scrolling" is read from the bounds of a node: they lie inside the test window (height 800 dp).
 */

const val SEARCH_FIELD = "Search exercises"

/** The app in a window whose width the test changes while the app runs (CP-005/US-9.AC-3): the same composition, a new width. */
class ResizableWindowApp(private val test: ComposeUiTest, initialWidthDp: Int, private val heightDp: Int = WindowHeight.WIDE) {
    private var width by mutableStateOf(initialWidthDp)

    /** Opens the app, signed in as the first user, at the initial width, with the fixed clock 2026-12-25 18:05. */
    suspend fun openAndLogIn(cognito: CognitoClient, api: FitnessApiClient) {
        Res.allStringResources.values.forEach { getString(it) }
        test.setContent {
            AppWindow(
                cognito = cognito,
                api = api,
                widthDp = width,
                allowWide = true,
                clock = FixedTime.clock(FixedTime.DRAFT_NOW) as Clock,
                timeZone = FixedTime.UTC_PLUS_2,
                heightDp = heightDp,
            )
        }
        test.logInAs(DraftUsers.FIRST_EMAIL, DraftUsers.PASSWORD)
        test.waitForIdle()
    }

    /** The user makes the window [widthDp] dp wide. */
    fun resizeTo(widthDp: Int) {
        width = widthDp
        test.waitForIdle()
    }
}

private fun ComposeUiTest.windowBounds(): Rect = onNodeWithTag(TEST_WINDOW_TAG).fetchSemanticsNode().boundsInRoot

private fun Rect.within(outer: Rect) = left >= outer.left - 0.5f &&
    right <= outer.right + 0.5f &&
    top >= outer.top - 0.5f &&
    bottom <= outer.bottom + 0.5f

private fun ComposeUiTest.fieldNode(label: String): SemanticsNode? =
    onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).fetchSemanticsNodes().firstOrNull()

/**
 * Presses a control by its click action, not by a touch at its place: in a window of 1280 dp the test root is 1024 dp wide, and
 * a touch outside the root is refused (as WideCalendarUiTest does with `byAction`).
 */
fun ComposeUiTest.pressByAction(matcher: SemanticsMatcher, what: String) {
    waitUntil("$what is shown", 5_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    onAllNodes(matcher)[0].performSemanticsAction(SemanticsActions.OnClick) { it() }
    waitForIdle()
    scanAccessibility()
}

/** Opens the workout listed in the day panel whose row shows [exerciseName], by the row's click action. */
fun ComposeUiTest.openWorkoutInDayPanelByAction(exerciseName: String) {
    val named = hasText(exerciseName, substring = true)
    val row = hasClickAction() and (named or hasAnyDescendant(named)) and
        hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL))
    waitUntil("the workout with $exerciseName is listed in the day panel", 5_000) {
        onAllNodes(row, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }
    onAllNodes(row, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick) { it() }
    waitForIdle()
}

/** The bounds of the field [label], or null when the screen has none (nothing is scrolled to). */
fun ComposeUiTest.fieldBounds(label: String): Rect? = fieldNode(label)?.boundsInRoot

/** The wide layout of a workout: the exercise picker's field "Search exercises" is on the screen next to the sets. */
fun ComposeUiTest.wideWorkoutLayoutShown(): Boolean = fieldNode(SEARCH_FIELD) != null

/** Starts a workout with [lift] with one empty set in either layout: in the wide one the picker is already open. */
fun ComposeUiTest.startWorkoutWithAnyLayout(lift: Lift) {
    pressByAction(
        hasText(WorkoutTexts.LOG_WORKOUT) and hasClickAction() and
            !hasAnyAncestor(hasContentDescription(NavigationTexts.EMPTY_MONTH)) and
            !hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL)),
        "the \"${WorkoutTexts.LOG_WORKOUT}\" button",
    )
    if (fieldNode(SEARCH_FIELD) != null) {
        onNode(hasSetTextAction() and (hasText(SEARCH_FIELD) or hasContentDescription(SEARCH_FIELD))).performTextClearance()
        onNode(hasSetTextAction() and (hasText(SEARCH_FIELD) or hasContentDescription(SEARCH_FIELD))).performTextInput(lift.name)
        waitForIdle()
        pressByAction(hasText(lift.name) and hasClickAction() and !hasSetTextAction(), "the card of ${lift.name}")
        // The card of the exercise is shown; its first set is added below when the screen did not add one (as on the phone).
        waitUntil("the card of ${lift.name} is shown", 5_000) {
            onAllNodes(hasText(WorkoutTexts.addSet(lift.name)) or hasContentDescription(WorkoutTexts.addSet(lift.name)))
                .fetchSemanticsNodes().isNotEmpty()
        }
    } else {
        addExercise(lift.name)
    }
    if (fieldNode(lift.reps(1)) == null) addSet(lift.name)
}

/** Every field of the [sets] sets of each lift (reps and weight) lies inside the window: nothing needs scrolling. Returns the bounds. */
fun ComposeUiTest.assertSetsVisibleWithoutScrolling(lifts: List<Lift>, sets: Int): Map<Pair<Lift, Int>, Rect> {
    val window = windowBounds()
    val found = mutableMapOf<Pair<Lift, Int>, Rect>()
    lifts.forEach { lift ->
        (1..sets).forEach { n ->
            listOf(lift.reps(n), lift.weight(n)).forEach { label ->
                val bounds = fieldBounds(label)
                assertTrue(bounds != null, "the field \"$label\" is on the screen")
                assertTrue(bounds.within(window), "the field \"$label\" is visible without scrolling: $bounds in $window")
            }
            found[lift to n] = fieldBounds(lift.reps(n))!!
        }
    }
    return found
}

/** The picker's field "Search exercises" is at the right of every one of [fields] and inside the window. */
fun ComposeUiTest.assertPickerColumnAtRight(fields: Collection<Rect>) {
    val picker = fieldBounds(SEARCH_FIELD)
    assertTrue(picker != null, "the exercise picker is shown beside the exercises (field \"$SEARCH_FIELD\")")
    assertTrue(picker.within(windowBounds()), "the exercise picker is inside the window: $picker")
    assertTrue(fields.all { picker.left >= it.right - 0.5f }, "the exercise picker is at the right of the exercise cards")
}

// ---- Calendar, 1280 x 800 --------------------------------------------------------------------------------------------

private fun ComposeUiTest.panelBounds(): Rect? = dayPanelBounds()

/** The texts [wanted] shown in the day panel, each with the bounds of every node that shows it, in the panel's window. */
fun ComposeUiTest.assertWorkoutFullyInDayPanel(names: List<String>, setTexts: Map<String, Int>) {
    val panel = panelBounds()
    assertTrue(panel != null, "the screen has a group \"${NavigationTexts.DAY_PANEL}\"")
    val window = windowBounds()
    fun nodesWith(text: String) = onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
        .filter { node ->
            generateSequence(node) { it.parent }.any { p -> p.config.contentDescriptions().contains(NavigationTexts.DAY_PANEL) }
        }
    names.forEach { name ->
        val inside = nodesWith(name).filter { it.boundsInRoot.within(panel) && it.boundsInRoot.within(window) }
        assertTrue(inside.isNotEmpty(), "the workout shows $name inside the day panel, without scrolling")
    }
    setTexts.forEach { (text, count) ->
        val inside = nodesWith(text).filter { it.boundsInRoot.within(panel) && it.boundsInRoot.within(window) }
        assertEquals(count, inside.size, "the number of sets shown as \"$text\" in the day panel, without scrolling")
    }
}

private fun androidx.compose.ui.semantics.SemanticsConfiguration.contentDescriptions(): List<String> =
    getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty()

private fun <T> androidx.compose.ui.semantics.SemanticsConfiguration.getOrNull(
    key: androidx.compose.ui.semantics.SemanticsPropertyKey<T>,
): T? = if (contains(key)) get(key) else null

/**
 * No empty column beside the month and the day panel is wider than [maxGap] dp: between the navigation and the month, between the
 * month and the day panel, and between the day panel and the window's right edge.
 */
fun ComposeUiTest.assertNoEmptyColumnWiderThan(maxGap: Float) {
    val window = windowBounds()
    val panel = panelBounds()
    assertTrue(panel != null, "the screen has a group \"${NavigationTexts.DAY_PANEL}\"")
    val cells = onAllNodes(hasClickAction() and hasContentDescription(CalendarTexts.CELL_PREFIX, substring = true)).fetchSemanticsNodes()
        .map { it.boundsInRoot }
    assertTrue(cells.isNotEmpty(), "the month is shown")
    val navigation = onAllNodes(hasContentDescription(NavigationTexts.BAR), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    val monthLeft = cells.minOf { it.left }
    val monthRight = cells.maxOf { it.right }
    val beforeMonth = monthLeft - (navigation?.boundsInRoot?.right ?: window.left)
    val betweenMonthAndPanel = panel.left - monthRight
    val afterPanel = window.right - panel.right
    assertTrue(beforeMonth <= maxGap, "the column between the navigation and the month is $beforeMonth dp wide, at most $maxGap")
    assertTrue(
        betweenMonthAndPanel <= maxGap,
        "the column between the month and the day panel is $betweenMonthAndPanel dp wide, at most $maxGap",
    )
    assertTrue(afterPanel <= maxGap, "the column beside the day panel is $afterPanel dp wide, at most $maxGap")
}
