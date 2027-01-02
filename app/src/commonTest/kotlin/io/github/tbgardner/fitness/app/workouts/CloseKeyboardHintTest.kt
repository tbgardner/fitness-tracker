package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalHintStore
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.app.ui.PopupsInTheScene
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.hint.Hint
import io.github.tbgardner.fitness.shared.hint.HintScreen
import io.github.tbgardner.fitness.shared.hint.InMemoryHintStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The hint about closing the keyboard (CP-010/US-6, ARCH-010 D-7, PLAN-010/TASK-34): no case of the Test design has it. It comes when the
 * keyboard opens again, once the hints about the next field and about adding a set were shown; it stands above the icon that closes the
 * keyboard, is stored when it appears, and is not shown again.
 */
@OptIn(ExperimentalTestApi::class)
class CloseKeyboardHintTest {
    private val entry = ExerciseDraft(ExerciseDto("back-squat", "Back Squat", MuscleGroup.LEGS, source = ExerciseSource.CATALOGUE))
    private val set = SetDraft().also { entry.sets.add(it) }
    private val field = SetField(entry, set, reps = true)
    private val text = ScreenLabels.HINT_CLOSE_KEYBOARD

    private fun androidx.compose.ui.test.ComposeUiTest.isShown() =
        onAllNodes(hasText(text) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun run(
        shown: Set<Hint>,
        body: suspend androidx.compose.ui.test.ComposeUiTest.(HintPlace, InMemoryHintStore, (Boolean) -> Unit) -> Unit,
    ) = runComposeUiTest {
        val store = InMemoryHintStore(shown)
        val place = HintPlace()
        val watch = CursorWatch().also { it.entered(field) }
        var keyboard by mutableStateOf(false)
        setContent {
            ProvideAppTheme {
                CompositionLocalProvider(
                    LocalHintStore provides store,
                    LocalKeyboardHeight provides {
                        if (keyboard) 300.dp else 0.dp
                    },
                ) {
                    PopupsInTheScene {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                            KeyboardBar(watch, onAddSet = {}, onClose = {}, hints = place)
                        }
                        HintEffects(place, HintScreen(), null, watch.inSet, watch.anywhere, null)
                    }
                }
            }
        }
        body(place, store) { keyboard = it }
    }

    private val earlierVisit = setOf(Hint.Drop, Hint.NextField, Hint.AddSet, Hint.Swipe)

    private fun androidx.compose.ui.test.ComposeUiTest.closeHint(text: String) {
        onAllNodes(hasText(text) and hasClickAction())[0].performClick()
        waitForIdle()
    }

    @Test
    fun theHintComesWhenTheKeyboardOpensAfterTheOthersWereShownInAnEarlierVisitAndStandsAboveItsIcon() =
        run(earlierVisit) { place, store, keyboard ->
            keyboard(true)
            waitForIdle()
            assertTrue(isShown(), "at the first opening of this visit")
            assertEquals(Hint.CloseKeyboard, place.active)
            val hint = onAllNodes(hasText(text) and hasClickAction())[0].getBoundsInRoot()
            val icon = onNodeWithContentDescription(ScreenLabels.KEYBOARD_CLOSE).getBoundsInRoot()
            assertTrue(hint.bottom <= icon.top + 1.dp, "the hint $hint is above the icon $icon")
            val middle = (icon.left + icon.right) / 2
            assertTrue(middle >= hint.left && middle <= hint.right, "the icon is at the hint's arrow")
            assertTrue(Hint.CloseKeyboard in store.read(), "it counts as shown when it appears")
        }

    @Test
    fun aTapClosesTheHintAndItDoesNotComeAgain() = run(earlierVisit) { place, _, keyboard ->
        keyboard(true)
        waitForIdle()
        closeHint(text)
        assertTrue(!isShown(), "the tap closes it")
        keyboard(false)
        waitForIdle()
        keyboard(true)
        waitForIdle()
        assertTrue(!isShown() && place.active == null, "it doesn't come again")
    }

    @Test
    fun whenTheOthersAreShownInTheSameOpeningTheHintWaitsForTheNextOpening() = run(setOf(Hint.Drop, Hint.Swipe)) { place, _, keyboard ->
        keyboard(true)
        waitForIdle()
        assertEquals(Hint.NextField, place.active, "the next field comes first")
        closeHint(ScreenLabels.HINT_NEXT_FIELD)
        assertEquals(Hint.AddSet, place.active, "the cursor is in the last set")
        closeHint(ScreenLabels.HINT_ADD_SET)
        assertTrue(!isShown() && place.active == null, "not in the opening in which the others were shown")
        keyboard(false)
        waitForIdle()
        keyboard(true)
        waitForIdle()
        assertTrue(isShown(), "at the next opening")
    }

    @Test
    fun noHintBeforeTheHintsAboutTheNextFieldAndAddingASetWereShown() = run(setOf(Hint.Drop, Hint.Swipe)) { place, _, keyboard ->
        keyboard(true)
        waitForIdle()
        keyboard(false)
        waitForIdle()
        keyboard(true)
        waitForIdle()
        assertTrue(!isShown() && place.active != Hint.CloseKeyboard, "the hint about closing the keyboard waits")
    }

    @Test
    fun theHintAboutTheNextFieldComesBeforeTheOneAboutAddingASetWhenTheKeyboardComesAfterTheCursor() =
        run(setOf(Hint.Drop, Hint.Swipe)) { place, _, keyboard ->
            mainClock.autoAdvance = false
            mainClock.advanceTimeBy(100)
            assertEquals(null, place.active, "no keyboard yet: the hint about adding a set waits for it")
            keyboard(true)
            mainClock.advanceTimeBy(100)
            assertEquals(Hint.NextField, place.active)
        }
}
