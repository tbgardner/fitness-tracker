@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.workout_error_no_sets
import org.jetbrains.compose.resources.getString
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "The next set appears by itself" (CP-005/US-2, TST-005 TC-2.x.1) and of the weight rule (TC-4.6.1) find
 * and fill the rows of a set. Every word is one of ARCH-005 §3.2: "<exercise> set <n> reps", "<exercise> set <n> weight (kg)",
 * and for a bodyweight exercise "<exercise> set <n> added weight (kg)"; "Add set" and "Add exercise".
 *
 * A "Given" with several sets is built with "Add set" (as the other ui tests do), so that it does not depend on the feature
 * under test, which adds a set by itself. Values are typed into the sets before the last one, and a field of the last set is
 * only left in the "When".
 */

/** An exercise as the rows of its sets name it: [bodyweight] exercises have "added weight" in place of "weight". */
class Lift(val name: String, val bodyweight: Boolean = false) {
    fun reps(set: Int) = WorkoutTexts.reps(name, set)

    /** The weight field of set [set]; for a bodyweight exercise the added-weight field. */
    fun weight(set: Int) = if (bodyweight) "$name set $set added weight (kg)" else WorkoutTexts.weight(name, set)

    companion object {
        val BACK_SQUAT = Lift(FakeExercises.BACK_SQUAT)
        val PULL_UP = Lift(FakeExercises.PULL_UP, bodyweight = true)
        val BELT_SQUAT = Lift(FakeExercises.BELT_SQUAT)
    }
}

private fun setField(label: String): SemanticsMatcher = hasSetTextAction() and (hasText(label) or hasContentDescription(label))

/** Whether the set [set] of [lift] has its two fields on the screen (scrolling to them when the list is long). */
fun ComposeUiTest.hasSet(lift: Lift, set: Int): Boolean = reachable(setField(lift.reps(set))) && reachable(setField(lift.weight(set)))

fun ComposeUiTest.assertSetShown(lift: Lift, set: Int, shown: Boolean = true) {
    assertEquals(shown, hasSet(lift, set), "set $set of ${lift.name} is ${if (shown) "" else "not "}on the screen")
}

/** What the reps field and the weight field of [set] hold. */
fun ComposeUiTest.repsOf(lift: Lift, set: Int): String = setValue(lift.name, lift.reps(set))

fun ComposeUiTest.weightOf(lift: Lift, set: Int): String = setValue(lift.name, lift.weight(set))

/** Starts a new workout, adds [lift] and gives it [sets] sets, all empty (a set that the user adds). */
fun ComposeUiTest.startWorkoutWith(lift: Lift, sets: Int = 1) {
    startNewWorkout()
    addExercise(lift.name)
    // An added exercise may already hold its first set; "Add set" only makes the missing ones.
    if (!reachable(setField(lift.reps(1)))) addSet(lift.name)
    var count = 1
    while (count < sets) {
        addSet(lift.name)
        count++
    }
    assertSetShown(lift, sets)
}

/** Puts the cursor in the field: a click at its place, after scrolling to it. */
private fun ComposeUiTest.focusField(label: String) {
    assertTrue(reachable(setField(label)), "the field \"$label\" is on the screen")
    val node = onNode(setField(label))
    try {
        node.performScrollTo()
    } catch (_: AssertionError) {
        // nothing to scroll in: the field is in view
    }
    node.performClick()
    waitForIdle()
}

private fun ComposeUiTest.typeInto(label: String, value: String) {
    assertTrue(reachable(setField(label)), "the field \"$label\" is on the screen")
    replaceValue(label, value)
}

/** Types [reps] and [weight] into set [set] of [lift], those that are not null, reps first. The cursor stays in the last field typed. */
fun ComposeUiTest.fill(lift: Lift, set: Int, reps: String?, weight: String?) {
    // An exercise that is shown closed is opened first, as a user does (PLAN-010 rule: shared helpers open a closed exercise).
    openExerciseIfClosed(lift.name)
    reps?.let { typeInto(lift.reps(set), it) }
    weight?.let { typeInto(lift.weight(set), it) }
}

/** Types reps and a weight of set [set]: the sets before the last are filled this way in a "Given". */
fun ComposeUiTest.fillAll(lift: Lift, sets: IntRange, reps: String, weight: String) {
    sets.forEach { fill(lift, it, reps, weight) }
}

/** The user leaves the weight field of [set]: the cursor goes to the reps field of the same set. */
fun ComposeUiTest.leaveWeight(lift: Lift, set: Int) = focusField(lift.reps(set))

/** The user leaves the reps field of [set]: the cursor goes to the weight field of the same set. */
fun ComposeUiTest.leaveReps(lift: Lift, set: Int) = focusField(lift.weight(set))

/** Leaves the field typed last: the weight when one was typed, else the reps. */
fun ComposeUiTest.leaveLastTyped(lift: Lift, set: Int, weightTyped: Boolean) =
    if (weightTyped) leaveWeight(lift, set) else leaveReps(lift, set)

