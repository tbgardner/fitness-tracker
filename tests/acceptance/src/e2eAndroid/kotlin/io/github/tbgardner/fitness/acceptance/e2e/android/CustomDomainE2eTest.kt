package io.github.tbgardner.fitness.acceptance.e2e.android

import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import java.net.URI
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull

/**
 * TST-003 TC-7.2.1, example "app: Android" (CP-003/US-7.AC-2): the dev build of the app on the emulator saves a workout through the
 * dev API address. The address is the dev stack output the build was made with, passed to the run as the instrumentation argument
 * `acceptance.apiUrl` (ARCH-003 D-4: with the `execute-api` endpoint off, a saved workout can only have reached the custom domain).
 */
class CustomDomainE2eTest {
    @get:Rule
    val rule = createAppComposeRule()

    @Test
    fun tst_003_tc_7_2_1_androidTheDevAppSavesAWorkoutThroughTheDevApiAddress() {
        // The API address of the build: https, on the domain, and not the prod API address
        val apiUrl = InstrumentationRegistry.getArguments().getString("acceptance.apiUrl")
        assertNotNull(apiUrl, "the run is not given the dev API address (instrumentation argument acceptance.apiUrl)")
        val api = URI(apiUrl)
        assertEquals("https", api.scheme, "the dev API address is HTTPS: $apiUrl")
        assertEquals("api.dev.fiare.app", api.host, "the dev API address is on the domain")
        assertNotEquals("api.fiare.app", api.host, "the dev API address is not the prod API address")

        TestAccount.fixed("lifter@example.com", "Lift2026", "CustomDomainE2eTest.tst_003_tc_7_2_1").use { account ->
            AndroidApp(rule).use { app ->
                // Given a dev build of the app and a verified dev user
                app.open()
                app.assertLoginScreenShown()

                // When the user logs in, saves a workout dated today with Back Squat 5 × 100 kg and opens the Calendar
                app.logIn(account.email, account.password)
                app.assertLoggedIn()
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
                app.seeInsideDay(java.time.LocalDate.now().toString(), HistoryTexts.LEGS_DOT)
                app.screenshot("TST-003-TC-7.2.1", "android-calendar-with-workout")
            }
        }
    }
}
