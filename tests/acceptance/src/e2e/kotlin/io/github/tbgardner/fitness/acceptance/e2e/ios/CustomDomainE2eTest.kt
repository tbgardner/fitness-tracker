@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.e2e.ios

import androidx.compose.ui.test.ExperimentalTestApi
import io.github.tbgardner.fitness.acceptance.DevStack
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

/**
 * TST-003 TC-7.2.1, example "app: iOS" (CP-003/US-7.AC-2): the dev build of the app on the simulator saves a workout through the
 * dev API address, the dev stack output the build was made with (ARCH-003 D-4: with the `execute-api` endpoint off, a saved workout
 * can only have reached the custom domain).
 */
class CustomDomainE2eTest {
    @Test
    fun tst_003_tc_7_2_1_iosTheDevAppSavesAWorkoutThroughTheDevApiAddress() = runIosCase("TST-003-TC-7.2.1") {
        // The API address of the build: https, on the domain, and not the prod API address
        val api = DevStack.API_URL
        assertEquals("https://api.dev.fiare.app", api.trimEnd('/'), "the dev API address is HTTPS and on the domain")
        assertNotEquals("https://api.fiare.app", api.trimEnd('/'), "the dev API address is not the prod API address")

        withAccount("lifter@example.com", "Lift2026") { account ->
            // Given a dev build of the app and a verified dev user
            val app = IosApp(this)
            app.open()
            app.signUp(account.email, account.password)
            app.enterCode(account.awaitNewestCode(null).code)
            app.assertLoggedIn()

            // When the user logs in, saves a workout dated today with Back Squat 5 × 100 kg and opens the Calendar
            val squat = "Back Squat"
            app.startNewWorkout()
            app.press(WorkoutTexts.ADD_EXERCISE)
            app.typeInto(WorkoutTexts.SEARCH_EXERCISES, squat)
            app.chooseResult(squat)
            app.press(WorkoutTexts.addSet(squat))
            app.typeInto(WorkoutTexts.reps(squat, 1), "5")
            app.typeInto(WorkoutTexts.weight(squat, 1), "100")
            app.saveWorkout()

            // Then the workout is shown in the Calendar (it was stored through the dev API address, the only one that answers)
            val today = Clock.System.todayIn(TimeZone.currentSystemDefault()).toString()
            app.seeInsideDay(today, HistoryTexts.LEGS_DOT)
            app.screenshot("TST-003-TC-7.2.1", "ios-calendar-with-workout")
        }
    }
}
