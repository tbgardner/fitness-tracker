@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/** Exactly the entry [name] reports the selected state; the other two entries do not. */
fun ComposeUiTest.assertMarkedEntry(name: String) {
    NavigationTexts.ENTRIES.forEach { entry ->
        assertTrue(
            navigationEntrySelected(entry) == (entry == name),
            if (entry == name) "\"$entry\" is the marked entry" else "\"$entry\" is not marked",
        )
    }
}

/** The three entries "Calendar", "PRs" and "Profile" are in the navigation bar. */
fun ComposeUiTest.assertThreeEntries() {
    NavigationTexts.ENTRIES.forEach { navigationEntry(it).assertExists("the entry \"$it\" is shown") }
}

/** Every navigation entry is at least 48 dp high and wide (SPEC-002/NFR-2). */
fun ComposeUiTest.assertEntriesAtLeast48dp() {
    NavigationTexts.ENTRIES.forEach { entry ->
        val bounds = navigationEntry(entry).getBoundsInRoot()
        val min: Dp = 48.dp
        assertTrue(
            bounds.right - bounds.left >= min && bounds.bottom - bounds.top >= min,
            "the entry \"$entry\" is at least 48 dp: ${bounds.right - bounds.left} × ${bounds.bottom - bounds.top}",
        )
    }
}

/** The screen is drawn in the dark theme: the corners of the window are dark (the observable effect of the dark background). */
fun ComposeUiTest.assertDarkTheme(what: String) {
    val image = onRoot().captureToImage().toPixelMap()
    listOf(1 to 1, image.width - 2 to 1, 1 to image.height - 2, image.width - 2 to image.height - 2).forEach { (x, y) ->
        val colour: Color = image[x, y]
        val luminance = 0.2126f * colour.red + 0.7152f * colour.green + 0.0722f * colour.blue
        assertTrue(luminance < 0.2f, "$what is shown in the dark theme: the pixel at ($x, $y) is $colour, luminance $luminance")
    }
}
