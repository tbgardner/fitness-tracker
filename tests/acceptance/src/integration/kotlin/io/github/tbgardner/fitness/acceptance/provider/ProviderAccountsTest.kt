package io.github.tbgardner.fitness.acceptance.provider

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.AppleFederationEvents
import io.github.tbgardner.fitness.acceptance.support.CASE_PASSWORD
import io.github.tbgardner.fitness.acceptance.support.FederationTrigger
import io.github.tbgardner.fitness.acceptance.support.FixedAccounts
import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.LogCapture
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.ResetCodeCatcher
import io.github.tbgardner.fitness.acceptance.support.STAND_IN_USER_NAME_PREFIX
import io.github.tbgardner.fitness.acceptance.support.SignUpCap
import io.github.tbgardner.fitness.acceptance.support.UserPoolAdmin
import io.github.tbgardner.fitness.acceptance.support.acceptNotice
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertNobodyLoggedIn
import io.github.tbgardner.fitness.acceptance.support.assertOnlyProviderAttributes
import io.github.tbgardner.fitness.acceptance.support.recordTexts
import io.github.tbgardner.fitness.acceptance.support.resetToNoticeStep
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

private const val PROVIDER_NAME = "Test Provider"
private const val PROVIDER_PICTURE = "https://photos.example.com/test-provider.png"

/**
 * Provider accounts, what is stored about them and what is refused (CP-004/US-1.AC-4, US-1.AC-5, US-4.AC-5, US-4.AC-6, US-4.AC-7),
 * against the dev pool, table and stand-in (TST-004 strategy: integration). Logs (CP-004/NFR-2): the test that runs a function in the
 * test JVM (TC-1.5.2) captures its log and fails on a token, code, secret or email. The deployed pre-sign-up trigger's log
 * (TC-1.5.1, TC-4.5.1, TC-4.6.2) is not read here: it is covered once, by the trigger's own handler tests (SA-5), the secret check
 * and the two review agents.
 */
class ProviderAccountsTest {
    private val google = FixedProviderAccount.NEW_PROVIDER1

