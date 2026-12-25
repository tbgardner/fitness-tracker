package io.github.tbgardner.fitness.backend.testprovider

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** An in-memory AP-7: a set of sort keys per partition. */
class FakeUsageStore : UsageStore {
    val items = mutableMapOf<String, MutableSet<String>>()

    override fun sortKeys(month: String): List<String> = items[month].orEmpty().toList()

    override fun putIfAbsent(month: String, sortKey: String) {
        items.getOrPut(month) { mutableSetOf() }.add(sortKey)
    }

    override fun put(month: String, sortKey: String) = putIfAbsent(month, sortKey)
}

// PLAN-004/TASK-4 DoD: unit tests of the cap (ARCH-004 D-8, AP-7, §11.2).
class MonthlyUsageTest {
    private val now = Instant.parse("2026-12-10T10:00:00Z")
    private val store = FakeUsageStore()
    private val usage = MonthlyUsage(store)

    private fun signInNewUsers(count: Int, from: Int = 1) = (from until from + count).map { usage.admit("TestGoogle_user$it", now) }

    @Test
    fun the46thBilledUserIsRefused() {
        val first45 = signInNewUsers(45)
        assertTrue(first45.all { it == Admission.Allowed(counted = true) })

        assertEquals(Admission.Refused(45), usage.admit("TestGoogle_user46", now))
        assertEquals(45, usage.count(now))
    }

    @Test
    fun aRepeatedSignInOfOneAccountIdInAMonthCountsOnce() {
        assertEquals(Admission.Allowed(counted = true), usage.admit("TestApple_fixed", now))
        assertEquals(Admission.Allowed(counted = false), usage.admit("TestApple_fixed", now.plusSeconds(3600)))
        assertEquals(Admission.Allowed(counted = false), usage.admit("TestApple_fixed", Instant.parse("2026-12-31T23:59:59Z")))
        assertEquals(1, usage.count(now))
    }

    @Test
    fun aKnownUserStillSignsInWhenTheCountIsAtTheCap() {
        signInNewUsers(45)
        assertEquals(Admission.Allowed(counted = false), usage.admit("TestGoogle_user7", now))
    }

    @Test
    fun aDeletionAddsOne() {
        signInNewUsers(44)
        usage.recordDeletion("TestGoogle_user1", "11111111-0000-4000-8000-000000000001", now)
        assertEquals(45, usage.count(now))

        // 44 sign-ins and one deletion leave no room for a new user: the user made after the deletion is a new billed user.
        assertEquals(Admission.Refused(45), usage.admit("TestGoogle_user45", now))
    }

    @Test
    fun aDeletedUserSigningInAgainIsNotCountedTwiceByTheSeenItem() {
        usage.admit("TestGoogle_again", now)
        usage.recordDeletion("TestGoogle_again", "sub-1", now)
        usage.admit("TestGoogle_again", now)
        // Cognito bills the first user, and the new one made by the second sign-in: the seen item and one deletion.
        assertEquals(2, usage.count(now))
    }

    @Test
    fun theCountStartsAgainInTheNextMonthInUtc() {
        signInNewUsers(45)
        assertEquals(Admission.Refused(45), usage.admit("TestGoogle_new", Instant.parse("2026-12-31T23:59:59Z")))
        assertEquals(Admission.Allowed(counted = true), usage.admit("TestGoogle_new", Instant.parse("2027-01-01T00:00:00Z")))
    }

    @Test
    fun itemsFollowAp7() {
        usage.admit("TestApple_abc", now)
        usage.recordDeletion("TestApple_abc", "sub-9", now)
        assertEquals(setOf("SEEN#TestApple_abc", "DELETED#TestApple_abc#sub-9"), store.items.getValue("2026-12"))
        assertEquals(setOf("2026-12"), store.items.keys)
        assertTrue(USAGE_PARTITION_PREFIX + "2026-12" == "TESTPROVIDER#2026-12")
    }

    @Test
    fun aStoreThatFailsStopsTheSignIn() {
        val broken = MonthlyUsage(object : UsageStore {
            override fun sortKeys(month: String): List<String> = error("table unreachable")

            override fun putIfAbsent(month: String, sortKey: String) = error("unused")

            override fun put(month: String, sortKey: String) = error("unused")
        })
        assertFailsWith<IllegalStateException> { broken.admit("TestApple_x", now) }
    }
}
