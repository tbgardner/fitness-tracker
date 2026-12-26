package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The stand-in's resets of a provider account (FLC-077). */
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
    fun `the notice reset of a missing user removes nothing`() {
        assertEquals(0, api.resetProviderNotice(username))
        assertNull(state.user(username))
    }
}
