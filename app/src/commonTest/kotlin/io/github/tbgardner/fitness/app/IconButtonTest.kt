package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.AlertExtra
import io.github.tbgardner.fitness.app.ui.AlertSpec
import io.github.tbgardner.fitness.app.ui.AppAlert
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.BelowAnchor
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.ScreenWithTopBar
import io.github.tbgardner.fitness.app.ui.TopBarAction
import io.github.tbgardner.fitness.app.ui.TopBarMenuEntry
import io.github.tbgardner.fitness.app.ui.TopBarSpec
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The icon button, the drawn top bar and the drawn alert (ARCH-010 D-1, D-9, D-10; CP-010/BR-2). */
@OptIn(ExperimentalTestApi::class)
class IconButtonTest {
    @Test
    fun holdingShowsTheNameAndDoesNothingElse() = runComposeUiTest {
        var clicks = 0
        mainClock.autoAdvance = false
        setContent { ProvideAppTheme { IconButton(AppIcon.Link, "Drop set", onClick = { clicks++ }) } }
        onNodeWithContentDescription("Drop set").performTouchInput { longClick() }
        mainClock.advanceTimeByFrame()
        onNode(hasText("Drop set")).assertExists()
        assertEquals(0, clicks)
    }

    @Test
    fun theNameGoesAfterTheFingerHasLetGo() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { ProvideAppTheme { IconButton(AppIcon.Link, "Drop set", onClick = {}) } }
        onNodeWithContentDescription("Drop set").performTouchInput { longClick() }
        mainClock.advanceTimeByFrame()
        mainClock.advanceTimeBy(3_000)
        onNode(hasText("Drop set")).assertDoesNotExist()
    }

    @Test
    fun aTapCallsOnClickAndShowsNoName() = runComposeUiTest {
        var clicks = 0
        setContent { ProvideAppTheme { IconButton(AppIcon.Plus, "Add set", onClick = { clicks++ }) } }
        onNodeWithContentDescription("Add set").performTouchInput { click() }
        assertEquals(1, clicks)
        onNode(hasText("Add set")).assertDoesNotExist()
    }

    @Test
    fun theMouseShowsTheNameToo() = runComposeUiTest {
        var clicks = 0
        setContent { ProvideAppTheme { IconButton(AppIcon.Bin, "Remove set", onClick = { clicks++ }) } }
        onNodeWithContentDescription("Remove set").performMouseInput { moveTo(center) }
        waitForIdle()
        onNode(hasText("Remove set")).assertExists()
        onNodeWithContentDescription("Remove set").performMouseInput { moveTo(center + androidx.compose.ui.geometry.Offset(500f, 500f)) }
        waitForIdle()
        onNode(hasText("Remove set")).assertDoesNotExist()
        assertEquals(0, clicks)
    }

    @Test
    fun theStateIsInTheAccessibilityTree() = runComposeUiTest {
        var on by mutableStateOf(false)
        setContent { ProvideAppTheme { IconButton(AppIcon.Link, "Set 2 is a drop", onClick = { on = !on }, state = on) } }
        onNodeWithContentDescription("Set 2 is a drop").assertIsOff()
        onNodeWithContentDescription("Set 2 is a drop").performClick()
        onNodeWithContentDescription("Set 2 is a drop").assertIsOn()
    }

    @Test
    fun aButtonWithoutAStateHasNone() = runComposeUiTest {
        setContent { ProvideAppTheme { IconButton(AppIcon.Plus, "Add set", onClick = {}) } }
        onNodeWithContentDescription("Add set").assert(
            SemanticsMatcher("has no toggle state") {
                !it.config.contains(androidx.compose.ui.semantics.SemanticsProperties.ToggleableState)
            },
        )
    }

    @Test
    fun theTargetIs48dp() = runComposeUiTest {
        setContent { ProvideAppTheme { IconButton(AppIcon.Plus, "Add set", onClick = {}) } }
        onNodeWithContentDescription("Add set").assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun aDisabledIconDoesNothing() = runComposeUiTest {
        var clicks = 0
        setContent { ProvideAppTheme { IconButton(AppIcon.Check, "Save workout", onClick = { clicks++ }, enabled = false) } }
        onNodeWithContentDescription("Save workout").assertIsNotEnabled().performClick()
        assertEquals(0, clicks)
    }

    @Test
    fun anIconThatDoesNotTakeTheCursorCannotBeFocused() = runComposeUiTest {
        setContent {
            ProvideAppTheme {
                Column {
                    IconButton(AppIcon.NextField, "Next field", onClick = {}, takesCursor = false)
                    IconButton(AppIcon.Plus, "Add set", onClick = {})
                }
            }
        }
        onNodeWithContentDescription("Next field").requestFocus()
        onNodeWithContentDescription("Next field").assertIsNotFocused()
        onNodeWithContentDescription("Add set").requestFocus()
        onNodeWithContentDescription("Add set").assertIsFocused()
    }

    @Test
    fun theNameStandsAboveAnIconAtTheBottomOfTheWindow() {
        val window = IntSize(400, 800)
        val label = IntSize(80, 24)
        val atBottom = BelowAnchor(4).calculatePosition(IntRect(100, 740, 148, 788), window, LayoutDirection.Ltr, label)
        assertTrue(atBottom.y + label.height <= 740, "above the icon")
        val atTop = BelowAnchor(4).calculatePosition(IntRect(100, 0, 148, 48), window, LayoutDirection.Ltr, label)
        assertEquals(52, atTop.y)
        val atEdge = BelowAnchor(4).calculatePosition(IntRect(360, 0, 408, 48), window, LayoutDirection.Ltr, label)
        assertTrue(atEdge.x + label.width <= window.width)
    }

    @Test
    fun theMainActionOfTheBarIsFilled() = runComposeUiTest {
        setContent { ProvideAppTheme { IconButton(AppIcon.Check, "Save workout", onClick = {}, filled = true) } }
        onNodeWithContentDescription("Save workout").assertWidthIsAtLeast(48.dp)
    }

    @Test
    fun theDrawnTopBarHasTheNamesAndTheMenu() = runComposeUiTest {
        var back = 0
        var saved = 0
        var discarded = 0
        val spec = TopBarSpec(
            title = "Log workout",
            onBack = { back++ },
            action = TopBarAction(AppIcon.Check, "Save workout", { saved++ }, main = true),
            menu = listOf(TopBarMenuEntry(AppIcon.Bin, "Discard workout", { discarded++ }, removesForGood = true)),
        )
        setContent { ProvideAppTheme { ScreenWithTopBar(spec) { androidx.compose.foundation.text.BasicText("content") } } }
        onNode(hasText("Log workout")).assertExists()
        onNode(hasText("content")).assertExists()
        onNodeWithContentDescription("Back").performClick()
        onNodeWithContentDescription("Save workout").performClick()
        onNodeWithContentDescription("More").performClick()
        onNode(hasText("Discard workout")).performClick()
        assertEquals(listOf(1, 1, 1), listOf(back, saved, discarded))
        onNode(hasText("Discard workout")).assertDoesNotExist()
    }

    @Test
    fun aTopBarWithoutAMenuHasNoMenuIcon() = runComposeUiTest {
        setContent { ProvideAppTheme { ScreenWithTopBar(TopBarSpec("Add exercise", {})) {} } }
        onNode(hasContentDescription("More")).assertDoesNotExist()
    }

    @Test
    fun theDrawnAlertShowsTheMessagesAndOk() = runComposeUiTest {
        var ok = 0
        var instead = 0
        setContent {
            ProvideAppTheme {
                AppAlert(AlertSpec(listOf("Add at least one exercise."), { ok++ }, AlertExtra("Delete workout instead") { instead++ }))
            }
        }
        onNode(hasText("Add at least one exercise.")).assertExists()
        // The words of "OK" come from the resources, which load after the first frame. Not waitUntil: it blocks the browser's one
        // thread, so the resource can't arrive while it waits.
        waitForNode(hasText("OK"))
        onNode(hasText("Delete workout instead")).performClick()
        onNode(hasText("OK")).performClick()
        assertTrue(ok == 1 && instead == 1)
    }

    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }
}
