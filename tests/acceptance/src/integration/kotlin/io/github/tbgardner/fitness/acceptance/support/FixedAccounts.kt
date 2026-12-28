package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import software.amazon.awssdk.services.dynamodb.model.DeleteRequest
import software.amazon.awssdk.services.dynamodb.model.WriteRequest
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration.Companion.hours
import kotlin.time.toJavaDuration

/**
 * Fixed test accounts (TST-001 test_data, FLC-046). A test that leaves its account as it is (a verified user with no data, or an
 * account that stays pending, also when the test locks it out) reuses an account of its own instead of signing up a new one: Cognito
 * counts a user once a month, however many runs use it. TST-001, now history, still gave pending and locked-out accounts a new user.
 * The account's email is the case's email with a stable tag, `user+fixed-<slot>-<test key>@example.com`; the slot keeps runs that may
 * overlap apart, the test key (a hash of the test's class and method, and the case's email) keeps tests apart. Before each use a
 * verified account is made verified with the case's password and its data is removed, except its profile, so the test starts as a new
 * user would; a pending account gets a code that has not expired.
 */
object FixedAccounts {
    /** The run slot: acceptance.accountSlot, or the level's name. */
    val slot: String = DevStack.ACCOUNT_SLOT.ifEmpty { "integration" }

    private val created = AtomicInteger()
    private val reused = AtomicInteger()

    init {
        // One line per run (FLC-046): counts only, never an email (CI logs are public).
        Runtime.getRuntime().addShutdownHook(
            Thread { println("fixed test accounts ($slot): ${created.get()} signed up, ${reused.get()} reused") },
        )
    }

    /** The fixed account's email for [caseEmail] in the test that [testKey] names. */
    fun email(caseEmail: String, testKey: String): String {
        val (local, domain) = caseEmail.split("@").also { require(it.size == 2 && it[1] == "example.com") }
        return "$local+fixed-$slot-${hash("$testKey|$caseEmail")}@$domain".lowercase()
    }

    /**
     * A part of the test key for a test whose own request Cognito must still accept: the two-hour block of the day (UTC), so such a
     * test has 12 accounts and each serves only a few runs a day. Cognito accepts 5 new-code requests and 15 wrong codes of an account
     * and then refuses more for over 50 minutes (measured on dev, 2026-12-28).
     */
    fun timeBlock(): String = "block ${LocalTime.now(ZoneOffset.UTC).hour / 2}"

    /**
     * The calling test: the first frame of a test method (named `tc_…`) outside this support package, or else the first frame
     * outside it. Read on the test's own thread, before any switch of dispatcher.
     */
    fun callerKey(): String {
        val frames = Throwable().stackTrace.filter {
            it.className.startsWith(TEST_PACKAGE) && !it.className.startsWith(SUPPORT_PACKAGE)
        }
        val frame = frames.firstOrNull { it.methodName.startsWith("tc_") } ?: frames.firstOrNull()
            ?: fail("fixed account: no calling test on the stack")
        return "${frame.className.substringBefore('$')}.${frame.methodName}"
    }

    /**
     * Makes [email] a verified account that signs in with [password] and has no data but its profile (TST-001 test_data). Signs it
     * up only when it has no account, or after removing one that is pending, in another state, or doesn't sign in.
     */
    suspend fun prepare(email: String, password: String) {
        val verified = UserPoolAdmin.status(email) == AccountStatus.VERIFIED &&
            CognitoClient(DevPool.cognitoConfig, InMemoryTokenStorage()).signIn(email, password) is AuthResult.Success
        if (verified) {
            reused.incrementAndGet()
        } else {
            // FLC-047: signing it up makes a new user, so the test is skipped at the monthly cap.
            SignUpCap.requireRoom()
            UserPoolAdmin.delete(email)
            signUpAndConfirm(email, password)
            created.incrementAndGet()
        }
        resetData(email)
    }

    /**
     * Makes [email] a pending account, signed up with [password], whose newest code has not expired, and returns it. Its code is the
     * newest stored one while that is younger than [CODE_REUSE_LIMIT]; otherwise a new one is asked for (Cognito allows 5 requests in
     * a row, so a run asks only when it has to). Signs the account up only when it has none, or after removing one that is in another
     * state or gets no new code.
     */
    suspend fun preparePending(email: String, password: String): PendingAccount {
        val app = App()
        val code = if (UserPoolAdmin.status(email) == AccountStatus.PENDING) usableCode(app, email) else null
        if (code != null) {
            reused.incrementAndGet()
            return PendingAccount(email, password, app, code)
        }
        // FLC-047: signing it up makes a new user, so the test is skipped at the monthly cap.
        SignUpCap.requireRoom()
        UserPoolAdmin.delete(email)
        val signUpCode = signUp(app, email, password)
        assertEquals(AccountStatus.PENDING, UserPoolAdmin.status(email), "given: the fixed account is pending")
        created.incrementAndGet()
        return PendingAccount(email, password, app, signUpCode)
    }

