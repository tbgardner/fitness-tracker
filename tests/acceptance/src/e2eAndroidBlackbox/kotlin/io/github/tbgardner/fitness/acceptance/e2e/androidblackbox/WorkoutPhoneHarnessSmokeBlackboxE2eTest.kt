package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import android.content.Intent
import android.view.MotionEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * Smoke tests of the steps that PLAN-010/TASK-8 adds to the Android blackbox harness (no case id): a field above the phone's real
 * keyboard, a swipe to the left, the phone's back button, and the closing of a hint. The keyboard and the back button are proven
 * on the screen of today. The swipe and the hint have nothing to act on there, so each is proven with something of the test's own,
 * as in [PhoneHarnessSmokeBlackboxE2eTest]: a screen that keeps the touches it gets ([SwipeProbeActivity]; on the emulator
 * no swipe that was tried takes a notification away, FLC-231), and a notification that says what a hint says, found and tapped like
 * the bubble. They assert no product behaviour of a case. The account is a fixed one: nothing is signed up.
 */
class WorkoutPhoneHarnessSmokeBlackboxE2eTest {
    @get:Rule
    val state = PhoneState()
    private val phone get() = state.control
    private val notifications = Notifications(phone)
    private val group = "workout-phone-harness-smoke"
    private val exercise = "Back Squat"

    @Test
    fun smoke_a_field_is_above_the_phones_keyboard_and_the_back_button_closes_the_keyboard_first() {
        TestAccount.fixed("smoke@example.com", "Lift2026", "WorkoutPhoneHarnessSmokeBlackboxE2eTest.keyboard").use { account ->
            val app = BlackboxApp()
            app.openFromLauncher()
            app.assertLoginScreenShown()
            app.logIn(account.email, account.password)
            app.assertLoggedIn()
            app.startNewWorkout()
            app.press("Add exercise")
            app.type("Search exercises", exercise)
            app.chooseResult(exercise)
            app.pressInForm("Add set to $exercise")
            assertFalse(app.closeHint(), "no hint is shown on the screen of today")

            // A tap on the field opens the phone's real keyboard, and the field is wholly above it
            app.openKeyboardOn(WorkoutScreenText.reps(exercise, 1))
            assertTrue(app.keyboardIsShown(), "the phone's keyboard is shown")
            app.seeFieldAboveKeyboard(WorkoutScreenText.reps(exercise, 1))
            phone.screenshot(group, "field-above-keyboard")

            // The phone's back button closes the keyboard first and the app stays in front
            app.pressPhoneBack()
            phone.waitFor("the keyboard is closed by the back button") { !app.keyboardIsShown() }
            assertNotNull(app.pid(), "the app is still running")
            app.see(WorkoutScreenText.reps(exercise, 1))
            phone.screenshot(group, "keyboard-closed-by-back")
        }
    }

    @Test
    fun smoke_a_far_swipe_to_the_left_crosses_the_row_of_a_short_text_as_a_finger_does() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val probe = instrumentation.startActivitySync(
            Intent(instrumentation.context, SwipeProbeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            val text = device.wait(Until.findObject(By.text(SwipeProbeActivity.TEXT)), 10_000) ?: fail("the probe's screen is not shown")
            phone.screenshot(group, "probe-before-swipe")
            val row = text.visibleBounds
            PhoneInput.swipeRowLeft(row, PhoneInput.FAR_SWIPE)

            // One finger goes down, moves and is lifted: the phone took the touch neither for its back gesture nor for anything else
            val touches = SwipeProbeActivity.touches.toList()
            assertEquals(MotionEvent.ACTION_DOWN, touches.first().action, "the finger goes down on the screen")
            assertEquals(MotionEvent.ACTION_UP, touches.last().action, "the finger is lifted on the screen")
            assertTrue(touches.drop(1).dropLast(1).let { it.size >= 5 && it.all { t -> t.action == MotionEvent.ACTION_MOVE } }, "it moves")
            // at the height of the text, at least 24 dp from the right edge (UXD-010 §4), across most of the screen
            val width = device.displayWidth
            val edge = 24 * instrumentation.context.resources.displayMetrics.density
            assertTrue(touches.all { it.y.toInt() in row.top..row.bottom }, "it stays at the height of the row")
            assertTrue(touches.first().x <= width - edge, "it starts at ${touches.first().x} of $width px")
            assertTrue(touches.first().x - touches.last().x >= width * 0.8f, "it goes from ${touches.first().x} to ${touches.last().x}")
            // and as fast as a finger, not in the four seconds that UiDevice.swipe took (FLC-231)
            val lasted = touches.last().at - touches.first().at
            assertTrue(lasted in 300..1_500, "it lasts $lasted ms")
        } finally {
            instrumentation.runOnMainSync { probe.finish() }
        }
    }

    @Test
    fun smoke_a_hint_is_found_by_its_words_and_closed_with_a_tap_and_none_is_closed_when_none_is_there() {
        val app = BlackboxApp()
        assertFalse(app.closeHint(), "no hint is there: nothing is closed")
        val hint = WorkoutScreenText.HINTS.first()
        val own = OwnNotification(hint)
        own.close()
        phone.givePermissions(own.packageName, setOf(PhonePermission.NOTIFICATIONS))
        own.use {
            it.post()
            notifications.awaitCount(own.packageName, 1)
            notifications.find(hint) // the shade is open, with the words of the first hint on it
            phone.screenshot(group, "hint-words-shown")
            assertTrue(app.closeHint(), "the hint is found and tapped")
            it.awaitTaps(1)
            notifications.awaitCount(own.packageName, 0)
            assertFalse(app.closeHint(), "no hint is left")
        }
    }
}
