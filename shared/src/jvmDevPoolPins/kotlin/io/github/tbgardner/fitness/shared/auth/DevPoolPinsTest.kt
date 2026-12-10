package io.github.tbgardner.fitness.shared.auth

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import software.amazon.awssdk.regions.Region
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import software.amazon.awssdk.services.dynamodb.DynamoDbClient
import software.amazon.awssdk.services.dynamodb.model.AttributeValue
import java.io.File
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/*
 * What DES-001 §13 leaves open, pinned against the dev user pool (PLAN-001/TASK-27): Cognito's own answers, before the client's
 * mapping. Run by hand with `./gradlew :shared:devPoolPins`, never in a pull request (DES-001 §10): it needs the dev pool's ids
 * and AWS credentials that may query the dev code table and delete dev users. The observed answers are written to
 * build/reports/dev-pool-pins/, without emails, codes or passwords.
 */

private const val PASSWORD = "Lift2026"
private const val WRONG_PASSWORD = "Wrong001"
private const val NEW_PASSWORD = "Squat2027"
private const val CODE_TABLE = "fitness-test-codes-dev"

/** The safety bound of a series of attempts (TST-001 test_data). */
private const val MAX_ATTEMPTS = 100
private const val MIN_FAILED_LOGINS = 6

private enum class Kind { PENDING, VERIFIED, UNKNOWN }

private enum class Call(val operation: CognitoOperation, val action: String) {
    RESEND(CognitoOperation.ResendCode, "ResendConfirmationCode"),
    CONFIRM(CognitoOperation.ConfirmSignUp, "ConfirmSignUp"),
    SIGN_IN(CognitoOperation.SignIn, "SignIn"),
    FORGOT(CognitoOperation.StartPasswordReset, "ForgotPassword"),
    CONFIRM_FORGOT(CognitoOperation.ConfirmPasswordReset, "ConfirmForgotPassword"),
}

/** Cognito's raw answer: "ok", or the exception and its message. [mapped] is what the client makes of it. */
private class Observed(val text: String, val code: String?, val mapped: String)

class DevPoolPinsTest {
    private val userPoolId = required("fitness.userPoolId")
    private val config = CognitoConfig(userPoolId.substringBefore('_'), userPoolId, required("fitness.appClientId"))
    private val api = CognitoApi(config.region, engine = null)
    private val admin = CognitoIdentityProviderClient.builder().region(Region.of(config.region)).build()
    private val codes = DynamoDbClient.builder().region(Region.of(config.region)).build()
    private val emails = mutableListOf<String>()
    private val report = mutableListOf<String>()

    private fun required(name: String): String =
        System.getProperty(name)?.takeIf { it.isNotEmpty() } ?: error("set -P$name=<the dev stack's value>")

    @AfterTest
    fun removeUsers() {
        emails.forEach { email ->
            try {
                admin.adminDeleteUser { it.userPoolId(userPoolId).username(email) }
            } catch (_: UserNotFoundException) {
                // Never signed up.
            }
        }
    }

    private fun write(name: String) {
        val file = File(System.getProperty("fitness.reportDir"), "$name.txt")
        file.parentFile.mkdirs()
        file.writeText(report.joinToString("\n", postfix = "\n"))
    }

    private fun request(fields: JsonObjectBuilder.() -> Unit): JsonObject = buildJsonObject {
        put("ClientId", config.appClientId)
        fields()
    }

    private fun newestCode(email: String, kind: String): Pair<String, String>? = codes.query {
        it.tableName(CODE_TABLE)
            .keyConditionExpression("PK = :pk AND begins_with(SK, :kind)")
            .expressionAttributeValues(mapOf(":pk" to AttributeValue.fromS(email), ":kind" to AttributeValue.fromS(kind)))
            .scanIndexForward(false)
            .consistentRead(true)
            .limit(1)
    }.items().firstOrNull()?.let { it.getValue("SK").s() to it.getValue("code").s() }

    private suspend fun awaitCode(email: String, previous: Pair<String, String>?): Pair<String, String> {
        repeat(60) {
            val newest = newestCode(email, "VERIFY#")
            if (newest != null && newest.first != previous?.first) return newest
            delay(1.seconds)
        }
        fail("no new code was stored")
    }

    private suspend fun account(kind: Kind): String {
        val email = "pins+${UUID.randomUUID().toString().take(8)}@example.com"
        emails += email
        if (kind == Kind.UNKNOWN) return email
        api.call(
            "SignUp",
            request {
                put("Username", email)
                put("Password", PASSWORD)
                putJsonArray("UserAttributes") {
                    addJsonObject {
                        put("Name", "email")
                        put("Value", email)
                    }
                }
            },
        )
        val code = awaitCode(email, previous = null)
        if (kind == Kind.VERIFIED) assertEquals(null, observe(Call.CONFIRM, email, code = code.second).code)
        return email
    }

