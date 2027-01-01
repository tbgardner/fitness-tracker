package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.HelperResponse
import io.github.tbgardner.fitness.acceptance.helper.HelperRestKept
import io.github.tbgardner.fitness.acceptance.helper.HelperRestSettings
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccount
import io.github.tbgardner.fitness.acceptance.helper.ProviderAccounts
import io.github.tbgardner.fitness.acceptance.helper.StoredCode

/** The dev code catcher's table (DES-001 §10), read with dynamodb:Query only. */
fun interface CodeStore {
    /** The newest code of [lowerCasedEmail] and [kind], or null. */
    fun newestCode(lowerCasedEmail: String, kind: CodeKind): StoredCode?
}

/** The dev user pool, through AdminGetUser and AdminDeleteUser only. */
interface UserPoolAdmin {
    fun status(email: String): AccountStatus

    /** False when there was no account. */
    fun delete(email: String): Boolean

    /** Whether the pool has the user [username] (`TestGoogle_<id>`, `TestApple_<id>`; FLC-080). Reads only. */
    fun exists(username: String): Boolean
}

/** Logs a workout through the HTTP API as the test user (FLC-004). Returns the new workout's id. */
fun interface WorkoutLogger {
    fun log(email: String, password: String, workout: HelperWorkout): String
}

/** Sets the rest settings of a test user through the HTTP API, as that user (PLAN-006/TASK-8, ARCH-006 §6). Answers what was kept. */
fun interface RestSettingsSetter {
    fun set(email: String, password: String, settings: HelperRestSettings): HelperRestKept
}

/**
 * Removes a fixed test account's data except its profile (FLC-046; the account by its user name: the email, or a provider account's
 * `TestGoogle_<id>` or `TestApple_<id>`, FLC-077): in dev the items of its partition in the data table, in the
 * stand-in its in-memory data. Returns how many items were removed; 0 when the account has none, or no account.
 */
fun interface UserDataReset {
    fun reset(email: String): Int
}

/**
 * Resets the provider user [username] (`TestGoogle_<id>`, `TestApple_<id>`) to "not accepted" (FLC-077, ARCH-004 D-8): its accepted
 * privacy-notice version and its profile go, the user stays. Returns how many of the two were removed; 0 when there is no such user.
 */
fun interface ProviderNoticeReset {
    fun reset(username: String): Int
}

/**
 * Makes sure a fixed test account exists, is verified and signs in with [password] (FLC-046). Returns true when it had to sign
 * the account up.
 */
fun interface FixedAccountPreparer {
    fun prepare(email: String, password: String): Boolean
}

/** The month's count of sign-ups in the dev pool (FLC-047). */
fun interface SignUpCount {
    fun thisMonth(): Int
}

/** FLC-047: a fixed account would have had to be signed up although the month's sign-ups reached the cap. */
class SignUpCapReached(message: String) : RuntimeException(message)

/** The skip message of TST-001 test_data (Monthly cap): counts and the date, never an email. */
fun signUpCapMessage(count: Int, cap: Int, now: java.time.Instant = java.time.Instant.now()): String {
    val next = java.time.YearMonth.from(now.atZone(java.time.ZoneOffset.UTC)).plusMonths(1).atDay(1)
    return "monthly test sign-up cap reached ($count/$cap): no new test users until $next"
}

/**
 * Answers the helper's requests (tests/acceptance-helper/client, HelperProtocol). Only test users are accepted: an email that
 * does not end in `@example.com`, letter case ignored (DES-001 §10), is refused. Error messages never hold an email or a code.
 */
