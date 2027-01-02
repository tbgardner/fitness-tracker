@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class, ExperimentalComposeUiApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.shared.hint.Hint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Smoke tests of the ui harness of PLAN-010/TASK-6 (no case id): each new part is proven on its own, with the controls of today
 * or a small screen of the test's own, never with a feature of CP-010. The tests that need a screen of the app are those of
 * [PhoneHarnessAppSmokeTest].
 */
class PhoneHarnessSmokeTest {
    @Test
    fun `harness smoke test the keyboard, text size, screen reader and way back reach the app`() = runComposeUiTest {
        val phone = Phone()
        var backs by mutableIntStateOf(0)
        var handlerOn by mutableStateOf(true)
        var keyboard = -1f
        var timeout = -1L
        var scale = -1f
        setContent {
            WithPhone(phone) {
                BackHandler(enabled = handlerOn) { backs++ }
                keyboard = LocalKeyboardHeight.current().value
                timeout = LocalAccessibilityManager.current!!.calculateRecommendedTimeoutMillis(4_000, containsControls = true)
                scale = LocalDensity.current.fontScale
            }
        }
        waitForIdle()

        // Without anything set: no keyboard, the normal text size, the platform's own message time
        assertEquals(0f, keyboard)
        assertEquals(1f, scale)
        assertEquals(4_000L, timeout)
        assertTrue(phone.hints.read().containsAll(Hint.entries), "every hint is shown by default")

        // The keyboard, as high as the test says, and the text at 200%
        showKeyboard(phone, 300.dp)
        phone.fontScale = 2f
        waitForIdle()
        assertEquals(300f, keyboard)
        assertEquals(2f, scale)
        hideKeyboard(phone)
        assertEquals(0f, keyboard)

        // A screen reader that runs: the platform reports a longer time for messages
        phone.screenReaderOn = true
        waitForIdle()
        assertEquals(4_000L * Phone.LONGER_TIME_FACTOR, timeout)
        assertTrue(timeout > 4_000L, "the time is longer")

        // The phone's own way back reaches the handler that is on, and no other
        pressPhoneBack(phone)
        assertEquals(1, backs, "the way back reached the handler")
        handlerOn = false
        waitForIdle()
        pressPhoneBack(phone)
        assertEquals(1, backs, "a handler that is off is not called")
    }

    @Test
    fun `harness smoke test hints are all shown by default and none on request`() = runComposeUiTest {
        assertEquals(Hint.entries.toSet(), Phone().hints.read())
        val fresh = Phone.withoutHints()
        assertEquals(emptySet(), fresh.hints.read())
        fresh.hints.add(Hint.Drop)
        fresh.hints.add(Hint.Drop)
        assertEquals(setOf(Hint.Drop), fresh.hints.read())
    }

    @Test
    fun `harness smoke test holding an icon and the mouse on it show its name and press nothing`() = runComposeUiTest {
        val phone = Phone()
        var presses by mutableIntStateOf(0)
        setContent {
            WithPhone(phone) { ProvideAppTheme { IconButton(AppIcon.More, "More", { presses++ }) } }
        }
        waitForIdle()
        assertTrue(onAllNodes(hasText("More")).fetchSemanticsNodes().isEmpty(), "the name is not shown before")

        // A finger that stays on the icon shows its name; letting go presses nothing
        pressAndKeepHoldingIcon("More")
        assertEquals(1, onAllNodes(hasText("More")).fetchSemanticsNodes().size, "the name is shown while the icon is held")
        letGoOfIcon("More")
        assertEquals(0, presses, "a hold that showed the name did not press the icon")
        // The name stays a moment after the finger lets go (IconButton's linger); the test's clock moves past it
        mainClock.advanceTimeBy(2_000)
        waitForIdle()
        assertTrue(onAllNodes(hasText("More")).fetchSemanticsNodes().isEmpty(), "the name is gone after the linger")

        // The mouse on it shows it, away from it hides it
        moveMouseOver("More")
        assertEquals(1, onAllNodes(hasText("More")).fetchSemanticsNodes().size, "the name is shown while the mouse rests on the icon")
        moveMouseAwayFrom("More")
        assertTrue(onAllNodes(hasText("More")).fetchSemanticsNodes().isEmpty(), "the name goes when the mouse goes")
    }

    @Test
    fun `harness smoke test a swipe on a set moves as far to the left as it is told`() = runComposeUiTest {
        val phone = Phone()
        var moved by mutableStateOf(0f)
        var density = 1f
        setContent {
            WithPhone(phone) {
                density = LocalDensity.current.density
                Box(
                    Modifier.fillMaxSize().pointerInput(Unit) { detectHorizontalDragGestures { _, delta -> moved += delta } },
                ) {
                    BasicTextField(
                        value = "",
                        onValueChange = {},
                        modifier = Modifier.semantics { contentDescription = "Test set 1 reps" },
                    )
                }
            }
        }
        waitForIdle()

        swipeSet("Test", 1, SwipeDistance.SHORT)
        val short = -moved / density
        assertTrue(short in 30f..SwipeDistance.SHORT.value, "a short swipe moved $short dp to the left")

        moved = 0f
        swipeSet("Test", 1, SwipeDistance.LONG)
        val long = -moved / density
        assertTrue(long > 180f && long <= SwipeDistance.LONG.value, "a long swipe moved $long dp to the left, past 180 dp")
    }

    @Test
    fun `harness smoke test a place on the screen is measured against the window and the keyboard`() = runComposeUiTest {
        val phone = Phone()
        setContent {
            WithPhone(phone) {
                Box(Modifier.fillMaxSize()) { BasicTextField("", {}, Modifier.semantics { contentDescription = "Low field" }) }
            }
        }
        waitForIdle()
        val window = windowSize()
        assertTrue(window.width > 0.dp && window.height > 0.dp, "the window has a size: $window")
        val field = drawnBounds("Low field")
        assertTrue(isAboveKeyboard(phone, field), "with no keyboard the field is in the window")
        showKeyboard(phone, window.height)
        assertFalse(isAboveKeyboard(phone, field), "a keyboard as high as the window covers it")
        assertFalse(isAboveKeyboard(phone, DrawnBox(0.dp, window.bottom - 10.dp, 10.dp, window.bottom + 10.dp)), "below the window")
    }
}
