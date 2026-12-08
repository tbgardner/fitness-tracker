package io.github.tbgardner.fitness.app.exercises

import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup

/**
 * The exercises the picker lists (SPEC-001/US-6.AC-2): those whose name contains [text], ignoring letter case, and whose
 * main muscle group is [group]. An empty [text] and a null [group] leave out nothing. The order is kept.
 */
internal fun filterExercises(exercises: List<ExerciseDto>, text: String, group: MuscleGroup?): List<ExerciseDto> =
    exercises.filter { it.name.contains(text, ignoreCase = true) && (group == null || it.mainMuscleGroup == group) }