class HelperService(
    private val codes: CodeStore,
    private val users: UserPoolAdmin,
    private val workouts: WorkoutLogger? = null,
    private val userData: UserDataReset? = null,
    private val fixedAccounts: FixedAccountPreparer? = null,
    private val signUps: SignUpCount? = null,
    /** The access code of the stand-in provider's page (ARCH-004 D-8); null where there is none. */
    private val providerAccessCode: (() -> String)? = null,
    private val providerNotice: ProviderNoticeReset? = null,
    private val restSettings: RestSettingsSetter? = null,
    private val clock: java.time.Clock = java.time.Clock.systemUTC(),
) {
    fun handle(request: HelperRequest): HelperResponse = when (request.op) {
        HelperProtocol.OP_PING -> HelperResponse(ok = true)
        HelperProtocol.OP_NEWEST_CODE ->
            withTestUser(request) { email ->
                val kind = CodeKind.entries.firstOrNull { it.name == request.kind }
                    ?: return@withTestUser HelperResponse(ok = false, error = "kind must be VERIFY or RESET")
                val code = codes.newestCode(email.lowercase(), kind)
                HelperResponse(ok = true, code = code?.code, storedAt = code?.storedAt)
            }
        HelperProtocol.OP_ACCOUNT_STATUS -> withTestUser(request) { email ->
            HelperResponse(ok = true, status = users.status(email).name)
        }
        HelperProtocol.OP_DELETE_USER -> withTestUser(request) { email -> HelperResponse(ok = true, deleted = users.delete(email)) }
        HelperProtocol.OP_LOG_WORKOUT -> withTestUser(request) { email ->
            val logger = workouts
                ?: return@withTestUser HelperResponse(
                    ok = false,
                    error = "logWorkout is not configured (ACCEPTANCE_APP_CLIENT_ID, ACCEPTANCE_API_URL)",
                )
            val password = request.password
            if (password.isNullOrEmpty()) return@withTestUser HelperResponse(ok = false, error = "password is missing")
            val workout = request.workout ?: return@withTestUser HelperResponse(ok = false, error = "workout is missing")
            if (isAtAnHourOfToday(workout, clock.instant())) {
                return@withTestUser HelperResponse(ok = false, error = HOUR_OF_TODAY)
            }
            HelperResponse(ok = true, workoutId = logger.log(email, password, workout))
        }
        HelperProtocol.OP_SET_REST_SETTINGS -> withTestUser(request) { email ->
            val setter = restSettings
                ?: return@withTestUser HelperResponse(
                    ok = false,
                    error = "setRestSettings is not configured (ACCEPTANCE_APP_CLIENT_ID, ACCEPTANCE_API_URL)",
                )
            val password = request.password
            if (password.isNullOrEmpty()) return@withTestUser HelperResponse(ok = false, error = "password is missing")
            val settings = request.restSettings ?: return@withTestUser HelperResponse(ok = false, error = "restSettings is missing")
            val hasTime = settings.exerciseId != null && settings.seconds != null
            if ((settings.exerciseId == null) != (settings.seconds == null) || (settings.timerOn == null && !hasTime)) {
                return@withTestUser HelperResponse(ok = false, error = "restSettings needs timerOn, or exerciseId with seconds")
            }
            HelperResponse(ok = true, restKept = setter.set(email, password, settings))
        }
        HelperProtocol.OP_RESET_USER_DATA -> withTestUser(request) { email ->
            if (!isFixedAccount(email)) {
                return@withTestUser HelperResponse(ok = false, error = "not a fixed test account: resetUserData is only for those")
            }
            val reset = userData
                ?: return@withTestUser HelperResponse(ok = false, error = "resetUserData is not configured (DATA_TABLE_NAME)")
            HelperResponse(ok = true, removed = reset.reset(email))
        }
        HelperProtocol.OP_PREPARE_FIXED_ACCOUNT -> withTestUser(request) { email ->
            if (!isFixedAccount(email)) {
                return@withTestUser HelperResponse(ok = false, error = "not a fixed test account: prepareFixedAccount is only for those")
            }
            val password = request.password
            if (password.isNullOrEmpty()) return@withTestUser HelperResponse(ok = false, error = "password is missing")
            val preparer = fixedAccounts
                ?: return@withTestUser HelperResponse(
                    ok = false,
                    error = "prepareFixedAccount is not configured (ACCEPTANCE_APP_CLIENT_ID)",
                )
            val reset = userData
                ?: return@withTestUser HelperResponse(ok = false, error = "resetUserData is not configured (DATA_TABLE_NAME)")
            val created =
                try {
                    preparer.prepare(email, password)
                } catch (e: SignUpCapReached) {
                    return@withTestUser HelperResponse(ok = false, error = "${HelperProtocol.SIGN_UP_CAP_ERROR}: ${e.message}")
                }
            HelperResponse(ok = true, created = created, removed = reset.reset(email))
        }
        HelperProtocol.OP_SIGN_UPS_THIS_MONTH -> {
            val count = signUps ?: return HelperResponse(ok = false, error = "signUpsThisMonth is not configured")
            HelperResponse(ok = true, count = count.thisMonth())
        }
        HelperProtocol.OP_TEST_PROVIDER_ACCESS_CODE -> {
            val read = providerAccessCode ?: return HelperResponse(ok = false, error = "testProviderAccessCode is not configured")
            HelperResponse(ok = true, code = read())
        }
        HelperProtocol.OP_RESET_PROVIDER_NOTICE -> withProviderAccount(request, ProviderAccounts.noticeStep) { username ->
            val reset = providerNotice
                ?: return@withProviderAccount HelperResponse(ok = false, error = "resetProviderNotice is not configured")
            HelperResponse(ok = true, removed = reset.reset(username))
        }
        HelperProtocol.OP_RESET_PROVIDER_USER_DATA -> withProviderAccount(request, ProviderAccounts.userDataReset) { username ->
            val reset = userData
                ?: return@withProviderAccount HelperResponse(ok = false, error = "resetProviderUserData is not configured")
            HelperResponse(ok = true, removed = reset.reset(username))
        }
        HelperProtocol.OP_PROVIDER_USER_EXISTS -> withProviderAccount(request, ProviderAccounts.newUsers) { username ->
            HelperResponse(ok = true, exists = users.exists(username))
        }
        else -> HelperResponse(ok = false, error = "unknown operation")
    }

    /**
     * FLC-077, FLC-078, FLC-080: only the [accepted] accounts of the operation, matched by provider and account id together; [action] gets the
     * user name.
     */
    private inline fun withProviderAccount(
        request: HelperRequest,
        accepted: List<ProviderAccount>,
        action: (String) -> HelperResponse,
    ): HelperResponse {
        val account = accepted.firstOrNull {
            it.provider.identityProvider == request.provider && it.accountId() == request.accountId
        } ?: return HelperResponse(ok = false, error = "${request.op} does not accept this provider account")
        return action(account.userName)
    }

    private inline fun withTestUser(request: HelperRequest, action: (String) -> HelperResponse): HelperResponse {
        val email = request.email?.trim()
        if (email.isNullOrEmpty()) return HelperResponse(ok = false, error = "email is missing")
        if (!isTestUser(email)) return HelperResponse(ok = false, error = "not a test user: only @example.com addresses are accepted")
        return action(email)
    }

    companion object {
        private const val HOUR_OF_TODAY =
            "the workout is dated today at a fixed hour, which fails in every run before that hour: date it today at 00:00, or earlier"

        /**
         * Whether [workout] is dated today, in its own UTC offset, at any time but 00:00. Refused at every hour, also when the time has
         * passed, so that such a test fails in its first run and not only in a run that starts earlier in the day (FLC-157). A date-time
         * that can't be read is left to the API.
         */
        internal fun isAtAnHourOfToday(workout: HelperWorkout, now: java.time.Instant): Boolean = try {
            val at = java.time.LocalDateTime.parse(workout.dateTime)
            val today = now.atOffset(java.time.ZoneOffset.of(workout.offset)).toLocalDate()
            at.toLocalDate() == today && at.toLocalTime() != java.time.LocalTime.MIDNIGHT
        } catch (e: java.time.DateTimeException) {
            false
        }

        /** DES-001 §10: a test user's email ends in `@example.com`, letter case ignored. */
        fun isTestUser(email: String): Boolean = email.lowercase().endsWith("@example.com")

        /** FLC-046: a fixed test account's local part holds `+fixed-`. */
        fun isFixedAccount(email: String): Boolean =
            isTestUser(email) && email.lowercase().substringBefore('@').contains(HelperProtocol.FIXED_ACCOUNT_TAG)
    }
}
