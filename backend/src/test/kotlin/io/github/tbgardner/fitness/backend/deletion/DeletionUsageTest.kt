package io.github.tbgardner.fitness.backend.deletion

import io.github.tbgardner.fitness.backend.testprovider.FakeUsageStore
import io.github.tbgardner.fitness.backend.testprovider.MonthlyUsage
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

// PLAN-004/TASK-30 (ARCH-004 AP-7): in dev the deletion function records a DELETED item for a stand-in user.
class DeletionUsageTest {
    private val now = Instant.parse("2026-12-10T10:00:00Z")
    private val store = FakeUsageStore()
    private val recorder = TestProviderDeletions(MonthlyUsage(store), { now })

    @Test
    fun aStandInUserIsRecordedWithItsUserNameAndSub() {
        recorder.record(AccountDeletion("sub-1", "TestApple_abc"))
        recorder.record(AccountDeletion("sub-2", "testgoogle_def"))

        assertEquals(setOf("DELETED#TestApple_abc#sub-1", "DELETED#testgoogle_def#sub-2"), store.items.getValue("2026-12"))
    }

    @Test
    fun anyOtherAccountIsNotRecorded() {
        for (name in listOf("SignInWithApple_001.abc", "Google_123", "00000000-0000-4000-8000-0000000000aa", "user@example.com")) {
            recorder.record(AccountDeletion("sub-1", name))
        }

        assertEquals(emptyMap(), store.items)
    }

    @Test
    fun theUnitIsRecordedBeforeAnythingIsRemovedAndOnceForARepeatedRun() {
        val calls = mutableListOf<String>()
        val data = object : UserData {
            override fun deleteProfile(userId: String) {
                calls += "profile"
            }

            override fun deleteAll(userId: String) {
                calls += "all"
            }
        }
        val deleteAccount = DeleteAccount(data, {
            recorder.record(it)
            calls += "usage"
        }) { calls += "account" }
        val deletion = AccountDeletion("sub-1", "TestApple_abc")

        deleteAccount(deletion)
        deleteAccount(deletion)

        assertEquals(listOf("usage", "profile", "all", "account", "usage", "profile", "all", "account"), calls)
        assertEquals(setOf("DELETED#TestApple_abc#sub-1"), store.items.getValue("2026-12"))
    }

    @Test
    fun aDeletionWithoutARecorderIsUnchanged() {
        val calls = mutableListOf<String>()
        val data = object : UserData {
            override fun deleteProfile(userId: String) {
                calls += "profile"
            }

            override fun deleteAll(userId: String) {
                calls += "all"
            }
        }

        DeleteAccount(data) { calls += "account" }(AccountDeletion("sub-1", "TestApple_abc"))

        assertEquals(listOf("profile", "all", "account"), calls)
    }

    // F-1 of REV-TASK-30-r1: the retried deletion function deletes Apple's token item too.
    @Test
    fun theDeletionFunctionDeletesAppleTokenItemOfTheAccountFirstAndAgainWhenRetried() {
        val calls = mutableListOf<String>()
        val data = object : UserData {
            override fun deleteProfile(userId: String) {
                calls += "profile"
            }

            override fun deleteAll(userId: String) {
                calls += "all"
            }
        }
        val deleteAccount = DeleteAccount(data, null, { calls += "token $it" }) { calls += "account" }
        val deletion = AccountDeletion("sub-1", "Google_1", "001.abc")

        deleteAccount(deletion)
        deleteAccount(AccountDeletion.fromEvent(deletion.toEvent()))
        deleteAccount(AccountDeletion("sub-2", "u"))

        assertEquals(
            listOf("token 001.abc", "profile", "all", "account", "token 001.abc", "profile", "all", "account", "profile", "all", "account"),
            calls,
        )
        assertEquals(AccountDeletion("sub-2", "u"), AccountDeletion.fromEvent(AccountDeletion("sub-2", "u").toEvent()))
    }

    // Q-TASK-30-2: without an Apple id in the payload, the deletion function reads the account for it.
    private fun recording(calls: MutableList<String>) = object : UserData {
        override fun deleteProfile(userId: String) {
            calls += "profile"
        }

        override fun deleteAll(userId: String) {
            calls += "all"
        }
    }

    @Test
    fun aLinkedAccountWithNoIdInThePayloadStillHasItsTokenItemDeletedFirst() {
        val calls = mutableListOf<String>()
        val deleteAccount = DeleteAccount(recording(calls), null, { calls += "token $it" }, { "001.linked" }) { calls += "account" }

        deleteAccount(AccountDeletion("sub-1", "Google_1"))

        assertEquals(listOf("token 001.linked", "profile", "all", "account"), calls)
    }

    @Test
    fun aFailedIdentityReadThrowsAndDeletesNeitherTheDataNorTheAccount() {
        val calls = mutableListOf<String>()
        val deleteAccount = DeleteAccount(recording(calls), null, { calls += "token $it" }, { error("throttled") }) { calls += "account" }

        kotlin.test.assertFailsWith<IllegalStateException> { deleteAccount(AccountDeletion("sub-1", "Google_1")) }

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aFailedTokenDeleteThrowsAndDeletesNeitherTheDataNorTheAccount() {
        val calls = mutableListOf<String>()
        val deleteAccount = DeleteAccount(recording(calls), null, { error("unavailable") }, { null }) { calls += "account" }

        kotlin.test.assertFailsWith<IllegalStateException> { deleteAccount(AccountDeletion("sub-1", "u", "001.abc")) }

        assertEquals(emptyList<String>(), calls)
    }

    @Test
    fun aRepeatedRunAfterTheAccountIsGoneDoesNotFail() {
        val calls = mutableListOf<String>()
        // The handler's lookup answers null for an account that is gone.
        val deleteAccount = DeleteAccount(recording(calls), null, { calls += "token $it" }, { null }) { calls += "account" }

        deleteAccount(AccountDeletion("sub-1", "Google_1"))

        assertEquals(listOf("profile", "all", "account"), calls)
    }
}
