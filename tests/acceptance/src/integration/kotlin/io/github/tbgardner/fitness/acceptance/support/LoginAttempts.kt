package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlin.test.fail

/** The password of the Nth failed login attempt: Wrong001, Wrong002, ... (TC-2.7.2); never the account's own password. */
fun wrongPassword(n: Int): String = "Wrong" + n.toString().padStart(3, '0')

/** The fewest failed logins the sign-in lockout series makes before the case's own attempt (TST-001 test_data, DES-001 §13). */
const val MIN_FAILED_LOGINS = 6

/**
 * Makes failed logins for [email] in a row, at least [MIN_FAILED_LOGINS], until the client returns TooManyAttempts (TST-001
 * test_data: Too many attempts). Fails after [MAX_ATTEMPTS] attempts, the safety bound of the test.
 */
suspend fun failLoginsUntilTooManyAttempts(client: CognitoClient, email: String) {
    for (n in 1..MAX_ATTEMPTS) {
        val result = client.signIn(email, wrongPassword(n))
        if (n >= MIN_FAILED_LOGINS && result == AuthResult.Failure(AuthError.TooManyAttempts)) return
    }
    fail("given: failed logins did not reach TooManyAttempts within $MAX_ATTEMPTS attempts (the test's safety bound)")
}
