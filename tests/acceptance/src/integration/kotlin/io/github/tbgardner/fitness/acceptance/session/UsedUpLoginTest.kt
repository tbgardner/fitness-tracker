package io.github.tbgardner.fitness.acceptance.session

import io.github.tbgardner.fitness.acceptance.support.WebLoginCopy
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.acceptance.support.log
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * A copy of what the web keeps of a login, used after the log-out (CP-007/US-4.AC-3, NFR-4), against the dev stack with the COMP-1
 * clients in the test JVM (TST-007 strategy: integration). The copy holds the refresh token, the user id and the email; the access
 * token lives only in memory, so it is not part of it (ARCH-007 §9).
 */
class UsedUpLoginTest {
    @Test
    fun tst_007_tc_4_3_3_aCopyOfALoginIsRefusedAfterTheLogOut() = apiTest("ana@example.com") {
        // Given Ana is logged in (with a workout of hers saved), and a copy was made of everything the browser keeps of her login
        val day = LocalDate(2026, 6, 1)
        log("2026-06-01T10:00:00Z", exerciseInput("back-squat", 5 to 100.0))
        val copy = WebLoginCopy.of(app)
        // And the copy works while she is logged in (so a refusal later is the log-out's doing)
        assertIs<AuthResult.Success<*>>(copy.restoredApp().client.accessToken(), "given: the copy gets new tokens before the log-out")

        // And she then logs out
        app.client.signOut()

        // When the copy is used after the log-out to ask for her workouts and to get a new login
        val restored = copy.restoredApp()
        val newLogin = restored.client.accessToken()
        val workouts = copy.apiClient(copy.restoredApp()).use { client ->
            expectRejected(401, "listWorkouts with the copy after the log-out") { client.listWorkouts(day, day) }
        }

        // Then both are refused, and no data of hers is returned
        assertIs<AuthResult.Failure>(newLogin, "Cognito refuses new tokens for the copy")
        assertEquals(401, workouts.status, "the API refuses the read")
    }
}
