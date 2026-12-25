package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.test.runTest
import org.kotlincrypto.hash.sha2.SHA256
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The provider sign-in of ARCH-004 §3.1: the address, the callback results and the token call, with the sign-in domain faked. */
class ProviderSignInTest {
    private val config = ProviderSignInConfig("auth.example.com", "example-client", "fiare://auth/callback")
    private val signedIn = AuthResult.Success(AuthSuccess.SignedIn)
    private val failed = AuthResult.Failure(AuthError.ProviderFailed)
    private val cancelled = AuthResult.Failure(AuthError.ProviderCancelled)

    private class Rig(config: ProviderSignInConfig, status: HttpStatusCode, body: String) {
        val requests = mutableListOf<Pair<String, String>>()
        val stored = mutableListOf<StoredTokens>()
        val engine =
            MockEngine { data ->
                requests += data.url.toString() to (data.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                respond(body, status)
            }
        val client = ProviderSignIn(config, InMemoryPendingProviderSignInStore(), engine) { stored += it }
    }

    private fun rig(status: HttpStatusCode = HttpStatusCode.OK, body: String = TOKENS) = Rig(config, status, body)

    private suspend fun ProviderSignIn.complete(callback: String) = completeProviderSignIn(callback) { null }

    private fun callback(vararg parameters: Pair<String, String>) =
        "fiare://auth/callback?" + parameters.joinToString("&") { (name, value) -> "$name=$value" }

    private fun sha256Url(text: String): String =
        Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(SHA256().digest(text.encodeToByteArray()))

    @Test
    fun theAddressHasTheParametersOfTheArchitecture() {
        val start = rig().client.beginProviderSignIn(IdentityProvider.Apple)
        val url = Url(start.address)
        assertEquals("auth.example.com", url.host)
        assertEquals("/oauth2/authorize", url.encodedPath)
        assertEquals("https", url.protocol.name)
        val p = url.parameters
        assertEquals("code", p["response_type"])
        assertEquals("example-client", p["client_id"])
        assertEquals("fiare://auth/callback", p["redirect_uri"])
        assertEquals("openid email aws.cognito.signin.user.admin", p["scope"])
        assertEquals("SignInWithApple", p["identity_provider"])
        assertEquals(start.state, p["state"])
        assertEquals("S256", p["code_challenge_method"])
        assertEquals(43, p["code_challenge"]!!.length)
        assertTrue("scope=openid%20email%20aws.cognito.signin.user.admin" in start.address)
    }

    @Test
    fun googleAndAStandInHaveTheirOwnProviderNames() {
        assertEquals("Google", Url(rig().client.beginProviderSignIn(IdentityProvider.Google).address).parameters["identity_provider"])
        assertEquals(
            "TestProviderA",
            Url(rig().client.beginProviderSignIn(IdentityProvider.Apple, "TestProviderA").address).parameters["identity_provider"],
        )
    }

    @Test
    fun everyAddressHasItsOwnStateAndChallenge() {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Google)
        val second = rig.client.beginProviderSignIn(IdentityProvider.Google)
        assertNotEquals(first.state, second.state)
        assertNotEquals(Url(first.address).parameters["code_challenge"], Url(second.address).parameters["code_challenge"])
    }

    @Test
    fun aCallbackWithTheStateAndACodeSignsIn() = runTest {
        val rig = rig()
        val start = rig.client.beginProviderSignIn(IdentityProvider.Google)
        val challenge = Url(start.address).parameters["code_challenge"]

        assertEquals(signedIn, rig.client.complete(callback("code" to "abc%2B1", "state" to start.state)))

        val (url, body) = rig.requests.single()
        assertEquals("https://auth.example.com/oauth2/token", url)
        val form = Url("https://x/?$body").parameters
        assertEquals("authorization_code", form["grant_type"])
        assertEquals("example-client", form["client_id"])
        assertEquals("abc+1", form["code"])
        assertEquals("fiare://auth/callback", form["redirect_uri"])
        assertTrue("client_secret" !in form)
        assertEquals(challenge, sha256Url(form["code_verifier"]!!))
        assertEquals(StoredTokens(ACCESS, ID_TOKEN, "refresh-1", USER_ID, EMAIL), rig.stored.single())
    }

