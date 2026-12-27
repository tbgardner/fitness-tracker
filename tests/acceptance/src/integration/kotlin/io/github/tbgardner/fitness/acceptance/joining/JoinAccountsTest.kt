package io.github.tbgardner.fitness.acceptance.joining

import io.github.tbgardner.fitness.acceptance.support.ApiOf
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CASE_PASSWORD
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.NOTICE_REQUIRED_CODE
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.StandInAccount
import io.github.tbgardner.fitness.acceptance.support.acceptNotice
import io.github.tbgardner.fitness.acceptance.support.api
import io.github.tbgardner.fitness.acceptance.support.assertInAccountWithWorkout
import io.github.tbgardner.fitness.acceptance.support.exerciseInput
import io.github.tbgardner.fitness.acceptance.support.passwordAccountWithDeadlift
import io.github.tbgardner.fitness.acceptance.support.raw
import io.github.tbgardner.fitness.acceptance.support.resetToNoticeStep
import io.github.tbgardner.fitness.acceptance.support.returning
import io.github.tbgardner.fitness.acceptance.support.sessionSub
import io.github.tbgardner.fitness.acceptance.support.workoutInput
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * The join cases (TST-004, CP-004/US-3, CP-004/US-7.AC-3; ARCH-004 D-3). A provider identity can be linked only on its first
 * sign-in (ARCH-004 D-3 Consequences), so on the first run of a pool these cases do the join, and on later runs they check the
 * account that is already joined (TST-004/Q-1). "No second account" is the same `sub` (TST-004/Q-2). Each fixed account is used by
 * one test or by tests of this class, which run one after the other.
 */
class JoinAccountsTest {
    private val google = FixedProviderAccount.JOINED_GOOGLE
    private val apple = FixedProviderAccount.JOINED_APPLE
    private val both = FixedProviderAccount.BOTH
    private val hidden = FixedProviderAccount.HIDDEN_EMAIL_APPLE

    @Test
    fun tst_004_tc_3_1_1_aVerifiedPasswordAccountIsJoinedByAGoogleSignin() = runBlocking {
        withTimeout(10.minutes) {
            // Given joined@example.com, a verified password account with one Deadlift workout, and a Google account with that verified email
            val password = passwordAccountWithDeadlift(google.email)
            val googleApp = ProviderApp()

            // When the user signs in with Google
            val result = googleApp.signIn(SignInProvider.Google, google.standIn)

            // Then they are logged in to that password account and see the Deadlift workout
            assertIs<AuthResult.Success<*>>(result, "the Google sign-in")
            googleApp.api().use { assertInAccountWithWorkout(googleApp.client, it, password.sub, "TC-3.1.1") }
            // and no second account exists for the email: the Google identity is on the password account, not on an account of its own
            val account = assertNotNull(ProviderAccounts.read(google.email), "the password account")
            assertTrue(account.identities.any { it.providerName == "TestGoogle" }, "the Google identity is linked to the password account")
            // and no notice step is shown
            assertEquals(200, googleApp.raw("GET", "/profile").status, "no notice step: the profile is readable")
        }
    }

    @Test
    fun tst_004_tc_3_2_1_aVerifiedPasswordAccountIsJoinedByAnAppleSignin() = runBlocking {
        withTimeout(10.minutes) {
            // Given joined@example.com, a verified password account with one workout, and an Apple account with that email, not hidden
            val password = passwordAccountWithDeadlift(apple.email)
            val appleApp = ProviderApp()

            // When the user signs in with Apple
            val result = appleApp.signIn(SignInProvider.Apple, apple.standIn)

            // Then they are logged in to that password account and see its workout, and no second account exists
            assertIs<AuthResult.Success<*>>(result, "the Apple sign-in")
            appleApp.api().use { assertInAccountWithWorkout(appleApp.client, it, password.sub, "TC-3.2.1") }
            val account = assertNotNull(ProviderAccounts.read(apple.email), "the password account")
            assertTrue(account.identities.any { it.providerName == "TestApple" }, "the Apple identity is linked to the password account")
            // and the email stays verified: without it, no password reset by email and no later join (ARCH-004 D-2, D-3)
            assertTrue(account.emailVerified, "the email is still verified after the Apple sign-in")
        }
    }

