package io.github.tbgardner.fitness.shared.hint

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** ARCH-010 D-7, CP-010/US-6.AC-2, AC-3, AC-6, AC-7: the order and the moments of the hints. */
class HintRuleTest {
    private val everything = HintScreen(
        linkIconShown = true,
        fieldHasCursorWithBar = true,
        cursorInLastSet = true,
        firstSetFilled = true,
        keyboardOpenedAgain = true,
    )

    @Test
    fun nothingOnTheScreenGivesNone() {
        assertNull(hintToShow(emptySet(), HintScreen()))
        assertNull(hintToShow(Hint.entries.toSet(), everything))
    }

    @Test
    fun dropIsFirstOfAll() {
        assertEquals(Hint.Drop, hintToShow(emptySet(), everything))
    }

    @Test
    fun noHintBeforeDropWasShownEvenWithoutALinkIcon() {
        val noLink = everything.copy(linkIconShown = false)
        assertNull(hintToShow(emptySet(), noLink))
        for (hint in Hint.entries - Hint.Drop) assertNull(hintToShow(setOf(hint), noLink), hint.key)
    }

    @Test
    fun theOrderIsDropNextFieldAddSetSwipeCloseKeyboard() {
        val shown = mutableSetOf<Hint>()
        val order = mutableListOf<Hint>()
        while (true) {
            val next = hintToShow(shown, everything) ?: break
            order += next
            shown += next
        }
        assertEquals(listOf(Hint.Drop, Hint.NextField, Hint.AddSet, Hint.Swipe, Hint.CloseKeyboard), order)
    }

    @Test
    fun aHintIsGivenOnlyWhenItsMomentIsThere() {
        val shown = setOf(Hint.Drop)
        assertNull(hintToShow(shown, HintScreen()))
        assertEquals(Hint.NextField, hintToShow(shown, HintScreen(fieldHasCursorWithBar = true)))
        assertEquals(Hint.AddSet, hintToShow(shown, HintScreen(cursorInLastSet = true)))
        assertEquals(Hint.Swipe, hintToShow(shown, HintScreen(firstSetFilled = true)))
    }

    @Test
    fun aShownHintIsNotGivenAgainAndTheNextOneWaitsForItsMoment() {
        val shown = setOf(Hint.Drop, Hint.NextField)
        assertNull(hintToShow(shown, HintScreen(fieldHasCursorWithBar = true)))
        assertEquals(Hint.AddSet, hintToShow(shown, everything))
    }

    @Test
    fun swipeNeedsNoNextFieldOrAddSet() {
        assertEquals(Hint.Swipe, hintToShow(setOf(Hint.Drop), HintScreen(firstSetFilled = true)))
    }

    @Test
    fun closeKeyboardWaitsForNextFieldAndAddSet() {
        val screen = HintScreen(keyboardOpenedAgain = true)
        assertNull(hintToShow(setOf(Hint.Drop), screen))
        assertNull(hintToShow(setOf(Hint.Drop, Hint.NextField), screen))
        assertNull(hintToShow(setOf(Hint.Drop, Hint.AddSet), screen))
        assertEquals(Hint.CloseKeyboard, hintToShow(setOf(Hint.Drop, Hint.NextField, Hint.AddSet), screen))
    }

    @Test
    fun noHintWhileUndoAMenuAnAlertOrAQuestionIsShown() {
        assertNull(hintToShow(emptySet(), everything.copy(blocked = true)))
        assertNull(hintToShow(setOf(Hint.Drop), everything.copy(blocked = true)))
    }

    @Test
    fun neverTwoHintsAtOnce() {
        // Every combination of shown hints and moments gives one hint or none, and that one wasn't shown.
        for (mask in 0 until 32) {
            val shown = Hint.entries.filterIndexed { i, _ -> mask and (1 shl i) != 0 }.toSet()
            for (screenMask in 0 until 32) {
                val screen = HintScreen(
                    linkIconShown = screenMask and 1 != 0,
                    fieldHasCursorWithBar = screenMask and 2 != 0,
                    cursorInLastSet = screenMask and 4 != 0,
                    firstSetFilled = screenMask and 8 != 0,
                    keyboardOpenedAgain = screenMask and 16 != 0,
                )
                val hint = hintToShow(shown, screen)
                if (hint != null) assertEquals(false, hint in shown)
                if (Hint.Drop !in shown && hint != null) assertEquals(Hint.Drop, hint)
            }
        }
    }

    @Test
    fun keysAreTheNamesOfTheStore() {
        assertEquals(listOf("drop", "nextField", "addSet", "swipe", "closeKeyboard"), Hint.entries.map { it.key })
        for (hint in Hint.entries) assertEquals(hint, Hint.fromKey(hint.key))
        assertNull(Hint.fromKey("other"))
    }
}
