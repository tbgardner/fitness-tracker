package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.util.Collections
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/** The password the sign-up cases use (TST-001 cases). */
const val CASE_PASSWORD = "Lift2026"

/**
 * The privacy-notice version the test users accept at sign-up (TST-001 test_data: "the current privacy-notice version"). No
 * artifact or code defines the current version yet; Q-TASK-13-1 (decided by the agent, to confirm): this test constant, the value
 * the shared unit tests and the code catcher test already use. No case asserts it; replace it if COMP-1 later defines one.
 */
const val PRIVACY_NOTICE_VERSION = "2026-11-01"

/** "A code that was not sent", as in the Spec (TST-001 test_data). */
const val CODE_NOT_SENT = "000000"

/** The safety bound of the too-many-attempts series: a bound of the test, not a product limit (TST-001 test_data). */
const val MAX_ATTEMPTS = 100

/**
 * One instance of the app: a COMP-1 Cognito client built with the dev pool's configuration and an in-memory token storage
 * (DES-001 §3.1 "Construction", TST-001 levels: integration).
 */
class App(val storage: InMemoryTokenStorage = InMemoryTokenStorage()) {
    val client: CognitoClient = CognitoClient(DevPool.cognitoConfig, storage)

    /**
     * "An app restart" (TST-001 levels: integration): a new client instance that never ran signUp. It keeps the token storage,
     * which outlives a restart on a device.
     */
    fun restart(): App = App(storage)
}

/** A pending account created with the public sign-up call only (TST-001 test_data). */
class PendingAccount(val email: String, val password: String, val app: App, val signUpCode: StoredCode)

/** A verified account: signed up, then confirmed with the newest stored code (TST-001 test_data). */
class VerifiedAccount(val email: String, val codeThatVerifiedIt: String)

/** The account of an example row (TST-001 cases): pending, verified or none. */
enum class Account(private val label: String) {
    PENDING("pending"),
    VERIFIED("verified"),
    NONE("none"),
    ;

    override fun toString(): String = label
}

/**
 * The state of a row's email after its Given: its email, its status, the newest code stored for it before the action, and the code
 * that verified it (null for a fixed account, which an earlier run verified).
 */
class RowAccount(val email: String, val status: AccountStatus, val newestCode: StoredCode?, val verifiedWith: String?)

/**
 * The users and data of one test (TST-001 test_data). A test whose account stays as it is uses its fixed ones ([fixedPendingAccount],
 * [fixedVerifiedAccount]), which are kept. A test that changes its account (verifies it, deletes it) or needs the code that verified
 * it makes brand-new users from tagged emails; each is removed with the Cognito admin delete when the test ends. Every test has
 * accounts of its own, so tests can run in any order and in parallel.
 *
 * [testKey] names the test for its fixed accounts (see [FixedAccounts.callerKey]).
 */
class SignUpFixture(private val testKey: String) : AutoCloseable {
    private val emails = Collections.synchronizedList(mutableListOf<String>())

    /**
     * The case's [caseEmail], made unique for this test (TST-001 test_data: user@example.com becomes user+<run id>@example.com),
     * and registered for removal.
     */
    fun email(caseEmail: String): String {
        // FLC-047: a fresh email is for a brand-new user, so the test is skipped at the monthly cap.
        SignUpCap.requireRoom()
        return taggedEmail(caseEmail)
    }

    private fun taggedEmail(caseEmail: String): String {
        val (local, domain) = caseEmail.split("@").also { require(it.size == 2 && it[1] == "example.com") }
        return "$local+$RUN_ID-${tag()}@$domain".lowercase().also { emails += it }
    }

    /** A fresh tagged email that no test signs up, checked with the admin get-user call to have no account. */
    fun unknownEmail(caseEmail: String): String = taggedEmail(caseEmail).also {
        assertEquals(AccountStatus.NONE, UserPoolAdmin.status(it), "given: the unknown email has no account")
    }

    /**
     * The test's fixed pending account for [caseEmail], for a test that leaves it pending (TST-001 test_data): signed up in an earlier
     * run, or now when it has none. [label] tells two accounts of one test and email apart, such as [FixedAccounts.timeBlock].
     */
    suspend fun fixedPendingAccount(caseEmail: String, password: String = CASE_PASSWORD, label: String = ""): PendingAccount =
        // "pending" is part of the key: a verified fixed account of the same test and email must not share the address
        FixedAccounts.preparePending(FixedAccounts.email(caseEmail, "$testKey|pending|$label"), password)

    /** The test's fixed verified account for [caseEmail], with no failed logins; returns its email. [label] as for a pending one. */
    suspend fun fixedVerifiedAccount(caseEmail: String, password: String = CASE_PASSWORD, label: String = ""): String =
        FixedAccounts.email(caseEmail, "$testKey|verified|$label").also { FixedAccounts.prepare(it, password) }

