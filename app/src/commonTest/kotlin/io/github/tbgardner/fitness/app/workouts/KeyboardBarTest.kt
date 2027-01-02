package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The keyboard bar (CP-010/US-5.AC-2, AC-4, ARCH-010 D-3, PLAN-010/TASK-28): drawn only while the on-screen keyboard is open and a field
 * has the cursor; "Add set" only in a set's field; its icons do what the screen gives them. Runs on every platform of the app's tests,
 * iOS included.
 */
@OptIn(ExperimentalTestApi::class)
class KeyboardBarTest {
    private val entry = ExerciseDraft(ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, source = ExerciseSource.CATALOGUE))
    private val set = SetDraft()
    private val repsField = SetField(entry, set, reps = true)

    @Test
    fun theCursorWatchFollowsTheCursorFromOneFieldToTheNext() {
        val watch = CursorWatch()
        val weight = SetField(entry, set, reps = false)
        watch.entered(repsField)
        // The next field gets the cursor before or after the old one reports that it lost it: either way it has it.
        watch.entered(weight)
        watch.left(repsField)
        assertEquals(weight, watch.inSet)
        watch.left(weight)
        assertNull(watch.inSet)
        assertTrue(!watch.anywhere)
        watch.dateEntered(true)
        assertTrue(watch.anywhere)
    }

    @Test
    fun noBarWithoutTheKeyboardOrWithoutACursor() = runComposeUiTest {
        val watch = CursorWatch()
        var keyboard by mutableStateOf(0.dp)
        setContent { Bar(watch) { keyboard } }
        assertNoBar()
        keyboard = 300.dp
        waitForIdle()
        assertNoBar()
        watch.entered(repsField)
        waitForIdle()
        onNodeWithContentDescription("Close keyboard").assertExists()
        keyboard = 0.dp
        waitForIdle()
        assertNoBar()
    }

    @Test
    fun inDateAndTimeTheBarHasOnlyTheIconThatClosesTheKeyboard() = runComposeUiTest {
        val watch = CursorWatch().also { it.dateEntered(true) }
        setContent { Bar(watch) { 300.dp } }
        onNodeWithContentDescription("Close keyboard").assertExists()
        assertTrue(onAllNodes(hasContentDescription("Add set")).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theIconsOfASetsFieldGiveTheFieldAndCloseTheKeyboard() = runComposeUiTest {
        val watch = CursorWatch().also { it.entered(repsField) }
        var added: SetField? = null
        var closed = 0
        setContent { Bar(watch, onAddSet = { added = it }, onClose = { closed++ }) { 300.dp } }
        onNodeWithContentDescription("Add set").performClick()
        assertSame(repsField, added)
        onNodeWithContentDescription("Close keyboard").performClick()
        assertEquals(1, closed)
    }

    @Test
    fun theNextIconGivesTheFieldAndIsDimmedWithoutAFurtherField() = runComposeUiTest {
        val watch = CursorWatch().also { it.entered(repsField) }
        var next: SetField? = null
        var enabled by mutableStateOf(true)
        setContent {
            CompositionLocalProvider(LocalKeyboardHeight provides { 300.dp }) {
                KeyboardBar(watch, onAddSet = {}, onClose = {}, onNext = { next = it }, nextEnabled = { enabled })
            }
        }
        onNodeWithContentDescription("Next field").performClick()
        assertSame(repsField, next)
        enabled = false
        waitForIdle()
        onNodeWithContentDescription("Next field").assertIsNotEnabled()
    }

    private fun androidx.compose.ui.test.ComposeUiTest.assertNoBar() {
        listOf("Add set", "Close keyboard").forEach {
            assertTrue(onAllNodes(hasContentDescription(it)).fetchSemanticsNodes().isEmpty(), "no \"$it\" is shown")
        }
    }

    @androidx.compose.runtime.Composable
    private fun Bar(watch: CursorWatch, onAddSet: (SetField) -> Unit = {}, onClose: () -> Unit = {}, keyboard: () -> Dp) {
        CompositionLocalProvider(LocalKeyboardHeight provides keyboard) { KeyboardBar(watch, onAddSet, onClose) }
    }
}
