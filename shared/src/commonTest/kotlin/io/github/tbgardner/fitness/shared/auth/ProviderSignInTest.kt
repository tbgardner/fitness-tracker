package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The provider sign-in of ARCH-004 §3.1: the address, the callback results and the token call, with the sign-in domain faked. */
class ProviderSignInTest {
    private val config = ProviderSignInConfig("auth.example.com", "example-client", "fiare://auth/callback")

    private class Rig(config: ProviderSignInConfig, answer: () -> Pair<HttpStatusCode, String>, val store: PendingProviderSignInStore) {
        val requests = mutableListOf<Pair<String, String>>()
        val signedIn = mutableListOf<StoredTokens>()
        val engine =
            MockEngine { data ->
                requests += data.url.toString() to (data.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                val (status, body) = answer()
                respond(body, status)
            }
        val client = ProviderSignIn(config, store, engine) { signedIn += it }
    }

    private fun rig(
        status: HttpStatusCode = HttpStatusCode.OK,
        body: String = TOKENS,
        store: PendingProviderSignInStore = InMemoryPendingProviderSignInStore(),
    ) = Rig(config, { status to body }, store)

    private fun callback(vararg parameters: Pair<String, String>) =
        "fiare://auth/callback?" + parameters.joinToString("&") { (name, value) -> "$name=$value" }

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

        assertEquals(
            ProviderSignInResult.SignedIn,
            rig.client.completeProviderSignIn(callback("code" to "abc%2B1", "state" to start.state)),
        )

        val (url, body) = rig.requests.single()
        assertEquals("https://auth.example.com/oauth2/token", url)
        val form = Url("https://x/?$body").parameters
        assertEquals("authorization_code", form["grant_type"])
        assertEquals("example-client", form["client_id"])
        assertEquals("abc+1", form["code"])
        assertEquals("fiare://auth/callback", form["redirect_uri"])
        assertTrue("client_secret" !in form)
        // The verifier sent hashes to the challenge of the address.
        val verifier = form["code_verifier"]!!
        assertEquals(challenge, sha256Url(verifier))
        assertEquals(StoredTokens(ACCESS, ID_TOKEN, "refresh-1", USER_ID, EMAIL), rig.signedIn.single())
    }

    private fun sha256Url(text: String): String =
        kotlin.io.encoding.Base64.UrlSafe.withPadding(kotlin.io.encoding.Base64.PaddingOption.ABSENT)
            .encode(org.kotlincrypto.hash.sha2.SHA256().digest(text.encodeToByteArray()))

    @Test
    fun aCallbackWithAnotherStateIsAFailureAndStoresNothing() = runTest {
        val rig = rig()
        rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(ProviderSignInResult.Failed, rig.client.completeProviderSignIn(callback("code" to "abc", "state" to "other")))
        assertTrue(rig.requests.isEmpty())
        assertTrue(rig.signedIn.isEmpty())
    }

    @Test
    fun aCallbackWithoutAStateOrWithoutAPendingSignInIsAFailure() = runTest {
        val rig = rig()
        val start = rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(ProviderSignInResult.Failed, rig.client.completeProviderSignIn(callback("code" to "abc")))
        // The pending sign-in is used up: a callback with the right state, later, is refused too.
        assertEquals(ProviderSignInResult.Failed, rig.client.completeProviderSignIn(callback("code" to "abc", "state" to start.state)))
        assertTrue(rig.requests.isEmpty())
        assertTrue(rig.signedIn.isEmpty())
    }

    @Test
    fun anAddressThatIsNotAnAddressIsAFailure() = runTest {
        val rig = rig()
        rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(ProviderSignInResult.Failed, rig.client.completeProviderSignIn("http://[::1"))
    }

    private suspend fun errorResult(vararg extra: Pair<String, String>, rig: Rig = rig()): ProviderSignInResult {
        val start = rig.client.beginProviderSignIn(IdentityProvider.Google)
        return rig.client.completeProviderSignIn(callback("state" to start.state, *extra))
    }

    @Test
    fun accessDeniedAndUserCancelledAreCancelled() = runTest {
        assertEquals(ProviderSignInResult.Cancelled, errorResult("error" to "access_denied"))
        assertEquals(
            ProviderSignInResult.Cancelled,
            errorResult("error" to "invalid_request", "error_description" to "user_cancelled_authorize"),
        )
        assertEquals(
            ProviderSignInResult.Cancelled,
            errorResult("error" to "server_error", "error_description" to "Error+user_cancelled_authorize+by+user"),
        )
    }

