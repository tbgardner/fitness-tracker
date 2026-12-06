package io.github.tbgardner.fitness.shared.auth.srp

import java.math.BigInteger
import java.util.Random
import kotlin.test.Test
import kotlin.test.assertEquals

/** The big-number arithmetic against java.math.BigInteger. */
class BigNumbersTest {
    private val random = Random(2026)

    private fun number(value: BigInteger, limbs: Int = 0) = numberOf(
        value.toByteArray().dropWhile {
            it == 0.toByte()
        }.toByteArray(),
        limbs,
    )

    private fun big(number: IntArray) = BigInteger(1, byteArrayOf(0) + bytesOf(number))

    @Test
    fun arithmeticMatchesBigInteger() {
        repeat(60) { i ->
            val bits = listOf(32, 64, 256, 1024, 3072)[i % 5]
            // Odd moduli with the top bit set, and one of all ones, which makes every carry happen.
            val modulus =
                if (i < 5) BigInteger.ONE.shiftLeft(bits) - BigInteger.ONE else BigInteger(bits, random).setBit(bits - 1).setBit(0)
            val arithmetic = Modulus(number(modulus))
            val size = number(modulus).size
            val a = if (i < 5) modulus - BigInteger.ONE else BigInteger(bits, random).mod(modulus)
            val b = if (i < 5) modulus - BigInteger.ONE else BigInteger(bits, random).mod(modulus)
            val exponent = BigInteger(256, random)

            assertEquals((a + b).mod(modulus), big(arithmetic.addMod(number(a, size), number(b, size))))
            assertEquals((a - b).mod(modulus), big(arithmetic.subtractMod(number(a, size), number(b, size))))
            assertEquals((b - a).mod(modulus), big(arithmetic.subtractMod(number(b, size), number(a, size))))
            assertEquals((a * b).mod(modulus), big(arithmetic.multiplyMod(number(a, size), number(b, size))))
            assertEquals(a.modPow(exponent, modulus), big(arithmetic.power(number(a, size), number(exponent))))
            assertEquals(a * b, big(multiply(number(a), number(b))))
            assertEquals(a + exponent, big(add(number(a), number(exponent))))
        }
    }

    /** Moduli close to 2^(32 × limbs), as the SRP prime is: the running sum then overflows into its top limb. */
    @Test
    fun multiplicationNearTheLimbBoundaryMatchesBigInteger() {
        repeat(20_000) {
            val bits = 32 * (1 + random.nextInt(4))
            val modulus = BigInteger.ONE.shiftLeft(bits) - BigInteger.valueOf(1L + 2 * random.nextInt(8))
            fun nearTheModulus() = modulus - BigInteger.ONE - BigInteger(random.nextInt(bits), random)
            val a = nearTheModulus()
            val b = nearTheModulus()
            val arithmetic = Modulus(number(modulus))

            assertEquals((a * b).mod(modulus), big(arithmetic.multiplyMod(number(a, bits / 32), number(b, bits / 32))))
        }
    }
}
