package io.github.tbgardner.fitness.backend.profile

import io.github.tbgardner.fitness.backend.api.ACCESS_CLAIMS
import io.github.tbgardner.fitness.backend.api.EMAIL
import io.github.tbgardner.fitness.backend.api.FakeAccounts
import io.github.tbgardner.fitness.backend.api.InMemoryProfileStore
import io.github.tbgardner.fitness.backend.api.NOW
import io.github.tbgardner.fitness.backend.api.SIGNED_UP_AT
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.backend.api.call
import io.github.tbgardner.fitness.backend.api.event
import io.github.tbgardner.fitness.backend.api.handler
import io.github.tbgardner.fitness.shared.model.Profile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-28: getProfile (DES-001 AP-9, §5.1; SPEC-001/US-2.AC-1).
class GetProfileTest {
    private val answered =
        """{"userId":"$USER_ID","email":"$EMAIL","privacyNoticeVersion":"2026-11-01","privacyAcceptedAt":"2026-11-19T16:45:00Z"}"""

    @Test
    fun theFirstCallCreatesTheProfileFromTheAccount() {
        val store = InMemoryProfileStore()

        val answer = handler(store).call()

        assertEquals(answered, answer.body)
        assertEquals(Profile(USER_ID, EMAIL, "2026-11-01", SIGNED_UP_AT, NOW), store.items.values.single())
    }

    @Test
    fun laterCallsAnswerTheStoredProfileWithoutAskingTheUserPool() {
        val store = InMemoryProfileStore()
        val accounts = FakeAccounts()
        val handler = handler(store, accounts)
        handler.call()

        val answer = handler.call()

        assertEquals(answered, answer.body)
        assertEquals(listOf(USER_ID), accounts.asked)
    }

    @Test
    fun theUserIdIsTheTokensSubAndTheAccountIsFoundByTheTokensUsername() {
        val accounts = FakeAccounts(mutableMapOf("name-1" to Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT)))
        val store = InMemoryProfileStore()

        val answer = handler(store, accounts).call(event(ACCESS_CLAIMS + ("username" to "name-1")))

        assertEquals(200, answer.status)
        assertEquals(setOf(USER_ID), store.items.keys)
        assertEquals(listOf("name-1"), accounts.asked)
    }

    @Test
    fun aDisabledOrUnknownUserIsNotFoundAndNothingIsStored() {
        val disabled = Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)

        for (accounts in listOf(mutableMapOf(USER_ID to disabled), mutableMapOf())) {
            val store = InMemoryProfileStore()

            val answer = handler(store, FakeAccounts(accounts)).call()

            assertEquals(404, answer.status)
            assertEquals("""{"code":"NOT_FOUND","message":"Not found"}""", answer.body)
            assertTrue(store.items.isEmpty())
        }
    }

    @Test
    fun anAccountWithoutAPrivacyNoticeVersionOrEmailCreatesNoProfile() {
        for (account in listOf(Account(true, EMAIL, null, SIGNED_UP_AT), Account(true, null, "2026-11-01", SIGNED_UP_AT))) {
            val store = InMemoryProfileStore()

            val answer = handler(store, FakeAccounts(mutableMapOf(USER_ID to account))).call()

            assertEquals(500, answer.status)
            assertTrue(store.items.isEmpty())
        }
    }

    @Test
    fun aFirstCallThatLosesTheRaceAnswersTheStoredProfile() {
        val winner = Profile(USER_ID, EMAIL, "2026-11-01", SIGNED_UP_AT, SIGNED_UP_AT)
        val store =
            object : ProfileStore {
                var stored: Profile? = null

                override fun find(userId: String) = stored

                override fun create(profile: Profile): Boolean {
                    stored = winner
                    return false
                }
            }

        val answer = handler(store).call()

        assertEquals(200, answer.status)
        assertEquals(answered, answer.body)
    }
}
