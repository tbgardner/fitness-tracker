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
import kotlin.test.assertTrue

// PLAN-001/TASK-59: the pre-sign-up trigger (DES-001 D-7, SPEC-001/NFR-3).
class PreSignUpHandlerTest {
    private val email = "lifter@example.com"
    private val pool = FakePool()
    private var providers = Providers.forStack(withStandIn = true)
    private val tokens = FakeTokens()

    private fun event(attributes: String) =
        """{"triggerSource":"PreSignUp_SignUp","userPoolId":"eu-central-1_Pool","request":{"userAttributes":{$attributes}},"response":{}}"""

    private fun run(json: String, logged: StringBuilder = StringBuilder()): String {
        val output = ByteArrayOutputStream()
        PreSignUpHandler(providers, { pool }, tokens).handleRequest(json.byteInputStream(), output, FakeContext(logged))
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
            providerEvent("TestGoogle_lifter", """"email":"$email","email_verified":"true"""", "p"),
            // The pool ignores case, so Cognito may give the name in lower case.
            providerEvent("testgoogle_lifter", """"email":"$email","email_verified":"true"""", "p"),
            // Apple's emails are always verified: the pool maps no flag for it.
            providerEvent("TestApple_lifter", """"email":"$email"""", "p"),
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

    // PLAN-004/TASK-27: ARCH-004 D-3 case 2.
    private fun google(id: String = "Google_123", verified: String? = "true", address: String? = email) = providerEvent(
        id,
        listOfNotNull(address?.let { """"email":"$it"""" }, verified?.let { """"email_verified":"$it"""" }).joinToString(","),
        pool = "eu-central-1_Pool",
    )

    private fun providerEvent(userName: String, attributes: String, pool: String) =
        providerEvent(userName, attributes).replace("\"request\"", "\"userPoolId\":\"$pool\",\"request\"")

    private fun password(name: String = "uuid-1", status: String = "CONFIRMED", verified: String? = "true", enabled: Boolean = true) =
        PoolAccount(name, enabled, status, verified)

    private fun assertLoggedOnly(logged: String, case: String) {
        assertEquals("pre-sign-up: $case: PreSignUp_ExternalProvider\n", logged)
    }

    private fun runLogged(json: String): String {
        val logged = StringBuilder()
        run(json, logged)
        return logged.toString()
    }

    @Test
    fun anUnverifiedGoogleEmailIsRefusedWithoutAskingThePool() {
        pool.accounts += password()
        listOf(google(verified = "false"), google(verified = null)).forEach { assertRejected(it) }
        assertEquals(emptyList(), pool.calls)
    }

    @Test
    fun aProviderNameThePoolDoesNotKnowIsRefused() {
        assertRejected(google(id = "Facebook_1"))
        assertRejected(google(id = "lifter"))
        // The stand-in's names are unknown where the stack has no stand-in.
        providers = Providers.forStack(withStandIn = false)
        assertRejected(google(id = "TestGoogle_1"))
    }

    @Test
    fun aDisabledMatchRefusesWhateverItIs() {
        pool.accounts += password(enabled = false)
        assertRejected(google())
        pool.accounts.clear()
        pool.accounts += PoolAccount("Google_9", false, "EXTERNAL_PROVIDER", null)
        assertRejected(google())
        assertFalse(pool.calls.any { it.startsWith("link") || it.startsWith("delete") })
    }

    @Test
    fun aDisabledMatchRefusesEvenWhenAConfirmedAccountExists() {
        pool.accounts += password("a")
        pool.accounts += PoolAccount("Google_9", false, "EXTERNAL_PROVIDER", null)
        assertRejected(google())
        assertFalse(pool.calls.any { it.startsWith("link") || it.startsWith("delete") })
    }

    @Test
    fun aConfirmedVerifiedPasswordAccountIsJoined() {
        pool.accounts += password("uuid-1")
        val json = google()
        val logged = StringBuilder()
        assertEquals(json, run(json, logged))
        assertEquals(listOf("find", "link uuid-1 <- Google/123"), pool.calls)
        assertLoggedOnly(logged.toString(), "joined")
    }

    @Test
    fun anAppleSignInIsJoinedWithoutAFlag() {
        pool.accounts += password("uuid-1")
        val json = providerEvent("SignInWithApple_abc.1", """"email":"$email"""", "p")
        assertLoggedOnly(runLogged(json), "joined")
        assertEquals(listOf("find", "link uuid-1 <- SignInWithApple/abc.1"), pool.calls)
    }

    @Test
    fun theLookupIsAskedForTheEmailAsGiven() {
        pool.accounts += password()
        run(google(address = "Mixed.Case@example.com"))
        assertEquals("Mixed.Case@example.com", pool.askedEmail)
    }

    @Test
    fun aProviderAccountIsTheDestinationWhenThereIsNoPasswordAccount() {
        pool.accounts += PoolAccount("Google_999", true, "EXTERNAL_PROVIDER", "true")
        val json = providerEvent("SignInWithApple_abc", """"email":"$email"""", "p")
        assertLoggedOnly(runLogged(json), "joined")
        assertEquals(listOf("find", "link Google/999 <- SignInWithApple/abc"), pool.calls)
    }

    @Test
    fun aProviderAccountWithAnAppleNameAndNoFlagIsADestination() {
        pool.accounts += PoolAccount("signinwithapple_Z", true, "EXTERNAL_PROVIDER", null)
        assertLoggedOnly(runLogged(google()), "joined")
        assertEquals(listOf("find", "link SignInWithApple/Z <- Google/123"), pool.calls)
    }

    @Test
    fun aPasswordAccountIsPreferredToAProviderAccount() {
        pool.accounts += PoolAccount("Google_999", true, "EXTERNAL_PROVIDER", "true")
        pool.accounts += password("uuid-1")
        run(providerEvent("SignInWithApple_abc", """"email":"$email"""", "p"))
        assertEquals(listOf("find", "link uuid-1 <- SignInWithApple/abc"), pool.calls)
    }

    @Test
    fun anUnconfirmedAccountIsDeletedAndIsNotADestination() {
        pool.accounts += password("uuid-2", status = "UNCONFIRMED", verified = "false")
        val json = google()
        val logged = StringBuilder()
        assertEquals(json, run(json, logged))
        assertEquals(listOf("find", "delete uuid-2"), pool.calls)
        assertLoggedOnly(logged.toString(), "dropped-unverified")
    }

    @Test
    fun anUnconfirmedAccountWithAVerifiedFlagIsStillNotADestination() {
        pool.accounts += password("uuid-2", status = "UNCONFIRMED", verified = "true")
        assertLoggedOnly(runLogged(google()), "dropped-unverified")
        assertFalse(pool.calls.any { it.startsWith("link") })
    }

    @Test
    fun aConfirmedAccountWhoseEmailIsNotVerifiedIsIgnored() {
        pool.accounts += password("uuid-3", verified = "false")
        pool.accounts += password("uuid-4", verified = null)
        pool.accounts += PoolAccount("Google_9", true, "EXTERNAL_PROVIDER", "false")
        assertLoggedOnly(runLogged(google()), "new")
        assertEquals(listOf("find"), pool.calls)
    }

    @Test
    fun withNoMatchCognitoMakesTheAccount() {
        val json = google()
        val logged = StringBuilder()
        assertEquals(json, run(json, logged))
        assertEquals(listOf("find"), pool.calls)
        assertLoggedOnly(logged.toString(), "new")
    }

    @Test
    fun aStandInNameIsKnownOnlyWhereTheStackHasTheStandIn() {
        pool.accounts += password()
        assertLoggedOnly(runLogged(google(id = "TestGoogle_1")), "joined")
        providers = Providers.forStack(withStandIn = false)
        // A password account named like a stand-in account is a password account there.
        pool.accounts.clear()
        pool.accounts += password("TestApple_x")
        pool.calls.clear()
        assertLoggedOnly(runLogged(google()), "joined")
        assertEquals(listOf("find", "link TestApple_x <- Google/123"), pool.calls)
    }

    @Test
    fun aFailingPoolCallRefusesTheSignInAndLogsNoEmail() {
        pool.accounts += password()
        pool.failWith = IllegalStateException("bad filter: $email")
        val logged = StringBuilder()
        val e = assertFailsWith<SignUpRejectedException> { run(google(), logged) }
        assertFalse(e.message!!.contains(email))
        assertFalse(logged.contains("example.com"))
        assertTrue(logged.contains("IllegalStateException"))
    }

    @Test
    fun aFailingLinkRefusesTheSignIn() {
        pool.accounts += password()
        pool.failOnLink = true
        assertRejected(google())
    }

    @Test
    fun aProviderEventWithoutAPoolIdIsRefused() {
        assertRejected(providerEvent("Google_1", """"email":"$email","email_verified":"true""""))
    }

    @Test
    fun aProviderEventWithoutAnEmailMakesANewAccountWithoutAskingThePool() {
        assertLoggedOnly(runLogged(google(address = null)), "new")
        assertEquals(emptyList(), pool.calls)
    }

    private fun signUp() = event(""""email":"$email","custom:privacy_version":"1"""")

    @Test
    fun aPasswordSignUpWithNoProviderOrDisabledAccountPassesUnchanged() {
        pool.accounts += password("uuid-1")
        pool.accounts += password("uuid-2", status = "UNCONFIRMED", verified = "false")
        val logged = StringBuilder()
        assertEquals(signUp(), run(signUp(), logged))
        assertEquals(listOf("find"), pool.calls)
        assertEquals("", logged.toString())
    }

    @Test
    fun aPasswordSignUpForAProviderEmailIsRefusedWithAccountExists() {
        listOf("Google_1", "SignInWithApple_2", "TestGoogle_3").forEach { name ->
            pool.accounts.clear()
            pool.accounts += PoolAccount(name, true, "EXTERNAL_PROVIDER", "true")
            val logged = StringBuilder()
            val e = assertFailsWith<SignUpRejectedException> { run(signUp(), logged) }
            assertEquals("ACCOUNT_EXISTS", e.message)
            assertEquals("pre-sign-up: refused-exists: PreSignUp_SignUp\n", logged.toString())
        }
        assertFalse(pool.calls.any { it.startsWith("link") || it.startsWith("delete") })
    }

    @Test
    fun aPasswordSignUpForADisabledAccountIsRefusedWithAccountExists() {
        pool.accounts += password(enabled = false)
        assertEquals("ACCOUNT_EXISTS", assertFailsWith<SignUpRejectedException> { run(signUp()) }.message)
    }

    @Test
    fun aMissingVersionIsRefusedWithoutAskingThePool() {
        assertRejected(event(""""email":"$email""""))
        assertEquals(emptyList(), pool.calls)
    }

    @Test
    fun aFailingPoolCallRefusesAPasswordSignUpAndLogsNoEmail() {
        pool.failWith = IllegalStateException("quoted $email")
        val logged = StringBuilder()
        val e = assertFailsWith<SignUpRejectedException> { run(signUp(), logged) }
        assertFalse(e.message!!.contains(email))
        assertFalse(logged.contains(email))
        assertEquals("pre-sign-up: error: PreSignUp_SignUp IllegalStateException\n", logged.toString())
    }

    @Test
    fun aPasswordSignUpWithoutAPoolIdOrAnEmailIsHandled() {
        val noPool = signUp().replace("\"userPoolId\":\"eu-central-1_Pool\",", "")
        assertFailsWith<SignUpRejectedException> { run(noPool) }
        val noEmail = event(""""custom:privacy_version":"1"""")
        assertEquals(noEmail, run(noEmail))
        assertEquals(emptyList(), pool.calls)
    }

    private class FakePool : PoolAccounts {
        val accounts = mutableListOf<PoolAccount>()
        val calls = mutableListOf<String>()
        var askedEmail: String? = null
        var failWith: Exception? = null
        var failOnLink = false

        override fun findByEmail(email: String): List<PoolAccount> {
            calls += "find"
            askedEmail = email
            failWith?.let { throw it }
            return accounts.toList()
        }

        override fun link(
            destination: PoolAccount,
            destinationProvider: Provider?,
            destinationId: String?,
            sourceProvider: Provider,
            sourceId: String,
        ) {
            if (failOnLink) throw IllegalStateException("link failed")
            val to = destinationProvider?.let { "${it.name}/$destinationId" } ?: destination.userName
            calls += "link $to <- ${sourceProvider.name}/$sourceId"
        }

        override fun delete(userName: String) {
            calls += "delete $userName"
        }
    }

    @Test
    fun aPasswordSignUpNamedLikeAStandInAccountStillNeedsThePrivacyVersion() = assertRejected(
        """{"triggerSource":"PreSignUp_SignUp","userName":"TestApple_lifter","request":{"userAttributes":{"email":"$email"}}}""",
    )

    // PLAN-004/TASK-29: a refused Apple sign-in deletes the refresh token that the inbound federation trigger kept (ARCH-004 D-6, AP-8).
    private fun apple(id: String = "001.abc", verified: String? = null) = google(id = "SignInWithApple_$id", verified = verified)

    @Test
    fun aRefusedAppleSignInDeletesItsRefreshToken() {
        pool.accounts += password(enabled = false)
        assertRejected(apple())
        assertEquals(listOf("001.abc"), tokens.deleted)
    }

    @Test
    fun aRefusedAppleSignInBecauseThePoolFailedDeletesItsRefreshToken() {
        pool.failWith = IllegalStateException("down")
        assertRejected(apple())
        assertEquals(listOf("001.abc"), tokens.deleted)
    }

    @Test
    fun anAcceptedAppleSignInKeepsItsRefreshToken() {
        run(apple())
        assertEquals(emptyList(), tokens.deleted)
    }

    @Test
    fun aRefusedGoogleSignInOrPasswordSignUpDeletesNoToken() {
        pool.accounts += password(enabled = false)
        assertRejected(google())
        assertRejected(event(""""email":"$email""""))
        assertEquals(emptyList(), tokens.deleted)
    }

    @Test
    fun aFailedTokenDeleteDoesNotChangeTheRefusal() {
        pool.accounts += password(enabled = false)
        tokens.failing = true
        val logged = StringBuilder()
        val e = assertFailsWith<SignUpRejectedException> { run(apple(), logged) }
        assertEquals(PROVIDER_SIGN_IN_REFUSED_MESSAGE, e.message)
        assertFalse(logged.contains("001.abc"))
    }

    private class FakeTokens : io.github.tbgardner.fitness.backend.federation.AppleTokens {
        val deleted = mutableListOf<String>()
        var failing = false
        override fun put(appleUserId: String, refreshToken: String) = error("the pre-sign-up trigger never stores")
        override fun delete(appleUserId: String) {
            deleted += appleUserId
            if (failing) error("down")
        }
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