    /** A brand-new pending account for [caseEmail], signed up on [app], whose sign-up code has been stored. */
    suspend fun pendingAccount(caseEmail: String, password: String = CASE_PASSWORD, app: App = App()): PendingAccount {
        val email = email(caseEmail)
        assertEquals(
            AuthResult.Success(AuthSuccess.PendingVerification),
            app.client.signUp(email, password, PRIVACY_NOTICE_VERSION),
            "given: sign-up of the pending account",
        )
        val code = CodeCatcher.awaitNewVerifyCode(email, previous = null, what = "given: the sign-up code")
        assertEquals(AccountStatus.PENDING, UserPoolAdmin.status(email), "given: the account is pending")
        return PendingAccount(email, password, app, code)
    }

    /** A brand-new verified account for [caseEmail]: public sign-up, then confirmSignUp with the newest stored code. */
    suspend fun verifiedAccount(caseEmail: String, password: String = CASE_PASSWORD): VerifiedAccount {
        val pending = pendingAccount(caseEmail, password)
        val code = CodeCatcher.newestVerifyCode(pending.email) ?: fail("given: no sign-up code stored")
        assertEquals(
            AuthResult.Success(AuthSuccess.Verified),
            pending.app.restart().client.confirmSignUp(pending.email, code.code),
            "given: confirmation of the verified account",
        )
        assertEquals(AccountStatus.VERIFIED, UserPoolAdmin.status(pending.email), "given: the account is verified")
        return VerifiedAccount(pending.email, code.code)
    }

    /** The account of an example row for [caseEmail]: the test's fixed one, which the test must leave as it is. */
    suspend fun rowAccount(caseEmail: String, account: Account, label: String = ""): RowAccount = when (account) {
        Account.PENDING -> fixedPendingAccount(caseEmail, label = label).let {
            RowAccount(it.email, AccountStatus.PENDING, it.signUpCode, null)
        }
        Account.VERIFIED -> fixedVerifiedAccount(caseEmail, label = label).let {
            RowAccount(it, AccountStatus.VERIFIED, CodeCatcher.newestVerifyCode(it), null)
        }
        Account.NONE -> RowAccount(unknownEmail(caseEmail), AccountStatus.NONE, null, null)
    }

    /** A brand-new verified account for a row that a fixed one can't serve: it needs the code that verified it, or a reset code. */
    suspend fun newVerifiedRowAccount(caseEmail: String): RowAccount = verifiedAccount(caseEmail).let {
        RowAccount(it.email, AccountStatus.VERIFIED, CodeCatcher.newestVerifyCode(it.email), it.codeThatVerifiedIt)
    }

    /** Removes every brand-new user of this test with the Cognito admin delete (TST-001 test_data: Removal). */
    override fun close() {
        val failures = mutableListOf<Exception>()
        synchronized(emails) { emails.toList() }.forEach {
            try {
                UserPoolAdmin.delete(it)
            } catch (e: Exception) {
                failures += e
            }
        }
        if (failures.isNotEmpty()) {
            throw IllegalStateException("removal of ${failures.size} test user(s) failed").apply { failures.forEach(::addSuppressed) }
        }
    }

    companion object {
        /** The run's id: the pipeline run where there is one, so a run's leftovers can be found; then a random tag per email. */
        private val RUN_ID: String = System.getenv("GITHUB_RUN_ID")?.let { "r$it" } ?: "local"

        private fun tag(): String = Random.nextLong(0, 36L * 36 * 36 * 36 * 36 * 36).toString(36).padStart(6, '0')
    }
}

/** Runs an integration test with its own [SignUpFixture], which removes the test's brand-new users at the end. */
fun signUpTest(block: suspend SignUpFixture.() -> Unit) {
    // Read here, on the test's own thread and outside any coroutine
    val testKey = FixedAccounts.callerKey()
    runBlocking { withTimeout(10.minutes) { SignUpFixture(testKey).use { it.block() } } }
}

/** A 6-digit code other than the newest stored one: a wrong code in a series of attempts (TST-001 test_data). */
fun wrongCode(newest: StoredCode?): String {
    while (true) {
        val code = Random.nextInt(0, 1_000_000).toString().padStart(6, '0')
        if (code != newest?.code) return code
    }
}

/** Fails unless "a code that was not sent" (000000) really was not sent to the account: the newest stored code differs. */
fun requireNotSent(code: String, newest: StoredCode?) {
    if (newest?.code == code) fail("given: the code that was not sent equals the stored code; run the test again")
}

/**
 * Repeats [attempt] without pause until the client returns TooManyAttempts (TST-001 test_data: Too many attempts). Fails after
 * [MAX_ATTEMPTS] attempts.
 */
suspend fun repeatUntilTooManyAttempts(what: String, attempt: suspend () -> AuthResult<*>) {
    repeat(MAX_ATTEMPTS) {
        if (attempt() == AuthResult.Failure(AuthError.TooManyAttempts)) return
    }
    fail("given: $what did not reach TooManyAttempts within $MAX_ATTEMPTS attempts (the test's safety bound)")
}
