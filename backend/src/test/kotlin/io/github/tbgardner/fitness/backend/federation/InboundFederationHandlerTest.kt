package io.github.tbgardner.fitness.backend.federation

import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// PLAN-004/TASK-29: the inbound federation trigger (ARCH-004 D-6, AP-8, CP-004/BR-4).
class InboundFederationHandlerTest {
    private val token = "r-made-up-refresh-token"
    private val tokens = FakeTokens()

    private fun event(
        providerType: String,
        userName: String = "SignInWithApple_001.abc",
        idToken: String = """"idToken":{"sub":"001.abc"},""",
    ): String {
        val tokenResponse = """"tokenResponse":{"refresh_token":"$token"}"""
        val request = """"providerType":"$providerType",$idToken"attributes":{$tokenResponse,"email":"a@example.com"}"""
        val head = """"triggerSource":"InboundFederation_ExternalProvider","userName":"$userName""""
        return """{$head,"request":{$request},"response":{}}"""
    }

    private fun run(json: String, logged: StringBuilder = StringBuilder()): JsonObject {
        val out = ByteArrayOutputStream()
        InboundFederationHandler(tokens).handleRequest(json.byteInputStream(), out, FakeContext(logged))
        val answer = out.toString(Charsets.UTF_8)
        assertFalse(answer.contains(token), "the answer never holds the token")
        return Json.parseToJsonElement(answer) as JsonObject
    }

    private fun assertEmptyMapping(answer: JsonObject) =
        assertEquals("{}", ((answer["response"] as JsonObject)["userAttributesToMap"] as JsonObject).toString())

    @Test
    fun theTokenIsStoredForAppleUnderTheAppleUserIdAndNoAttributeIsMapped() {
        val logged = StringBuilder()
        assertEmptyMapping(run(event("SignInWithApple"), logged))
        assertEquals(listOf("001.abc" to token), tokens.puts)
        assertFalse(logged.contains(token))
        assertFalse(logged.contains("001.abc"))
    }

    @Test
    fun aLaterAppleSignInReplacesTheOlderToken() {
        run(event("SignInWithApple"))
        run(event("SignInWithApple").replace(token, "newer"))
        assertEquals(listOf("001.abc" to token, "001.abc" to "newer"), tokens.puts)
        assertEquals(setOf("001.abc"), tokens.current.keys)
        assertEquals("newer", tokens.current["001.abc"])
    }

    @Test
    fun theUserNameGivesTheIdWhenTheEventHasNoIdToken() {
        run(event("SignInWithApple", idToken = ""))
        assertEquals(listOf("001.abc" to token), tokens.puts)
    }

    @Test
    fun theUserNameIsMatchedIgnoringCase() {
        run(event("SignInWithApple", userName = "signinwithapple_001.abc", idToken = ""))
        assertEquals(listOf("001.abc" to token), tokens.puts)
    }

    @Test
    fun anotherProviderStoresNothingAndMapsNothing() {
        listOf("Google", "OIDC", "TestApple").forEach { assertEmptyMapping(run(event(it, userName = "${it}_1"))) }
        assertEquals(emptyList(), tokens.puts)
    }

    @Test
    fun aFailedStoreNeverBlocksTheSignInAndLogsOnlyTheClass() {
        tokens.failing = true
        val logged = StringBuilder()
        assertEmptyMapping(run(event("SignInWithApple"), logged))
        assertEquals("inbound-federation: error: IllegalStateException\n", logged.toString())
    }

    @Test
    fun anAppleEventWithoutATokenStoresNothing() {
        assertEmptyMapping(run(event("SignInWithApple").replace("\"refresh_token\"", "\"other\"")))
        assertEquals(emptyList(), tokens.puts)
    }

    @Test
    fun anEventItCannotReadIsAnsweredWithTheEmptyMapping() {
        assertEmptyMapping(run("""{"request":{"providerType":"SignInWithApple""""))
        assertTrue(tokens.puts.isEmpty())
    }

    private class FakeTokens : AppleTokens {
        val puts = mutableListOf<Pair<String, String>>()
        val current = mutableMapOf<String, String>()
        var failing = false
        override fun put(appleUserId: String, refreshToken: String) {
            if (failing) throw IllegalStateException("quotes $refreshToken")
            puts += appleUserId to refreshToken
            current[appleUserId] = refreshToken
        }
        override fun delete(appleUserId: String) = error("the inbound federation trigger never deletes")
    }

    private class FakeContext(private val logged: StringBuilder) : Context {
        override fun getAwsRequestId() = "request"
        override fun getLogGroupName() = "group"
        override fun getLogStreamName() = "stream"
        override fun getFunctionName() = "function"
        override fun getFunctionVersion() = "1"
        override fun getInvokedFunctionArn() = "arn"
        override fun getIdentity(): CognitoIdentity? = null
        override fun getClientContext(): ClientContext? = null
        override fun getRemainingTimeInMillis() = 1000
        override fun getMemoryLimitInMB() = 512
        override fun getLogger() = object : LambdaLogger {
            override fun log(message: String) {
                logged.append(message)
            }
            override fun log(message: ByteArray) {
                logged.append(message.decodeToString())
            }
        }
    }
}
