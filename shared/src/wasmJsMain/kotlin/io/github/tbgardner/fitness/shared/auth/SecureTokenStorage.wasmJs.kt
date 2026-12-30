@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.auth

import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days

/** How long a login is remembered, counted from the login (CP-007/BR-2, D-3). The one place that says it. */
internal val LOGIN_LIFETIME: Duration = 30.days

/**
 * On the web (D-3): the access token and the ID token stay in memory; the refresh token goes to the browser's local storage,
 * with the user id and email, and with the end of the login, [LOGIN_LIFETIME] after it was written. The end is written last
 * and removed first, so it never stands without a login. A read at or after the end, or without one, clears the login.
 */
actual class SecureTokenStorage internal constructor(private val web: WebStore, private val clock: Clock) : TokenStorage {
    constructor() : this(BrowserLocalStorage, Clock.System)

    private var accessToken = ""
    private var idToken = ""

    actual override suspend fun read(): StoredTokens? {
        val refreshToken = web.get(REFRESH_TOKEN_KEY)
        val endsAt = web.get(ENDS_AT_KEY)?.toLongOrNull()
        if (refreshToken == null || endsAt == null || clock.now().toEpochMilliseconds() >= endsAt) {
            // No login: the tokens in memory go too, also when every key is gone already (a log-out in another tab, D-4).
            accessToken = ""
            idToken = ""
            if (refreshToken != null || endsAt != null || web.get(USER_ID_KEY) != null || web.get(EMAIL_KEY) != null) clear()
            return null
        }
        return StoredTokens(accessToken, idToken, refreshToken, web.get(USER_ID_KEY).orEmpty(), web.get(EMAIL_KEY).orEmpty())
    }

    actual override suspend fun write(tokens: StoredTokens) {
        web.remove(ENDS_AT_KEY)
        try {
            web.set(REFRESH_TOKEN_KEY, tokens.refreshToken)
            web.set(USER_ID_KEY, tokens.userId)
            web.set(EMAIL_KEY, tokens.email)
            web.set(ENDS_AT_KEY, (clock.now() + LOGIN_LIFETIME).toEpochMilliseconds().toString())
        } catch (e: Throwable) {
            // A storage that can't be written (full, or closed to the page): no half of a login stays.
            runCatching { clear() }
            throw e
        }
        accessToken = tokens.accessToken
        idToken = tokens.idToken
    }

    actual override suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean {
        // read() also clears a login that has ended.
        if (read()?.refreshToken != usedRefreshToken) return false
        web.set(REFRESH_TOKEN_KEY, tokens.refreshToken)
        web.set(USER_ID_KEY, tokens.userId)
        web.set(EMAIL_KEY, tokens.email)
        accessToken = tokens.accessToken
        idToken = tokens.idToken
        return true
    }

    actual override suspend fun clear() {
        accessToken = ""
        idToken = ""
        // The end first: it never stands without a login.
        listOf(ENDS_AT_KEY, REFRESH_TOKEN_KEY, USER_ID_KEY, EMAIL_KEY).forEach(web::remove)
    }

    internal companion object {
        const val REFRESH_TOKEN_KEY = "fitness.auth.refreshToken"
        const val USER_ID_KEY = "fitness.auth.userId"
        const val EMAIL_KEY = "fitness.auth.email"
        const val ENDS_AT_KEY = "fitness.auth.endsAt"
    }
}

/** A key-value store of the browser. */
internal interface WebStore {
    fun get(key: String): String?

    fun set(key: String, value: String)

    fun remove(key: String)
}

private fun localGet(key: String): String? = js("globalThis.localStorage.getItem(key)")

private fun localSet(key: String, value: String): Unit = js("globalThis.localStorage.setItem(key, value)")

private fun localRemove(key: String): Unit = js("globalThis.localStorage.removeItem(key)")

private object BrowserLocalStorage : WebStore {
    override fun get(key: String): String? = localGet(key)

    override fun set(key: String, value: String) = localSet(key, value)

    override fun remove(key: String) = localRemove(key)
}
