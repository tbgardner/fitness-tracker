package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeApi
import io.github.tbgardner.fitness.acceptance.ui.support.addExercise
import io.github.tbgardner.fitness.acceptance.ui.support.enterSets
import io.github.tbgardner.fitness.acceptance.ui.support.startLoggedIn
import io.github.tbgardner.fitness.acceptance.ui.support.startNewWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.textOfLabelled
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Previous performance beside the sets being entered (SPEC-001/US-5.AC-2), on the shared screens with the API faked (TST-001 levels: ui). */
@OptIn(ExperimentalTestApi::class)
class PreviousPerformanceUiTest {
    @Test
    fun `tc_5_2_1 rows are aligned by set number and set 4 has an empty previous cell`() = runComposeUiTest {
        // Given previous performance with 3 sets
        val previousSets =
            listOf(SetDto(reps = 5, weightKg = 100.0), SetDto(reps = 5, weightKg = 105.0), SetDto(reps = 3, weightKg = 110.0))
        val api =
            FakeApi(
                PreviousPerformanceDto(
                    "00000000-0000-4000-8000-000000000001",
                    PerformedAt.parse("2026-03-08T18:00:00+00:00"),
                    previousSets,
                ),
            )
        startLoggedIn(api)
        startNewWorkout()
        addExercise("Back Squat")

        // When the user enters 4 sets
        enterSets("Back Squat", listOf(100 to 5, 105 to 5, 110 to 3, 110 to 2))

        // Then rows are aligned by set number
        previousSets.forEachIndexed { index, set ->
            val number = index + 1
            val cell = textOfLabelled(ExerciseTexts.previousOfSet(number))
            val expected = Regex("""\b${set.reps}\s*×\s*${set.weightKg.toInt()}(\.0+)?\s*(kg)?\b""")
            assertTrue(
                expected.containsMatchIn(cell),
                "the previous-performance cell of row $number shows ${set.reps} × ${set.weightKg.toInt()}, but shows \"$cell\"",
            )
        }

        // and row 4 has an empty previous-performance cell
        assertEquals("", textOfLabelled(ExerciseTexts.previousOfSet(4)), "the previous-performance cell of row 4 is empty")
    }
}
