package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.api.jsonResponse
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.Exercise
import kotlinx.serialization.builtins.ListSerializer

/** `listExercises` — GET /exercises: the catalogue plus the caller's own custom exercises (SPEC-001/BR-6, US-6.AC-1). */
class ListExercises(private val catalogue: Catalogue, private val exercises: ExerciseStore) {
    fun operation() = Operation("listExercises", "GET /exercises") { request ->
        val visible = catalogue.exercises + exercises.list(request.caller.userId)
        jsonResponse(200, ListSerializer(ExerciseDto.serializer()), visible.map { it.toDto() })
    }
}

internal fun Exercise.toDto() = ExerciseDto(id, name, mainMuscleGroup, secondaryMuscleGroup, source, bodyweight)
