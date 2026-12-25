package io.github.tbgardner.fitness.shared.auth

import io.github.tbgardner.fitness.shared.auth.srp.secureRandomBytes
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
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
 * It sits next to the Cognito client and leaves every password operation alone.
 */

/**
 * The configuration of the provider sign-in: stack outputs, not secrets (ARCH-004 §3.1 "Configuration").
 * [authDomain] is the host of the sign-in address, [redirectUri] the address the sheet returns to (D-7).
 */
data class ProviderSignInConfig(val authDomain: String, val appClientId: String, val redirectUri: String)

/** The providers, with the name Cognito knows each by. */
enum class IdentityProvider(val cognitoName: String) {
    Apple("SignInWithApple"),
    Google("Google"),
}

/** beginProviderSignIn's success: the [address] to open, and the [state] kept until the callback. */
data class ProviderSignInStart(val address: String, val state: String)

/** What is kept between beginProviderSignIn and the callback. */
class PendingProviderSignIn(val state: String, val verifier: String, val providerName: String)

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

/** What a callback means, before the one silent retry of D-3 is applied. Never public (SA-7). */
private sealed interface Step {
    data class Done(val result: AuthResult<AuthSuccess.SignedIn>) : Step

    /** D-3: open the sign-in address again, once. */
    data class Retry(val providerName: String) : Step
}

private val cancelled = Step.Done(AuthResult.Failure(AuthError.ProviderCancelled))
private val failed = Step.Done(AuthResult.Failure(AuthError.ProviderFailed))

/**
 * The provider sign-in of ARCH-004 §3.1. The HTTP [engine] is replaced in unit tests. An app creates one instance and keeps it:
 * each instance keeps its own HTTP client open.
 */
class ProviderSignIn internal constructor(
    private val config: ProviderSignInConfig,
    private val store: PendingProviderSignInStore,
    engine: HttpClientEngine?,
    private val signedIn: suspend (StoredTokens) -> Unit,
) {
    private val http by lazy {
        val configure: HttpClientConfig<*>.() -> Unit = {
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
        begin(providerName)

    private fun begin(providerName: String): ProviderSignInStart {
        val state = randomText(STATE_BYTES)
        val verifier = randomText(VERIFIER_BYTES)
        val challenge = base64Url(SHA256().digest(verifier.encodeToByteArray()))
        store.save(PendingProviderSignIn(state, verifier, providerName))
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

    /**
     * Completes the sign-in from the [callback] address: signed in, [AuthError.ProviderCancelled] or [AuthError.ProviderFailed].
     * For the one silent retry of D-3 the sign-in address is opened again through [open], which gives the next callback address,
     * or null when the sheet can't open or is closed (then the result is [AuthError.ProviderFailed]). The user sees nothing of it.
     * [open] is required, so that no caller can skip the retry.
     */
    suspend fun completeProviderSignIn(
        callback: String,
        open: suspend (address: String) -> String?,
    ): AuthResult<AuthSuccess.SignedIn> {
        val first = step(callback)
        if (first !is Step.Retry) return (first as Step.Done).result
        val next = open(begin(first.providerName).address) ?: return failed.result
        // The retry happens once: a second retry-worthy error is a failure.
        return when (val second = step(next)) {
            is Step.Done -> second.result
            is Step.Retry -> failed.result
        }
    }

    private suspend fun step(callback: String): Step {
        val pending = store.take() ?: return failed
        val parameters =
            try {
                Url(callback).parameters
            } catch (e: Exception) {
                return failed
            }
        if (parameters["state"] != pending.state) {
            // A stray callback must not end the sign-in in progress: keep it for the real one.
            store.save(pending)
            return failed
        }
        val error = parameters["error"]
        if (error != null) return failureOf(error, parameters["error_description"].orEmpty(), pending)
        val code = parameters["code"] ?: return failed
        val tokens = exchange(code, pending.verifier) ?: return failed
        signedIn(tokens)
        return Step.Done(AuthResult.Success(AuthSuccess.SignedIn))
    }

    private fun failureOf(error: String, description: String, pending: PendingProviderSignIn): Step = when {
        error == ACCESS_DENIED || USER_CANCELLED in description -> cancelled
        // D-3: only that error.
        LINKED_FIRST_SIGN_IN_ERROR in description -> Step.Retry(pending.providerName)
        else -> failed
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
