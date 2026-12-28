package io.github.tbgardner.fitness.shared.auth

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** One value kept by the platform's secure store: the Android Keystore or the iOS Keychain protects it at rest. */
internal interface SecureValue {
    fun read(): ByteArray?

    fun write(value: ByteArray)

    fun delete()
}

/** Keeps all the tokens as one [SecureValue], and nowhere else. */
internal class EncryptedTokenStorage(private val value: SecureValue) : TokenStorage {
    override suspend fun read(): StoredTokens? {
        val bytes = value.read() ?: return null
        val json =
            try {
                Json.parseToJsonElement(bytes.decodeToString()).jsonObject
            } catch (e: IllegalArgumentException) {
                return null
            }
        return StoredTokens(
            accessToken = json.string("accessToken") ?: return null,
            idToken = json.string("idToken") ?: return null,
            refreshToken = json.string("refreshToken") ?: return null,
            userId = json.string("userId").orEmpty(),
            email = json.string("email").orEmpty(),
        )
    }

    override suspend fun write(tokens: StoredTokens) {
        val json =
            buildJsonObject {
                put("accessToken", tokens.accessToken)
                put("idToken", tokens.idToken)
                put("refreshToken", tokens.refreshToken)
                put("userId", tokens.userId)
                put("email", tokens.email)
            }
        value.write(json.toString().encodeToByteArray())
    }

    override suspend fun update(tokens: StoredTokens, usedRefreshToken: String): Boolean {
        if (read()?.refreshToken != usedRefreshToken) return false
        write(tokens)
        return true
    }

    override suspend fun clear() = value.delete()
}
