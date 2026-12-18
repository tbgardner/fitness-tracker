package io.github.tbgardner.fitness.acceptance.e2e.android

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper
import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.SignUpCapReachedException
import io.github.tbgardner.fitness.acceptance.helper.StoredCode
import kotlinx.coroutines.runBlocking
import org.junit.AssumptionViolatedException
import java.security.MessageDigest
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * A test user (TST-001 test_data). By default a brand-new one: the case's email made unique per run by a tag, removed after the
 * test. Made with [fixed], the test's fixed account (FLC-046): the same email in every run, made verified and emptied of data
 * before the test, never removed. Codes are never printed.
 */
class TestAccount private constructor(
    val email: String,
    val password: String,
    private val helper: AcceptanceHelper,
    private val isFixed: Boolean,
) : AutoCloseable {
    constructor(base: String, password: String, helper: AcceptanceHelper = AcceptanceHelper()) :
        this(
            base.substringBefore('@') + "+" + Random.nextLong(Long.MAX_VALUE).toString(36) + "@" + base.substringAfter('@'),
            password,
            helper,
            false,
        ) {
        // FLC-047: a brand-new user, so the test is skipped at the monthly sign-up cap.
        requireSignUpRoom(helper)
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
        if (!isFixed) runBlocking { helper.deleteUser(email) }
    }

    companion object {
        /** The run slot of the fixed accounts: the instrumentation argument accountSlot, or "android". */
        private val slot: String by lazy {
            InstrumentationRegistry.getArguments().getString("accountSlot")?.takeIf { it.matches(Regex("[a-z0-9-]{1,24}")) } ?: "android"
        }

        /**
         * The fixed account of the test that [testKey] names (its class and method) for [base], prepared through the helper:
         * verified, signing in with [password], with no data (TST-001 test_data, FLC-046). The test logs in instead of signing up.
         */
        fun fixed(base: String, password: String, testKey: String, helper: AcceptanceHelper = AcceptanceHelper()): TestAccount {
            val (local, domain) = base.split("@").also { require(it.size == 2 && it[1] == "example.com") }
            val digest = MessageDigest.getInstance("SHA-256").digest("$testKey|$base".toByteArray()).joinToString("") { "%02x".format(it) }
            val email = "$local+fixed-$slot-${digest.take(12)}@$domain".lowercase()
            val created =
                try {
                    runBlocking { helper.prepareFixedAccount(email, password) }
                } catch (e: SignUpCapReachedException) {
                    // FLC-047: the account would have had to be signed up past the monthly cap.
                    throw AssumptionViolatedException(e.message)
                }
            // Counts only, never an email (CI logs are public).
            Log.i("FixedAccounts", "fixed test account ($slot) ${if (created) "signed up" else "reused"}")
            return TestAccount(email, password, helper, true)
        }
    }
}

/**
 * FLC-047 (TST-001 test_data: Monthly cap): skips the calling test when the month's sign-ups in the dev pool have reached the cap
 * (the instrumentation argument signUpCap, default 9000), before it signs up a brand-new user.
 */
internal fun requireSignUpRoom(helper: AcceptanceHelper) {
    val cap = InstrumentationRegistry.getArguments().getString("signUpCap")?.toIntOrNull() ?: HelperProtocol.DEFAULT_SIGN_UP_CAP
    val count = runBlocking { helper.signUpsThisMonth() }
    if (count >= cap) {
        val next = java.time.YearMonth.now(java.time.ZoneOffset.UTC).plusMonths(1).atDay(1)
        throw AssumptionViolatedException("monthly test sign-up cap reached ($count/$cap): no new test users until $next")
    }
}
