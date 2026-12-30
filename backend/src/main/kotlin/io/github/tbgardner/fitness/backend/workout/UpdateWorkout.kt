package io.github.tbgardner.fitness.backend.workout

import io.github.tbgardner.fitness.backend.api.ApiError
import io.github.tbgardner.fitness.backend.api.Caller
import io.github.tbgardner.fitness.backend.api.Operation
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.shared.calculation.mainMuscleGroups
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import io.github.tbgardner.fitness.shared.rest.keepSetTimes
import io.github.tbgardner.fitness.shared.validation.SERVER_CLOCK_TOLERANCE
import io.github.tbgardner.fitness.shared.validation.validateWorkout
import kotlin.time.Clock

/** How often a write is tried again when another request changed the workout in between. */
private const val ATTEMPTS = 3

/**
 * `updateWorkout` — PUT /workouts/{workoutId} (DES-001 AP-2, AP-3, D-6): replaces the date and contents of the caller's workout
 * and its performance items in one transaction, so calendar, PRs and previous performance follow at once (SPEC-001/BR-9). The
 * input is checked like createWorkout's (§7, BR-10, BR-11). Another user's workout is not found (SPEC-001/US-2.AC-4). For a user
 * without a profile item the [EnsureProfile] step runs (404 for a deleted account, §9; otherwise the write goes ahead).
 */
class UpdateWorkout(
    private val visibleExercises: VisibleExercises,
    private val workouts: WorkoutStore,
    private val ensureProfile: EnsureProfile,
    private val clock: Clock = Clock.System,
) {
    fun operation() = Operation("updateWorkout", "PUT /workouts/{workoutId}") { request ->
        val caller = request.caller
        val id = workoutIdOf(request)
        workouts.find(caller.userId, id) ?: throw ApiError.notFound()
        // The rule for keeping set times is applied before anything is stored (ARCH-006 D-7).
        val input = keepSetTimes(workoutInputOf(request.body))
        val now = clock.now()
        validateWorkout(input, now, SERVER_CLOCK_TOLERANCE, visibleExercises.bodyweightIdsOf(input)).firstOrNull()?.let {
            throw ApiError(422, it.code, it.message ?: INVALID_INPUT_MESSAGE, it.field)
        }
        val exercises = visibleExercisesOf(visibleExercises, ensureProfile, caller, input)
        val logged = input.exercises.map { exercise ->
            WorkoutExercise(exercise.exerciseId, exercise.sets.map { WorkoutSet(it.reps, it.weightKg, it.drop) })
        }
        val muscleGroups = mainMuscleGroups(logged.map { exercises.getValue(it.exerciseId) })
        val updated =
            replaceWorkout(workouts, ensureProfile, caller, id) { previous ->
                TimedWorkout(
                    previous.copy(performedAt = input.performedAt, exercises = logged, mainMuscleGroups = muscleGroups, updatedAt = now),
                    setTimesOf(input),
                )
            }
        workoutResponse(200, updated.workout, exercises, updated.setTimes)
    }
}

/**
 * Replaces the caller's workout [id] by [change] of the stored one (ARCH-005 AP-2), tried again when another request changed it in
 * between. 404 when it does not exist (any more). Shared by updateWorkout and by createWorkout for an id that is already stored.
 */
internal fun replaceWorkout(
    workouts: WorkoutStore,
    ensureProfile: EnsureProfile,
    caller: Caller,
    id: String,
    change: (Workout) -> TimedWorkout,
): TimedWorkout {
    var profileEnsured = false
    repeat(ATTEMPTS) {
        // 404 if it was deleted since.
        val previous = workouts.find(caller.userId, id) ?: throw ApiError.notFound()
        val updated = change(previous)
        when (workouts.updateTimed(caller.userId, previous, updated.workout, updated.setTimes)) {
            ChangeResult.DONE -> return updated
            ChangeResult.CHANGED -> Unit
            ChangeResult.NO_PROFILE -> {
                // False again after the step: account deletion removed the profile in the meantime.
                if (profileEnsured) throw ApiError.notFound()
                ensureProfile(caller)
                profileEnsured = true
            }
        }
    }
    error("the workout was changed by other requests in every attempt")
}
