package io.github.tbgardner.fitness.shared.auth

/** No app runs on the JVM target: the tokens stay in memory and are never written anywhere. */
actual class SecureTokenStorage : TokenStorage {
    private val memory = InMemoryTokenStorage()

    actual override suspend fun read(): StoredTokens? = memory.read()

    actual override suspend fun write(tokens: StoredTokens) = memory.write(tokens)

    actual override suspend fun clear() = memory.clear()
}
