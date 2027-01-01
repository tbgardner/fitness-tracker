@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/*
 * How the ui cases of "The next set while typing" (CP-010/US-5; TST-010 TC-5.x.x) use the keyboard bar. The icons are named as in
 * ARCH-010 §3.2: "Add set", "Next field" and "Close keyboard". The bar is shown by the app while the phone's keyboard is open in a
 * field (D-3); the test opens the keyboard (`showKeyboard`) after the cursor is in a field, as a phone does, and lowers it when no
 * field has the cursor any more, as a phone does. "The keyboard stays open" is read as the cursor never leaving the fields of the sets
 * (ARCH-010 D-3: the cursor moves directly): it is checked after every step, and on the frames that follow a press of an icon.
 */
object KeyboardBarIcons {
    const val ADD_SET = "Add set"
    const val NEXT_FIELD = "Next field"
    const val CLOSE_KEYBOARD = KeyboardBarTexts.CLOSE_KEYBOARD
}

/** How many frames are looked at after an icon of the bar was pressed: the cursor is in a field in every one of them. */
private const val FRAMES_WATCHED = 12

/** The words of the field that has the cursor contain [label]. */
fun ComposeUiTest.cursorIsIn(label: String): Boolean = fieldWithCursor().orEmpty().any { it.contains(label) }

fun ComposeUiTest.assertCursorIn(label: String, what: String) =
    assertTrue(cursorIsIn(label), "the cursor is in \"$label\" $what; it is in ${fieldWithCursor()}")

/** No field has the cursor: the keyboard has no field to type in. */
fun ComposeUiTest.assertNoCursor(what: String) = assertEquals(null, fieldWithCursor(), "no field has the cursor $what")

/** The keyboard was open all the time: some field has the cursor, at this moment of [what]. */
fun ComposeUiTest.assertCursorStillInAField(what: String) =
    assertNotNull(fieldWithCursor(), "the keyboard stays open: the cursor is in a field $what")

/** The user puts the cursor in the field [label] with a tap (after scrolling to it), and the keyboard of [phone] opens. */
fun ComposeUiTest.openKeyboardIn(phone: Phone, label: String) {
    putCursorIn(label)
    showKeyboard(phone)
    assertCursorIn(label, "after the tap")
}

/** The keyboard of [phone] opens where the cursor is. */
fun ComposeUiTest.openKeyboardWhereTheCursorIs(phone: Phone) {
    assertCursorStillInAField("before the keyboard opens")
    showKeyboard(phone)
}

/** The user types [text] where the cursor is, in place of what the field holds: into the field that has it, never into another one. */
fun ComposeUiTest.typeWhereTheCursorIs(text: String) {
    val field = onAllNodes(isFocused() and hasSetTextAction())
    assertTrue(field.fetchSemanticsNodes().isNotEmpty(), "a field has the cursor, to type $text in")
    field[0].performTextClearance()
    field[0].performTextInput(text)
    waitForIdle()
}

/** The icon [name] of the keyboard bar is on the screen, enabled or not. */
fun ComposeUiTest.hasBarIcon(name: String): Boolean = onAllNodes(named(name)).fetchSemanticsNodes().isNotEmpty()

/** The icon [name] of the keyboard bar can be used: it is on the screen and not disabled. */
fun ComposeUiTest.barIconEnabled(name: String): Boolean = onAllNodes(named(name)).fetchSemanticsNodes().let { nodes ->
    nodes.isNotEmpty() && nodes.all { !it.config.contains(SemanticsProperties.Disabled) }
}

/**
 * The user chooses the icon [name] of the keyboard bar. The screen is looked at frame by frame afterwards: the cursor is in a field
 * of a set in each of them when [keyboardStaysOpen], and the phone then lowers the keyboard when no field has the cursor.
 */
fun ComposeUiTest.chooseBarIcon(name: String, keyboardStaysOpen: Boolean = true) {
    assertTrue(hasBarIcon(name), "the keyboard bar has the icon \"$name\"")
    val icon = onAllNodes(named(name) and hasClickAction())
    assertTrue(icon.fetchSemanticsNodes().isNotEmpty(), "the icon \"$name\" of the keyboard bar can be pressed")
    mainClock.autoAdvance = false
    try {
        icon[0].performClick()
        repeat(FRAMES_WATCHED) { frame ->
            mainClock.advanceTimeByFrame()
            if (keyboardStaysOpen) assertCursorStillInAField("in frame ${frame + 1} after \"$name\"")
        }
    } finally {
        mainClock.autoAdvance = true
    }
    waitForIdle()
}

/** A phone lowers its keyboard when no field has the cursor any more. */
fun ComposeUiTest.phoneFollowsTheCursor(phone: Phone) {
    if (fieldWithCursor() == null) hideKeyboard(phone)
}

/** The whole bar is gone: none of its icons is on the screen. */
fun ComposeUiTest.assertKeyboardBarGone(what: String) {
    assertTrue(keyboardBarBox() == null, "no keyboard bar is shown $what")
    listOf(KeyboardBarIcons.ADD_SET, KeyboardBarIcons.NEXT_FIELD, KeyboardBarIcons.CLOSE_KEYBOARD).forEach {
        assertTrue(!hasBarIcon(it), "the icon \"$it\" is not shown $what")
    }
}

/**
 * The field [label] is visible: fully between the top bar and the keyboard bar (ARCH-010 D-3: the field with the cursor is always
 * scrolled between the top bar and whatever stands above the keyboard).
 */
fun ComposeUiTest.assertFieldInSight(label: String, what: String) {
    val top = requireTopBar().bottom
    val bottom = requireKeyboardBar().top
    val box = fieldBox(label)
    assertTrue(
        box != null && box.isBetween(top, bottom),
        "the field \"$label\" at $box is visible between the top bar and the keyboard bar $what",
    )
}
