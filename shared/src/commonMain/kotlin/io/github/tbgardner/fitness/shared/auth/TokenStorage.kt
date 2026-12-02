package io.github.tbgardner.fitness.shared.auth

/** The Cognito tokens of a signed-in user. Its [toString] never shows a token (SPEC-001/NFR-8). */
class StoredTokens(val accessToken: String, val idToken: String, val refreshToken: String) {
    override fun equals(other: Any?): Boolean =
        other is StoredTokens && other.accessToken == accessToken && other.idToken == idToken && other.refreshToken == refreshToken

    override fun hashCode(): Int = (accessToken.hashCode() * 31 + idToken.hashCode()) * 31 + refreshToken.hashCode()

    override fun toString(): String = "StoredTokens(***)"
}

/**
 * Where the [CognitoClient] keeps the tokens, and the only place it keeps them (DES-001 §3.1 "Session", D-11). The apps use
 * platform secure storage (Android Keystore, iOS Keychain; on the web the access token in memory and the refresh token in
 * session storage); acceptance tests can use [InMemoryTokenStorage].
 */
interface TokenStorage {
    /** The stored tokens, or null when nothing is stored. */
    suspend fun read(): StoredTokens?

    suspend fun write(tokens: StoredTokens)

    /** Deletes the stored tokens. */
    suspend fun clear()
}

/** A [TokenStorage] that keeps the tokens in memory only, for tests. */
class InMemoryTokenStorage : TokenStorage {
    private var tokens: StoredTokens? = null

    override suspend fun read(): StoredTokens? = tokens

    override suspend fun write(tokens: StoredTokens) {
        this.tokens = tokens
    }

    override suspend fun clear() {
        tokens = null
    }
}