    @Test
    fun aCallbackWithAnotherStateIsProviderFailedAndStoresNothing() = runTest {
        val rig = rig()
        rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(failed, rig.client.complete(callback("code" to "abc", "state" to "other")))
        assertTrue(rig.requests.isEmpty())
        assertTrue(rig.stored.isEmpty())
    }

    @Test
    fun aCallbackWithoutAStateIsProviderFailedAndKeepsTheSignInInProgress() = runTest {
        val rig = rig()
        val start = rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(failed, rig.client.complete(callback("code" to "abc")))
        // A stray callback does not use up the sign-in in progress: the real callback still signs in.
        assertEquals(signedIn, rig.client.complete(callback("code" to "abc", "state" to start.state)))
        // A completed sign-in is used up: the same callback again is refused.
        assertEquals(failed, rig.client.complete(callback("code" to "abc", "state" to start.state)))
        assertEquals(1, rig.requests.size)
    }

    @Test
    fun anAddressThatIsNotAnAddressIsProviderFailed() = runTest {
        val rig = rig()
        rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(failed, rig.client.complete("http://[::1"))
    }

    private suspend fun errorResult(vararg extra: Pair<String, String>, rig: Rig = rig()): AuthResult<AuthSuccess.SignedIn> {
        val start = rig.client.beginProviderSignIn(IdentityProvider.Google)
        return rig.client.complete(callback("state" to start.state, *extra))
    }

    @Test
    fun accessDeniedAndUserCancelledAreProviderCancelled() = runTest {
        assertEquals(cancelled, errorResult("error" to "access_denied"))
        assertEquals(cancelled, errorResult("error" to "invalid_request", "error_description" to "user_cancelled_authorize"))
        assertEquals(cancelled, errorResult("error" to "server_error", "error_description" to "Error+user_cancelled_authorize+by+user"))
    }

    @Test
    fun anyOtherCallbackErrorIsProviderFailedAndStoresNothing() = runTest {
        val rig = rig()
        assertEquals(failed, errorResult("error" to "invalid_request", "error_description" to "PreSignUp failed", rig = rig))
        assertEquals(failed, errorResult("error" to "server_error", rig = rig))
        assertTrue(rig.requests.isEmpty())
        assertTrue(rig.stored.isEmpty())
    }

    @Test
    fun aCallbackWithNeitherCodeNorErrorIsProviderFailed() = runTest {
        assertEquals(failed, errorResult())
    }

    private val linkedError = arrayOf("error" to "invalid_request", "error_description" to "Already+found+an+entry+for+username+Google_1")

    @Test
    fun theFirstLinkedSignInErrorIsRetriedOnceSilentlyWithTheSameProvider() = runTest {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Apple, "TestProviderA")
        val opened = mutableListOf<String>()

        val result =
            rig.client.completeProviderSignIn(callback("state" to first.state, *linkedError)) { address ->
                opened += address
                val again = Url(address).parameters
                assertEquals("TestProviderA", again["identity_provider"])
                assertNotEquals(first.state, again["state"])
                callback("code" to "c", "state" to again["state"]!!)
            }

