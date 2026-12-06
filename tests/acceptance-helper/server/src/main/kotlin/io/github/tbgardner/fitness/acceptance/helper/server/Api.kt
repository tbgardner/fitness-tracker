package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset

/**
 * Logs workouts through the HTTP API as the test user (FLC-004), the way the apps do: sign-in with the COMP-1 Cognito client
 * (SRP, tokens in memory only), then createWorkout with the COMP-1 API client. It uses the user's own token, so the helper needs
 * no AWS permission for it. Failures name only the auth error case or the error's class, never the email or the password.
 */
class ApiWorkoutLogger(private val config: CognitoConfig, private val apiUrl: String) : WorkoutLogger {
    override fun log(email: String, password: String, workout: HelperWorkout): String = runBlocking {
        val cognito = CognitoClient(config, InMemoryTokenStorage())
        val signedIn = cognito.signIn(email, password)
        if (signedIn is AuthResult.Failure) throw IllegalStateException("sign-in failed: ${signedIn.error.name}")
        FitnessApiClient(apiUrl, AccessTokenProvider { (cognito.accessToken() as? AuthResult.Success)?.value?.value }).use { api ->
            api.createWorkout(workout.toInput()).id
        }
    }
}

/** The helper's workout as createWorkout's input. */
fun HelperWorkout.toInput(): WorkoutInputDto = WorkoutInputDto(
    performedAt = PerformedAt(LocalDateTime.parse(dateTime), UtcOffset.parse(offset)),
    exercises = exercises.map { exercise ->
        WorkoutExerciseInputDto(exercise.exerciseId, exercise.sets.map { SetDto(it.reps, it.weightKg) })
    },
)
