package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertTrue

/**
 * Coming back to the Android app during a rest (TST-006 level: e2e, the blackbox suite, which locks the phone, opens another app and
 * closes the app): TC-2.2.2 (CP-006/US-2.AC-2) and the Android row of TC-3.6.2 (CP-006/US-3.AC-6). Both permissions are given through
 * `adb` right after the app's data is cleared, before it starts, so that the explanation of the notifications never stands in the
 * way. Each test uses a fixed account with the rest timer on (set through the API) and no sign-up (FLC-046). Back Squat has a rest
 * time of 3:00 in the catalogue. The time is the phone's real clock; every wait counts from the moment of the action.
 */
class RestComeBackBlackboxE2eTest {
    @get:Rule
    val state = PhoneState()
    private val phone get() = state.control
    private val helper = AcceptanceHelper()
    private val exercise = "Back Squat"
    private val password = "Lift2026"
    private val restRow = RestRow()

    /** Both permissions given before the app starts; signed in with the rest timer on; Back Squat set 1 chosen, not typed yet. */
    private fun withWorkout(testKey: String, block: (TestAccount, BlackboxApp) -> Unit) =
        TestAccount.fixed("lifter@example.com", password, testKey, helper).use { account ->
            runBlocking { helper.setRestTimer(account.email, account.password, true) }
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
            block(account, app)
        }

    private fun assertAbout(expected: Int, tolerance: Int, left: Int, what: String) =
        assertTrue(left in (expected - tolerance)..(expected + tolerance), "$what: $left s left instead of $expected ± $tolerance")

    private fun restAfterLeaving(testKey: String, caseId: String, leave: (BlackboxApp) -> Unit) = withWorkout(testKey) { _, app ->
        // Given a current workout with the rest timer on, Back Squat set 1 with 5 × 100 and the cursor still in the weight field
        app.type("$exercise set 1 reps", "5")
        app.type("$exercise set 1 weight (kg)", "100")
        app.screenshot(caseId, "android-weight-field-in-use")

        // When the user does what is shown and opens the app again 20 seconds later
        val start = System.currentTimeMillis()
        leave(app)
        sleepUntil(start + AWAY_MS)
        phone.unlock()
        app.openFromLauncher()

        // Then the rest is running, with 2:40 left (± 5 seconds for the run)
        assertAbout(160, 5, restRow.timeLeftSeconds(), "the rest after coming back")
        app.screenshot(caseId, "android-rest-running")
    }

    @Test
    fun tst_006_tc_2_2_2_afterTheUserLocksThePhoneAndOpensTheAppAgain20SecondsLaterTheRestIsRunningWith240Left() =
        restAfterLeaving("RestComeBackBlackboxE2eTest.tc_2_2_2.lock", "TC-2.2.2") { phone.lock() }

    @Test
    fun tst_006_tc_2_2_2_afterTheUserOpensAnotherAppAndOpensTheAppAgain20SecondsLaterTheRestIsRunningWith240Left() =
        restAfterLeaving("RestComeBackBlackboxE2eTest.tc_2_2_2.other", "TC-2.2.2") { phone.openOtherApp() }

    @Test
    fun tst_006_tc_3_6_2_afterTheAndroidAppIsClosed10SecondsIntoTheRestAndOpenedAgain20SecondsLaterTheRestIsRunningWith230Left() =
        withWorkout("RestComeBackBlackboxE2eTest.tc_3_6_2") { account, app ->
            // Given a current workout with a rest of 3:00 in the Android app
            app.type("$exercise set 1 reps", "5")
            app.type("$exercise set 1 weight (kg)", "100")
            app.pressInForm("Add set to $exercise") // the cursor leaves the weight field: the rest starts
            val start = System.currentTimeMillis()
            restRow.timeLeftSeconds() // waits until the rest row is shown, as a user does before looking away
            app.screenshot("TC-3.6.2", "android-rest-started")

            // When the user closes it 10 seconds after the rest started and opens the workout again 20 seconds later
            sleepUntil(start + CLOSE_AFTER_MS)
            app.sendToBackgroundAndEndProcess()
            sleepUntil(start + OPEN_AT_MS)
            app.openFromLauncher()
            app.seeSignedInOrLogInAgain(account.email, account.password)
            app.pressLast("Continue workout")

            // Then the rest is running with 2:30 left (± 5 seconds for the run)
            assertAbout(150, 5, restRow.timeLeftSeconds(), "the rest after the app was opened again")
            app.screenshot("TC-3.6.2", "android-rest-running")
        }

    private companion object {
        /** 20 s after the action began; the lock or the other app takes about a second of it, the opening of the app another. */
        const val AWAY_MS = 19_000L

        /** The app is closed 10 s into the rest; opened 20 s after that, less the 5 s that closing and opening take. */
        const val CLOSE_AFTER_MS = 10_000L
        const val OPEN_AT_MS = 25_000L
    }
}
