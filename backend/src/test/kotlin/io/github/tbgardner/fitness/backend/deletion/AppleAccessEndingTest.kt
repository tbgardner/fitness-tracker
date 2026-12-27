package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.federation.StoredAppleTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

// PLAN-004/TASK-30 (ARCH-004 D-6): the revoker's part of requestAccountDeletion, with a faked Apple: 200 is removed, a missing token or
// an error is not removed, and the token item is deleted in both cases.
class AppleAccessEndingTest {
    private val appleId = "001234.abcdef.0001"
    private val token = "r.refresh-token-value"

    private class FakeTokens(
        var stored: MutableMap<String, String> = mutableMapOf(),
        val failDelete: Boolean = false,
        val failGet: Boolean = false,
    ) : StoredAppleTokens {
        val deleted = mutableListOf<String>()

        override fun get(appleUserId: String): String? = if (failGet) error("unavailable") else stored[appleUserId]

        override fun delete(appleUserId: String) {
            deleted += appleUserId
            if (failDelete) error("unavailable")
            stored.remove(appleUserId)
        }
    }

    private val logged = mutableListOf<String>()
    private val asked = mutableListOf<Pair<String, String?>>()

    private fun ending(tokens: FakeTokens, identity: String? = appleId, apple: (String?) -> Boolean = { true }) = AppleAccessEnding(
        identities = { identity },
        tokens = tokens,
        revoker = { id, t ->
            asked += id to t
            apple(t)
        },
        log = { logged += it },
    )

    @Test
    fun appleSaying200MeansRemovedAndTheTokenItemIsDeleted() {
        val tokens = FakeTokens(mutableMapOf(appleId to token))

        assertTrue(ending(tokens).end("SignInWithApple_$appleId").removed)

        assertEquals(listOf<Pair<String, String?>>(appleId to token), asked)
        assertEquals(listOf(appleId), tokens.deleted)
        assertNull(tokens.stored[appleId])
    }

    @Test
    fun appleRefusingMeansNotRemovedAndTheTokenItemIsDeletedAnyway() {
        val tokens = FakeTokens(mutableMapOf(appleId to token))

        assertFalse(ending(tokens, apple = { false }).end("u").removed)

        assertEquals(listOf(appleId), tokens.deleted)
    }

    @Test
    fun anErrorOfTheRevokerMeansNotRemovedAndTheTokenItemIsDeletedAnyway() {
        val tokens = FakeTokens(mutableMapOf(appleId to token))

        assertFalse(ending(tokens, apple = { error("Apple is down, token $token") }).end("u").removed)

        assertEquals(listOf(appleId), tokens.deleted)
        assertTrue(logged.none { token in it }, logged.toString())
    }

    @Test
    fun aMissingTokenMeansNotRemovedAndAppleIsNotAsked() {
        val tokens = FakeTokens()

        assertFalse(ending(tokens).end("u").removed)

        assertEquals(emptyList<Pair<String, String?>>(), asked)
        assertEquals(listOf(appleId), tokens.deleted)
    }

    @Test
    fun aTokenThatCouldNotBeReadMeansNotRemovedAndTheItemIsStillDeleted() {
        val tokens = FakeTokens(mutableMapOf(appleId to token), failGet = true)

        assertFalse(ending(tokens).end("u").removed)

        assertEquals(emptyList<Pair<String, String?>>(), asked)
        assertEquals(listOf(appleId), tokens.deleted)
    }

    @Test
    fun aTokenItemThatCouldNotBeDeletedNeverStopsTheDeletion() {
        val tokens = FakeTokens(mutableMapOf(appleId to token), failDelete = true)

        assertTrue(ending(tokens).end("u").removed)
        assertTrue(logged.any { "token-delete-error" in it }, logged.toString())
    }

    @Test
    fun anAccountWithoutAnAppleIdentityIsNotAnAppleAccount() {
        val tokens = FakeTokens(mutableMapOf(appleId to token))

        assertTrue(ending(tokens, identity = null).end("u").removed)

        assertEquals(emptyList<Pair<String, String?>>(), asked)
        assertEquals(emptyList<String>(), tokens.deleted)
    }

    // F-1 of REV-TASK-30-r1: the token item must not outlive the account on a failure path.
    @Test
    fun anAppleOnlyAccountThatCouldNotBeReadIsStillRevokedFromItsUserNameAndItsTokenItemDeleted() {
        val tokens = FakeTokens(mutableMapOf(appleId to token))
        val failing = AppleAccessEnding({ error("throttled") }, tokens, { _, _ -> true }, { logged += it })

        val ending = failing.end("SignInWithApple_$appleId")

        assertEquals(AppleEnding(true, appleId), ending)
        assertEquals(listOf(appleId), tokens.deleted)
    }

    @Test
    fun anAccountThatCouldNotBeReadAndHasNoAppleUserNameIsNotRemovedWithNoIdForTheDeletionFunction() {
        val failing = AppleAccessEnding({ error("throttled") }, FakeTokens(), { _, _ -> true }, { logged += it })

        assertEquals(AppleEnding(false, null), failing.end("Google_123"))
    }

    @Test
    fun aTokenItemThatCouldNotBeDeletedStillGivesTheIdToTheDeletionFunction() {
        val tokens = FakeTokens(mutableMapOf(appleId to token), failDelete = true)

        assertEquals(AppleEnding(true, appleId), ending(tokens).end("u"))
    }

    @Test
    fun aStepThatTakesTooLongIsNotRemovedAndKeepsTheIdThatTheUserNameGives() {
        val slow = AppleAccessEnding(
            identities = {
                Thread.sleep(5_000)
                appleId
            },
            tokens = FakeTokens(),
            revoker = { _, _ -> true },
            log = { logged += it },
            budget = java.time.Duration.ofMillis(50),
        )

        assertEquals(AppleEnding(false, appleId), slow.end("SignInWithApple_$appleId"))
    }

    @Test
    fun aNonAppleAccountHasNoId() {
        assertEquals(AppleEnding(true, null), ending(FakeTokens(), identity = null).end("u"))
    }

    @Test
    fun theLogHoldsNeitherTheTokenNorAnId() {
        ending(FakeTokens(mutableMapOf(appleId to token))).end("SignInWithApple_$appleId")
        ending(FakeTokens(mutableMapOf(appleId to token)), apple = { false }).end("SignInWithApple_$appleId")

        assertTrue(logged.isNotEmpty())
        assertTrue(logged.none { token in it || appleId in it }, logged.toString())
    }

    @Test
    fun appleIsFoundInTheIdentitiesOfTheAccount() {
        val identities =
            """[{"userId":"g-1","providerName":"Google","providerType":"Google"},""" +
                """{"userId":"$appleId","providerName":"SignInWithApple","providerType":"SignInWithApple"}]"""
        assertEquals(appleId, appleUserIdOf(identities))
        assertEquals("x-1", appleUserIdOf("""[{"userId":"x-1","providerName":"TestApple","providerType":"OIDC"}]"""))
        assertNull(appleUserIdOf("""[{"userId":"g-1","providerName":"Google"}]"""))
        assertNull(appleUserIdOf("""[]"""))
        assertNull(appleUserIdOf("""{}"""))
    }
}
