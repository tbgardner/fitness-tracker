package io.github.tbgardner.fitness.shared.auth.srp

/*
 * The big-number arithmetic SRP needs (D-11), written here because commonMain has no BigInteger. A number is an IntArray of
 * unsigned 32-bit limbs, least significant first. Only the client's own values go through it, on the user's own device.
 */

private const val LIMB_BITS = 32
private const val LIMB_BYTES = 4
private const val LIMB_MASK = 0xffffffffuL

private fun Int.unsigned(): ULong = toUInt().toULong()

/** The number written big-endian in [bytes], in at least [limbs] limbs. */
internal fun numberOf(bytes: ByteArray, limbs: Int = 0): IntArray {
    val number = IntArray(maxOf(limbs, (bytes.size + LIMB_BYTES - 1) / LIMB_BYTES, 1))
    for (i in bytes.indices) {
        val fromEnd = bytes.size - 1 - i
        number[fromEnd / LIMB_BYTES] = number[fromEnd / LIMB_BYTES] or ((bytes[i].toInt() and 0xff) shl (8 * (fromEnd % LIMB_BYTES)))
    }
    return number
}

/** The shortest big-endian bytes of [number]; empty for zero. */
internal fun bytesOf(number: IntArray): ByteArray {
    val all = ByteArray(number.size * LIMB_BYTES) { i ->
        val fromEnd = number.size * LIMB_BYTES - 1 - i
        (number[fromEnd / LIMB_BYTES] ushr (8 * (fromEnd % LIMB_BYTES))).toByte()
    }
    val first = all.indexOfFirst { it != 0.toByte() }
    return if (first < 0) ByteArray(0) else all.copyOfRange(first, all.size)
}

internal fun isZero(number: IntArray): Boolean = number.all { it == 0 }

/** -1, 0 or 1 as [a] is less than, equal to or greater than [b]. */
internal fun compare(a: IntArray, b: IntArray): Int {
    for (i in maxOf(a.size, b.size) - 1 downTo 0) {
        val x = a.getOrElse(i) { 0 }.toUInt()
        val y = b.getOrElse(i) { 0 }.toUInt()
        if (x != y) return if (x < y) -1 else 1
    }
    return 0
}

/** [a] + [b], one limb longer than the longer of them. */
internal fun add(a: IntArray, b: IntArray): IntArray {
    val sum = IntArray(maxOf(a.size, b.size) + 1)
    var carry = 0uL
    for (i in sum.indices) {
        val t = a.getOrElse(i) { 0 }.unsigned() + b.getOrElse(i) { 0 }.unsigned() + carry
        sum[i] = t.toInt()
        carry = t shr LIMB_BITS
    }
    return sum
}

/** [a] × [b]. */
internal fun multiply(a: IntArray, b: IntArray): IntArray {
    val product = IntArray(a.size + b.size)
    for (i in a.indices) {
        var carry = 0uL
        for (j in b.indices) {
            val t = a[i].unsigned() * b[j].unsigned() + product[i + j].unsigned() + carry
            product[i + j] = t.toInt()
            carry = t shr LIMB_BITS
        }
        product[i + b.size] = carry.toInt()
    }
    return product
}

/** Subtracts [b] from [a] in place, modulo 2^(32 × a.size). */
private fun subtractInPlace(a: IntArray, b: IntArray) {
    var borrow = 0uL
    for (i in a.indices) {
        val t = a[i].unsigned() - b.getOrElse(i) { 0 }.unsigned() - borrow
        a[i] = t.toInt()
        borrow = if (t > LIMB_MASK) 1uL else 0uL
    }
}

/** Arithmetic modulo the odd number [modulus] with Montgomery multiplication. Operands must be less than the modulus. */
internal class Modulus(private val modulus: IntArray) {
    private val size = modulus.size

    // -modulus^-1 mod 2^32 by Newton's iteration: each step doubles the number of correct low bits.
    private val inverse: UInt = run {
        val low = modulus[0].toUInt()
        var x = low
        repeat(4) { x *= 2u - low * x }
        0u - x
    }

    // R^2 mod modulus, with R = 2^(32 × size): 1 doubled 64 × size times.
    private val rSquared: IntArray = run {
        var x = IntArray(size).also { it[0] = 1 }
        repeat(2 * LIMB_BITS * size) { x = addMod(x, x) }
        x
    }

    fun addMod(a: IntArray, b: IntArray): IntArray {
        val sum = add(a, b)
        if (compare(sum, modulus) >= 0) subtractInPlace(sum, modulus)
        return sum.copyOf(size)
    }

    fun subtractMod(a: IntArray, b: IntArray): IntArray {
        val difference = a.copyOf(size + 1)
        if (compare(a, b) < 0) {
            val raised = add(a.copyOf(size), modulus)
            raised.copyInto(difference)
        }
        subtractInPlace(difference, b)
        return difference.copyOf(size)
    }

    fun multiplyMod(a: IntArray, b: IntArray): IntArray = montgomery(montgomery(a.copyOf(size), b.copyOf(size)), rSquared)

    /** [base]^[exponent] mod modulus. */
    fun power(base: IntArray, exponent: IntArray): IntArray {
        val one = IntArray(size).also { it[0] = 1 }
        val factor = montgomery(base.copyOf(size), rSquared)
        var result = montgomery(one, rSquared)
        for (bit in exponent.size * LIMB_BITS - 1 downTo 0) {
            result = montgomery(result, result)
            if (exponent[bit / LIMB_BITS] ushr (bit % LIMB_BITS) and 1 == 1) result = montgomery(result, factor)
        }
        return montgomery(result, one)
    }

    /** a × b × R^-1 mod modulus. */
    private fun montgomery(a: IntArray, b: IntArray): IntArray {
        val t = IntArray(size + 2)
        for (i in 0 until size) {
            val ai = a[i].unsigned()
            var carry = 0uL
            for (j in 0 until size) {
                val s = ai * b[j].unsigned() + t[j].unsigned() + carry
                t[j] = s.toInt()
                carry = s shr LIMB_BITS
            }
            var top = t[size].unsigned() + carry
            t[size] = top.toInt()
            t[size + 1] = (top shr LIMB_BITS).toInt()

            val m = (t[0].toUInt() * inverse).toULong()
            carry = (m * modulus[0].unsigned() + t[0].unsigned()) shr LIMB_BITS
            for (j in 1 until size) {
                val s = m * modulus[j].unsigned() + t[j].unsigned() + carry
                t[j - 1] = s.toInt()
                carry = s shr LIMB_BITS
            }
            top = t[size].unsigned() + carry
            t[size - 1] = top.toInt()
            t[size] = t[size + 1] + (top shr LIMB_BITS).toInt()
        }
        if (compare(t, modulus) >= 0) subtractInPlace(t, modulus)
        return t.copyOf(size)
    }
}
