package io.github.tbgardner.fitness.acceptance.exercises

import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.create
import io.github.tbgardner.fitness.acceptance.support.customExercises
import io.github.tbgardner.fitness.acceptance.support.expectDuplicate
import io.github.tbgardner.fitness.acceptance.support.expectRejected
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** TC-7.6.1: a catalogue name with other whitespace around it is a duplicate (SPEC-001/US-7.AC-6). One run per row. */
@RunWith(Parameterized::class)
class CatalogueNameTrimmedDuplicateTest(private val row: NameRow) {
    @Test
    fun tc_7_6_1_catalogueNameWithOuterWhitespaceIsBlockedAndNothingStored() = apiTest {
        // Given the catalogue contains Barbell Bench Press
        assertTrue(
            api.listExercises().any {
                it.name == "Barbell Bench Press" && it.source == ExerciseSource.CATALOGUE
            },
            "given: the catalogue has it",
        )

        // When a user creates a custom exercise with main muscle group chest and the name in the table
        // Then creation is blocked with the message and nothing more is stored
        expectDuplicate(row.name, "chest")
        assertEquals(emptyList(), customExercises())
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<NameRow> = listOf(
            NameRow(" barbell bench press ", "one space before and one after"),
            NameRow("\tBarbell Bench Press\t", "one tab before and one after"),
            NameRow("${NBSP}barbell bench press$NBSP", "one non-breaking space before and one after"),
        )
    }
}

/** TC-7.6.2: an own name with other whitespace around it is a duplicate (SPEC-001/US-7.AC-6). One run per row. */
@RunWith(Parameterized::class)
class OwnNameTrimmedDuplicateTest(private val row: NameRow) {
    @Test
    fun tc_7_6_2_ownNameWithOuterWhitespaceIsBlockedAndStillOneLandminePress() = apiTest {
        // Given the user already created Landmine Press
        create("Landmine Press", "shoulders")

        // When they create a custom exercise with main muscle group shoulders and the name in the table
        // Then creation is blocked with the message and nothing more is stored
        expectDuplicate(row.name, "shoulders")
        assertEquals(listOf("Landmine Press"), customExercises().map { it.name })
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<NameRow> = listOf(
            NameRow(" landmine press ", "one space before and one after"),
            NameRow("\tLANDMINE PRESS", "one tab before"),
            NameRow("Landmine Press$NBSP", "one non-breaking space after"),
        )
    }
}

/** TC-7.7.1: a name that differs in its inner whitespace is a different name (SPEC-001/US-7.AC-7). One run per row. */
@RunWith(Parameterized::class)
class InnerWhitespaceIsDifferentNameTest(private val row: NameRow) {
    @Test
    fun tc_7_7_1_nameWithOtherInnerWhitespaceIsSavedNextToTheExistingOne() = apiTest {
        // Given Barbell Bench Press in the catalogue, the user's own custom exercise Landmine Press, and no exercise with the name in the table
        create("Landmine Press", "shoulders")
        val before = api.listExercises()
        assertTrue(before.any { it.name == "Barbell Bench Press" && it.source == ExerciseSource.CATALOGUE }, "given: the catalogue has it")
        assertTrue(before.none { it.name == row.name }, "given: no exercise has the name in the table")

        // When the user creates a custom exercise with the name in the table and a main muscle group
        create(row.name, "chest")

        // Then it is saved and their exercise list returns it with exactly that name, next to the existing exercise
        val after = api.listExercises()
        assertEquals(1, after.count { it.name == row.name }, "the list returns it with exactly that name")
        assertTrue(
            after.any {
                it.name == "Landmine Press" && it.source == ExerciseSource.CUSTOM
            },
            "the existing custom exercise is still listed",
        )
        assertTrue(
            after.any {
                it.name == "Barbell Bench Press" && it.source == ExerciseSource.CATALOGUE
            },
            "the catalogue exercise is still listed",
        )
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<NameRow> = listOf(
            NameRow("Barbell  Bench Press", "two spaces between Barbell and Bench"),
            NameRow("Barbell\tBench Press", "a tab instead of the first space"),
            NameRow("Barbell${NBSP}Bench Press", "a non-breaking space instead of the first space"),
            NameRow("Landmine  Press", "two spaces between the words"),
        )
    }
}

/** TC-7.8.1: outer whitespace is removed from the saved name (SPEC-001/US-7.AC-8). One new user per row. */
@RunWith(Parameterized::class)
class OuterWhitespaceTrimmedTest(private val row: NameRow) {
    @Test
    fun tc_7_8_1_nameIsSavedWithoutOuterWhitespace() = apiTest {
        // Given a new logged-in user with no exercise named Landmine Press
        assertTrue(api.listExercises().none { it.name == "Landmine Press" }, "given: no exercise named Landmine Press")

        // When they create a custom exercise with main muscle group shoulders and the name in the table
        create(row.name, "shoulders")

        // Then it is saved, and their exercise list returns it named exactly "Landmine Press"
        assertEquals(listOf("Landmine Press"), customExercises().map { it.name })
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<NameRow> = listOf(
            NameRow(" Landmine Press ", "one space before and one after"),
            NameRow("\tLandmine Press\t", "one tab before and one after"),
            NameRow("${NBSP}Landmine Press$NBSP", "one non-breaking space before and one after"),
        )
    }
}

/** TC-7.9.2: an empty or whitespace-only name is rejected by the API (SPEC-001/US-7.AC-9). One run per row. */
@RunWith(Parameterized::class)
class EmptyNameRejectedTest(private val row: NameRow) {
    @Test
    fun tc_7_9_2_emptyOrWhitespaceNameIsRejectedAndNothingStored() = apiTest {
        // Given a client that skips its own validation (the test calls the API directly)

        // When it creates a custom exercise with main muscle group legs and the name in the table
        expectRejected(422, "creating a name of only whitespace") { create(row.name, "legs") }

        // Then creation is rejected and nothing is stored
        assertEquals(emptyList(), customExercises())
    }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun rows(): List<NameRow> = listOf(
            NameRow("", "empty"),
            NameRow("   ", "three spaces"),
            NameRow("\t", "one tab"),
            NameRow(NBSP, "one non-breaking space"),
        )
    }
}
