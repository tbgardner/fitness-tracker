package io.github.tbgardner.fitness.acceptance.gate

import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.raw
import io.github.tbgardner.fitness.acceptance.support.recordTexts
import io.github.tbgardner.fitness.acceptance.support.resetToNoticeStep
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

private const val NOTICE_REQUIRED = "PRIVACY_NOTICE_REQUIRED"

/**
 * A login that has not accepted the notice, after the tab was closed and the user came back to the notice step through the web
 * (CP-007/US-4.AC-6; TST-007 strategy: integration): one run per row of TC-4.6.2, with the tokens of the stand-in's Google account
 * whose notice acceptance was reset. The login that comes back is the stored one, restarted: the web keeps it across the closed tab.
 */
@RunWith(Parameterized::class)
class NoticeStepRefusedTest(private val row: Row) {
    class Row(val action: String, val path: String, val method: String, val body: String?) {
        override fun toString(): String = action
    }

    private val account = FixedProviderAccount.NEW_PROVIDER1

    @Test
    fun tst_007_tc_4_6_2_aLoginThatHasNotAcceptedTheNoticeCanNeitherReadNorWrite() = runBlocking {
        withTimeout(10.minutes) {
            // Given a new user signed in with Google, closed the tab on the notice step without accepting, and came back to it
            account.resetToNoticeStep()
            val closed = ProviderApp()
            assertIs<AuthResult.Success<*>>(closed.signIn(account.provider, account.standIn), "given: the Google sign-in")
            assertEquals(403, closed.raw("GET", "/profile").status, "given: the notice step is shown")
            val back = closed.restart()
            assertEquals(403, back.raw("GET", "/profile").status, "given: the notice step is shown again")
            val sub = assertNotNull(ProviderAccounts.read(account.userName), "given: the account").sub
            val recordsBefore = ProviderAccounts.recordTexts(sub)

            // When, without accepting, their login is used to <action>
            val answer = back.raw(row.method, row.path, row.body)

            // Then it is refused, and nothing is returned or saved
            assertEquals(403, answer.status, "${row.action}: refused")
            assertEquals(NOTICE_REQUIRED, answer.errorCode, "${row.action}: the error code")
            assertEquals(recordsBefore, ProviderAccounts.recordTexts(sub), "nothing was saved")
            assertNull(ProviderAccounts.read(account.userName)?.privacyVersion, "the notice was not recorded")
        }
    }

    companion object {
        /** The case's 2027-01-08 moved to a day in the past on the run day, so a missing gate can't be hidden by a FUTURE_DATE refusal (TST-007 test_data). */
        private val day: LocalDate = LocalDate.now(ZoneOffset.UTC).minusDays(7)

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Array<Any>> = listOf(
            arrayOf(Row("read the list of workouts", "/workouts?from=${day.minusDays(7)}&to=${day.plusDays(7)}", "GET", null)),
            arrayOf(
                Row(
                    "save a workout on 2027-01-08 with Squat 3 x 5 x 80 kg",
                    "/workouts",
                    "POST",
                    """{"performedAt":"${day}T10:00:00Z","exercises":[""" +
                        """{"exerciseId":"back-squat","sets":[{"reps":5,"weight":80.0},{"reps":5,"weight":80.0},{"reps":5,"weight":80.0}]}]}""",
                ),
            ),
        )
    }
}
