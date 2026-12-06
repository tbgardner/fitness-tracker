package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDate

/** A workout input at [performedAt] (ISO 8601 with offset) with the given exercises. */
fun workoutInput(performedAt: String, vararg exercises: WorkoutExerciseInputDto) =
    WorkoutInputDto(PerformedAt.parse(performedAt), exercises.toList())

/** One exercise with sets given as reps to weight. */
fun exerciseInput(exerciseId: String, vararg repsAndWeight: Pair<Int, Double>) =
    WorkoutExerciseInputDto(exerciseId, repsAndWeight.map { SetDto(it.first, it.second) })

/** The dots the calendar shows for [day]: distinct main muscle groups of all its workouts, in the order of SPEC-001/BR-5. */
suspend fun ApiUser.dotsOn(day: LocalDate): List<MuscleGroup> =
    api.listWorkouts(day, day).flatMap { it.mainMuscleGroups }.distinct().sortedBy { it.ordinal }

/** Creates a workout through the API and returns it. */
suspend fun ApiUser.log(performedAt: String, vararg exercises: WorkoutExerciseInputDto): WorkoutDto =
    api.createWorkout(workoutInput(performedAt, *exercises))
