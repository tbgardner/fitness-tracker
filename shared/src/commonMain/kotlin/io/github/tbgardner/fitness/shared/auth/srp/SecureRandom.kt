package io.github.tbgardner.fitness.shared.auth.srp

/** [size] bytes from the platform's cryptographic random number generator. */
internal expect fun secureRandomBytes(size: Int): ByteArray
