@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.app.auth

import io.github.tbgardner.fitness.app.BuildConfigurationValues
import io.github.tbgardner.fitness.app.ProviderCallback
import io.github.tbgardner.fitness.app.testProviders
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.PendingProviderSignIn
import io.github.tbgardner.fitness.shared.auth.PendingProviderSignInStorage
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import io.github.tbgardner.fitness.shared.auth.ProviderSignIn
import io.github.tbgardner.fitness.shared.auth.ProviderSignInConfig
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.awaitCancellation

private fun sessionGet(key: String): String? = js("globalThis.sessionStorage.getItem(key)")

private fun sessionSet(key: String, value: String): Unit = js("globalThis.sessionStorage.setItem(key, value)")

private fun sessionRemove(key: String): Unit = js("globalThis.sessionStorage.removeItem(key)")

private fun pageHref(): String = js("globalThis.location.href")

/** The page's own folder with a slash at the end (ARCH-007 D-6): the fallback return address, `<origin>/app/` when the app is served there. */
private fun pageFolder(): String = js("globalThis.location.origin + globalThis.location.pathname.replace(/[^/]*\$/, '')")

private fun pageSearch(): String = js("globalThis.location.search")

private fun pagePath(): String = js("globalThis.location.pathname")

private fun pageHash(): String = js("globalThis.location.hash")

private fun navigateTo(address: String): Unit = js("globalThis.location.assign(address)")

private fun replacePageAddress(address: String): Unit = js("globalThis.history.replaceState(null, '', address)")

/** A page restored from the browser's back-forward cache would still show the busy buttons: load it again. */
private fun reloadWhenRestored(): Unit =
    js("globalThis.addEventListener('pageshow', function (e) { if (e.persisted) globalThis.location.reload() })")

private const val PENDING_KEY = "fitness.auth.providerPending"
private const val START_KEY = "fitness.auth.providerStart"
private const val SIGN_UP = "signup"
private const val LOGIN = "login"
private const val PENDING_PARTS = 4

/**
 * The pending provider sign-in in the tab's session storage (ARCH-004 §3.1: on the web the state, the PKCE verifier and `retry`
 * survive the page leaving). State and verifier are URL-safe Base64, so `|` separates the parts.
 */
internal object SessionPendingProviderSignInStorage : PendingProviderSignInStorage {
    fun exists(): Boolean = sessionGet(PENDING_KEY) != null

    override suspend fun read(): PendingProviderSignIn? {
        val parts = sessionGet(PENDING_KEY)?.split('|') ?: return null
        if (parts.size != PENDING_PARTS) return null
        val provider = SignInProvider.entries.firstOrNull { it.name == parts[0] } ?: return null
        return PendingProviderSignIn(provider, state = parts[1], codeVerifier = parts[2], retry = parts[3] == "true")
    }

    override suspend fun write(pending: PendingProviderSignIn) {
        sessionSet(PENDING_KEY, listOf(pending.provider.name, pending.state, pending.codeVerifier, pending.retry).joinToString("|"))
    }

    override suspend fun clear() = sessionRemove(PENDING_KEY)
}

/** The web's provider sheet: a redirect follower. `open` leaves the page; the next callback reaches a new page load. */
internal object RedirectFollower : ProviderSheet {
    override suspend fun open(address: String): ProviderSheetResult {
        navigateTo(address)
        awaitCancellation()
    }
}

/** The query parameters a callback from Cognito carries, which the app removes from the address after the sign-in. */
private val CALLBACK_PARAMETERS = setOf("code", "state", "error", "error_description")

/** [query] (with its `?`) without the callback parameters; empty when nothing else is left. */
internal fun withoutCallbackParameters(query: String): String =
    query.removePrefix("?").split('&').filter { it.isNotEmpty() && it.substringBefore('=') !in CALLBACK_PARAMETERS }
        .joinToString("&").let { if (it.isEmpty()) "" else "?$it" }

/** True when [query] holds `state` and `code` (or `error`): the return of the sheet (ARCH-004 D-7). */
internal fun isProviderCallback(query: String): Boolean {
    val names = query.removePrefix("?").split('&').map { it.substringBefore('=') }
    return "state" in names && ("code" in names || "error" in names)
}

/**
 * The web wiring of the provider sign-in (PLAN-004/TASK-21, ARCH-004 D-1, D-7): the [launcher] navigates the whole page to the
 * authorize address; when the app starts with `code` and `state` in its address and a stored state, [callback] completes the
 * sign-in and the parameters leave the address. A callback with no stored state (a second use of the same address) signs nobody in.
 */
internal class WebProviderSignIn private constructor(
    val cognito: CognitoClient,
    val launcher: ProviderSignInLauncher,
    val callback: ProviderCallback?,
) {
    companion object {
        fun create(): WebProviderSignIn {
            val cognito =
                CognitoClient(
                    CognitoConfig(
                        region = BuildConfigurationValues.REGION,
                        userPoolId = BuildConfigurationValues.USER_POOL_ID,
                        appClientId = BuildConfigurationValues.APP_CLIENT_ID,
                    ),
                    SecureTokenStorage(),
                )
            val providerSignIn =
                ProviderSignIn(
                    cognito,
                    ProviderSignInConfig(
                        authDomain = BuildConfigurationValues.AUTH_DOMAIN,
                        clientId = BuildConfigurationValues.APP_CLIENT_ID,
                        redirectUri = BuildConfigurationValues.REDIRECT_URL.ifEmpty { pageFolder() },
                        identityProviderNames = identityProviderNames(),
                        startPage = signInStartPage(BuildConfigurationValues.AUTH_DOMAIN),
                    ),
                    SessionPendingProviderSignInStorage,
                    RedirectFollower,
                )
            reloadWhenRestored()
            val launcher =
                ProviderSignInLauncher { provider ->
                    navigateTo(providerSignIn.beginProviderSignIn(provider).address)
                    awaitCancellation()
                }
            return WebProviderSignIn(cognito, launcher, callbackOf(providerSignIn))
        }

        private fun identityProviderNames(): Map<SignInProvider, String> {
            if (!testProviders) return ProviderSignInConfig("", "", "").identityProviderNames
            return mapOf(SignInProvider.Apple to "TestApple", SignInProvider.Google to "TestGoogle")
        }

        private fun callbackOf(providerSignIn: ProviderSignIn): ProviderCallback? {
            val query = pageSearch()
            if (!isProviderCallback(query)) return null
            val address = pageHref()
            val fromSignUp = sessionGet(START_KEY) == SIGN_UP
            sessionRemove(START_KEY)
            // No stored state: the address was used already (or never began here). Nobody is signed in; the address is cleaned.
            if (!SessionPendingProviderSignInStorage.exists()) {
                removeCallbackParameters(query)
                return null
            }
            return ProviderCallback(fromSignUp) {
                try {
                    providerSignIn.completeProviderSignIn(address)
                } finally {
                    removeCallbackParameters(query)
                }
            }
        }

        private fun removeCallbackParameters(query: String) {
            replacePageAddress(pagePath() + withoutCallbackParameters(query) + pageHash())
        }

        /** Remembers the screen a provider sign-in starts from, for the page that comes back (CP-004/US-4.AC-3). */
        fun rememberStart(fromSignUp: Boolean) = sessionSet(START_KEY, if (fromSignUp) SIGN_UP else LOGIN)
    }
}
