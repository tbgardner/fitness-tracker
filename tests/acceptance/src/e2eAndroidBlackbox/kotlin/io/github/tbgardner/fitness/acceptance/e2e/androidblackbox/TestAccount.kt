package io.github.tbgardner.fitness.acceptance.e2e.androidblackbox

import androidx.test.platform.app.InstrumentationRegistry
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.coroutines.runBlocking
import org.junit.AssumptionViolatedException
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

/** A test user (TST-001 test_data): the case's email made unique per run by a tag, removed after the test. Codes are never printed. */
class TestAccount(base: String, val password: String, private val helper: AcceptanceHelper = AcceptanceHelper()) : AutoCloseable {
    val email: String = base.substringBefore('@') + "+" + Random.nextLong(Long.MAX_VALUE).toString(36) + "@" + base.substringAfter('@')

    init {
        // FLC-047 (TST-001 test_data: Monthly cap): a brand-new user, so the test is skipped once the month's sign-ups in the dev
        // pool reached the cap (the instrumentation argument signUpCap, default 9000).
        val cap = InstrumentationRegistry.getArguments().getString("signUpCap")?.toIntOrNull() ?: HelperProtocol.DEFAULT_SIGN_UP_CAP
        val count = runBlocking { helper.signUpsThisMonth() }
        if (count >= cap) {
            val next = java.time.YearMonth.now(java.time.ZoneOffset.UTC).plusMonths(1).atDay(1)
            throw AssumptionViolatedException("monthly test sign-up cap reached ($count/$cap): no new test users until $next")
        }
    }

    fun assertStatus(expected: AccountStatus, message: String) {
        assertEquals(expected, runBlocking { helper.accountStatus(email) }, message)
    }

    /** The newest stored code once it is newer than [after] (null: any code), polling the dev code catcher. */
    fun awaitNewestCode(after: StoredCode?): StoredCode {
        repeat(60) {
            val code = runBlocking { helper.newestCode(email, CodeKind.VERIFY) }
            if (code != null && code != after) return code
            Thread.sleep(1_000)
        }
        fail("no new code was stored for the account")
    }

    override fun close() {
        runBlocking { helper.deleteUser(email) }
    }
}
