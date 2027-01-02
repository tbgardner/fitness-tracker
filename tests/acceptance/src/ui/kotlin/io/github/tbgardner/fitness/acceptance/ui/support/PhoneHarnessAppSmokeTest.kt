@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.hint.Hint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * Smoke tests of the ui harness of PLAN-010/TASK-6 (no case id) against the app as it is: the screen of 360 x 800 dp with the
 * text at 200% and the accessibility scan on it, the keyboard and the window of an iPhone, and the hint store of a device that
 * outlives the app's composition.
 */
class PhoneHarnessAppSmokeTest {
    @Test
    fun `harness smoke test the app at 360 dp with the text at 200 percent passes the accessibility scan`() = runComposeUiTest {
        val phone = Phone(fontScale = 2f)
        val app = RestartableApp(this, widthDp = PhoneScreen.SMALL_WIDTH, heightDp = PhoneScreen.SMALL_HEIGHT)
        app.switchTo(Device(phone = phone))
        val api = DraftApi()
        app.openAndLogIn(DraftUsers.cognito(), api.client())

        val window = windowSize()
        assertEquals(PhoneScreen.SMALL_WIDTH.dp, window.width, "the window width")
        assertEquals(PhoneScreen.SMALL_HEIGHT.dp, window.height, "the window height")
        scanAccessibility()

        // A workout screen with the keyboard up: the scan runs on it too, and the control is where the window has room for it
        startWorkoutWithAnyLayout(Lift(FakeExercises.BENCH_PRESS))
        showKeyboard(phone, Phone.KEYBOARD_PHONE)
        scanAccessibility()
        val save = drawnBounds(hasClickAction() and named(WorkoutTexts.SAVE_WORKOUT))
        assertTrue(save.right <= window.right + 1.dp && save.left >= window.left, "\"Save workout\" is inside the width: $save in $window")
    }

    @Test
    fun `harness smoke test the large phone window and the hints of a device that outlives the app`() = runComposeUiTest {
        val phone = Phone.withoutHints()
        val app = RestartableApp(this, widthDp = PhoneScreen.LARGE_WIDTH, heightDp = PhoneScreen.LARGE_HEIGHT)
        app.switchTo(Device(phone = phone))
        app.openAndLogIn(DraftUsers.cognito(), DraftApi().client())
        assertEquals(PhoneScreen.LARGE_WIDTH.dp, windowSize().width)
        assertEquals(PhoneScreen.LARGE_HEIGHT.dp, windowSize().height)
        assertEquals(emptySet(), app.phone.hints.read(), "a new user has seen no hint")

        phone.hints.add(Hint.Drop)
        app.close()
        app.openAndLogIn(DraftUsers.cognito(), DraftApi().client())
        assertEquals(setOf(Hint.Drop), app.phone.hints.read(), "a hint that was shown is still shown when the app is opened again")
    }
}