    @Test
    fun tst_004_tc_1_4_1_aProviderAccountHasNoPasswordSoALoginWithOneFailsGenerically() = runBlocking {
        withTimeout(10.minutes) {
            // Given a provider account made with Google for new.provider1@example.com
            google.resetToNoticeStep()
            val existing = assertNotNull(ProviderAccounts.read(google.userName), "given: the provider account exists")

            // When someone logs in with the email and the password 'Correct-Horse-9' on the login form
            val app = App()
            val result = app.client.signIn(google.email, "Correct-Horse-9")

            // Then login fails with the generic error, the same as for a wrong password, and nobody is logged in
            assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), result, "the generic login error")
            assertNoTokensAndSignedOut(app)
            assertEquals(existing.sub, ProviderAccounts.read(google.userName)?.sub, "the provider account is unchanged")
        }
    }

    @Test
    fun tst_004_tc_1_5_1_onlyTheEmailAndTheProvidersIdAreStoredFromAGoogleAccount() = runBlocking {
        withTimeout(10.minutes) {
            // Given a new user whose Google account has the name 'Test Provider', a profile photo and the email new.provider1@example.com
            google.resetToNoticeStep()
            val account = google.standIn.copy(name = PROVIDER_NAME, picture = PROVIDER_PICTURE)
            val app = ProviderApp()
            try {
                // When they finish the sign-in and accept the notice step, so the account is created
                assertIs<AuthResult.Success<*>>(app.signIn(google.provider, account), "the provider sign-in")
                assertEquals(200, app.acceptNotice(PRIVACY_NOTICE_VERSION).status, "the notice step")

                // Then the only things stored from the provider are the email address and the provider's id
                val user = assertNotNull(ProviderAccounts.read(google.userName), "the account")
                assertOnlyProviderAttributes(user)
                assertEquals(google.email, user.attributes["email"], "the email address")
                assertEquals(listOf(google.standIn.accountId), user.identities.map { it.userId }, "the provider's id")
                // And the name and the photo are not stored anywhere in the account's records
                val everything = user.attributes.values + ProviderAccounts.recordTexts(user.sub)
                assertTrue(everything.none { it.contains(PROVIDER_NAME) }, "the name is stored somewhere")
                assertTrue(everything.none { it.contains(PROVIDER_PICTURE) }, "the photo is stored somewhere")
            } finally {
                ProviderAccounts.resetToNotAccepted(google.userName)
            }
        }
    }

    @Test
    fun tst_004_tc_1_5_2_onlyTheEmailApplesIdAndApplesRefreshTokenAreStoredFromAnAppleAccount() = runBlocking {
        withTimeout(10.minutes) {
            // Given a new user who signs in with Apple and shares the email new.apple@example.com
            val apple = FixedProviderAccount.NEW_APPLE
            apple.resetToNoticeStep()
            val app = ProviderApp()
            val refreshToken = AppleFederationEvents.madeUpRefreshToken()
            try {
                assertIs<AuthResult.Success<*>>(app.signIn(apple.provider, apple.standIn), "given: the Apple sign-in")

                // When they accept the notice step, so the account is created
                assertEquals(200, app.acceptNotice(PRIVACY_NOTICE_VERSION).status, "the notice step")
                val user = assertNotNull(ProviderAccounts.read(apple.userName), "the account")
                val appleId = user.identities.single().userId
                // (the stand-in gives no refresh token: the federation trigger runs with a synthetic Apple event, TST-004 strategy)
                val event = AppleFederationEvents.event(DevStack.USER_POOL_ID, appleId, refreshToken, apple.email)
                val log = LogCapture.capture { FederationTrigger.invoke(event) }
                // The trigger maps no attribute (ARCH-004 D-6): its answer has an empty userAttributesToMap.
                val mapped = log.result["response"]?.jsonObject?.get("userAttributesToMap")?.jsonObject
                assertTrue(mapped == null || mapped.isEmpty(), "the trigger maps attributes")
                LogCapture.assertHolds(
                    log,
                    "a refresh token" to refreshToken,
                    "an email" to apple.email,
                    "the account's email local part" to apple.email.substringBefore('@'),
                )

                // Then the only things stored from Apple are the email address, Apple's id and Apple's refresh token
                val after = assertNotNull(ProviderAccounts.read(apple.userName), "the account")
                assertOnlyProviderAttributes(after)
                assertEquals(apple.email, after.attributes["email"], "the email address")
                assertEquals(listOf(appleId), after.identities.map { it.userId }, "Apple's id")
                val tokens = ProviderAccounts.appleTokenItems(appleId)
                assertEquals(1, tokens.size, "one token item for Apple's id")
                assertEquals(refreshToken, tokens.single()["refreshToken"]?.s(), "Apple's refresh token")
                assertEquals(setOf("PK", "SK", "refreshToken"), tokens.single().keys, "the token item holds nothing else")
            } finally {
                // The token item is replaced by the trigger's next PutItem, so one item stays on reruns; the test role may not delete it.
                ProviderAccounts.resetToNotAccepted(apple.userName)
            }
        }
    }

    @Test
    fun tst_004_tc_4_5_1_aGoogleEmailThatIsNotVerifiedIsRefusedAndNoAccountIsMade() = runBlocking {
        withTimeout(10.minutes) {
            // Given a Google account whose email, unverified@example.com, Google does not report as verified
            val unverified = FixedProviderAccount.UNVERIFIED
            val app = ProviderApp()

            // When the visitor signs in with Google
            val result = app.signIn(unverified.provider, unverified.standIn)

            // Then the sign-in is refused with the sign-in-failed message, no account is created and nobody is logged in
            assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result, "the sign-in-failed result")
            assertNull(ProviderAccounts.providerUser(unverified.provider, unverified.standIn), "no provider account is created")
            assertNull(ProviderAccounts.read(unverified.email), "no password account is created")
            assertNobodyLoggedIn(app)
        }
    }

    @Test
    fun tst_004_tc_4_6_2_aPasswordSignUpForAProviderAccountsEmailIsRefusedWithAccountExists() = runBlocking {
        withTimeout(10.minutes) {
            // Given a provider account made with Google for new.provider1@example.com
            google.resetToNoticeStep()
            val existing = assertNotNull(ProviderAccounts.read(google.userName), "given: the provider account exists")
            SignUpCap.requireRoom()
            try {
                // When a visitor tries to sign up with that email and the password 'Another-Pass-2'
                val app = App()
                val result = app.client.signUp(google.email, "Another-Pass-2", PRIVACY_NOTICE_VERSION)

                // Then the refusal is the account-exists answer (the screen offers "Log in", "Forgot password" and the buttons from it)
                assertEquals(AuthResult.Failure(AuthError.AccountExists), result, "the account-exists answer")
                // And no second account is created and no password is added to the account
                assertEquals(AccountStatus.NONE, UserPoolAdmin.status(google.email), "no password account for the email")
                val after = assertNotNull(ProviderAccounts.read(google.userName), "the provider account")
                assertEquals(existing.sub, after.sub, "the provider account is the same (its sub)")
                assertEquals(existing.identities, after.identities, "the identities are unchanged")
                val login = App()
                assertEquals(
                    AuthResult.Failure(AuthError.InvalidCredentials),
                    login.client.signIn(google.email, "Another-Pass-2"),
                    "the new password does not log in",
                )
                assertNoTokensAndSignedOut(login)
            } finally {
                // Remove only a password account the refused sign-up wrongly made; never a provider user, which is a fixed account.
                val found = ProviderAccounts.read(google.email)
                if (found != null) {
                    val provider = STAND_IN_USER_NAME_PREFIX.values.any { found.username.startsWith(it) }
                    if (provider) fail("the email resolves to a provider user; it is not removed") else UserPoolAdmin.delete(google.email)
                }
            }
        }
    }

    @Test
    fun tst_004_tc_4_7_1_aResetForAProviderEmailGivesTheSameConfirmationAndSendsNothing() = runBlocking {
        // The test's own key, read on the test's thread: the fixed password account joined@example.com is kept, never deleted.
        val testKey = FixedAccounts.callerKey()
        withTimeout(10.minutes) {
            // Given a provider account made with Google for new.provider1@example.com, and a password account joined@example.com
            google.resetToNoticeStep()
            val joinedEmail = FixedAccounts.email("joined@example.com", testKey)
            FixedAccounts.prepare(joinedEmail, CASE_PASSWORD)
            val beforeProvider = ResetCodeCatcher.newestResetCode(google.email)
            val beforeJoined = ResetCodeCatcher.newestResetCode(joinedEmail)

            // When a visitor asks to reset the password for new.provider1@example.com, and then for joined@example.com
            val forProvider = App().client.startPasswordReset(google.email)
            val forJoined = App().client.startPasswordReset(joinedEmail)

            // Then the same confirmation is shown for both
            assertEquals(AuthResult.Success(AuthSuccess.CodeSent), forJoined, "the confirmation for the password account")
            assertEquals(forJoined, forProvider, "the same confirmation for the provider email")
            // And no email is sent for new.provider1@example.com (joined's arrives first, so a sent one would be stored by now)
            ResetCodeCatcher.awaitNewResetCode(joinedEmail, beforeJoined, "the reset code of the password account")
            assertEquals(beforeProvider?.storedAt, ResetCodeCatcher.newestResetCode(google.email)?.storedAt, "a reset email was sent")
            // And the account stays without a password (a login with any password still fails)
            val login = App()
            assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), login.client.signIn(google.email, CASE_PASSWORD), "login fails")
            assertNoTokensAndSignedOut(login)
            assertEquals(AccountStatus.NONE, UserPoolAdmin.status(google.email), "no password account for the email")
        }
    }
}