        assertEquals(signedIn, result)
        assertEquals(1, opened.size)
        assertEquals(1, rig.stored.size)
    }

    @Test
    fun aSecondLinkedSignInErrorIsProviderFailed() = runTest {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Google)
        var opened = 0
        val result =
            rig.client.completeProviderSignIn(callback("state" to first.state, *linkedError)) { address ->
                opened++
                callback("state" to Url(address).parameters["state"]!!, *linkedError)
            }
        assertEquals(failed, result)
        assertEquals(1, opened)
        assertTrue(rig.requests.isEmpty())
    }

    @Test
    fun aRetryThatCannotOpenOrIsCancelledEndsAsTheCaseTellsIt() = runTest {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Google)
        // No way to open the sheet (the default): ProviderFailed.
        assertEquals(failed, rig.client.complete(callback("state" to first.state, *linkedError)))
        val second = rig.client.beginProviderSignIn(IdentityProvider.Google)
        val result =
            rig.client.completeProviderSignIn(callback("state" to second.state, *linkedError)) { address ->
                callback("state" to Url(address).parameters["state"]!!, "error" to "access_denied")
            }
        assertEquals(cancelled, result)
    }

    @Test
    fun aTokenCallThatFailsIsProviderFailedAndStoresNothing() = runTest {
        suspend fun result(rig: Rig): AuthResult<AuthSuccess.SignedIn> {
            val start = rig.client.beginProviderSignIn(IdentityProvider.Google)
            return rig.client.complete(callback("code" to "c", "state" to start.state))
        }
        val bad =
            listOf(
                rig(status = HttpStatusCode.BadRequest, body = """{"error":"invalid_grant"}"""),
                rig(body = "not json"),
                rig(body = """{"id_token":"$ID_TOKEN","refresh_token":"r"}"""),
                rig(body = """{"access_token":"$ACCESS","refresh_token":"r"}"""),
                rig(body = """{"access_token":"$ACCESS","id_token":"$ID_TOKEN"}"""),
                rig(body = """{"access_token":"$ACCESS","id_token":"not-a-jwt","refresh_token":"r"}"""),
                rig(body = """{"access_token":"$ACCESS","id_token":"${token("{}")}","refresh_token":"r"}"""),
            )
        bad.forEach {
            assertEquals(failed, result(it))
            assertTrue(it.stored.isEmpty())
        }
    }

    @Test
    fun noNetworkIsProviderFailed() = runTest {
        val engine = MockEngine { error("offline") }
        val client = ProviderSignIn(config, InMemoryPendingProviderSignInStore(), engine) { error("no tokens expected") }
        val start = client.beginProviderSignIn(IdentityProvider.Google)
        assertEquals(failed, client.complete(callback("code" to "c", "state" to start.state)))
    }

    @Test
    fun anIdTokenWithoutAnEmailStillSignsIn() = runTest {
        val idToken = token("""{"sub":"$USER_ID"}""")
        val rig = rig(body = """{"access_token":"$ACCESS","id_token":"$idToken","refresh_token":"r"}""")
        val start = rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(signedIn, rig.client.complete(callback("code" to "c", "state" to start.state)))
        assertEquals("", rig.stored.single().email)
    }

    @Test
    fun theStoreGivesWhatWasSavedOnce() {
        val store = InMemoryPendingProviderSignInStore()
        assertNull(store.take())
        store.save(PendingProviderSignIn("s", "v", "Google"))
        assertEquals("s", store.take()?.state)
        assertNull(store.take())
    }

    @Test
    fun theTokensGoToTheClientsStorageAndSession() = runTest {
        val storage = InMemoryTokenStorage()
        val client = FakeCognito().client(storage)
        val engine = MockEngine { respond(TOKENS, HttpStatusCode.OK) }
        val provider = ProviderSignIn(config, client, InMemoryPendingProviderSignInStore(), engine)
        assertEquals(SessionState.SignedOut, client.session.value)
        val start = provider.beginProviderSignIn(IdentityProvider.Google)
        assertEquals(signedIn, provider.complete(callback("code" to "c", "state" to start.state)))
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), client.session.value)
        assertEquals(StoredTokens(ACCESS, ID_TOKEN, "refresh-1", USER_ID, EMAIL), storage.read())
    }

    @Test
    fun theFactoryNeedsTheClientCognitoClientCreates() {
        val other = object : CognitoClient by FakeCognito().client() {}
        val failure = runCatching { ProviderSignIn(config, other) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException)
    }

    private companion object {
        val ACCESS = accessTokenExpiring(3600)
        val TOKENS = """{"access_token":"$ACCESS","id_token":"$ID_TOKEN","refresh_token":"refresh-1","token_type":"Bearer"}"""
    }
}
