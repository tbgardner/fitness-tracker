package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The rest alert on the Android app (TST-006 level: e2e, the blackbox suite, which locks the phone, leaves and closes the app, reads
 * the notifications and sets airplane mode): TC-5.1.2 (CP-006/US-5.AC-1) in its four states, and TC-5.2.1 (CP-006/US-5.AC-2). Both
 * permissions are given through `adb` right after the app's data is cleared, before it starts. Each test uses a fixed account with the
 * rest timer on and Back Squat's own rest time of 0:15 (set through the API, no sign-up, FLC-046). The time is the phone's real clock.
 */
class RestAlertBlackboxE2eTest {
    @get:Rule
    val state = PhoneState()
    private val phone get() = state.control
    private val helper = AcceptanceHelper()
    private val notifications = Notifications(phone)
    private val exercise = "Back Squat"
    private val password = "Lift2026"
    private val pkg = BlackboxApp.APP_PACKAGE

    /**
     * Both permissions given before the app starts; signed in with the rest timer on and a rest time of 0:15 for Back Squat; set 1
     * entered as 5 × 100. [block] gets the app and a time (epoch ms) just before the rest after set 2 started, so the rest ends no
     * earlier than [REST_SECONDS] after it.
     */
    private fun afterSet2Rest(testKey: String, block: (BlackboxApp, Long) -> Unit) =
        TestAccount.fixed("lifter@example.com", password, testKey, helper).use { account ->
            runBlocking {
                helper.setRestTime(account.email, account.password, "back-squat", REST_SECONDS)
                helper.setRestTimer(account.email, account.password, true)
            }
            val app = BlackboxApp(permissions = PhonePermission.entries.toSet())
            app.openFromLauncher()
            app.assertLoginScreenShown()
            app.logIn(account.email, account.password)
            app.assertLoggedIn()
            app.startNewWorkout()
            app.press("Add exercise")
            app.type("Search exercises", exercise)
            app.chooseResult(exercise)
            app.pressInForm("Add set to $exercise")
            app.type("$exercise set 1 reps", "5")
            app.type("$exercise set 1 weight (kg)", "100")
            app.pressInForm("Add set to $exercise") // the rest after set 1 starts; set 2 replaces it
            app.type("$exercise set 2 reps", "5")
            app.type("$exercise set 2 weight (kg)", "100")
            // Closing the keyboard leaves the set 2 weight field (CP-006 §2): the rest after set 2 starts. Nothing is looked for after it. On
            // dev, finding "Add set" took 12 of the rest's 15 seconds, and the rest was over before the phone was locked (FLC-124).
            val start = System.currentTimeMillis()
            app.closeKeyboard()
            block(app, start)
        }

    /**
     * Called when the phone is in the case's state: asserts that the rest still runs then, as the case's given says. Waits until the rest
     * is over and asserts that there is one rest alert, and no second one after it.
     */
    private fun assertOneRestAlert(start: Long) {
        val taken = System.currentTimeMillis() - start
        assertTrue(taken < REST_SECONDS * 1_000L, "the rest still runs in the case's state, which was reached $taken ms after it started")
        sleepUntil(start + REST_SECONDS * 1_000L)
        notifications.awaitCount(pkg, 1, ALERT_TIMEOUT)
        Thread.sleep(SETTLE_MS)
        assertEquals(1, notifications.count(pkg), "exactly one rest alert")
    }

    private fun alertCase(testKey: String, name: String, leave: (BlackboxApp) -> Unit) = afterSet2Rest(testKey) { app, start ->
        // Given a rest of 0:15 running after set 2 of Back Squat, in the state shown
        leave(app)

        // When the rest ends
        assertOneRestAlert(start)

        // Then the phone shows one rest alert that says "Rest over" and "Back Squat"
        notifications.find("Rest over")
        notifications.find(exercise)
        app.screenshot("TC-5.1.2", name)
        notifications.closeShade()
    }

    @Test
    fun tst_006_tc_5_1_2_thePhoneIsLockedAndAfterTheRestEndsShowsOneRestAlertThatSaysRestOverAndBackSquat() =
        alertCase("RestAlertBlackboxE2eTest.tc_5_1_2.locked", "android-locked", { phone.lock() })

    @Test
    fun tst_006_tc_5_1_2_anotherAppIsInUseAndAfterTheRestEndsThePhoneShowsOneRestAlertThatSaysRestOverAndBackSquat() =
        alertCase("RestAlertBlackboxE2eTest.tc_5_1_2.other", "android-other-app", { phone.openOtherApp() })

    @Test
    fun tst_006_tc_5_1_2_fiareWasClosedAndAfterTheRestEndsThePhoneShowsOneRestAlertThatSaysRestOverAndBackSquat() =
        alertCase("RestAlertBlackboxE2eTest.tc_5_1_2.closed", "android-closed", { it.sendToBackgroundAndEndProcess() })

    @Test
    fun tst_006_tc_5_1_2_lockedWithoutAConnectionAndAfterTheRestEndsThePhoneShowsOneRestAlertThatSaysRestOverAndBackSquat() =
        alertCase("RestAlertBlackboxE2eTest.tc_5_1_2.offline", "android-locked-offline") {
            // airplane mode is set after the rest started
            phone.setAirplaneMode(true)
            phone.lock()
        }

    @Test
    fun tst_006_tc_5_2_1_tappingTheRestAlertOpensTheWorkoutWithBackSquatAndTheRestAlertIsGone() =
        afterSet2Rest("RestAlertBlackboxE2eTest.tc_5_2_1") { app, start ->
            // Given the app in the background, a current workout with Back Squat, and its rest alert shown
            phone.openOtherApp()
            assertOneRestAlert(start)
            app.screenshot("TC-5.2.1", "android-rest-alert")

            // When the user taps the rest alert
            notifications.closeShade()
            notifications.tap("Rest over")

            // Then the app opens the workout with Back Squat, and the rest alert is gone
            phone.waitFor("the workout with $exercise is shown", ALERT_TIMEOUT) { app.hasField("$exercise set 1 reps") }
            assertTrue(app.hasField("$exercise set 1 reps"), "the workout with $exercise is open")
            notifications.awaitCount(pkg, 0)
            app.screenshot("TC-5.2.1", "android-workout-opened")
        }

    private companion object {
        const val REST_SECONDS = 15
        const val ALERT_TIMEOUT = 40_000L

        /** Time to let a second alert come, were there one. */
        const val SETTLE_MS = 3_000L
    }
}
