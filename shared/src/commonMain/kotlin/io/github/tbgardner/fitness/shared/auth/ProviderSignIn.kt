package io.github.tbgardner.fitness.shared.auth

import io.github.tbgardner.fitness.shared.auth.srp.secureRandomBytes
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Url
import io.ktor.http.content.ByteArrayContent
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.kotlincrypto.hash.sha2.SHA256
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64

/*
 * Provider sign-in of ARCH-004 §3.1 and D-1, D-3, D-7: Cognito's authorization-code flow with PKCE at the user pool's domain.
 * It sits next to the Cognito client and leaves every password operation alone. It adds only new code: AuthError and the
 * CognitoClient interface are unchanged here (see ProviderSignInResult).
 */

/**
 * The configuration of the provider sign-in: stack outputs, not secrets (ARCH-004 §3.1 "Configuration").
 * [authDomain] is the host of the sign-in address, [redirectUri] the address the sheet returns to (D-7).
 */
data class ProviderSignInConfig(val authDomain: String, val appClientId: String, val redirectUri: String)

/** The providers, with the name Cognito knows each by. [cognitoName] of a dev build's stand-in is given to [ProviderSignIn.beginProviderSignIn]. */
enum class IdentityProvider(val cognitoName: String) {
    Apple("SignInWithApple"),
    Google("Google"),
}

/** beginProviderSignIn's success: the [address] to open, and the [state] kept until the callback. */
data class ProviderSignInStart(val address: String, val state: String)

/**
 * The result of completeProviderSignIn (ARCH-004 §3.1). [Cancelled] and [Failed] are the cases *ProviderCancelled* and
 * *ProviderFailed* of the auth errors; they are a type of their own until the auth error set moves to the new contract.
 */
sealed interface ProviderSignInResult {
    /** Tokens are stored and the session is signed in. */
    data object SignedIn : ProviderSignInResult

    /** The user cancelled at the provider. */
    data object Cancelled : ProviderSignInResult

    /** The sign-in failed, for any other reason. */
    data object Failed : ProviderSignInResult

    /** The one silent retry of D-3: open [start] again, without showing anything to the user. */
    data class Retry(val start: ProviderSignInStart) : ProviderSignInResult
}

/** What is kept between beginProviderSignIn and the callback. */
class PendingProviderSignIn(val state: String, val verifier: String, val providerName: String, val retried: Boolean)

/** Where the pending sign-in is kept: memory on mobile, session storage on the web (ARCH-004 §3.1). */
interface PendingProviderSignInStore {
    fun save(pending: PendingProviderSignIn)

    /** Returns what was saved and forgets it; null when nothing is saved. */
    fun take(): PendingProviderSignIn?
}

/** A [PendingProviderSignInStore] in memory. */
class InMemoryPendingProviderSignInStore : PendingProviderSignInStore {
    private var pending: PendingProviderSignIn? = null

    override fun save(pending: PendingProviderSignIn) {
        this.pending = pending
    }

    override fun take(): PendingProviderSignIn? = pending.also { pending = null }
}

/** The text of Cognito's error for the first sign-in after a link (ARCH-004 D-3, §13 risk 2: assumed, pinned by the first integration test). */
internal const val LINKED_FIRST_SIGN_IN_ERROR = "Already found an entry for username"

private const val USER_CANCELLED = "user_cancelled_authorize"
private const val ACCESS_DENIED = "access_denied"
private const val SCOPE = "openid email aws.cognito.signin.user.admin"
private const val REQUEST_TIMEOUT_MILLIS = 30_000L
private const val STATE_BYTES = 16
private const val VERIFIER_BYTES = 32

/**
 * Creates the provider sign-in. The tokens are stored through the token storage of [client] and its session becomes signed in, as
 * after signIn; [client] must be the one [CognitoClient] creates.
 */
fun ProviderSignIn(
    config: ProviderSignInConfig,
    client: CognitoClient,
    store: PendingProviderSignInStore = InMemoryPendingProviderSignInStore(),
    engine: HttpClientEngine? = null,
): ProviderSignIn {
    require(client is DefaultCognitoClient) { "The provider sign-in needs the client that CognitoClient() creates" }
    return ProviderSignIn(config, store, engine) { client.signedInWith(it) }
}

