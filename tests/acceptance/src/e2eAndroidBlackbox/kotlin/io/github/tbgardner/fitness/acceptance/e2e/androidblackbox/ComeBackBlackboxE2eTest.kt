package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import org.junit.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * TC-1.1.1, the Android row "closes the mobile app and opens it again" (TST-005 level: e2e, CP-005/US-1.AC-1). TST-005 says the test
 * really closes the app: this module runs in its own process, so it can end the app's process (Home, then `am kill`), open the app
 * from the launcher and check that the process id changed. Only then a draft held in memory is gone, and the workout must come
 * from the draft file (ARCH-005 D-5). The test uses a fixed account and no sign-up (FLC-046). The case's data: Back Squat, 5 × 100
 * and 5 × 105, the date moved to the day before the run, at 18:05 (TST-005 test_data).
 */
class ComeBackBlackboxE2eTest {
    private val exercise = "Back Squat"
    private val sets = listOf("5" to "100", "5" to "105")

    private fun repsLabel(n: Int) = "$exercise set $n reps"

    private fun weightLabel(n: Int) = "$exercise set $n weight (kg)"

    @Test
    fun tst_005_tc_1_1_1_afterTheMobileAppIsClosedAndOpenedAgainTheButtonSaysContinueWorkoutAndTheWorkoutIsAsEntered() {
        TestAccount.fixed("lifter@example.com", "Lift2026", "ComeBackBlackboxE2eTest.tc_1_1_1").use { account ->
            val app = BlackboxApp()
            // Given a new workout dated 18:05 with Back Squat, 5 × 100 and 5 × 105, not saved
            app.openFromLauncher()
            app.assertLoginScreenShown()
            app.logIn(account.email, account.password)
            app.assertLoggedIn()
            val dateTime = "${LocalDate.now().minusDays(1)} 18:05"
            app.startNewWorkout()
            app.type("Date and time", dateTime)
            app.press("Add exercise")
            app.type("Search exercises", exercise)
            app.chooseResult(exercise)
            sets.forEachIndexed { index, (reps, weight) ->
                val n = index + 1
                app.press("Add set to $exercise")
                app.type(repsLabel(n), reps)
                app.type(weightLabel(n), weight)
            }
            app.hideKeyboard()
            app.screenshot("TC-1.1.1", "android-app-workout-entered")

            // When the user closes the mobile app (its process ends) and opens it again on the same device
            val pidBefore = assertNotNull(app.pid(), "the app is running before")
            app.sendToBackgroundAndEndProcess()
            app.openFromLauncher()
            assertNotEquals(pidBefore, assertNotNull(app.pid(), "the app is running after"), "the app's process id differs")
            app.seeSignedInOrLogInAgain(account.email, account.password)

            // Then the button says "Continue workout"
            app.see("Continue workout")
            assertFalse(app.isShown("Log workout"), "no button says \"Log workout\"")
            app.screenshot("TC-1.1.1", "android-app-continue-workout")
            // Choosing it opens the workout with the date and time, Back Squat and the sets 5 × 100 and 5 × 105
            app.pressLastButton("Continue workout")
            app.see(exercise)
            assertEquals(dateTime, app.fieldText("Date and time"), "the date and time")
            sets.forEachIndexed { index, (reps, weight) ->
                val n = index + 1
                assertEquals(reps, app.fieldText(repsLabel(n)), "set $n reps")
                assertEquals(weight, app.fieldText(weightLabel(n)).removeSuffix(".0"), "set $n weight")
            }
            app.screenshot("TC-1.1.1", "android-app-workout-as-entered")
        }
    }
}
