package io.github.tbgardner.fitness.shared.auth

/**
 * The Cognito tokens of a signed-in user, with the identity the session publishes ([userId], the token's `sub`, and [email]),
 * so that a start-up needs no network. A storage that keeps only the refresh token across a restart (the web, D-11) gives back
 * empty [accessToken] and [idToken]; the client then refreshes them. Its [toString] never shows a value (SPEC-001/NFR-8).
 */
class StoredTokens(
    val accessToken: String,
    val idToken: String,
    val refreshToken: String,
    val userId: String = "",
    val email: String = "",
) {
    private val values get() = listOf(accessToken, idToken, refreshToken, userId, email)

    override fun equals(other: Any?): Boolean = other is StoredTokens && other.values == values

    override fun hashCode(): Int = values.hashCode()

    override fun toString(): String = "StoredTokens(***)"
}

/**
 * Where the [CognitoClient] keeps the tokens, and the only place it keeps them (DES-001 §3.1 "Session", D-11). The apps use
 * platform secure storage, [SecureTokenStorage] (Android Keystore, iOS Keychain; on the web the access token in memory and the
 * refresh token in local storage, with the end of the login, D-3); acceptance tests can use [InMemoryTokenStorage].
 */
interface TokenStorage {
    /** The stored tokens, or null when nothing is stored. */
    suspend fun read(): StoredTokens?

    /** Stores the tokens of a login. The web sets the end of the login (D-3) here. */
    suspend fun write(tokens: StoredTokens)

    /**
     * Stores the [tokens] of a refresh, which used the refresh token [usedRefreshToken] (ARCH-007 §3.1). It never moves the end
     * of a login, and keeps nothing when the stored refresh token is no longer the one that was used (the user logged out, or
     * another login replaced it). True when the tokens were kept.
     */
    suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean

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

    override suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean {
        if (this.tokens?.refreshToken != usedRefreshToken) return false
        this.tokens = tokens
        return true
    }

    override suspend fun clear() {
        tokens = null
    }
}
