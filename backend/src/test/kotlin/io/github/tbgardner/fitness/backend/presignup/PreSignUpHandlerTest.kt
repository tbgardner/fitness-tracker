package io.github.tbgardner.fitness.backend.presignup

import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse

// PLAN-001/TASK-59: the pre-sign-up trigger (DES-001 D-7, SPEC-001/NFR-3).
class PreSignUpHandlerTest {
    private val email = "lifter@example.com"

    private fun event(attributes: String) =
        """{"triggerSource":"PreSignUp_SignUp","request":{"userAttributes":{$attributes}},"response":{}}"""

    private fun run(json: String, logged: StringBuilder = StringBuilder()): String {
        val output = ByteArrayOutputStream()
        PreSignUpHandler().handleRequest(json.byteInputStream(), output, FakeContext(logged))
        return output.toString(Charsets.UTF_8)
    }

    private fun assertRejected(json: String) {
        val logged = StringBuilder()
        val e = assertFailsWith<SignUpRejectedException> { run(json, logged) }
        assertFalse(e.message!!.contains(email))
        assertFalse(logged.contains(email))
        assertFalse(logged.contains("example.com"))
    }

    @Test
    fun aSignUpWithoutThePrivacyVersionIsRejected() = assertRejected(event(""""email":"$email""""))

    @Test
    fun aBlankPrivacyVersionIsRejected() {
        assertRejected(event(""""email":"$email","custom:privacy_version":"""""))
        assertRejected(event(""""email":"$email","custom:privacy_version":"   """"))
    }

    @Test
    fun aNonStringOrNullVersionIsRejected() {
        assertRejected(event(""""email":"$email","custom:privacy_version":null"""))
        assertRejected(event(""""email":"$email","custom:privacy_version":3"""))
    }

    @Test
    fun anEventWithoutAttributesOrThatIsNotJsonIsRejectedWithoutQuotingIt() {
        assertRejected("""{"triggerSource":"PreSignUp_SignUp"}""")
        assertRejected("""{"request":{"userAttributes":{"email":"$email"""")
    }

    @Test
    fun aSignUpWithAVersionPassesUnchanged() {
        val json = event(""""email":"$email","custom:privacy_version":"2026-12-01"""")
        assertEquals(json, run(json))
    }

    // FLC-079: the provider sign-ins of the dev stand-in (ARCH-004 D-3 case 2(a) and 2(f), D-8).
    private fun providerEvent(userName: String, attributes: String) =
        """{"triggerSource":"PreSignUp_ExternalProvider","userName":"$userName",""" +
            """"request":{"userAttributes":{$attributes}},"response":{}}"""

    @Test
    fun aStandInSignInWithAVerifiedEmailPassesUnchangedWithoutAPrivacyVersion() {
        listOf(
            providerEvent("TestGoogle_lifter", """"email":"$email","email_verified":"true""""),
            // The pool ignores case, so Cognito may give the name in lower case.
            providerEvent("testgoogle_lifter", """"email":"$email","email_verified":"true""""),
            // Apple's emails are always verified: the pool maps no flag for it.
            providerEvent("TestApple_lifter", """"email":"$email""""),
        ).forEach { json ->
            val logged = StringBuilder()
            assertEquals(json, run(json, logged))
            assertFalse(logged.contains("lifter"), "the log names the account")
        }
    }

    @Test
    fun aStandInGoogleSignInWithoutAVerifiedEmailIsRejected() {
        assertRejected(providerEvent("TestGoogle_lifter", """"email":"$email","email_verified":"false""""))
        assertRejected(providerEvent("TestGoogle_lifter", """"email":"$email""""))
    }

    @Test
    fun aRealProviderSignInIsStillRejectedUntilTheTriggerCanJoinAccounts() {
        assertRejected(providerEvent("Google_123", """"email":"$email","email_verified":"true""""))
        assertRejected(providerEvent("SignInWithApple_123", """"email":"$email""""))
        assertRejected(providerEvent("lifter", """"email":"$email","email_verified":"true""""))
    }

    @Test
    fun aPasswordSignUpNamedLikeAStandInAccountStillNeedsThePrivacyVersion() = assertRejected(
        """{"triggerSource":"PreSignUp_SignUp","userName":"TestApple_lifter","request":{"userAttributes":{"email":"$email"}}}""",
    )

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
