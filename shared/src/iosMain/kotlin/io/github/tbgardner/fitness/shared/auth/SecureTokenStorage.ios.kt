@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package io.github.tbgardner.fitness.shared.auth

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleWhenUnlockedThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

private const val SERVICE = "io.github.tbgardner.fitness.auth"
private const val ACCOUNT = "tokens"

/** The tokens in one iOS Keychain item (D-11), readable while the device is unlocked and never moved to another device. */
actual class SecureTokenStorage : TokenStorage {
    private val storage = EncryptedTokenStorage(KeychainValue)

    actual override suspend fun read(): StoredTokens? = storage.read()

    actual override suspend fun write(tokens: StoredTokens) = storage.write(tokens)

    actual override suspend fun update(tokens: StoredTokens, usedRefreshToken: String) = storage.update(tokens, usedRefreshToken)

    actual override suspend fun clear() = storage.clear()
}

private object KeychainValue : SecureValue {
    override fun read(): ByteArray? = memScoped {
        val result = alloc<CFTypeRefVar>()
        val status = withItem(kSecReturnData to kCFBooleanTrue) { SecItemCopyMatching(it, result.ptr) }
        if (status == errSecItemNotFound) return null
        check(status == errSecSuccess) { "Keychain read failed: $status" }
        (CFBridgingRelease(result.value) as? NSData)?.toByteArray()
    }

    // Updated in place where it exists, so that writing never depends on deleting.
    override fun write(value: ByteArray) {
        val data = CFBridgingRetain(value.toData())
        try {
            var status = withDictionary(kSecValueData to data) { changes -> withItem { SecItemUpdate(it, changes) } }
            if (status == errSecItemNotFound) {
                status =
                    withItem(kSecValueData to data, kSecAttrAccessible to kSecAttrAccessibleWhenUnlockedThisDeviceOnly) {
                        SecItemAdd(it, null)
                    }
            }
            check(status == errSecSuccess) { "Keychain write failed: $status" }
        } finally {
            CFRelease(data)
        }
    }

    override fun delete() {
        val status = withItem { SecItemDelete(it) }
        check(status == errSecSuccess || status == errSecItemNotFound) { "Keychain delete failed: $status" }
    }

    /** Runs [block] with the query for the one token item, plus [more] attributes. */
    private fun <T> withItem(vararg more: Pair<CFTypeRef?, CFTypeRef?>, block: (CFDictionaryRef?) -> T): T {
        val service = CFBridgingRetain(SERVICE)
        val account = CFBridgingRetain(ACCOUNT)
        try {
            return withDictionary(
                kSecClass to kSecClassGenericPassword,
                kSecAttrService to service,
                kSecAttrAccount to account,
                *more,
                block = block,
            )
        } finally {
            CFRelease(service)
            CFRelease(account)
        }
    }

    private fun <T> withDictionary(vararg entries: Pair<CFTypeRef?, CFTypeRef?>, block: (CFDictionaryRef?) -> T): T {
        val dictionary =
            CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        try {
            entries.forEach { (key, value) -> CFDictionarySetValue(dictionary, key, value) }
            return block(dictionary)
        } finally {
            CFRelease(dictionary)
        }
    }

    private fun ByteArray.toData(): NSData =
        if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

    private fun NSData.toByteArray(): ByteArray {
        val bytes = ByteArray(length.toInt())
        if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
        return bytes
    }
}
