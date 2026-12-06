package io.github.tbgardner.fitness.acceptance.ui

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.ExerciseTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FakeApi
import io.github.tbgardner.fitness.acceptance.ui.support.click
import io.github.tbgardner.fitness.acceptance.ui.support.hasAnyGroupLine
import io.github.tbgardner.fitness.acceptance.ui.support.hasGroupLine
import io.github.tbgardner.fitness.acceptance.ui.support.listedExercises
import io.github.tbgardner.fitness.acceptance.ui.support.openDetailsOf
import io.github.tbgardner.fitness.acceptance.ui.support.openExercisePicker
import io.github.tbgardner.fitness.acceptance.ui.support.search
import io.github.tbgardner.fitness.acceptance.ui.support.selectFilter
import io.github.tbgardner.fitness.acceptance.ui.support.startLoggedIn
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Searching and filtering the exercise picker, and the exercise details (SPEC-001/US-6.AC-2, AC-3), on the shared screens (TST-001 levels: ui). */
@OptIn(ExperimentalTestApi::class)
class ExercisePickerUiTest {
    private val curlExercises = listOf(
        "Barbell Curl",
        "Cable Curl",
        "Dumbbell Curl",
        "Hammer Curl",
        "Lying Leg Curl",
        "Preacher Curl",
        "Wrist Curl",
    )

    @Test
    fun `tc_6_2_1 typing a name part lists matching exercises whatever the letter case`() = runComposeUiTest {
        // Given the exercise picker with the catalogue
        startLoggedIn(FakeApi())
        openExercisePicker()

        // When the user types "curl", and separately "CURL"
        // Then both show exactly Barbell Curl, Cable Curl, Dumbbell Curl, Hammer Curl, Lying Leg Curl, Preacher Curl, Wrist Curl
        listOf("curl", "CURL").forEach { typed ->
            search(typed)
            assertEquals(curlExercises, listedExercises(), "the exercises listed for \"$typed\"")
        }
    }

    @Test
    fun `tc_6_2_2 the arms filter and the text press list only Close-Grip Bench Press`() = runComposeUiTest {
        // Given the exercise picker with the catalogue
        startLoggedIn(FakeApi())
        openExercisePicker()

        // When the user selects the arms filter and types "press"
        selectFilter(MuscleGroup.ARMS)
        search("press")

        // Then only Close-Grip Bench Press is listed
        assertEquals(listOf("Close-Grip Bench Press"), listedExercises(), "the exercises listed")
    }

    @Test
    fun `tc_6_3_1 details show the main muscle group and the secondary one only if set`() = runComposeUiTest {
        // Given the catalogue
        startLoggedIn(FakeApi())
        openExercisePicker()

        // When the user opens Barbell Bench Press, then Dumbbell Fly
        openDetailsOf("Barbell Bench Press")

        // Then Barbell Bench Press shows main chest and secondary arms;
        assertTrue(hasGroupLine(ExerciseTexts.MAIN_GROUP_FIELD, MuscleGroup.CHEST), "Barbell Bench Press shows main chest")
        assertTrue(hasGroupLine(ExerciseTexts.SECONDARY_GROUP_FIELD, MuscleGroup.ARMS), "Barbell Bench Press shows secondary arms")

        click(ExerciseTexts.BACK)
        openDetailsOf("Dumbbell Fly")

        // Dumbbell Fly shows main chest and no secondary group
        assertTrue(hasGroupLine(ExerciseTexts.MAIN_GROUP_FIELD, MuscleGroup.CHEST), "Dumbbell Fly shows main chest")
        assertFalse(hasAnyGroupLine(ExerciseTexts.SECONDARY_GROUP_FIELD), "Dumbbell Fly shows no secondary group")
    }
}
