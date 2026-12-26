@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.cards

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.acceptance.ui.support.CARD_CATALOGUE
import io.github.tbgardner.fitness.acceptance.ui.support.CardApi
import io.github.tbgardner.fitness.acceptance.ui.support.CardTexts
import io.github.tbgardner.fitness.acceptance.ui.support.FixedTime
import io.github.tbgardner.fitness.acceptance.ui.support.assertPicture
import io.github.tbgardner.fitness.acceptance.ui.support.cardReading
import io.github.tbgardner.fitness.acceptance.ui.support.cardReadings
import io.github.tbgardner.fitness.acceptance.ui.support.listedCards
import io.github.tbgardner.fitness.acceptance.ui.support.openExercisePicker
import io.github.tbgardner.fitness.acceptance.ui.support.savedWorkout
import io.github.tbgardner.fitness.acceptance.ui.support.search
import io.github.tbgardner.fitness.acceptance.ui.support.selectFilter
import io.github.tbgardner.fitness.acceptance.ui.support.startCardApp
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/**
 * The exercise picker's cards (CP-005/US-6.AC-1 to AC-4, US-4.AC-11), on the shared screens with the API faked (TST-005 strategy
 * ui). The clock is 2026-12-25 18:05. A card shows the name, then "<Main>, <secondary>" (ARCH-005 §3.2) and the muscle picture, which
 * has no label: its colours are read from the pixels of the card, as the picture is drawn from shapes in the theme's colours.
 * The name is searched first where the list is long, so that the card is on the screen.
 */
class ExerciseCardsUiTest {
    @Test
    fun `tst_005_tc_4_11_1 the user's own Pull-Up and the catalogue's Pull-Up are both listed and can be told apart`() = runComposeUiTest {
        // Given a user with a custom exercise "Pull-Up" and the set 5 × 15 of 2026-12-01, both from before this change
        val api = CardApi(
            custom = mutableListOf(
                ExerciseDto("custom-pull-up", "Pull-Up", MuscleGroup.BACK, MuscleGroup.ARMS, ExerciseSource.CUSTOM),
            ),
            workouts = mutableListOf(
                savedWorkout(
                    "00000000-0000-4000-8000-000000000411",
                    "2026-12-01T17:00:00+02:00",
                    Triple("custom-pull-up", "Pull-Up", MuscleGroup.BACK),
                    sets = listOf(SetDto(reps = 5, weightKg = 15.0)),
                ),
            ),
        )
        startCardApp(api)

        // When they open the exercise picker
        openExercisePicker()
        search("Pull-Up")

        // Then their own Pull-Up and the catalogue's Pull-Up are both listed and can be told apart
        val cards = cardReadings("Pull-Up")
        assertEquals(2, cards.size, "the number of cards named Pull-Up")
        val own = cards.filter { card -> card.texts.any { it.contains(CardTexts.CUSTOM) } }
        val catalogue = cards.filter { card -> card.texts.none { it.contains(CardTexts.CUSTOM) } }
        assertEquals(1, own.size, "the cards of the user's own Pull-Up (marked \"${CardTexts.CUSTOM}\")")
        assertEquals(1, catalogue.size, "the cards of the catalogue's Pull-Up (not marked)")
        assertTrue(
            own.single().texts.contains(CardTexts.groupsLine(MuscleGroup.BACK, MuscleGroup.ARMS, custom = true)),
            "the own card reads ${own.single().texts}",
        )
        assertTrue(
            catalogue.single().texts.contains(CardTexts.groupsLine(MuscleGroup.BACK, MuscleGroup.ARMS)),
            "the catalogue's card reads ${catalogue.single().texts}",
        )
    }

    @Test
    fun `tst_005_tc_6_1_1 the exercises are cards with the name, the main muscle group in words and a muscle picture`() = runComposeUiTest {
        // Given a logged-in user
        startCardApp(CardApi())

        // When they open the exercise picker
        openExercisePicker()

        listOf(
            // Barbell Bench Press (chest, secondary arms): "Chest" in words; chest filled in, arms lighter
            Triple("Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
            // Cable Crunch (core, no secondary): "Core" in words; only core filled in
            Triple("Cable Crunch", MuscleGroup.CORE, null),
        ).forEach { (name, main, secondary) ->
            search(name)

            // Then the exercise is a card with the name and the main muscle group in words
            val reading = cardReading(name)
            assertEquals(
                listOf(name, CardTexts.groupsLine(main, secondary)),
                reading.texts,
                "the card of $name reads the name and its muscle groups",
            )
            // and a muscle picture with the main group filled in and the secondary one, if set, lighter
            assertPicture(name, main, secondary)
        }
    }

    @Test
    fun `tst_005_tc_6_2_1 the card of a custom exercise has the muscle picture with back filled in and arms lighter`() = runComposeUiTest {
        // Given a custom exercise "My Row" with main muscle group back and secondary muscle group arms
        val api = CardApi(
            custom = mutableListOf(ExerciseDto("custom-my-row", "My Row", MuscleGroup.BACK, MuscleGroup.ARMS, ExerciseSource.CUSTOM)),
        )
        startCardApp(api)

        // When the exercise picker lists it
        openExercisePicker()
        search("My Row")

        // Then its card has the muscle picture with back filled in and arms lighter
        assertPicture("My Row", MuscleGroup.BACK, MuscleGroup.ARMS)
    }

    @Test
    fun `tst_005_tc_6_3_1 searching and choosing a muscle group filter filter the cards`() = runComposeUiTest {
        // Given the exercise picker, with cards
        startCardApp(CardApi())
        openExercisePicker()

        // When the user searches for "squat"
        search("squat")

        // Then only exercises whose name contains "squat" are listed
        assertEquals(
            CARD_CATALOGUE.map { it.name }.filter { it.contains("squat", ignoreCase = true) }.sorted(),
            listedCards(),
            "the cards listed for \"squat\"",
        )

        // When the user clears the search and chooses the filter Chest
        search("")
        selectFilter(MuscleGroup.CHEST)

        // Then only exercises that the filter Chest of CP-001/US-6.AC-2 gives are listed: those whose main muscle group is chest
        assertEquals(
            CARD_CATALOGUE.filter { it.main == MuscleGroup.CHEST }.map { it.name }.sorted(),
            listedCards(),
            "the cards listed for the filter Chest",
        )
    }

    @Test
    fun `tst_005_tc_6_4_1 a card reads the name and its muscle groups, and nothing more for the picture`() = runComposeUiTest {
        // Given a user with a screen reader, on the exercise picker
        startCardApp(CardApi())
        openExercisePicker()

        listOf(
            // Barbell Bench Press: name, chest, arms
            Triple("Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
            // Cable Crunch: name, core
            Triple("Cable Crunch", MuscleGroup.CORE, null),
        ).forEach { (name, main, secondary) ->
            // When they reach the card
            search(name)

            // Then it reads the name and the muscle groups, and no label or text for the picture
            val reading = cardReading(name)
            assertEquals(listOf(name, CardTexts.groupsLine(main, secondary)), reading.texts, "the texts read at the card of $name")
            assertEquals(emptyList(), reading.labels, "the labels read at the card of $name")
        }
    }
}