/** Set [below] is drawn lower than set [above] (their reps fields; both are in view in the short lists these cases use). */
fun ComposeUiTest.assertBelow(lift: Lift, below: Int, above: Int) {
    assertTrue(reachable(setField(lift.reps(below))) && reachable(setField(lift.reps(above))), "sets $above and $below are on the screen")
    val upper = onNode(setField(lift.reps(above))).fetchSemanticsNode().boundsInRoot.top
    val lower = onNode(setField(lift.reps(below))).fetchSemanticsNode().boundsInRoot.top
    assertTrue(lower > upper, "set $below is below set $above")
}

/** The message "an exercise with no sets" of CP-001/US-4.AC-5, as the app's string resource words it, for [exercise]. */
suspend fun noSetsMessage(exercise: String): String = getString(Res.string.workout_error_no_sets, exercise)

// ---- "Add set" and "Add exercise" as buttons with a plus icon (CP-005/US-2.AC-9) -----------------------------------------------------

private fun addSetButton(exercise: String): SemanticsMatcher =
    (hasText(WorkoutTexts.addSet(exercise)) or hasContentDescription(WorkoutTexts.addSet(exercise))) and hasClickAction()

private fun addExerciseButton(): SemanticsMatcher =
    (hasText(WorkoutTexts.ADD_EXERCISE) or hasContentDescription(WorkoutTexts.ADD_EXERCISE)) and hasClickAction()

/** The button to press for "Add set" of [exercise]. */
fun ComposeUiTest.assertAddSetIsAButtonWithPlus(exercise: String) = assertButtonWithPlus(addSetButton(exercise), "Add set", "\"Add set\"")

/** The button "Add exercise". */
fun ComposeUiTest.assertAddExerciseIsAButtonWithPlus() =
    assertButtonWithPlus(addExerciseButton(), WorkoutTexts.ADD_EXERCISE, "\"${WorkoutTexts.ADD_EXERCISE}\"")

private fun Color.distanceTo(other: Color): Int =
    abs(((red - other.red) * 255).roundToInt()) + abs(((green - other.green) * 255).roundToInt()) +
        abs(((blue - other.blue) * 255).roundToInt())

/**
 * The control looks like a button and draws a plus icon (CP-005/US-2.AC-9; UXD-005 §2: they "look like buttons"). Read from the
 * pixels of the whole window, so that what is checked is what the user sees:
 * - shape: the button's leftmost pixels, at the middle of its height (clear of rounded corners), differ from the screen just
 *   outside its bounds: it has a fill or an outline. A control in the page's own colour has neither;
 * - icon: only in the two strips that have the height of the drawn [word], beside it and inside the button's padding (never at
 *   the corners or the edges), at least 8 pixels differ from the strip's own colour. The role of a button is asserted too.
 *   A button that draws no words at all (the icons of ARCH-010 §3.2, CP-010/BR-2) has nothing to look beside: there the same 8
 *   pixels are counted inside its box, less the padding and the rounded ends (half its height), where an outline would count.
 */
private fun ComposeUiTest.assertButtonWithPlus(button: SemanticsMatcher, word: String, what: String) {
    assertTrue(reachable(button), "the $what button is on the screen")
    val interaction = onNode(button)
    try {
        interaction.performScrollTo()
    } catch (_: AssertionError) {
        // in view already
    }
    val node = interaction.fetchSemanticsNode()
    assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role), "$what has the role of a button")
    val box: Rect = node.boundsInRoot
    // The texts drawn in the button; a name that is only in the accessibility tree isn't one.
    val texts = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .filter {
            val at = it.boundsInRoot
            at.left >= box.left - 1 && at.right <= box.right + 1 && at.top >= box.top - 1 && at.bottom <= box.bottom + 1
        }
    val words: Rect = texts.firstOrNull { hasText(word).matches(it) }?.boundsInRoot ?: box
    val image = onRoot().captureToImage().toPixelMap()
    fun at(x: Float, y: Float): Color = image[x.roundToInt().coerceIn(0, image.width - 1), y.roundToInt().coerceIn(0, image.height - 1)]

    // Shape
    val middle = (box.top + box.bottom) / 2
    val screen = at(box.left - 4, middle)
    val edge = (0..6).map { at(box.left + it, middle) }
    assertTrue(
        edge.any { it.distanceTo(screen) > 30 },
        "$what has the shape of a button: its edge looks like the screen around it (no fill, no outline)",
    )

    // Icon
    val pad = 3
    val inset = 6f
    val strips = if (texts.isEmpty()) {
        val end = box.height / 2
        listOf((box.left + end)..(box.right - end) to (box.top + inset)..(box.bottom - inset))
    } else {
        listOf(
            (box.left + inset)..(words.left - pad) to (words.top..words.bottom),
            (words.right + pad)..(box.right - inset) to (words.top..words.bottom),
        )
    }
    val drawn = strips.sumOf { (xs, ys) ->
        if (xs.start >= xs.endInclusive) {
            0
        } else {
            val pixels = (xs.start.roundToInt()..xs.endInclusive.roundToInt()).flatMap { x ->
                (ys.start.roundToInt()..ys.endInclusive.roundToInt()).map { y -> at(x.toFloat(), y.toFloat()) }
            }
            val own = pixels.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            if (own == null) 0 else pixels.count { it.distanceTo(own) > 60 }
        }
    }
    assertTrue(
        drawn >= 8,
        "$what has a plus icon${if (texts.isEmpty()) "" else " beside its words"}: only $drawn pixels there differ from the button's colour",
    )
}
