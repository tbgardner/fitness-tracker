package io.github.tbgardner.fitness.shared.auth

import io.github.tbgardner.fitness.shared.auth.srp.secureRandomBytes
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.http.parameters
import io.ktor.http.parseQueryString
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.kotlincrypto.hash.sha2.SHA256
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.encoding.Base64

private const val SCOPE = "openid email aws.cognito.signin.user.admin"
private const val REQUEST_TIMEOUT_MILLIS = 30_000L
private const val STATE_BYTES = 16
private const val VERIFIER_BYTES = 32

private const val ACCESS_DENIED = "access_denied"
private const val USER_CANCELLED = "user_cancelled_authorize"

/**
 * The text of the error Cognito gives for the first sign-in of a linked identity (ARCH-004 D-3). ASSUMPTION, not yet pinned
 * (ARCH-004 §13, risk 2): the first integration test of the task that links accounts pins the real text.
 */
internal const val LINKED_SIGN_IN_ERROR_TEXT = "Already found an entry for username"

private val base64Url = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)

/** The PKCE `S256` challenge of [verifier]: the unpadded URL-safe Base64 of its SHA-256 (RFC 7636). */
internal fun pkceChallenge(verifier: String): String = base64Url.encode(SHA256().digest(verifier.encodeToByteArray()))

/** The [ProviderSignIn] of ARCH-004 §3.1. [engine] is replaced in unit tests; [adopt] stores the tokens and signs the session in. */
internal class DefaultProviderSignIn(
    private val config: ProviderSignInConfig,
    private val pendingStorage: PendingProviderSignInStorage,
    private val sheet: ProviderSheet,
    private val adopt: suspend (StoredTokens) -> Unit,
    engine: HttpClientEngine? = null,
) : ProviderSignIn {
    private val http by lazy {
        val configure: HttpClientConfig<*>.() -> Unit = {
            expectSuccess = false
            followRedirects = false
            install(HttpTimeout) { requestTimeoutMillis = REQUEST_TIMEOUT_MILLIS }
        }
        if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
    }

    override suspend fun beginProviderSignIn(provider: SignInProvider): ProviderSignInStart {
        val begun = begin(provider, retry = false)
        // D-11: through the start page when there is one; its parameters follow `#`, so they reach no server.
        val startPage = config.startPage
        val address = if (startPage == null) begun.authorizeAddress else "$startPage#${begun.query}"
        return ProviderSignInStart(address, begun.pending)
    }

    private class Begun(val pending: PendingProviderSignIn, val query: String, val authorizeAddress: String)

    private suspend fun begin(provider: SignInProvider, retry: Boolean): Begun {
        val pending =
            PendingProviderSignIn(
                provider = provider,
                state = base64Url.encode(secureRandomBytes(STATE_BYTES)),
                codeVerifier = base64Url.encode(secureRandomBytes(VERIFIER_BYTES)),
                retry = retry,
            )
        pendingStorage.write(pending)
        val query =
            listOf(
                "response_type" to "code",
                "client_id" to config.clientId,
                "redirect_uri" to config.redirectUri,
                "scope" to SCOPE,
                "identity_provider" to config.identityProviderNames.getValue(provider),
                "state" to pending.state,
                "code_challenge" to pkceChallenge(pending.codeVerifier),
                "code_challenge_method" to "S256",
            ).joinToString("&") { (name, value) -> "$name=${value.encodeURLParameter()}" }
        return Begun(pending, query, "https://${config.authDomain}/oauth2/authorize?$query")
    }

    override suspend fun completeProviderSignIn(callback: String): AuthResult<AuthSuccess.SignedIn> {
        val pending = pendingStorage.read() ?: return failed(AuthError.ProviderFailed)
        val query = parseQueryString(callback.substringBefore('#').substringAfter('?', ""))
        // Another state: the callback is not for this sign-in. Nothing is stored and the pending sign-in stays.
        if (query["state"] != pending.state) return failed(AuthError.ProviderFailed)
        pendingStorage.clear()
        val error = query["error"]
        if (error != null) return callbackError(pending, error, query["error_description"].orEmpty())
        val code = query["code"] ?: return failed(AuthError.ProviderFailed)
        return exchange(code, pending)
    }

    private suspend fun callbackError(
        pending: PendingProviderSignIn,
        error: String,
        description: String,
    ): AuthResult<AuthSuccess.SignedIn> = when {
        error == ACCESS_DENIED || USER_CANCELLED in description -> failed(AuthError.ProviderCancelled)
        LINKED_SIGN_IN_ERROR_TEXT in description && !pending.retry -> retry(pending.provider)
        else -> failed(AuthError.ProviderFailed)
    }

    /** The one silent retry of D-3: a new sign-in with the same provider, marked `retry`, at the authorize address (never the start page) through the sheet. */
    private suspend fun retry(provider: SignInProvider): AuthResult<AuthSuccess.SignedIn> =
        when (val opened = sheet.open(begin(provider, retry = true).authorizeAddress)) {
            is ProviderSheetResult.Callback -> completeProviderSignIn(opened.address)
            ProviderSheetResult.Closed -> failed(AuthError.ProviderCancelled)
            ProviderSheetResult.CouldNotOpen -> failed(AuthError.ProviderFailed)
        }

    private suspend fun exchange(code: String, pending: PendingProviderSignIn): AuthResult<AuthSuccess.SignedIn> {
        val tokens =
            try {
                val response =
                    http.submitForm(
                        "https://${config.authDomain}/oauth2/token",
                        parameters {
                            append("grant_type", "authorization_code")
                            append("client_id", config.clientId)
                            append("code", code)
                            append("redirect_uri", config.redirectUri)
                            append("code_verifier", pending.codeVerifier)
                        },
                    )
                if (!response.status.isSuccess()) return failed(AuthError.ProviderFailed)
                tokensOf(Json.parseToJsonElement(response.bodyAsText()).jsonObject)
            } catch (e: CancellationException) {
                currentCoroutineContext().ensureActive()
                return failed(AuthError.ProviderFailed)
            } catch (e: Throwable) {
                // No network, an unreadable answer, or the JS engine's Error for a failed fetch.
                return failed(AuthError.ProviderFailed)
            } ?: return failed(AuthError.ProviderFailed)
        adopt(tokens)
        return AuthResult.Success(AuthSuccess.SignedIn)
    }

    private fun tokensOf(answer: JsonObject): StoredTokens? {
        val accessToken = answer.string("access_token") ?: return null
        val idToken = answer.string("id_token") ?: return null
        val refreshToken = answer.string("refresh_token") ?: return null
        val claims = jwtClaims(idToken) ?: return null
        val userId = claims.string("sub") ?: return null
        val email = claims.string("email") ?: return null
        return StoredTokens(accessToken, idToken, refreshToken, userId, email)
    }

    private fun failed(error: AuthError) = AuthResult.Failure(error)
}
