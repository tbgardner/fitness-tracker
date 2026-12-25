package io.github.tbgardner.fitness.shared.validation

/** ARCH-004 D-5, CP-004/BR-6: the word that confirms an account deletion. */
const val CONFIRMATION_WORD = "DELETE"

/**
 * ARCH-004 D-5, CP-004/BR-6: true when [typed] is the confirmation word [CONFIRMATION_WORD] in any capitalisation. The text is
 * compared as typed: no trimming, and no other word (not "DELET", not an email address, not an empty text).
 */
fun isConfirmationWord(typed: String): Boolean = typed.equals(CONFIRMATION_WORD, ignoreCase = true)
