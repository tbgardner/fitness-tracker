package io.github.tbgardner.fitness.backend.presignup

/**
 * An identity provider of the pool (ARCH-004 D-2, D-8): [name] is the provider's name in the pool, [prefix] starts the user name
 * of each of its users (`<name>_<id>`). Apple's emails are always verified and its mapping has no flag ([alwaysVerified]).
 */
data class Provider(val name: String, val alwaysVerified: Boolean) {
    val prefix: String get() = "${name}_"
}

/** The providers a user name can belong to, in this stack. */
class Providers(private val all: List<Provider>) {
    /** The provider of a user name, or null for a password account. The pool ignores case, so the prefix is compared that way. */
    fun of(userName: String): Provider? = all.firstOrNull { userName.startsWith(it.prefix, ignoreCase = true) }

    /** The provider's id in a user name that [of] matched. */
    fun idOf(userName: String, provider: Provider): String = userName.substring(provider.prefix.length)

    companion object {
        private val REAL = listOf(Provider("Google", alwaysVerified = false), Provider("SignInWithApple", alwaysVerified = true))
        private val STAND_IN = listOf(Provider("TestGoogle", alwaysVerified = false), Provider("TestApple", alwaysVerified = true))

        /** The stand-in's prefixes (ARCH-004 D-8) only when the stack has the stand-in: the prod pool has none. */
        fun forStack(withStandIn: Boolean) = Providers(if (withStandIn) REAL + STAND_IN else REAL)
    }
}
