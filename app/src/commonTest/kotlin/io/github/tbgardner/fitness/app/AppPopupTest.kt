package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.PopupsInTheScene
import io.github.tbgardner.fitness.app.ui.ScreenWithTopBar
import io.github.tbgardner.fitness.app.ui.TopBarMenuEntry
import io.github.tbgardner.fitness.app.ui.TopBarSpec
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * What stands over the screen on the web (FLC-203): in the scene of the screen, not in a layer of its own, because the page's
 * accessibility tree never changes again once a layer was closed (CP-001/NFR-7). A layer would be a second root here.
 */
@OptIn(ExperimentalTestApi::class)
class AppPopupTest {
    private fun ComposeUiTest.assertOneRoot() {
        onAllNodes(isRoot()).assertCountEquals(1)
    }

    @Test
    fun theNameOfAnIconStandsBelowItInTheSameScene() = runComposeUiTest {
        setContent {
            PopupsInTheScene {
                ProvideAppTheme { Column(Modifier.padding(80.dp)) { IconButton(AppIcon.Bin, "Remove set", onClick = {}) } }
            }
        }
        onNodeWithContentDescription("Remove set").performMouseInput { moveTo(center) }
        waitForIdle()
        assertOneRoot()
        val icon = onNodeWithContentDescription("Remove set").getBoundsInRoot()
        val name = onNode(hasText("Remove set")).getBoundsInRoot()
        assertTrue(name.top >= icon.bottom && name.top < icon.bottom + 12.dp, "the name is at $name, the icon at $icon")
        assertTrue(name.left < icon.right && name.right > icon.left, "the name is at $name, the icon at $icon")
        onNodeWithContentDescription("Remove set").performMouseInput { moveTo(center + Offset(300f, 300f)) }
        waitForIdle()
        onNode(hasText("Remove set")).assertDoesNotExist()
    }

    @Test
    fun theMenuOfTheBarIsInTheSameSceneAndAnEntryClosesIt() = runComposeUiTest {
        var discarded = 0
        setMenu { discarded++ }
        onNodeWithContentDescription("More").performClick()
        assertOneRoot()
        val more = onNodeWithContentDescription("More").getBoundsInRoot()
        val entry = onNode(hasText("Discard workout")).getBoundsInRoot()
        assertTrue(entry.top >= more.bottom - 1.dp, "the entry is at $entry, the icon at $more")
        onNode(hasText("Discard workout")).performClick()
        assertEquals(1, discarded)
        onNode(hasText("Discard workout")).assertDoesNotExist()
    }

    @Test
    fun aPressBesideTheMenuClosesItAndReachesWhatItWasFor() = runComposeUiTest {
        var discarded = 0
        var added = 0
        setMenu({ added++ }) { discarded++ }
        onNodeWithContentDescription("More").performClick()
        onNode(hasText("Discard workout")).assertExists()
        onNodeWithContentDescription("Add set").performClick()
        onNode(hasText("Discard workout")).assertDoesNotExist()
        assertEquals(listOf(1, 0), listOf(added, discarded))
    }

    @Test
    fun escapeClosesTheMenu() = runComposeUiTest {
        setMenu { }
        onNodeWithContentDescription("More").performClick()
        onNode(hasText("Discard workout")).assertExists()
        onNodeWithContentDescription("More").requestFocus()
        onNodeWithContentDescription("More").performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        onNode(hasText("Discard workout")).assertDoesNotExist()
    }

    private fun ComposeUiTest.setMenu(onAdd: () -> Unit = {}, onDiscard: () -> Unit) {
        val menu = listOf(TopBarMenuEntry(AppIcon.Bin, "Discard workout", onDiscard, removesForGood = true))
        setContent {
            PopupsInTheScene {
                ProvideAppTheme {
                    ScreenWithTopBar(TopBarSpec("Log workout", {}, menu = menu)) {
                        Column {
                            BasicText("content", Modifier.height(200.dp))
                            IconButton(AppIcon.Plus, "Add set", onAdd, Modifier.size(48.dp))
                        }
                    }
                }
            }
        }
    }
}