    /** The pending account's newest code when it is young enough, else a new one; null when Cognito refuses to send one. */
    private suspend fun usableCode(app: App, email: String): StoredCode? {
        val newest = CodeCatcher.newestVerifyCode(email)
        if (newest != null && Instant.parse(newest.storedAt).isAfter(Instant.now() - CODE_REUSE_LIMIT.toJavaDuration())) return newest
        if (app.client.resendCode(email) != AuthResult.Success(AuthSuccess.CodeSent)) return null
        return CodeCatcher.awaitNewVerifyCode(email, newest, "given: a new code for the fixed pending account")
    }

    /** Signs [email] up on [app] and returns its sign-up code. A code of an account removed before may still be stored. */
    private suspend fun signUp(app: App, email: String, password: String): StoredCode {
        val previous = CodeCatcher.newestVerifyCode(email)
        assertEquals(
            AuthResult.Success(AuthSuccess.PendingVerification),
            app.client.signUp(email, password, PRIVACY_NOTICE_VERSION),
            "given: sign-up of the fixed account",
        )
        return CodeCatcher.awaitNewVerifyCode(email, previous, "given: the fixed account's sign-up code")
    }

    private suspend fun signUpAndConfirm(email: String, password: String) {
        val app = App()
        val code = signUp(app, email, password)
        assertEquals(
            AuthResult.Success(AuthSuccess.Verified),
            app.restart().client.confirmSignUp(email, code.code),
            "given: confirmation of the fixed account",
        )
        assertEquals(AccountStatus.VERIFIED, UserPoolAdmin.status(email), "given: the fixed account is verified")
    }

    /**
     * Removes the account's data from the dev data table (DES-001 §5.2, through the test role): every item of the partition
     * `USER#<sub>` but the profile, 25 per batch, retrying unprocessed items.
     */
    private fun resetData(email: String) {
        val sub =
            try {
                DevPool.cognito.adminGetUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(email) }
                    .userAttributes().firstOrNull { it.name() == "sub" }?.value()
            } catch (_: UserNotFoundException) {
                null
            } ?: fail("given: the fixed account has no sub")
        clearData(sub)
    }

    /** Removes every item of the partition `USER#<sub>` but the profile (the data of the account, for password and provider accounts). */
    internal fun clearData(sub: String) {
        val keys = mutableListOf<Map<String, AttributeValue>>()
        var start: Map<String, AttributeValue>? = null
        do {
            val page =
                DevPool.dynamoDb.query {
                    it.tableName(DevStack.DATA_TABLE_NAME)
                        .keyConditionExpression("PK = :pk")
                        .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS("USER#$sub")))
                        .projectionExpression("PK, SK")
                        .consistentRead(true)
                        .exclusiveStartKey(start)
                }
            page.items().filter {
                it["SK"]?.s() != "PROFILE"
            }.forEach { keys += mapOf("PK" to it.getValue("PK"), "SK" to it.getValue("SK")) }
            start = page.lastEvaluatedKey().takeIf { page.hasLastEvaluatedKey() && it.isNotEmpty() }
        } while (start != null)
        keys.chunked(25).forEach { batch ->
            var pending = batch.map { WriteRequest.builder().deleteRequest(DeleteRequest.builder().key(it).build()).build() }
            var attempt = 0
            while (pending.isNotEmpty()) {
                if (attempt++ >= 8) fail("given: the fixed account's data could not be removed")
                if (attempt > 1) Thread.sleep(100L shl minOf(attempt, 6))
                pending = DevPool.dynamoDb.batchWriteItem { it.requestItems(mapOf(DevStack.DATA_TABLE_NAME to pending)) }
                    .unprocessedItems()[DevStack.DATA_TABLE_NAME].orEmpty()
            }
        }
    }

    private fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(12)

    /** A pending account's code is used again up to this age: Cognito's sign-up codes expire after 24 hours. */
    private val CODE_REUSE_LIMIT = 20.hours

    private const val TEST_PACKAGE = "io.github.tbgardner.fitness.acceptance."
    private const val SUPPORT_PACKAGE = "io.github.tbgardner.fitness.acceptance.support."
}
