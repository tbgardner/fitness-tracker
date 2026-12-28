package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRestKept
import io.github.tbgardner.fitness.acceptance.helper.HelperRestSettings
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.UtcOffset
import kotlin.time.Clock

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

/**
 * Sets the rest settings through the HTTP API as the test user (PLAN-006/TASK-8), as [ApiWorkoutLogger] logs workouts: sign-in with the
 * COMP-1 Cognito client, then setRestTimer and setRestTime with the COMP-1 API client. The change counts as made now (ARCH-006 D-5).
 * Failures name only the auth error case or the error's class, never the email or the password.
 */
class ApiRestSettingsSetter(private val config: CognitoConfig, private val apiUrl: String) : RestSettingsSetter {
    override fun set(email: String, password: String, settings: HelperRestSettings): HelperRestKept = runBlocking {
        val cognito = CognitoClient(config, InMemoryTokenStorage())
        val signedIn = cognito.signIn(email, password)
        if (signedIn is AuthResult.Failure) throw IllegalStateException("sign-in failed: ${signedIn.error.name}")
        FitnessApiClient(apiUrl, AccessTokenProvider { (cognito.accessToken() as? AuthResult.Success)?.value?.value }).use { api ->
            var kept = settings.timerOn?.let { api.setRestTimer(RestTimerInputDto(it, Clock.System.now())) }
            val exerciseId = settings.exerciseId
            val seconds = settings.seconds
            if (exerciseId != null && seconds != null) {
                kept = api.setRestTime(exerciseId, RestTimeInputDto(seconds, Clock.System.now()))
            }
            val answer = kept ?: api.getRestSettings()
            HelperRestKept(answer.timerOn, exerciseId?.let { answer.own[it] })
        }
    }
}

/**
 * FLC-046: prepares a fixed test account in the dev user pool with the COMP-1 Cognito client, as TST-001 test_data says: a verified
 * account that signs in with the password is kept; one that is pending, in another state or doesn't sign in is removed (AdminDeleteUser)
 * and signed up again; a missing one is signed up (public sign-up with the apps' privacy-notice version, then confirmSignUp with the
 * newest stored code, read like the tests read it). Failures name only the auth error case, never the email or the password.
 */
class CognitoFixedAccountPreparer(
    private val config: CognitoConfig,
    private val codes: CodeStore,
    private val users: UserPoolAdmin,
    private val signUps: SignUpCount? = null,
    private val cap: Int = HelperProtocol.DEFAULT_SIGN_UP_CAP,
) : FixedAccountPreparer {
    override fun prepare(email: String, password: String): Boolean = runBlocking {
        if (users.status(email) == AccountStatus.VERIFIED &&
            CognitoClient(config, InMemoryTokenStorage()).signIn(email, password) is AuthResult.Success
        ) {
            return@runBlocking false
        }
        // FLC-047: no new user once the month's sign-ups reached the cap.
        signUps?.thisMonth()?.let { count -> if (count >= cap) throw SignUpCapReached(signUpCapMessage(count, cap)) }
        users.delete(email)
        signUpAndConfirm(email, password)
        true
    }

    private suspend fun signUpAndConfirm(email: String, password: String) {
        val cognito = CognitoClient(config, InMemoryTokenStorage())
        val signedUp = cognito.signUp(email, password, HelperProtocol.FIXED_ACCOUNT_PRIVACY_VERSION)
        if (signedUp is AuthResult.Failure) throw IllegalStateException("sign-up failed: ${signedUp.error.name}")
        val code = awaitCode(email)
        val confirmed = cognito.confirmSignUp(email, code)
        if (confirmed is AuthResult.Failure) throw IllegalStateException("confirmation failed: ${confirmed.error.name}")
        val signedIn = cognito.signIn(email, password)
        if (signedIn is AuthResult.Failure) throw IllegalStateException("sign-in failed: ${signedIn.error.name}")
    }

    /** The sign-up code, once the code catcher has stored it (the trigger runs asynchronously: up to 60 s). */
    private suspend fun awaitCode(email: String): String {
        repeat(60) {
            codes.newestCode(email.lowercase(), CodeKind.VERIFY)?.let { return it.code }
            delay(1_000)
        }
        throw IllegalStateException("no sign-up code was stored within 60 s")
    }
}

/** The helper's workout as createWorkout's input. */
fun HelperWorkout.toInput(): WorkoutInputDto = WorkoutInputDto(
    performedAt = PerformedAt(LocalDateTime.parse(dateTime), UtcOffset.parse(offset)),
    exercises = exercises.map { exercise ->
        WorkoutExerciseInputDto(exercise.exerciseId, exercise.sets.map { SetDto(it.reps, it.weightKg) })
    },
)
