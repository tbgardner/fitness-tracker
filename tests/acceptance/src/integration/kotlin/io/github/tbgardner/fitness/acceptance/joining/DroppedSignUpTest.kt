package io.github.tbgardner.fitness.acceptance.joining

import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.CodeCatcher
import io.github.tbgardner.fitness.acceptance.support.NOTICE_REQUIRED_CODE
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.SignUpCap
import io.github.tbgardner.fitness.acceptance.support.StandInAccount
import io.github.tbgardner.fitness.acceptance.support.UserPoolAdmin
import io.github.tbgardner.fitness.acceptance.support.raw
import io.github.tbgardner.fitness.acceptance.support.sessionSub
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.junit.Assume
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private const val ATTACKER_PASSWORD = "Attacker-Pass-1"

/** What the scenario of TC-3.4.1 leaves: TC-3.4.2 starts from "the state after TC-3.4.1". */
private class VictimState(val droppedSub: String, val droppedCode: String, val signIn: AuthResult<*>, val ownerApp: ProviderApp)

/**
 * The unverified sign-up cases (TST-004, CP-004/US-3.AC-4, CP-004/NFR-3, ARCH-004 D-3(d)): new-user cases of the dev-destructive job,
 * with victim@example.com as `user+newuser-victim@example.com` and one stand-in account id reused every run (TST-004 test_data).
 * The scenario runs once per run of the class and both cases read its result, so the run makes the 1 billed user D-8 counts for it.
 */
class DroppedSignUpTest {
    private companion object {
        const val ACCOUNT_ID = "user.newuser-victim"
        const val EMAIL = "user+newuser-victim@example.com"
        val owner = StandInAccount(ACCOUNT_ID, EMAIL, emailVerified = true)
        private val lock = Mutex()
        private var state: VictimState? = null

        suspend fun scenario(): VictimState = lock.withLock {
            state ?: build().also { state = it }
        }

        /**
         * Deletes the stand-in user the last run left through requestAccountDeletion, never with AdminDeleteUser: in dev the deletion
         * function writes the `DELETED#<id>#<sub>` unit under `TESTPROVIDER#<yyyy-MM>` (ARCH-004 AP-7, built by PLAN-004/TASK-30), so the
         * stand-in's count never falls below what Cognito bills (ARCH-004 D-8). A direct delete of a TestGoogle_ or TestApple_ user
         * would not be counted, so there is no fallback to one: when the sign-in or the deletion fails, the run fails.
         */
        private suspend fun deleteLeftoverOwner() {
            val userName = "TestGoogle_$ACCOUNT_ID"
            if (ProviderAccounts.read(userName) == null) return
            val app = ProviderApp()
            assertIs<AuthResult.Success<*>>(
                app.signIn(SignInProvider.Google, owner),
                "cleanup: the leftover stand-in user could not sign in, so it cannot be deleted through the product (no direct delete)",
            )
            // D-4 exempts the deletion from the notice gate
            val answer = app.raw("POST", "/profile/deletion", """{"confirmation":"DELETE"}""")
            assertEquals(202, answer.status, "cleanup: requestAccountDeletion of the leftover stand-in user")
            val start = TimeSource.Monotonic.markNow()
            while (ProviderAccounts.read(userName) != null) {
                if (start.elapsedNow() >
                    2.minutes
                ) {
                    fail("cleanup: the leftover stand-in user still exists 2 minutes after its deletion was accepted")
                }
                delay(1.seconds)
            }
        }

        private suspend fun build(): VictimState {
            // New-user case (ARCH-004 D-8, §11.2): deleting and re-creating the stand-in user bills a new Cognito user each run, so it
            // runs only in the dev-destructive job, which sets ACCEPTANCE_DEV_DESTRUCTIVE=true (PLAN-004/TASK-38 turns it on). The deploy
            // job's integrationTest runs every class of this source set, so without the switch this scenario is skipped.
            Assume.assumeTrue(
                "new-user case: runs only in the dev-destructive job (ACCEPTANCE_DEV_DESTRUCTIVE=true)",
                System.getenv("ACCEPTANCE_DEV_DESTRUCTIVE") == "true",
            )
            // The run begins by deleting what the last left (ARCH-004 D-8): the owner's provider user, through the product's own
            // deletion, then the sign-up
            deleteLeftoverOwner()
            UserPoolAdmin.delete(EMAIL)
            SignUpCap.requireRoom()
            // Given someone signed up with the password and the email but never entered the 6-digit code
            val attacker = App()
            val before = CodeCatcher.newestVerifyCode(EMAIL)
            assertEquals(
                AuthResult.Success(AuthSuccess.PendingVerification),
                attacker.client.signUp(EMAIL, ATTACKER_PASSWORD, PRIVACY_NOTICE_VERSION),
                "given: the sign-up",
            )
            val code = CodeCatcher.awaitNewVerifyCode(EMAIL, before, "given: the sign-up's code")
            assertEquals(AccountStatus.PENDING, UserPoolAdmin.status(EMAIL), "given: the email is unverified")
            val droppedSub = assertNotNull(ProviderAccounts.read(EMAIL), "given: the unverified account").sub
            // When the owner, with a Google account with the verified email, signs in with Google
            val ownerApp = ProviderApp()
            val result = ownerApp.signIn(SignInProvider.Google, owner)
            return VictimState(droppedSub, code.code, result, ownerApp)
        }
    }

    @Test
    fun tst_004_tc_3_4_1_aGoogleSigninDropsAnUnverifiedSignupAndDoesNotGetIntoIt() = runBlocking {
        withTimeout(10.minutes) {
            val s = scenario()

            // Then the unverified sign-up is dropped
            assertNull(ProviderAccounts.read(s.droppedSub), "the unverified sign-up no longer exists")
            assertNotEquals(AccountStatus.PENDING, UserPoolAdmin.status(EMAIL), "no unverified account is left for the email")
            // the Google sign-in does not get into it
            assertIs<AuthResult.Success<*>>(s.signIn, "the Google sign-in")
            assertNotEquals(s.droppedSub, s.ownerApp.client.sessionSub(), "the session is not in the dropped sign-up's account")
            // and the owner is taken to the notice step of a new account
            val user = assertNotNull(ProviderAccounts.providerUser(SignInProvider.Google, owner), "the owner's new account")
            assertEquals(user.sub, s.ownerApp.client.sessionSub(), "the session is in the new account")
            assertNull(user.privacyVersion, "the new account has not accepted the notice")
            val gate = s.ownerApp.raw("GET", "/profile")
            assertEquals(403, gate.status, "the notice step is shown")
            assertEquals(NOTICE_REQUIRED_CODE, gate.errorCode, "the notice gate's code")
        }
    }

    @Test
    fun tst_004_tc_3_4_2_theDroppedSignupsPasswordAndCodeLetNobodyIn(): Unit = runBlocking {
        withTimeout(10.minutes) {
            // Given the state after TC-3.4.1
            val s = scenario()

            // When someone logs in with the email and the password, or enters the code the dropped sign-up was sent
            val byPassword = App()
            val login = byPassword.client.signIn(EMAIL, ATTACKER_PASSWORD)
            val byCode = App()
            val confirm = byCode.client.confirmSignUp(EMAIL, s.droppedCode)

            // Then neither lets anyone in, to the new account or to any other
            assertIs<AuthResult.Failure>(login, "the password login")
            assertIs<AuthResult.Failure>(confirm, "the code")
            assertIs<AuthResult.Failure>(byPassword.client.accessToken(), "the password login left no session")
            assertIs<AuthResult.Failure>(byCode.client.accessToken(), "the code left no session")
        }
    }
}
