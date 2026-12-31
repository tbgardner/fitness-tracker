package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Smoke tests of the steps that PLAN-010/TASK-8 adds to the Android blackbox harness (no case id): a field above the phone's real
 * keyboard, a swipe to the left, the phone's back button, and the closing of a hint. The keyboard and the back button are proven
 * on the screen of today. The swipe and the hint have nothing to act on there, so each is proven with something of the test's own,
 * as in [PhoneHarnessSmokeBlackboxE2eTest]: a notification is swiped away, and a notification that says what a hint says is found
 * and tapped like the bubble. They assert no product behaviour of a case. The account is a fixed one: nothing is signed up.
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
    fun smoke_a_far_swipe_to_the_left_takes_a_notification_away() {
        val own = OwnNotification("Own swipe probe")
        own.close()
        val testApp = own.packageName
        phone.givePermissions(testApp, setOf(PhonePermission.NOTIFICATIONS))
        own.use {
            it.post()
            notifications.awaitCount(testApp, 1)
            val row = notifications.find("Own swipe probe")
            phone.screenshot(group, "notification-before-swipe")
            PhoneInput.swipeLeft(row, PhoneInput.FAR_SWIPE)
            notifications.awaitCount(testApp, 0)
            assertEquals(0, notifications.count(testApp), "the notification is gone")
            notifications.closeShade()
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
