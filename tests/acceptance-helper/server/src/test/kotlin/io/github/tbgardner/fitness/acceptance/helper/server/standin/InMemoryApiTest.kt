package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.server.HelperService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The stand-in's resets of a provider account (FLC-077, FLC-078) and its answer whether one exists (FLC-080). */
class InMemoryApiTest {
    private val state = StandInState()
    private val tokens = TokenIssuer()
    private val api = InMemoryApi(state)
    private val gateway = ApiGateway(api.router, tokens)
    private val username = ProviderAccounts.newProvider1.userName

    @Test
    fun `the notice reset removes the version and the profile and keeps the user and its data`() {
        val user = StandInUser(username, password = "unused", privacyVersion = "2026-12-07").also {
            it.confirmed = true
            state.add(it)
        }
        val authorization = "Bearer " + tokens.authenticationResult(user, null).string("AccessToken")
        // The first write stores the profile (the ensure-profile step).
        val created = gateway.handle("POST", "/exercises", emptyMap(), authorization, """{"name":"Sled Push","mainMuscleGroup":"legs"}""")
        assertEquals(201, created?.status, created?.body)

        assertEquals(2, api.resetProviderNotice(username))
        assertSame(user, state.user(username))
        assertNull(user.privacyVersion)
        assertEquals(0, api.resetProviderNotice(username), "nothing is left to remove")
        assertEquals(1, api.resetData(user.userId), "the custom exercise was kept")
    }

    @Test
    fun `the user-data reset clears the five accounts through the helper and keeps the users`() {
        // The stand-in's own wiring (StandInMain.kt): the same service, over the in-memory state.
        val helper = HelperService(state, state, userData = { name -> state.user(name)?.let { api.resetData(it.userId) } ?: 0 })
        assertEquals(5, ProviderAccounts.userDataReset.size)
        for (account in ProviderAccounts.userDataReset) {
            val request =
                HelperRequest(
                    HelperProtocol.OP_RESET_PROVIDER_USER_DATA,
                    provider = account.provider.identityProvider,
                    accountId = account.accountId(),
                )
            assertEquals(0, helper.handle(request).removed, "${account.key}: no user yet")
            val user = StandInUser(account.userName, password = "unused", privacyVersion = "2026-12-07").also {
                it.confirmed = true
                state.add(it)
            }
            val authorization = "Bearer " + tokens.authenticationResult(user, null).string("AccessToken")
            val body = """{"name":"Sled Push","mainMuscleGroup":"legs"}"""
            assertEquals(201, gateway.handle("POST", "/exercises", emptyMap(), authorization, body)?.status)

            assertEquals(1, helper.handle(request).removed, account.key)
            assertEquals(0, helper.handle(request).removed, "${account.key}: nothing is left to remove")
            assertSame(user, state.user(account.userName))
            assertEquals("2026-12-07", user.privacyVersion)
        }
    }

    @Test
    fun `a new-user account exists until its user is removed`() {
        val helper = HelperService(state, state)
        val account = ProviderAccounts.newUsers.first { it.key == "notice-delete" }
        val request =
            HelperRequest(
                HelperProtocol.OP_PROVIDER_USER_EXISTS,
                provider = account.provider.identityProvider,
                accountId = account.accountId(),
            )
        assertEquals(false, helper.handle(request).exists, "no user yet")
        val user = StandInUser(account.userName, password = "unused", privacyVersion = null)
        state.add(user)
        assertEquals(true, helper.handle(request).exists)
        assertSame(user, state.user(account.userName), "the question changes nothing")
        state.remove(account.userName)
        assertEquals(false, helper.handle(request).exists, "the user was removed")
    }

    @Test
    fun `the notice reset of a missing user removes nothing`() {
        assertEquals(0, api.resetProviderNotice(username))
        assertNull(state.user(username))
    }
}
