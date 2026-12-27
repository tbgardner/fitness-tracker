package io.github.tbgardner.fitness.shared.auth

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val REDIRECT = "fiare://auth/callback"
private val CONFIG = ProviderSignInConfig(authDomain = "auth.dev.example.com", clientId = "example-client", redirectUri = REDIRECT)

/** A sheet that gives the next prepared result and records the addresses it was asked to open. */
private class FakeSheet(private val results: MutableList<ProviderSheetResult> = mutableListOf()) : ProviderSheet {
    val opened = mutableListOf<String>()

    fun then(result: ProviderSheetResult) = apply { results += result }

    override suspend fun open(address: String): ProviderSheetResult {
        opened += address
        return results.removeAt(0)
    }
}

private class Rig(
    val sheet: FakeSheet = FakeSheet(),
    val tokenAnswer: () -> Pair<HttpStatusCode, String> = { HttpStatusCode.OK to tokenBody() },
    val failToReach: Boolean = false,
    val timeOut: Boolean = false,
) {
    val tokenRequests = mutableListOf<Pair<String, Map<String, String>>>()
    val pendingStorage = InMemoryPendingProviderSignInStorage()
    val tokenStorage = InMemoryTokenStorage()
    val cognito = FakeCognito().client(tokenStorage) as DefaultCognitoClient
    private val engine =
        MockEngine { data ->
            val form = parseQueryString((data.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
            tokenRequests += data.url.toString() to form.entries().associate { it.key to it.value.single() }
            check(data.method == HttpMethod.Post)
            if (timeOut) throw CancellationException("timeout")
            if (failToReach) throw IllegalStateException("connection refused")
            val (status, body) = tokenAnswer()
            respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
    val signIn = DefaultProviderSignIn(CONFIG, pendingStorage, sheet, cognito::adoptTokens, engine)

    fun callback(state: String, vararg more: Pair<String, String>) =
        "$REDIRECT?" + (listOf("state" to state) + more).joinToString("&") { (k, v) -> "$k=$v" }
}

private fun tokenBody() = """{"access_token":"access-1","id_token":"$ID_TOKEN","refresh_token":"refresh-1","token_type":"Bearer"}"""

class ProviderSignInTest {
    private fun query(address: String) = Url(address).parameters.entries().associate { it.key to it.value.single() }

    @Test
    fun theAddressHasTheParametersOfSection31() = runTest {
        val rig = Rig()
        val start = rig.signIn.beginProviderSignIn(SignInProvider.Google)
        val url = Url(start.address)
        assertEquals("auth.dev.example.com", url.host)
        assertEquals("/oauth2/authorize", url.encodedPath)
        val q = query(start.address)
        assertEquals("code", q["response_type"])
        assertEquals("example-client", q["client_id"])
        assertEquals(REDIRECT, q["redirect_uri"])
        assertEquals("openid email aws.cognito.signin.user.admin", q["scope"])
        assertEquals("Google", q["identity_provider"])
        assertEquals(start.pending.state, q["state"])
        assertEquals("S256", q["code_challenge_method"])
        assertEquals(43, start.pending.codeVerifier.length)
        assertEquals(start.pending, rig.pendingStorage.read())
        assertFalse(start.pending.retry)
    }

    @Test
    fun appleUsesCognitosNameForIt() = runTest {
        val rig = Rig()
        assertEquals("SignInWithApple", query(rig.signIn.beginProviderSignIn(SignInProvider.Apple).address)["identity_provider"])
    }

    @Test
    fun theChallengeIsTheSha256OfTheVerifier() = runTest {
        // RFC 7636 appendix B: verifier dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk gives E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM.
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val challenge = pkceChallenge(verifier)
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", challenge)
        val rig = Rig()
        val start = rig.signIn.beginProviderSignIn(SignInProvider.Google)
        assertEquals(pkceChallenge(start.pending.codeVerifier), query(start.address)["code_challenge"])
    }

    @Test
    fun everyBeginHasItsOwnStateAndVerifier() = runTest {
        val rig = Rig()
        val a = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        val b = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        assertNotEquals(a.state, b.state)
        assertNotEquals(a.codeVerifier, b.codeVerifier)
    }

    @Test
    fun aCodeIsTradedAndTheTokensAreStored() = runTest {
        val rig = Rig()
        val pending = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        val result = rig.signIn.completeProviderSignIn(rig.callback(pending.state, "code" to "code-1"))
        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), result)
        val (url, form) = rig.tokenRequests.single()
        assertEquals("https://auth.dev.example.com/oauth2/token", url)
        assertEquals(
            mapOf(
                "grant_type" to "authorization_code",
                "client_id" to "example-client",
                "code" to "code-1",
                "redirect_uri" to REDIRECT,
                "code_verifier" to pending.codeVerifier,
            ),
            form,
        )
        assertEquals(StoredTokens("access-1", ID_TOKEN, "refresh-1", USER_ID, EMAIL), rig.tokenStorage.read())
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), rig.cognito.session.value)
        assertNull(rig.pendingStorage.read())
    }

    @Test
    fun aCallbackWithAnotherStateIsAFailureAndStoresNothing() = runTest {
        val rig = Rig()
        val pending = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        val result = rig.signIn.completeProviderSignIn(rig.callback("other-state", "code" to "code-1"))
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
        assertTrue(rig.tokenRequests.isEmpty())
        assertNull(rig.tokenStorage.read())
        assertEquals(SessionState.SignedOut, rig.cognito.session.value)
        assertEquals(pending, rig.pendingStorage.read())
        // Neither does a callback without a state.
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), rig.signIn.completeProviderSignIn("$REDIRECT?code=code-1"))
        assertTrue(rig.tokenRequests.isEmpty())
    }

    @Test
    fun aCallbackWithNoPendingSignInIsAFailure() = runTest {
        val rig = Rig()
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), rig.signIn.completeProviderSignIn(rig.callback("s", "code" to "c")))
        assertTrue(rig.tokenRequests.isEmpty())
    }

    @Test
    fun accessDeniedAndUserCancelledAreProviderCancelled() = runTest {
        val rig = Rig()
        val callbacks =
            listOf(
                arrayOf("error" to "access_denied"),
                arrayOf("error" to "invalid_request", "error_description" to "user_cancelled_authorize"),
                arrayOf("error" to "server_error", "error_description" to "Error+user_cancelled_authorize+by+the+user"),
            )
        for (extra in callbacks) {
            val pending = rig.signIn.beginProviderSignIn(SignInProvider.Apple).pending
            assertEquals(
                AuthResult.Failure(AuthError.ProviderCancelled),
                rig.signIn.completeProviderSignIn(rig.callback(pending.state, *extra)),
            )
        }
        assertTrue(rig.tokenRequests.isEmpty())
        assertNull(rig.tokenStorage.read())
    }

    @Test
    fun anyOtherCallbackErrorIsProviderFailed() = runTest {
        val rig = Rig()
        val pending = rig.signIn.beginProviderSignIn(SignInProvider.Apple).pending
        val callback = rig.callback(
            pending.state,
            "error" to "server_error",
            "error_description" to "PreSignUp+failed+with+error+EMAIL_NOT_VERIFIED.",
        )
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), rig.signIn.completeProviderSignIn(callback))
        assertNull(rig.pendingStorage.read())
        // No error and no code.
        val second = rig.signIn.beginProviderSignIn(SignInProvider.Apple).pending
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), rig.signIn.completeProviderSignIn(rig.callback(second.state)))
    }

    @Test
    fun theTokenCallFailingIsProviderFailed() = runTest {
        val answers =
            listOf(
                { HttpStatusCode.BadRequest to """{"error":"invalid_grant"}""" },
                { HttpStatusCode.OK to "not json" },
                { HttpStatusCode.OK to """{"id_token":"$ID_TOKEN","refresh_token":"r"}""" },
                { HttpStatusCode.OK to """{"access_token":"a","refresh_token":"r"}""" },
                { HttpStatusCode.OK to """{"access_token":"a","id_token":"$ID_TOKEN"}""" },
                { HttpStatusCode.OK to """{"access_token":"a","id_token":"not-a-jwt","refresh_token":"r"}""" },
                { HttpStatusCode.OK to """{"access_token":"a","id_token":"${token("""{"email":"$EMAIL"}""")}","refresh_token":"r"}""" },
                { HttpStatusCode.OK to """{"access_token":"a","id_token":"${token("""{"sub":"$USER_ID"}""")}","refresh_token":"r"}""" },
            )
        for (answer in answers) {
            val rig = Rig(tokenAnswer = answer)
            val pending = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
            val result = rig.signIn.completeProviderSignIn(rig.callback(pending.state, "code" to "c"))
            assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
            assertNull(rig.tokenStorage.read())
            assertEquals(SessionState.SignedOut, rig.cognito.session.value)
        }
        val offline = Rig(failToReach = true)
        val pending = offline.signIn.beginProviderSignIn(SignInProvider.Google).pending
        assertEquals(
            AuthResult.Failure(AuthError.ProviderFailed),
            offline.signIn.completeProviderSignIn(offline.callback(pending.state, "code" to "c")),
        )
    }

    @Test
    fun aTimedOutTokenCallIsProviderFailed() = runTest {
        val rig = Rig(timeOut = true)
        val pending = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        val result = rig.signIn.completeProviderSignIn(rig.callback(pending.state, "code" to "c"))
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
    }

    /** The client the factory makes uses the platform's HTTP engine: an address nobody answers at fails, as no network does. */
    @Test
    fun theFactorysClientFailsWhenNothingAnswers() = runTest {
        val storage = InMemoryPendingProviderSignInStorage()
        val config = ProviderSignInConfig(authDomain = "localhost:1", clientId = "example-client", redirectUri = REDIRECT)
        val signIn = ProviderSignIn(CognitoClient(TEST_CONFIG, InMemoryTokenStorage()), config, storage, FakeSheet())
        val pending = signIn.beginProviderSignIn(SignInProvider.Google).pending
        val result = signIn.completeProviderSignIn("$REDIRECT?state=${pending.state}&code=c")
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
    }

    private val linkedError = "Already+found+an+entry+for+username+Google_123"

    @Test
    fun aLinkedSignInErrorIsRetriedOnceThroughTheSheetWithTheSameProvider() = runTest {
        val rig = Rig()
        val first = rig.signIn.beginProviderSignIn(SignInProvider.Google).pending
        // The retry's callback is read with the state the retry saved, so the fake sheet answers it from the storage.
        val sheet =
            object : ProviderSheet {
                override suspend fun open(address: String): ProviderSheetResult {
                    rig.sheet.opened += address
                    return ProviderSheetResult.Callback(rig.callback(query(address).getValue("state"), "code" to "code-2"))
                }
            }
        val signIn = DefaultProviderSignIn(CONFIG, rig.pendingStorage, sheet, rig.cognito::adoptTokens, MockEngine { respond(tokenBody()) })
        val result = signIn.completeProviderSignIn(
            rig.callback(
                first.state,
                "error" to "invalid_request",
                "error_description" to linkedError,
            ),
        )
        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), result)
        val retried = query(rig.sheet.opened.single())
        assertEquals("Google", retried["identity_provider"])
        assertNotEquals(first.state, retried["state"])
        assertEquals(SessionState.SignedIn(USER_ID, EMAIL), rig.cognito.session.value)
    }

    private val startPageConfig = CONFIG.copy(startPage = "https://dev.example.com/sign-in-start.html")

    @Test
    fun withAStartPageTheAddressIsThePageWithTheSameParametersAfterTheHash() = runTest {
        val rig = Rig()
        val signIn = DefaultProviderSignIn(startPageConfig, rig.pendingStorage, rig.sheet, rig.cognito::adoptTokens)
        val start = signIn.beginProviderSignIn(SignInProvider.Google)
        assertTrue(start.address.startsWith("https://dev.example.com/sign-in-start.html#"))
        assertFalse(start.address.contains('?'))
        val fragment = start.address.substringAfter('#')
        val q = parseQueryString(fragment).entries().associate { it.key to it.value.single() }
        val names = listOf("response_type", "client_id", "redirect_uri", "scope")
        val more = listOf("identity_provider", "state", "code_challenge", "code_challenge_method")
        assertEquals((names + more).toSet(), q.keys)
        assertEquals(start.pending.state, q["state"])
        assertEquals(REDIRECT, q["redirect_uri"])
        // The same parameters as the direct form.
        val direct = rig.signIn.beginProviderSignIn(SignInProvider.Google).address.substringAfter('?')
        assertEquals(direct.split('&').map { it.substringBefore('=') }, fragment.split('&').map { it.substringBefore('=') })
    }

    @Test
    fun withoutAStartPageTheAddressIsTheAuthorizeAddress() = runTest {
        val start = Rig().signIn.beginProviderSignIn(SignInProvider.Apple)
        assertTrue(start.address.startsWith("https://auth.dev.example.com/oauth2/authorize?"))
        assertFalse(start.address.contains('#'))
    }

    @Test
    fun theRetryOpensTheAuthorizeAddressEvenWithAStartPage() = runTest {
        val rig = Rig(sheet = FakeSheet().then(ProviderSheetResult.Closed))
        val signIn = DefaultProviderSignIn(startPageConfig, rig.pendingStorage, rig.sheet, rig.cognito::adoptTokens)
        val first = signIn.beginProviderSignIn(SignInProvider.Google).pending
        signIn.completeProviderSignIn(rig.callback(first.state, "error" to "invalid_request", "error_description" to linkedError))
        val opened = rig.sheet.opened.single()
        assertTrue(opened.startsWith("https://auth.dev.example.com/oauth2/authorize?"), opened)
        assertFalse(opened.contains("sign-in-start"))
        assertTrue(rig.pendingStorage.read()!!.retry)
    }

    @Test
    fun theRetrysSheetResultsAreMappedAsForTheFirstSheet() = runTest {
        val cases =
            listOf(
                ProviderSheetResult.Closed to AuthError.ProviderCancelled,
                ProviderSheetResult.CouldNotOpen to AuthError.ProviderFailed,
            )
        for ((sheetResult, error) in cases) {
            val rig = Rig(sheet = FakeSheet().then(sheetResult))
            val first = rig.signIn.beginProviderSignIn(SignInProvider.Apple).pending
            val result =
                rig.signIn.completeProviderSignIn(
                    rig.callback(first.state, "error" to "invalid_request", "error_description" to linkedError),
                )
            assertEquals(AuthResult.Failure(error), result)
            assertEquals("SignInWithApple", query(rig.sheet.opened.single())["identity_provider"])
            assertTrue(rig.pendingStorage.read()!!.retry)
        }
    }

    @Test
    fun aRetrysCallbackIsHandledAsUsual() = runTest {
        val cancelled = Rig()
        val first = cancelled.signIn.beginProviderSignIn(SignInProvider.Google).pending
        val sheet =
            object : ProviderSheet {
                override suspend fun open(address: String) =
                    ProviderSheetResult.Callback(cancelled.callback(query(address).getValue("state"), "error" to "access_denied"))
            }
        val signIn = DefaultProviderSignIn(CONFIG, cancelled.pendingStorage, sheet, cancelled.cognito::adoptTokens)
        val result =
            signIn.completeProviderSignIn(cancelled.callback(first.state, "error" to "invalid_request", "error_description" to linkedError))
        assertEquals(AuthResult.Failure(AuthError.ProviderCancelled), result)
    }

    @Test
    fun aLinkedSignInErrorOnAPendingRetryIsProviderFailedNotAnotherRetry() = runTest {
        val rig = Rig()
        // The page reloaded: the retry flag comes from the storage.
        rig.pendingStorage.write(PendingProviderSignIn(SignInProvider.Google, "state-r", "verifier-r", retry = true))
        val result =
            rig.signIn.completeProviderSignIn(rig.callback("state-r", "error" to "invalid_request", "error_description" to linkedError))
        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
        assertTrue(rig.sheet.opened.isEmpty())
        assertNull(rig.pendingStorage.read())
    }

    @Test
    fun theFactoryNeedsTheClientOfTheCognitoFactory() = runTest {
        val real = CognitoClient(TEST_CONFIG, InMemoryTokenStorage())
        ProviderSignIn(real, CONFIG, InMemoryPendingProviderSignInStorage(), FakeSheet())
        val other =
            object : CognitoClient by real {}
        assertFailsWith<IllegalArgumentException> { ProviderSignIn(other, CONFIG, InMemoryPendingProviderSignInStorage(), FakeSheet()) }
    }

    @Test
    fun pendingSignInsNeverShowTheirSecrets() {
        val pending = PendingProviderSignIn(SignInProvider.Google, "state-secret", "verifier-secret")
        assertFalse("secret" in pending.toString())
    }
}
