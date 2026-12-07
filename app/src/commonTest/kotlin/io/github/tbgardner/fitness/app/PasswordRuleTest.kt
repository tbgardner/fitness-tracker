package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.meetsPasswordRule
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** SPEC-001/US-1.AC-4, with the passwords of TC-1.4.1 and the edges of "letter" and "digit". */
class PasswordRuleTest {
    @Test
    fun acceptsEightCharactersWithALetterAndADigit() {
        listOf("Lift2026", "lift2026", "LIFT2026", "häben 12", "1234567a").forEach { assertTrue(meetsPasswordRule(it), it) }
    }

    @Test
    fun blocksShortPasswordsAndThoseWithoutALetterOrADigit() {
        // The last has an Arabic-Indic digit, which the user pool's policy does not count as a digit.
        listOf("", "Lift202", "liftingg", "12345678", "lifting٣").forEach { assertFalse(meetsPasswordRule(it), it) }
    }
}
