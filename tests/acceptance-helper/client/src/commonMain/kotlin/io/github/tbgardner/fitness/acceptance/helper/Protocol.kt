package io.github.tbgardner.fitness.acceptance.helper

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The wire protocol between the acceptance helper and its client (PLAN-001/TASK-12, Q-TASK-12-3): one connection per request, the
 * request as one line of JSON, the response as one line of JSON, then the helper closes the connection.
 */
object HelperProtocol {
    /** The helper's TCP port on the runner's loopback address. */
    const val DEFAULT_PORT = 47613

    const val OP_PING = "ping"
    const val OP_NEWEST_CODE = "newestCode"
    const val OP_ACCOUNT_STATUS = "accountStatus"
    const val OP_DELETE_USER = "deleteUser"

    /** Logs a workout through the API as the test user (FLC-004): sign-in with the COMP-1 Cognito client, then createWorkout. */
    const val OP_LOG_WORKOUT = "logWorkout"

    val json = Json { ignoreUnknownKeys = true }
}

@Serializable
data class HelperRequest(
    val op: String,
    val email: String? = null,
    /** `VERIFY` or `RESET` (newestCode only). */
    val kind: String? = null,
    /** The test user's password (logWorkout only). Never printed: see [toString]. */
    val password: String? = null,
    /** The workout to log (logWorkout only). */
    val workout: HelperWorkout? = null,
) {
    override fun toString(): String =
        "HelperRequest(op=$op, kind=$kind, email=${if (email == null) null else "***"}, " +
            "password=${if (password == null) null else "***"}, workout=$workout)"
}

/**
 * A workout as createWorkout takes it (DES-001.openapi.yaml, D-8): the local date-time (`2026-03-01T10:00`) and its UTC offset
 * (`+01:00`), and the exercises by catalogue id with their sets.
 */
@Serializable
data class HelperWorkout(val dateTime: String, val offset: String, val exercises: List<HelperWorkoutExercise>)

@Serializable
data class HelperWorkoutExercise(val exerciseId: String, val sets: List<HelperSet>)

@Serializable
data class HelperSet(val reps: Int, val weightKg: Double)

@Serializable
data class HelperResponse(
    val ok: Boolean,
    /** Why the request failed; never holds an email address or a code. */
    val error: String? = null,
    val code: String? = null,
    val storedAt: String? = null,
    val status: String? = null,
    val deleted: Boolean? = null,
    /** The logged workout's id (logWorkout only). */
    val workoutId: String? = null,
)
