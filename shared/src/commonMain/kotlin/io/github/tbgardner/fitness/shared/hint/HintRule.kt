package io.github.tbgardner.fitness.shared.hint

// The hint rule of ARCH-010 §3.1 and D-7 (CP-010/US-6, BR-3).

/** The hints of the workout screen, in the order D-7 gives them. [key] is the name kept in the store. */
enum class Hint(val key: String) {
    Drop("drop"),
    NextField("nextField"),
    AddSet("addSet"),
    Swipe("swipe"),
    CloseKeyboard("closeKeyboard"),
    ;

    companion object {
        fun fromKey(key: String): Hint? = entries.firstOrNull { it.key == key }
    }
}

/**
 * What is on the screen, as far as the rule cares (D-7). Each flag says whether the moment of one hint is there.
 *
 * @property linkIconShown the first link icon is on the screen
 * @property fieldHasCursorWithBar a set's field has the cursor and the keyboard bar is shown
 * @property cursorInLastSet the cursor is in the last set of an exercise
 * @property firstSetFilled the first set of a workout is filled in, in the phone layout
 * @property keyboardOpenedAgain the keyboard opens again (after it was closed)
 * @property blocked the "Undo" line, a menu, an alert or a question is shown
 */
data class HintScreen(
    val linkIconShown: Boolean = false,
    val fieldHasCursorWithBar: Boolean = false,
    val cursorInLastSet: Boolean = false,
    val firstSetFilled: Boolean = false,
    val keyboardOpenedAgain: Boolean = false,
    val blocked: Boolean = false,
)

/**
 * The one hint to show now, or none (D-7): the first in the order drop, next field, add set, swiping, close keyboard that wasn't
 * [shown] yet and whose moment is there. Never two. None while something in [screen] blocks, and none at all before "drop" was
 * shown, whatever else is on the screen. "Close keyboard" also needs "next field" and "add set" to have been shown.
 */
fun hintToShow(shown: Set<Hint>, screen: HintScreen): Hint? {
    if (screen.blocked) return null
    if (Hint.Drop !in shown) return if (screen.linkIconShown) Hint.Drop else null
    return Hint.entries.firstOrNull { it !in shown && momentIsThere(it, shown, screen) }
}

private fun momentIsThere(hint: Hint, shown: Set<Hint>, screen: HintScreen): Boolean = when (hint) {
    Hint.Drop -> screen.linkIconShown
    Hint.NextField -> screen.fieldHasCursorWithBar
    Hint.AddSet -> screen.cursorInLastSet
    Hint.Swipe -> screen.firstSetFilled
    Hint.CloseKeyboard -> screen.keyboardOpenedAgain && Hint.NextField in shown && Hint.AddSet in shown
}
