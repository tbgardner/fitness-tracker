package io.github.tbgardner.fitness.acceptance.helper

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProviderAccountsTest {
    @Test
    fun `a fixed account has no run slot in its id and email`() {
        val account = ProviderAccounts.joinedGoogle
        assertEquals("joined+fixed-joined-google@example.com", account.email())
        assertEquals("joined.fixed-joined-google", account.accountId())
    }

    @Test
    fun `the notice-step accounts have the user names Cognito makes`() {
        assertEquals(
            listOf("TestGoogle_new.provider1.fixed-new-provider1", "TestApple_new.apple.fixed-new-apple"),
            ProviderAccounts.noticeStep.map { it.userName },
        )
    }

    @Test
    fun `the user-data reset is for the notice-step, the returning and the hidden Apple accounts`() {
        assertEquals(
            listOf(
                "TestGoogle_new.provider1.fixed-new-provider1",
                "TestApple_new.apple.fixed-new-apple",
                "TestGoogle_returning.google.fixed-returning-google",
                "TestApple_returning.apple.fixed-returning-apple",
                "TestApple_hidden.apple.fixed-hidden-apple",
            ),
            ProviderAccounts.userDataReset.map { it.userName },
        )
    }

    @Test
    fun `the hidden Apple address is on example com and new-user ids carry no fixed tag`() {
        assertEquals("hidden.apple.fixed-hidden-apple@privaterelay.example.com", ProviderAccounts.hiddenApple.shownEmail())
        assertEquals("newuser-victim", ProviderAccounts.newUsers.first().accountId())
        assertEquals(10, ProviderAccounts.fixed.size)
        assertTrue(ProviderAccounts.fixed.all { it.email().endsWith("@example.com") })
    }
}
