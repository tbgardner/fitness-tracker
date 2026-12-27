package io.github.tbgardner.fitness.acceptance.gate

import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.acceptNotice
import io.github.tbgardner.fitness.acceptance.support.api
import io.github.tbgardner.fitness.acceptance.support.raw
import io.github.tbgardner.fitness.acceptance.support.resetToNoticeStep
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.minutes

private const val GATE_CODE = "PRIVACY_NOTICE_REQUIRED"
private const val WORKOUT =
    """{"performedAt":"2025-03-10T10:00:00Z","exercises":[""" +
        """{"exerciseId":"barbell-bench-press","sets":[{"reps":5,"weight":60.0}]}]}"""

/** Accepting the notice of a provider account (CP-004/US-5.AC-3; ARCH-004 D-4), on the fixed account new.provider1. */
class PrivacyNoticeAcceptTest {
    private val account = FixedProviderAccount.NEW_PROVIDER1

    @Test
    fun tst_004_tc_5_3_1_acceptingTheNoticeOfAGoogleProviderAccountRecordsItsVersion(): Unit = runBlocking {
        withTimeout(10.minutes) {
            // Given the notice step of a new Google provider account, showing privacy-notice version V
            account.resetToNoticeStep()
            val app = ProviderApp()
            assertIs<AuthResult.Success<*>>(app.signIn(account.provider, account.standIn), "given: the provider sign-in")
            assertEquals(403, app.raw("GET", "/profile").status, "given: the account is at the notice step")
            val version = PRIVACY_NOTICE_VERSION
            try {
                // When the user checks the box and continues
                val accepted = app.acceptNotice(version)

                // Then the account can be used
                assertEquals(200, accepted.status, "acceptPrivacyNotice")
                app.api().use { api ->
                    assertEquals(version, api.getProfile().privacyNoticeVersion, "the profile holds version V")
                    api.listWorkouts(kotlinx.datetime.LocalDate(2025, 3, 10), kotlinx.datetime.LocalDate(2025, 3, 10))
                }
                // And version V is recorded for it, the same as for a password account (custom:privacy_version)
                val user = assertNotNull(ProviderAccounts.read(account.userName), "the account")
                assertEquals(version, user.privacyVersion, "custom:privacy_version")
                assertNotNull(ProviderAccounts.profileItem(user.sub), "the profile item exists")
            } finally {
                ProviderAccounts.resetToNotAccepted(account.userName)
            }
        }
    }
}

/** Leaving the notice step without accepting (CP-004/US-5.AC-4): one run per row of TC-5.4.1. */
@RunWith(Parameterized::class)
class PrivacyNoticeRefusedTest(private val row: Row) {
    /** [leave] is what the user does between the two sign-ins; the second sign-in is with the same Google account. */
    class Row(val input: String, val leave: suspend (ProviderApp) -> ProviderApp) {
        override fun toString(): String = input
    }

    private val account = FixedProviderAccount.NEW_PROVIDER1

    @Test
    fun tst_004_tc_5_4_1_aProviderAccountThatHasNotAcceptedIsRefusedOnDataOperations() = runBlocking {
        withTimeout(10.minutes) {
            // Given a new user who signed in with Google and is on the notice step
            account.resetToNoticeStep()
            val first = ProviderApp()
            assertIs<AuthResult.Success<*>>(first.signIn(account.provider, account.standIn), "given: the first sign-in")
            assertEquals(403, first.raw("GET", "/profile").status, "given: the notice step is shown")

            // When they leave without accepting, then sign in again with the same account
            val second = row.leave(first)
            assertIs<AuthResult.Success<*>>(second.signIn(account.provider, account.standIn), "the second sign-in")

            // And, before accepting, a request is made to read or write a workout
            val profile = second.raw("GET", "/profile")
            val list = second.raw("GET", "/workouts?from=2025-03-10&to=2025-03-10")
            val write = second.raw("POST", "/workouts", WORKOUT)

            // Then the notice step is shown again (getProfile says the notice is required), and the requests are refused
            assertEquals(403, profile.status, "getProfile: the notice step is shown again")
            assertEquals(GATE_CODE, profile.errorCode, "getProfile's error code")
            assertEquals(403, list.status, "reading workouts is refused")
            assertEquals(GATE_CODE, list.errorCode, "the read's error code")
            assertEquals(403, write.status, "writing a workout is refused")
            assertEquals(GATE_CODE, write.errorCode, "the write's error code")
            val user = assertNotNull(ProviderAccounts.read(account.userName), "the account")
            assertEquals(null, user.privacyVersion, "nothing was recorded")
        }
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<Array<Any>> = listOf(
            // The app is closed: its tokens are gone, a new app starts.
            arrayOf(Row("close the app, sign in again") { ProviderApp() }),
            // "Go back" leaves the step and signs the user out, as the app does.
            arrayOf(
                Row("choose to go back, sign in again") { app ->
                    app.client.signOut()
                    ProviderApp()
                },
            ),
        )
    }
}
