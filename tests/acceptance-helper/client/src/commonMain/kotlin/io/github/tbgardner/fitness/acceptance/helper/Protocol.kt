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

    /**
     * Sets the rest settings of a test user through the API, as the user (PLAN-006/TASK-8, ARCH-006 §6): the rest timer on or off
     * (`setRestTimer`) and/or the user's own rest time of one exercise (`setRestTime`, for example 15 seconds). Works against dev and
     * in the local stand-in alike: the helper signs in with the user's password and calls the API with the user's token.
     */
    const val OP_SET_REST_SETTINGS = "setRestSettings"

    /**
     * Removes all of a fixed test account's data except its profile (FLC-046, TST-001 test_data), so a test that reuses the
     * account starts with no data. Only for fixed accounts: test users whose email's local part holds [FIXED_ACCOUNT_TAG].
     */
    const val OP_RESET_USER_DATA = "resetUserData"

    /**
     * Makes sure the fixed test account exists, is verified and signs in with the given password, then removes its data as
     * [OP_RESET_USER_DATA] does (FLC-046). It signs the account up (public sign-up, newest stored code, confirmation) only when it
     * has no account, or after removing one that is pending, in another state or whose password no longer works.
     */
    const val OP_PREPARE_FIXED_ACCOUNT = "prepareFixedAccount"

    /** The month's count of sign-ups in the dev pool (FLC-047): the code catcher's counter, `SIGNUPS` / `yyyy-MM` in UTC. */
    const val OP_SIGN_UPS_THIS_MONTH = "signUpsThisMonth"

    /**
     * The access code of the stand-in provider's page (ARCH-004 D-8): against dev the helper reads it from the secret
     * `fiare/dev/test-provider` with the test role; the local stand-in makes one at start-up. The answer is in `code`. Never printed.
     */
    const val OP_TEST_PROVIDER_ACCESS_CODE = "testProviderAccessCode"

    /**
     * Resets a notice-step provider account to "not accepted" (FLC-077, ARCH-004 D-8): removes `custom:privacy_version` and the
     * profile, never the user. Only for [ProviderAccounts.noticeStep], named by `provider` and `accountId`.
     */
    const val OP_RESET_PROVIDER_NOTICE = "resetProviderNotice"

    /**
     * [OP_RESET_USER_DATA] for a provider account (FLC-077, FLC-078): removes its workouts and custom exercises, never the user. Only for
     * [ProviderAccounts.userDataReset], named by `provider` and `accountId`.
     */
    const val OP_RESET_PROVIDER_USER_DATA = "resetProviderUserData"

    /**
     * Whether a new-user provider account has a user in the pool (FLC-080, TC-5.5.1): AdminGetUser only, it changes nothing. Only for
     * [ProviderAccounts.newUsers], named by `provider` and `accountId`. The answer is in `exists`.
     */
    const val OP_PROVIDER_USER_EXISTS = "providerUserExists"

    /** The default monthly cap on new test users (FLC-047, TST-001 test_data: Monthly cap). */
    const val DEFAULT_SIGN_UP_CAP = 9000

    /** The start of the helper's error when prepareFixedAccount would have to sign up past the cap (FLC-047). */
    const val SIGN_UP_CAP_ERROR = "SIGN_UP_CAP"

    /** The privacy-notice version a fixed account accepts when it is signed up: the apps' current one (SignUpScreen.kt). */
    const val FIXED_ACCOUNT_PRIVACY_VERSION = "2026-12-07"

    /** The tag in a fixed test account's email: `user+fixed-<slot>-<test key>@example.com` (TST-001 test_data, FLC-046). */
    const val FIXED_ACCOUNT_TAG = "+fixed-"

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
    /** Cognito's name of the account's provider, `TestGoogle` or `TestApple` (the two provider resets, providerUserExists). */
    val provider: String? = null,
    /** The account id typed on the stand-in's page (the two provider resets, providerUserExists). */
    val accountId: String? = null,
    /** The rest settings to set (setRestSettings only). */
    val restSettings: HelperRestSettings? = null,
) {
    override fun toString(): String = "HelperRequest(op=$op, kind=$kind, email=${if (email == null) null else "***"}, " +
        "password=${if (password == null) null else "***"}, workout=$workout, provider=$provider, accountId=$accountId, " +
        "restSettings=$restSettings)"
}

/**
 * What [HelperProtocol.OP_SET_REST_SETTINGS] sets: [timerOn] when it is not null (`setRestTimer`), and [seconds] as the user's own rest
 * time of [exerciseId] when both are not null (`setRestTime`; 15 to 600, in steps of 15). The change counts as made at the moment of
 * the request.
 */
@Serializable
data class HelperRestSettings(val timerOn: Boolean? = null, val exerciseId: String? = null, val seconds: Int? = null)

/**
 * The rest settings as the API kept them after [HelperProtocol.OP_SET_REST_SETTINGS] (the answer of its last call): whether the timer is on,
 * and the user's own rest time in seconds of the exercise that was set, or null when none was set or none is kept.
 */
@Serializable
data class HelperRestKept(val timerOn: Boolean, val ownSeconds: Int? = null)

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
    /** How many items were removed (resetUserData, prepareFixedAccount, resetProviderNotice, resetProviderUserData). */
    val removed: Int? = null,
    /** Whether the fixed account had to be signed up (prepareFixedAccount only). */
    val created: Boolean? = null,
    /** The month's sign-up count (signUpsThisMonth only). */
    val count: Int? = null,
    /** The rest settings as kept (setRestSettings only). */
    val restKept: HelperRestKept? = null,
    /** Whether the provider account has a user (providerUserExists only). */
    val exists: Boolean? = null,
)
