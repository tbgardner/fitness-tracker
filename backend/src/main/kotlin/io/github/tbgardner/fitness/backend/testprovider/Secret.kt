package io.github.tbgardner.fitness.backend.testprovider

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject

/** The secret's JSON fields: `accessCode` (made by CDK) and `signingKey` (made by the stand-in at its first use). */
const val SECRET_ACCESS_CODE = "accessCode"
const val SECRET_SIGNING_KEY = "signingKey"

/** The secret `fiare/dev/test-provider` as a JSON text: the stand-in's role may read and write it, nothing else may write it. */
interface SecretStore {
    fun read(): String

    fun write(secretString: String)
}

/** What the stand-in needs from its secret. [toString] shows neither field. */
class ProviderSecret(val accessCode: String, val signingKey: SigningKey) {
    override fun toString(): String = "ProviderSecret()"

    companion object {
        /**
         * Reads the secret. When it has no signing key yet, makes one, writes it with the other fields kept, and reads again to use
         * what was stored. Two first uses at the very same moment can each keep their own key (the last write wins in the secret,
         * the other instance keeps the one it wrote): a token signed by the loser fails once, and the next cold start agrees.
         */
        fun load(store: SecretStore, generate: () -> SigningKey = SigningKey::generate): ProviderSecret {
            var fields = parse(store.read())
            if (fields.string(SECRET_SIGNING_KEY) == null) {
                val updated = buildJsonObject {
                    fields.forEach { (key, value) -> put(key, value) }
                    put(SECRET_SIGNING_KEY, JsonPrimitive(generate().encoded()))
                }
                store.write(updated.toString())
                fields = parse(store.read())
            }
            val accessCode = checkNotNull(fields.string(SECRET_ACCESS_CODE)) { "the secret has no $SECRET_ACCESS_CODE" }
            return ProviderSecret(accessCode, SigningKey.decode(checkNotNull(fields.string(SECRET_SIGNING_KEY))))
        }

        private fun parse(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject
    }
}