    @Test
    fun anyOtherCallbackErrorIsAFailureAndStoresNothing() = runTest {
        val rig = rig()
        assertEquals(
            ProviderSignInResult.Failed,
            errorResult("error" to "invalid_request", "error_description" to "PreSignUp failed", rig = rig),
        )
        assertEquals(ProviderSignInResult.Failed, errorResult("error" to "server_error", rig = rig))
        assertTrue(rig.requests.isEmpty())
        assertTrue(rig.signedIn.isEmpty())
    }

    @Test
    fun aCallbackWithNeitherCodeNorErrorIsAFailure() = runTest {
        assertEquals(ProviderSignInResult.Failed, errorResult())
    }

    @Test
    fun theFirstLinkedSignInErrorIsRetriedOnceWithTheSameProvider() = runTest {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Apple, "TestProviderA")
        val error = arrayOf("error" to "invalid_request", "error_description" to "Already+found+an+entry+for+username+Google_1")

        val retry = rig.client.completeProviderSignIn(callback("state" to first.state, *error))

        val again = assertIs<ProviderSignInResult.Retry>(retry).start
        assertNotEquals(first.state, again.state)
        assertEquals("TestProviderA", Url(again.address).parameters["identity_provider"])
        // A second time the same error is a failure: one retry only.
        assertEquals(ProviderSignInResult.Failed, rig.client.completeProviderSignIn(callback("state" to again.state, *error)))
        assertTrue(rig.requests.isEmpty())
    }

    @Test
    fun theRetriedSignInCanSucceed() = runTest {
        val rig = rig()
        val first = rig.client.beginProviderSignIn(IdentityProvider.Google)
        val retry =
            rig.client.completeProviderSignIn(
                callback(
                    "state" to first.state,
                    "error" to "invalid_request",
                    "error_description" to "Already+found+an+entry+for+username+x",
                ),
            )
        val state = assertIs<ProviderSignInResult.Retry>(retry).start.state
        assertEquals(ProviderSignInResult.SignedIn, rig.client.completeProviderSignIn(callback("code" to "c", "state" to state)))
    }

    @Test
    fun aTokenCallThatFailsIsAFailureAndStoresNothing() = runTest {
        suspend fun result(rig: Rig): ProviderSignInResult {
            val start = rig.client.beginProviderSignIn(IdentityProvider.Google)
            return rig.client.completeProviderSignIn(callback("code" to "c", "state" to start.state))
        }
        val bad = listOf(
            rig(status = HttpStatusCode.BadRequest, body = """{"error":"invalid_grant"}"""),
            rig(body = "not json"),
            rig(body = """{"id_token":"$ID_TOKEN","refresh_token":"r"}"""),
            rig(body = """{"access_token":"$ACCESS","refresh_token":"r"}"""),
            rig(body = """{"access_token":"$ACCESS","id_token":"$ID_TOKEN"}"""),
            rig(body = """{"access_token":"$ACCESS","id_token":"not-a-jwt","refresh_token":"r"}"""),
            rig(body = """{"access_token":"$ACCESS","id_token":"${token("{}")}","refresh_token":"r"}"""),
        )
        bad.forEach {
            assertEquals(ProviderSignInResult.Failed, result(it))
            assertTrue(it.signedIn.isEmpty())
        }
    }

    @Test
    fun noNetworkIsAFailure() = runTest {
        val engine = MockEngine { error("offline") }
        val client = ProviderSignIn(config, InMemoryPendingProviderSignInStore(), engine) { error("no tokens expected") }
        val start = client.beginProviderSignIn(IdentityProvider.Google)
        assertEquals(ProviderSignInResult.Failed, client.completeProviderSignIn(callback("code" to "c", "state" to start.state)))
    }

    @Test
    fun anIdTokenWithoutAnEmailStillSignsIn() = runTest {
        val idToken = token("""{"sub":"$USER_ID"}""")
        val rig = rig(body = """{"access_token":"$ACCESS","id_token":"$idToken","refresh_token":"r"}""")
        val start = rig.client.beginProviderSignIn(IdentityProvider.Apple)
        assertEquals(ProviderSignInResult.SignedIn, rig.client.completeProviderSignIn(callback("code" to "c", "state" to start.state)))
        assertEquals("", rig.signedIn.single().email)
    }

    @Test
    fun theStoreGivesWhatWasSavedOnce() {
        val store = InMemoryPendingProviderSignInStore()
        assertNull(store.take())
        store.save(PendingProviderSignIn("s", "v", "Google", false))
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
        assertEquals(ProviderSignInResult.SignedIn, provider.completeProviderSignIn(callback("code" to "c", "state" to start.state)))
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
