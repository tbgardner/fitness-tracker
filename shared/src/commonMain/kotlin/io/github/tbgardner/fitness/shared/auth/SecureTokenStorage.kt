package io.github.tbgardner.fitness.shared.auth

/**
 * The platform's secure token storage (D-11). Each platform has its own constructor: Android takes a `Context` (Keystore),
 * iOS takes none (Keychain), and neither does the web (memory and local storage). The JVM target has no app, only the backend
 * and tests, so there it keeps the tokens in memory and writes them nowhere.
 */
expect class SecureTokenStorage : TokenStorage {
    override suspend fun read(): StoredTokens?

    override suspend fun write(tokens: StoredTokens)

    override suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean

    override suspend fun clear()
}
