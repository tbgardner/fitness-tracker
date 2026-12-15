@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * What the ui cases of SPEC-002/US-1.AC-2 and US-2 share (PLAN-002/TASK-6): a signed-in start at a window width, and the
 * assertions on where the navigation bar is and which entry is marked. They use only the words of DES-002 §3.2.
 */

/** Starts the app at [widthDp] with the fake clients and the fixed clock of TST-002, logs in, and returns the fake Cognito client. */
suspend fun ComposeUiTest.startSignedIn(
    widthDp: Int,
    allowWide: Boolean = false,
    appearance: DeviceAppearance = DeviceAppearance.Dark,
    api: FakeHistoryApi = FakeHistoryApi(),
): FakeCognitoClient {
    loadAppMessages()
    val cognito = FakeCognitoClient()
    setAppContent(
        cognito,
        api.client(),
        widthDp = widthDp,
        allowWide = allowWide,
        clock = FixedTime.clock(FixedTime.noonOf(FixedTime.TODAY)),
        timeZone = FixedTime.UTC_PLUS_2,
        appearance = appearance,
    )
    logInAs("user@example.com", "Lift2026")
    return cognito
}

/** The navigation bar is shown at the bottom of the window: as wide as the window, touching its lower edge. */
fun ComposeUiTest.assertBarAtBottom() {
    assertTrue(navigationBarShown(), "the navigation bar is shown")
    val bar = navigationBar().getBoundsInRoot()
    val window = onTagBounds()
    val root = onRoot().getBoundsInRoot()
    assertTrue(bar.bottom >= root.bottom - 2.dp, "the bar is at the bottom of the screen (bar bottom ${bar.bottom}, screen ${root.bottom})")
    assertTrue(bar.top > root.bottom / 2, "the bar is in the lower half of the screen")
    assertTrue(
        (bar.right - bar.left) >= (window.right - window.left) - 2.dp,
        "the bar spans the width of the window (${bar.right - bar.left} of ${window.right - window.left})",
    )
}

/** The navigation bar is shown on the left side of the window, a column that does not reach to the middle, not at the bottom. */
fun ComposeUiTest.assertBarAtLeft() {
    assertTrue(navigationBarShown(), "the navigation bar is shown")
    val bar = navigationBar().getBoundsInRoot()
    val window = onTagBounds()
    assertTrue(bar.left <= window.left + 2.dp, "the bar is at the left edge of the window (bar left ${bar.left}, window ${window.left})")
    assertTrue(bar.right < window.left + (window.right - window.left) / 2, "the bar is on the left side, narrower than half the window")
    assertTrue((bar.bottom - bar.top) > (bar.right - bar.left), "the bar is a column, taller than wide")
}

private fun ComposeUiTest.onTagBounds() = onNodeWithTag(TEST_WINDOW_TAG).getBoundsInRoot()

private fun labelledEntry(name: String) = hasContentDescription(name) or hasText(name)

/** The entry [name] inside the node labelled "Navigation bar" (an entry elsewhere on the screen doesn't count). */
private fun ComposeUiTest.barEntry(name: String) = onNode(
    labelledEntry(name) and hasClickAction() and hasAnyAncestor(hasContentDescription(NavigationTexts.BAR)),
)

/** Exactly the entry [name] of the navigation bar reports the selected state; the other two entries do not. */
fun ComposeUiTest.assertMarkedEntry(name: String) {
    NavigationTexts.ENTRIES.forEach { entry ->
        val selected = barEntry(entry).fetchSemanticsNode("the entry \"$entry\" is in the navigation bar")
            .config.getOrNull(SemanticsProperties.Selected) == true
        assertTrue(selected == (entry == name), if (entry == name) "\"$entry\" is the marked entry" else "\"$entry\" is not marked")
    }
}

/** The three entries "Calendar", "PRs" and "Profile" are in the navigation bar. */
fun ComposeUiTest.assertThreeEntries() {
    NavigationTexts.ENTRIES.forEach { barEntry(it).assertExists("the entry \"$it\" is in the navigation bar") }
}

/** Every navigation entry is at least 48 dp high and wide (SPEC-002/NFR-2). */
fun ComposeUiTest.assertEntriesAtLeast48dp() {
    NavigationTexts.ENTRIES.forEach { entry ->
        val bounds = barEntry(entry).getBoundsInRoot()
        val min: Dp = 48.dp
        assertTrue(
            bounds.right - bounds.left >= min && bounds.bottom - bounds.top >= min,
            "the entry \"$entry\" is at least 48 dp: ${bounds.right - bounds.left} × ${bounds.bottom - bounds.top}",
        )
    }
}

/** The theme's `background` (#0E1013) and `bar` (#14171B, the navigation bar and rail) of UXD-002-theme.yaml, as 8-bit channels. */
private val THEME_BACKGROUND = intArrayOf(0x0E, 0x10, 0x13)
private val THEME_BAR = intArrayOf(0x14, 0x17, 0x1B)

/**
 * The screen is drawn in the dark theme: the four corners of the app's window (not of the host) have the theme's background colour
 * (UXD-002-theme.yaml), or, with [barAtEdge] (the signed-in screens), the colour of the navigation bar, which the theme paints at
 * the bottom edge on a phone and the left edge in the wide layout. Until `AppTheme` exists, the tokens can't be read, so the colour
 * drawn is checked.
 */
fun ComposeUiTest.assertDarkTheme(what: String, barAtEdge: Boolean = false) {
    val image = onNodeWithTag(TEST_WINDOW_TAG).captureToImage().toPixelMap()
    val allowed = if (barAtEdge) listOf(THEME_BACKGROUND, THEME_BAR) else listOf(THEME_BACKGROUND)
    listOf(1 to 1, image.width - 2 to 1, 1 to image.height - 2, image.width - 2 to image.height - 2).forEach { (x, y) ->
        val colour: Color = image[x, y]
        val channels = intArrayOf((colour.red * 255).roundToInt(), (colour.green * 255).roundToInt(), (colour.blue * 255).roundToInt())
        assertTrue(
            allowed.any { expected -> channels.indices.all { abs(channels[it] - expected[it]) <= 2 } },
            "$what is shown in the dark theme: the pixel at ($x, $y) is $colour, not a dark theme colour (background #0E1013" +
                (if (barAtEdge) " or bar #14171B" else "") + ")",
        )
    }
}

/** The PR dashboard is shown: the record seeded by [seedPersonalRecord] is listed and its "<Muscle group> filter" is offered. */
fun ComposeUiTest.assertPrDashboardShown() {
    waitUntil("the PR dashboard lists $PR_EXERCISE", 5_000) { shown(PR_EXERCISE) }
    assertShownText(HistoryTexts.filter(MuscleGroup.LEGS))
}

const val PR_EXERCISE = "Back Squat"

/** A personal record for [PR_EXERCISE] (legs), for the fake API of a case that opens the PR dashboard. */
fun seedPersonalRecord(api: FakeHistoryApi) {
    api.records +=
        personalRecord(PR_EXERCISE, MuscleGroup.LEGS, 5, 100.0, "00000000-0000-4000-8000-000000000091", "2026-12-08T08:00:00+02:00")
}
