package io.github.tbgardner.fitness.shared.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val KEYSTORE = "AndroidKeyStore"
private const val KEY_ALIAS = "io.github.tbgardner.fitness.auth"
private const val TRANSFORMATION = "AES/GCM/NoPadding"
private const val IV_BYTES = 12
private const val TAG_BITS = 128
private const val FILE_NAME = "auth-tokens"

/**
 * The tokens encrypted with an AES-GCM key that never leaves the Android Keystore (D-11), in a private file that backups leave
 * out. A file that can't be decrypted (its key is gone) counts as nothing stored.
 */
actual class SecureTokenStorage(context: Context) : TokenStorage {
    private val storage = EncryptedTokenStorage(KeystoreValue(File(context.applicationContext.noBackupFilesDir, FILE_NAME)))

    actual override suspend fun read(): StoredTokens? = storage.read()

    actual override suspend fun write(tokens: StoredTokens) = storage.write(tokens)

    actual override suspend fun update(tokens: StoredTokens, usedRefreshToken: String) = storage.update(tokens, usedRefreshToken)

    actual override suspend fun clear() = storage.clear()
}

private class KeystoreValue(file: File) : SecureValue {
    private val file = AtomicFile(file)

    override fun read(): ByteArray? {
        val stored =
            try {
                file.readFully()
            } catch (e: FileNotFoundException) {
                return null
            }
        if (stored.size <= IV_BYTES) return null
        return try {
            existingKey()?.let { decrypt(stored, it) }
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: ProviderException) {
            null
        } catch (e: IOException) {
            // KeyStore.load
            null
        }
    }

    override fun write(value: ByteArray) {
        val encrypted =
            try {
                encrypt(value, existingKey() ?: newKey())
            } catch (e: GeneralSecurityException) {
                encryptWithAFreshKey(value)
            } catch (e: ProviderException) {
                encryptWithAFreshKey(value)
            }
        val stream = file.startWrite()
        try {
            stream.write(encrypted)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    override fun delete() = file.delete()

    private fun keyStore(): KeyStore = KeyStore.getInstance(KEYSTORE).apply { load(null) }

    private fun existingKey(): SecretKey? = keyStore().getKey(KEY_ALIAS, null) as? SecretKey

    private fun decrypt(stored: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, stored, 0, IV_BYTES))
        return cipher.doFinal(stored, IV_BYTES, stored.size - IV_BYTES)
    }

    private fun encrypt(value: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        return cipher.iv + cipher.doFinal(value)
    }

    /** For a key that can't be used any more: it is replaced, once. What it encrypted is about to be overwritten. */
    private fun encryptWithAFreshKey(value: ByteArray): ByteArray {
        keyStore().deleteEntry(KEY_ALIAS)
        return encrypt(value, newKey())
    }

    private fun newKey(): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }
}
