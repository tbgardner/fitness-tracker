package io.github.tbgardner.fitness.app.auth

private val EMAIL_FORMAT = Regex("""[^@\s]+@[^@\s.]+(\.[^@\s.]+)+""")

/**
 * Whether [email] has the form of an address: something, one "@", and a domain with a dot, without spaces. "Verify your
 * email" checks it before it calls Cognito, so that Cognito's InvalidParameterException never stands for a malformed email
 * (DES-001 §3.1 "No account enumeration"). It is deliberately lenient: whether the address exists is never checked here.
 */
internal fun hasEmailFormat(email: String): Boolean = EMAIL_FORMAT.matches(email)
