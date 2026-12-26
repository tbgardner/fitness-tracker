package io.github.tbgardner.fitness.acceptance.harness

import io.github.tbgardner.fitness.acceptance.support.FixedProviderAccount
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.StandInUsage
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * Harness smoke test (PLAN-004/TASK-8; no case id): signs in through TestGoogle on dev with a fixed account, without a browser, and
 * gets Cognito tokens; reads the account with AdminGetUser; reads the stand-in's monthly count; then resets the account to "not
 * accepted", the way the integration cases will run. It asserts nothing of what the implementing tasks add (the notice step, the
 * join, the gate).
 */
class ProviderHarnessSmokeTest {
    @Test
    fun `provider harness smoke test sign in through TestGoogle with a fixed account then reset it`() = runBlocking {
        withTimeout(5.minutes) {
            // Fixed account (7) of ARCH-004 D-8, the notice-step account, whose reset this exercises: the smoke test adds no billed user.
            val account = FixedProviderAccount.NEW_PROVIDER1.standIn
            val app = ProviderApp()

            val result = app.signIn(SignInProvider.Google, account)
            assertIs<AuthResult.Success<*>>(result, "the provider sign-in through the stand-in's page gives a signed-in session")
            val token = app.client.accessToken()
            assertIs<AuthResult.Success<*>>(token, "the session has an access token")

            val user = assertNotNull(ProviderAccounts.providerUser(SignInProvider.Google, account), "AdminGetUser finds the provider user")
            // The pool ignores the case of user names and stores this one in lower case.
            assertTrue(user.username.startsWith("TestGoogle_", ignoreCase = true), "Cognito made the user with the TestGoogle_ prefix")
            assertTrue(user.sub.isNotEmpty(), "the user has a sub")
            assertEquals(listOf("TestGoogle"), user.identities.map { it.providerName }, "its identity is TestGoogle's")

            val usage = StandInUsage.thisMonth()
            assertTrue(usage in 1..StandInUsage.CAP, "the stand-in's monthly count is read and holds this sign-in")

            ProviderAccounts.resetToNotAccepted(user.username)
            val after = assertNotNull(ProviderAccounts.read(user.username), "the account is kept after the reset")
            assertNull(after.privacyVersion, "the reset removed custom:privacy_version")
            assertNull(ProviderAccounts.profileItem(user.sub), "the reset removed the profile item")
        }
    }
}
