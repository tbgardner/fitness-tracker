package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.prs.plainNumber
import io.github.tbgardner.fitness.app.prs.prsToShow
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlin.test.Test
import kotlin.test.assertEquals

class PrDashboardTest {
    private fun pr(name: String, group: MuscleGroup) = PersonalRecordDto(
        exerciseId = name, exerciseName = name, mainMuscleGroup = group, reps = 5, weightKg = 100.0, setScore = 500.0,
        workoutId = "00000000-0000-4000-8000-000000000091", performedAt = PerformedAt.parse("2027-03-03T08:00:00+02:00"), setNumber = 1,
    )

    private val records = listOf(
        pr("Overhead Press", MuscleGroup.SHOULDERS),
        pr("Back Squat", MuscleGroup.LEGS),
        pr("Leg Press", MuscleGroup.LEGS),
    )

    @Test
    fun sortedAlphabetically() {
        assertEquals(listOf("Back Squat", "Leg Press", "Overhead Press"), prsToShow(records, null).map { it.exerciseName })
    }

    @Test
    fun filteredByMainMuscleGroup() {
        assertEquals(listOf("Back Squat", "Leg Press"), prsToShow(records, MuscleGroup.LEGS).map { it.exerciseName })
    }

    @Test
    fun numbersShowWithoutNeedlessDecimals() {
        assertEquals("100", plainNumber(100.0))
        assertEquals("62.5", plainNumber(62.5))
    }
}
