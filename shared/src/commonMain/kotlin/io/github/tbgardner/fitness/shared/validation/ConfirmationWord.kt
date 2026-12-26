package io.github.tbgardner.fitness.shared.validation

/** CP-004/BR-6, ARCH-004 D-5: the word that confirms an account deletion, for every account. */
const val DELETION_CONFIRMATION_WORD = "DELETE"

/**
 * CP-004/BR-6, ARCH-004 D-5: true when [typed] is the confirmation word in any capitalisation. The text is compared as typed:
 * no trimming, no other word (not "DELET", not an email address, not an empty text).
 */
fun isDeletionConfirmed(typed: String): Boolean = typed.equals(DELETION_CONFIRMATION_WORD, ignoreCase = true)
