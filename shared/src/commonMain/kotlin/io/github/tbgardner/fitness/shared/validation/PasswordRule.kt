package io.github.tbgardner.fitness.shared.validation

/** CP-001/US-1.AC-4: the shortest allowed password. */
const val MIN_PASSWORD_LENGTH = 8

/**
 * The password rule of CP-001/US-1.AC-4: at least 8 characters, with at least one letter and one digit. The digit is
 * 0 to 9, as the user pool's policy counts it; Cognito can't require a letter, so this check is the only one that does.
 * ARCH-001 §3.1 and D-1 place it with the COMP-1 validators, so every client gets it from here (FLC-008).
 */
fun isValidPassword(password: String): Boolean =
    password.length >= MIN_PASSWORD_LENGTH && password.any { it.isLetter() } && password.any { it in '0'..'9' }