    @Test
    fun tst_004_tc_3_3_1_thePasswordStillLogsInToTheJoinedAccount() = runBlocking {
        withTimeout(10.minutes) {
            // Given the password account joined@example.com after it was joined by a Google sign-in
            val password = passwordAccountWithDeadlift(google.email)
            assertIs<AuthResult.Success<*>>(
                ProviderApp().signIn(SignInProvider.Google, google.standIn),
                "given: the Google sign-in joins it",
            )

            // When the user logs in with joined@example.com and their password
            val again = App()
            val result = again.client.signIn(google.email, CASE_PASSWORD)

            // Then they are logged in to the same account, with the same workout
            assertIs<AuthResult.Success<*>>(result, "the password login")
            ApiOf(again).use { assertInAccountWithWorkout(again.client, it, password.sub, "TC-3.3.1") }
        }
    }

    @Test
    fun tst_004_tc_3_5_1_anAppleSigninOnAGoogleAccountsVerifiedEmailLandsInTheSameAccount() = runBlocking {
        withTimeout(10.minutes) {
            // Given a provider account made with Google for both@example.com, with one logged workout
            val googleApp = both.returning(PRIVACY_NOTICE_VERSION)
            googleApp.api().use { it.createWorkout(workoutInput("2025-03-10T10:00:00Z", exerciseInput("deadlift", 5 to 100.0))) }
            val sub = assertNotNull(ProviderAccounts.read(both.userName), "given: the Google account").sub
            assertEquals(sub, googleApp.client.sessionSub(), "given: the Google session is in the account")
            // and an Apple account with the same verified address, not hidden
            val appleAccount = StandInAccount(both.standIn.accountId, both.email, emailVerified = true, hideEmail = false)

            // When the user signs in with Apple
            val appleApp = ProviderApp()
            val result = appleApp.signIn(SignInProvider.Apple, appleAccount)

            // Then they are logged in to the same account (the same sub in assertInAccountWithWorkout is the proof that no second
            // account exists, TST-004/Q-2), with the same workout
            assertIs<AuthResult.Success<*>>(result, "the Apple sign-in")
            appleApp.api().use { assertInAccountWithWorkout(appleApp.client, it, sub, "TC-3.5.1") }
            val account = assertNotNull(ProviderAccounts.read(both.userName), "the Google account")
            assertTrue(account.identities.any { it.providerName == "TestApple" }, "the Apple identity is linked to the Google account")
            assertEquals(sub, account.sub, "the Google account kept its sub")
            assertTrue(account.emailVerified, "the email is still verified after the Apple sign-in")
        }
    }

    @Test
    fun tst_004_tc_7_3_1_aHiddenAppleEmailMakesASecondAccountAndLeavesThePasswordAccountAsItWas() = runBlocking {
        withTimeout(10.minutes) {
            // Given a password account joined@example.com with one logged workout
            val passwordEmail = "joined+fixed-${FixedAccounts.slot}-hidden-password@example.com"
            val password = passwordAccountWithDeadlift(passwordEmail)
            // and the same person signs in with Apple and hides their email
            hidden.resetToNoticeStep()
            val appleApp = ProviderApp()
            assertIs<AuthResult.Success<*>>(
                appleApp.signIn(SignInProvider.Apple, hidden.standIn),
                "given: the Apple sign-in with a hidden email",
            )
            val gate = appleApp.raw("GET", "/profile")
            assertEquals(403, gate.status, "given: the notice step is shown")
            assertEquals(NOTICE_REQUIRED_CODE, gate.errorCode, "given: the notice gate's code")

            // When they accept the notice step
            assertEquals(200, appleApp.acceptNotice(PRIVACY_NOTICE_VERSION).status, "acceptPrivacyNotice")

            // Then a second account with no workouts exists
            assertNotEquals(password.sub, appleApp.client.sessionSub(), "the Apple session is in another account")
            appleApp.api().use {
                // The API lists at most 62 days at a time: the window holds the password account's workout day; the records cover all time
                val window = it.listWorkouts(LocalDate(2025, 2, 1), LocalDate(2025, 4, 3))
                assertTrue(window.isEmpty(), "the new account has no workouts: $window")
                assertTrue(it.listPersonalRecords().isEmpty(), "the new account has no records")
            }
            // and the password account stays as it was, with its workout
            val again = App()
            assertIs<AuthResult.Success<*>>(again.client.signIn(passwordEmail, CASE_PASSWORD), "the password account still logs in")
            ApiOf(again).use { assertInAccountWithWorkout(again.client, it, password.sub, "TC-7.3.1") }
            val account = assertNotNull(ProviderAccounts.read(passwordEmail), "the password account")
            assertTrue(account.identities.isEmpty(), "no identity was linked to the password account")
        }
    }
}
