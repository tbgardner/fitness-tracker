package io.github.tbgardner.fitness.acceptance.deletion

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.support.AccountDeletionHandler
import io.github.tbgardner.fitness.acceptance.support.AppleFederationEvents
import io.github.tbgardner.fitness.acceptance.support.FakeAppleAccessRevoker
import io.github.tbgardner.fitness.acceptance.support.FederationTrigger
import io.github.tbgardner.fitness.acceptance.support.NewUserAccount
import io.github.tbgardner.fitness.acceptance.support.PRIVACY_NOTICE_VERSION
import io.github.tbgardner.fitness.acceptance.support.PoolUser
import io.github.tbgardner.fitness.acceptance.support.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.support.ProviderApp
import io.github.tbgardner.fitness.acceptance.support.RevokeOutcome
import io.github.tbgardner.fitness.acceptance.support.acceptNotice
import io.github.tbgardner.fitness.acceptance.support.api
import io.github.tbgardner.fitness.acceptance.support.awaitDeleted
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/**
 * Account deletion with Apple's side faked (CP-004/US-6.AC-3, US-6.AC-5, US-7.AC-2), against the dev pool, table and stand-in with the
 * backend handler in the test JVM and a fake AppleAccessRevoker (TST-004 strategy: integration; ARCH-004 D-6). Each test deletes only
 * its own new-user account id (dev-destructive job, ARCH-004 D-8), never a fixed account. The message of US-6.AC-5 is proven at ui
 * level (SA-5): here the 202 says `appleAccessRemoved: false`.
 */
class AccountDeletionTest {
    /** Signs the new user in, accepts the notice, adds data and seeds Apple's token item through the federation trigger. */
    private suspend fun givenAppleUser(account: NewUserAccount, app: ProviderApp): Pair<PoolUser, String> {
        account.requireRoom()
        account.removeLeftover()
        assertIs<AuthResult.Success<*>>(app.signIn(account.provider, account.standIn), "given: the Apple sign-in")
        assertEquals(200, app.acceptNotice(PRIVACY_NOTICE_VERSION).status, "given: the notice step")
        app.api().use { it.createExercise(ExerciseInputDto("Sled Push", MuscleGroup.LEGS, null)) }
        val user = assertNotNull(ProviderAccounts.read(account.userName), "given: the account")
        val appleId = user.identities.single().userId
        FederationTrigger.invoke(AppleFederationEvents.event(DevStack.USER_POOL_ID, appleId, email = account.email))
        assertEquals(1, ProviderAccounts.appleTokenItems(appleId).size, "given: Fiare stores Apple's refresh token")
        return user to appleId
    }

    private fun tokenOf(app: ProviderApp): String = runBlocking {
        (assertIs<AuthResult.Success<*>>(app.client.accessToken(), "the session has an access token").value as AccessToken).value
    }

    private suspend fun assertDataNotRetrievable(app: ProviderApp) {
        try {
            app.api().use { it.getProfile() }
            fail("the profile is still retrievable")
        } catch (e: ApiException) {
            assertEquals(404, e.status, "getProfile after deletion")
        }
    }

    @Test
    fun tst_004_tc_6_3_2_afterDeletionFiareNoLongerStoresARefreshTokenForTheAppleAccount() = runBlocking {
        withTimeout(10.minutes) {
            val account = NewUserAccount.APPLE_DELETE
            val app = ProviderApp()
            val revoker = FakeAppleAccessRevoker(RevokeOutcome.REMOVED)
            // Given a logged-in user with an Apple account, whose Apple refresh token Fiare stores, who typed DELETE
            val (user, appleId) = givenAppleUser(account, app)

            // When the deletion completes
            val answer = AccountDeletionHandler.request(tokenOf(app), "DELETE", revoker)
            assertEquals(202, answer.status, "the deletion is accepted")
            awaitDeleted(account, user.sub)

            // Then Fiare no longer stores a refresh token for that Apple account
            assertEquals(emptyList(), ProviderAccounts.appleTokenItems(appleId), "Apple's token items after the deletion")
        }
    }

    @Test
    fun tst_004_tc_6_5_1_theAccountIsDeletedAnywayWhenAppleDoesNotAcceptTheEndOfAccess() = runBlocking {
        withTimeout(10.minutes) {
            val account = NewUserAccount.APPLE_REFUSED
            val app = ProviderApp()
            // Given a logged-in Apple user who typed DELETE, and Apple does not accept the end of Fiare's access
            val revoker = FakeAppleAccessRevoker(RevokeOutcome.NOT_REMOVED)
            val (user, _) = givenAppleUser(account, app)

            // When the deletion runs
            val answer = AccountDeletionHandler.request(tokenOf(app), "DELETE", revoker)

            // Then the account and its data are deleted anyway
            assertEquals(202, answer.status, "the deletion is accepted")
            awaitDeleted(account, user.sub)
            assertNull(ProviderAccounts.read(account.userName), "the account")
            assertNull(ProviderAccounts.profileItem(user.sub), "the profile")
            assertDataNotRetrievable(app)
            // And the answer tells the app to say that the user can remove Fiare in their Apple account settings
            assertEquals(false, answer.appleAccessRemoved, "appleAccessRemoved")
            assertEquals(1, revoker.revoked.size, "Apple was asked once")
        }
    }

    @Test
    fun tst_004_tc_7_2_1_aHiddenEmailAccountIsDeletedWithOnlyDelete() = runBlocking {
        withTimeout(10.minutes) {
            val account = NewUserAccount.HIDDEN_DELETE
            val app = ProviderApp()
            val revoker = FakeAppleAccessRevoker(RevokeOutcome.REMOVED)
            // Given a logged-in user whose account has a hidden email, which they do not know
            val (user, appleId) = givenAppleUser(account, app)
            assertTrue(
                assertNotNull(user.attributes["email"], "given: the account has an email").endsWith("@privaterelay.example.com"),
                "given: the email is the hidden one",
            )

            // When they delete their account and type only DELETE
            val answer = AccountDeletionHandler.request(tokenOf(app), "DELETE", revoker)

            // Then deletion completes as in US-6.AC-3: accepted, with Fiare removed from their Apple apps
            assertEquals(202, answer.status, "the deletion is accepted")
            assertEquals(true, answer.appleAccessRemoved, "appleAccessRemoved")
            assertEquals(listOf(FakeAppleAccessRevoker.Call(appleId, true)), revoker.revoked, "Apple was asked to end Fiare's access")
            awaitDeleted(account, user.sub)
            // And there is no login to that account, its data is not retrievable and no token item is left
            assertNull(ProviderAccounts.read(account.userName), "the account")
            assertNull(ProviderAccounts.profileItem(user.sub), "the profile")
            assertDataNotRetrievable(app)
            assertEquals(emptyList(), ProviderAccounts.appleTokenItems(appleId), "Apple's token items after the deletion")
        }
    }
}