    /** A code that is not any stored one. */
    private fun wrongCode(email: String): String {
        val stored = listOfNotNull(newestCode(email, "VERIFY#")?.second, newestCode(email, "RESET#")?.second)
        return (0..stored.size).map { "00000$it" }.first { it !in stored }
    }

    private suspend fun observe(call: Call, email: String, password: String = WRONG_PASSWORD, code: String? = null): Observed = try {
        when (call) {
            Call.SIGN_IN -> api.srpSignIn(config, email, password, Clock.System)
            else ->
                api.call(
                    call.action,
                    request {
                        put("Username", email)
                        if (call == Call.CONFIRM || call == Call.CONFIRM_FORGOT) put("ConfirmationCode", code ?: wrongCode(email))
                        if (call == Call.CONFIRM_FORGOT) put("Password", NEW_PASSWORD)
                    },
                )
        }
        Observed("ok", null, "success")
    } catch (e: CognitoException) {
        val mapped =
            if (meansCodeSent(call.operation, e.code)) "success" else authErrorOf(call.operation, e.code, e.serviceMessage).name
        Observed("${e.code}: ${e.serviceMessage.replace(email, "<email>")}", e.code, mapped)
    }

    private fun assertSameForEveryEmail(call: Call, what: String, observed: Map<Kind, Observed>) {
        assertEquals(1, observed.values.map { it.mapped }.distinct().size, "$what differs between emails (DES-001 Q-9)")
        // ConfirmSignUp answers ExpiredCodeException for a verified and an unknown email; the client maps it to InvalidCode
        // (DES-001 §3.1, FLC-014). Anywhere else it still needs an open question.
        if (call != Call.CONFIRM) {
            assertTrue(
                observed.filterKeys { it != Kind.PENDING }.values.none { it.code == "ExpiredCodeException" },
                "$what: ExpiredCodeException for a verified or unknown email needs an open question",
            )
        }
    }

    @Test
    fun olderCodeAfterANewOne() = runBlocking {
        val email = account(Kind.PENDING)
        val older = awaitCode(email, previous = null)
        assertEquals(null, observe(Call.RESEND, email).code)
        val newer = awaitCode(email, previous = older)
        val same = older.second == newer.second
        val answer = observe(Call.CONFIRM, email, code = older.second)
        report += "new code equals the older one: $same"
        report += "ConfirmSignUp with the older code after a new one: ${answer.text}"
        write("older-code")
    }

    @Test
    fun answersForAPendingAVerifiedAndAnUnknownEmail() = runBlocking {
        val accounts = Kind.entries.associateWith { account(it) }
        val failures = mutableListOf<String>()
        for (call in Call.entries) {
            val observed = accounts.mapValues { (_, email) -> observe(call, email) }
            observed.forEach { (kind, answer) -> report += "$call, $kind: ${answer.text}" }
            // TC-1.8.1, TC-1.9.1 and TC-2.2.1. confirmPasswordReset has no "same result" rule before the limit, and Cognito answers
            // a pending account there with ExpiredCodeException, others with CodeMismatchException (Q-TASK-27-4).
            if (call != Call.CONFIRM_FORGOT) {
                runCatching { assertSameForEveryEmail(call, "$call", observed) }.onFailure { failures += "$it" }
            }
        }
        report += "SIGN_IN with the right password, PENDING: ${observe(Call.SIGN_IN, accounts.getValue(Kind.PENDING), PASSWORD).text}"
        write("normal-answers")
        assertEquals(emptyList<String>(), failures)
    }

    @Test
    fun answersAtTheAttemptLimits() = runBlocking {
        val failures = mutableListOf<String>()
        for (call in Call.entries) {
            val observed =
                Kind.entries.associateWith { kind ->
                    val email = account(kind)
                    if (call == Call.CONFIRM_FORGOT) observe(Call.FORGOT, email)
                    var attempts = 0
                    var answer: Observed
                    do {
                        answer = observe(call, email)
                        attempts++
                        val reached = answer.mapped == "TooManyAttempts" && (call != Call.SIGN_IN || attempts >= MIN_FAILED_LOGINS)
                    } while (!reached && attempts < MAX_ATTEMPTS)
                    report += "$call, $kind, attempt $attempts: ${answer.text}"
                    answer
                }
            runCatching { assertSameForEveryEmail(call, "$call at the limit", observed) }.onFailure { failures += "$it" }
        }
        write("limits")
        assertEquals(emptyList<String>(), failures)
    }
}
