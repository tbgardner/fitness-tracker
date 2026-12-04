package io.github.tbgardner.fitness.acceptance.signup

import io.github.tbgardner.fitness.acceptance.support.RowAccount
import kotlin.test.fail

/** The code column of an example row (TST-001 cases TC-1.9.1, TC-1.11.2). Its [toString] is the column's text, never a code. */
sealed interface RowCode {
    /** The code to enter for the row's account. */
    fun resolve(account: RowAccount): String

    /** A code written in the row, e.g. 000000. */
    data class Written(val value: String, val note: String = "") : RowCode {
        override fun resolve(account: RowAccount): String = value

        override fun toString(): String = if (note.isEmpty()) value else "$value ($note)"
    }

    /** "the code that verified it": the code the verified account was confirmed with. */
    data object CodeThatVerifiedIt : RowCode {
        override fun resolve(account: RowAccount): String = account.verifiedWith ?: fail("given: the account was not verified")

        override fun toString(): String = "the code that verified it"
    }

    /** "the correct code sent to it": the newest code stored for the pending account. */
    data object CorrectCodeSentToIt : RowCode {
        override fun resolve(account: RowAccount): String = account.newestCode?.code ?: fail("given: no code was sent to it")

        override fun toString(): String = "the correct code sent to it"
    }
}
