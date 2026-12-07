@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.auth

/**
 * On the web (D-11): the access token and the ID token stay in memory; the refresh token goes to the tab's session storage,
 * with the user id and email, which the session shows after a page reload and which are not tokens.
 */
actual class SecureTokenStorage internal constructor(private val web: WebStore) : TokenStorage {
    constructor() : this(BrowserSessionStorage)

    private var accessToken = ""
    private var idToken = ""

    actual override suspend fun read(): StoredTokens? {
        val refreshToken = web.get(REFRESH_TOKEN_KEY) ?: return null
        return StoredTokens(accessToken, idToken, refreshToken, web.get(USER_ID_KEY).orEmpty(), web.get(EMAIL_KEY).orEmpty())
    }

    actual override suspend fun write(tokens: StoredTokens) {
        accessToken = tokens.accessToken
        idToken = tokens.idToken
        web.set(REFRESH_TOKEN_KEY, tokens.refreshToken)
        web.set(USER_ID_KEY, tokens.userId)
        web.set(EMAIL_KEY, tokens.email)
    }

    actual override suspend fun clear() {
        accessToken = ""
        idToken = ""
        listOf(REFRESH_TOKEN_KEY, USER_ID_KEY, EMAIL_KEY).forEach(web::remove)
    }

    internal companion object {
        const val REFRESH_TOKEN_KEY = "fitness.auth.refreshToken"
        const val USER_ID_KEY = "fitness.auth.userId"
        const val EMAIL_KEY = "fitness.auth.email"
    }
}

/** A key-value store of the browser. */
internal interface WebStore {
    fun get(key: String): String?

    fun set(key: String, value: String)

    fun remove(key: String)
}

private fun sessionGet(key: String): String? = js("globalThis.sessionStorage.getItem(key)")

private fun sessionSet(key: String, value: String): Unit = js("globalThis.sessionStorage.setItem(key, value)")

private fun sessionRemove(key: String): Unit = js("globalThis.sessionStorage.removeItem(key)")

private object BrowserSessionStorage : WebStore {
    override fun get(key: String): String? = sessionGet(key)

    override fun set(key: String, value: String) = sessionSet(key, value)

    override fun remove(key: String) = sessionRemove(key)
}