/** The provider sign-in of ARCH-004 §3.1. The HTTP [engine] is replaced in unit tests. */
class ProviderSignIn internal constructor(
    private val config: ProviderSignInConfig,
    private val store: PendingProviderSignInStore,
    engine: HttpClientEngine?,
    private val signedIn: suspend (StoredTokens) -> Unit,
) {
    private val http by lazy {
        val configure: io.ktor.client.HttpClientConfig<*>.() -> Unit = {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS }
        }
        if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
    }

    /**
     * Builds the address to open for [provider] and keeps the state and the PKCE verifier. [providerName] replaces the Cognito
     * name of the provider (a dev build's stand-in, ARCH-004 D-8).
     */
    fun beginProviderSignIn(provider: IdentityProvider, providerName: String = provider.cognitoName): ProviderSignInStart =
        begin(providerName, retried = false)

    private fun begin(providerName: String, retried: Boolean): ProviderSignInStart {
        val state = randomText(STATE_BYTES)
        val verifier = randomText(VERIFIER_BYTES)
        val challenge = base64Url(SHA256().digest(verifier.encodeToByteArray()))
        store.save(PendingProviderSignIn(state, verifier, providerName, retried))
        val query =
            listOf(
                "response_type" to "code",
                "client_id" to config.appClientId,
                "redirect_uri" to config.redirectUri,
                "scope" to SCOPE,
                "identity_provider" to providerName,
                "state" to state,
                "code_challenge" to challenge,
                "code_challenge_method" to "S256",
            ).joinToString("&") { (name, value) -> "$name=${value.encodeURLParameter()}" }
        return ProviderSignInStart("https://${config.authDomain}/oauth2/authorize?$query", state)
    }

    /** Completes the sign-in from the [callback] address. */
    suspend fun completeProviderSignIn(callback: String): ProviderSignInResult {
        val pending = store.take() ?: return ProviderSignInResult.Failed
        val parameters =
            try {
                Url(callback).parameters
            } catch (e: Exception) {
                return ProviderSignInResult.Failed
            }
        if (parameters["state"] != pending.state) return ProviderSignInResult.Failed
        val error = parameters["error"]
        if (error != null) return failureOf(error, parameters["error_description"].orEmpty(), pending)
        val code = parameters["code"] ?: return ProviderSignInResult.Failed
        val tokens = exchange(code, pending.verifier) ?: return ProviderSignInResult.Failed
        signedIn(tokens)
        return ProviderSignInResult.SignedIn
    }

    private fun failureOf(error: String, description: String, pending: PendingProviderSignIn): ProviderSignInResult = when {
        error == ACCESS_DENIED || USER_CANCELLED in description -> ProviderSignInResult.Cancelled
        // D-3: only that error, and only once.
        LINKED_FIRST_SIGN_IN_ERROR in description && !pending.retried ->
            ProviderSignInResult.Retry(begin(pending.providerName, retried = true))
        else -> ProviderSignInResult.Failed
    }

    /** The token call; null when it fails in any way. */
    private suspend fun exchange(code: String, verifier: String): StoredTokens? {
        val body =
            listOf(
                "grant_type" to "authorization_code",
                "client_id" to config.appClientId,
                "code" to code,
                "redirect_uri" to config.redirectUri,
                "code_verifier" to verifier,
            ).joinToString("&") { (name, value) -> "$name=${value.encodeURLParameter()}" }
        val answer =
            try {
                val response =
                    http.post("https://${config.authDomain}/oauth2/token") {
                        setBody(ByteArrayContent(body.encodeToByteArray(), ContentType.Application.FormUrlEncoded))
                    }
                if (!response.status.isSuccess()) return null
                Json.parseToJsonElement(response.bodyAsText()).jsonObject
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                return null
            } catch (e: Throwable) {
                return null
            }
        return tokensOf(answer)
    }

    private fun tokensOf(answer: JsonObject): StoredTokens? {
        val accessToken = answer.string("access_token") ?: return null
        val idToken = answer.string("id_token") ?: return null
        val refreshToken = answer.string("refresh_token") ?: return null
        val claims = jwtClaims(idToken)
        val userId = claims?.string("sub") ?: return null
        return StoredTokens(accessToken, idToken, refreshToken, userId, claims.string("email").orEmpty())
    }

    private fun randomText(bytes: Int): String = base64Url(secureRandomBytes(bytes))

    private fun base64Url(bytes: ByteArray): String = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).encode(bytes)
}
