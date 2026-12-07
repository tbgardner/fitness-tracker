package io.github.tbgardner.fitness.app.auth

private const val MIN_PASSWORD_LENGTH = 8

/**
 * The password rule of SPEC-001/US-1.AC-4: at least 8 characters, with at least one letter and one digit. The digit is
 * 0 to 9, as the user pool's policy counts it; Cognito can't require a letter, so this check is the only one that does.
 * DES-001 §3.1 places it with the COMP-1 validators. It stays here for now: a follow-up fast-lane change moves it there
 * (PLAN-001/TASK-29 Q-TASK-29-1, answered (a)).
 */
internal fun meetsPasswordRule(password: String): Boolean =
    password.length >= MIN_PASSWORD_LENGTH && password.any { it.isLetter() } && password.any { it in '0'..'9' }
