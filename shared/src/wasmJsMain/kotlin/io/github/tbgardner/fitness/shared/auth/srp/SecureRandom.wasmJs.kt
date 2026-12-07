@file:OptIn(ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.shared.auth.srp

// Web Crypto, in the browser and in Node (unit tests).
private fun randomByte(): Int = js("globalThis.crypto.getRandomValues(new Uint8Array(1))[0]")

internal actual fun secureRandomBytes(size: Int): ByteArray = ByteArray(size) { randomByte().toByte() }
