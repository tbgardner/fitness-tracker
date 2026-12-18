package io.github.tbgardner.fitness.acceptance.e2e.browser

import io.github.tbgardner.fitness.acceptance.e2e.support.requireSignUpRoom
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.coroutines.runBlocking
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

/** A test user (TST-001 test_data): the case's email made unique per run by a tag, removed after the test. Codes are never printed. */
class TestAccount(base: String, val password: String, private val helper: AcceptanceHelper = AcceptanceHelper()) : AutoCloseable {
    val email: String = base.substringBefore('@') + "+" + Random.nextLong(Long.MAX_VALUE).toString(36) + "@" + base.substringAfter('@')

    init {
        // FLC-047: a brand-new user, so the test is skipped at the monthly sign-up cap.
        runBlocking { requireSignUpRoom(helper) }
    }

    fun newestCode(): StoredCode? = runBlocking { helper.newestCode(email, CodeKind.VERIFY) }

    /** Asserts the account's status in the dev user pool (AdminGetUser, through the helper). */
    fun assertStatus(expected: AccountStatus, message: String) {
        assertEquals(expected, runBlocking { helper.accountStatus(email) }, message)
    }

    /** The newest stored code once it is newer than [after] (null: any code), polling the dev code catcher. */
    fun awaitNewestCode(after: StoredCode?): StoredCode {
        repeat(60) {
            val code = newestCode()
            if (code != null && code != after) return code
            Thread.sleep(1_000)
        }
        fail("no new code was stored for the account")
    }

    override fun close() {
        runBlocking { helper.deleteUser(email) }
    }
}
