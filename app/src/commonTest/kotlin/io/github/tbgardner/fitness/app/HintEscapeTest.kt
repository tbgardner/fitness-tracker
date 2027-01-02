package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.PopupsInTheScene
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.app.workouts.HintBubble
import io.github.tbgardner.fitness.app.workouts.HintPlace
import io.github.tbgardner.fitness.shared.hint.Hint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Escape closes the hint, with no field focused and with one focused, and the focus stays where it is (ARCH-010 D-7, CP-010/US-6). */
@OptIn(ExperimentalTestApi::class)
class HintEscapeTest {
    @Test
    fun escapeClosesTheHintWhenNoFieldHasTheFocus() = runComposeUiTest {
        val place = HintPlace().also { it.active = Hint.Drop }
        setContent { PopupsInTheScene { ProvideAppTheme { Box(Modifier.padding(40.dp)) { HintBubble(place) } } } }
        waitForIdle()
        onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertNull(place.active, "the hint is closed")
    }

    @Test
    fun escapeClosesTheHintWhileAFieldHasTheFocusAndTheFocusStays() = runComposeUiTest {
        val place = HintPlace().also {
            it.active = Hint.Drop
            it.fieldHasCursor = true
        }
        val field = FocusRequester()
        var focused = false
        setContent {
            PopupsInTheScene {
                ProvideAppTheme {
                    Box(Modifier.padding(40.dp)) {
                        BasicTextField("", {}, Modifier.focusRequester(field).onFocusChanged { focused = it.isFocused })
                        HintBubble(place)
                    }
                }
            }
        }
        runOnUiThread { field.requestFocus() }
        waitForIdle()
        assertTrue(focused, "the field has the focus")
        onAllNodes(isRoot())[0].performKeyInput { pressKey(Key.Escape) }
        waitForIdle()
        assertNull(place.active, "the hint is closed")
        assertEquals(true, focused, "the field still has the focus")
    }
}
