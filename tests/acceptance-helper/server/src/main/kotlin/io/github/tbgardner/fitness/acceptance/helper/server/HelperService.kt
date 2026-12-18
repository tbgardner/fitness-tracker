package io.github.tbgardner.fitness.acceptance.helper.server

import io.github.tbgardner.fitness.acceptance.helper.AccountStatus
import io.github.tbgardner.fitness.acceptance.helper.CodeKind
import io.github.tbgardner.fitness.acceptance.helper.HelperProtocol
import io.github.tbgardner.fitness.acceptance.helper.HelperRequest
import io.github.tbgardner.fitness.acceptance.helper.HelperResponse
import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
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
}

/** Logs a workout through the HTTP API as the test user (FLC-004). Returns the new workout's id. */
fun interface WorkoutLogger {
    fun log(email: String, password: String, workout: HelperWorkout): String
}

/**
 * Removes a fixed test account's data except its profile (FLC-046): in dev the items of its partition in the data table, in the
 * stand-in its in-memory data. Returns how many items were removed; 0 when the account has none, or no account.
 */
fun interface UserDataReset {
    fun reset(email: String): Int
}

/**
 * Makes sure a fixed test account exists, is verified and signs in with [password] (FLC-046). Returns true when it had to sign
 * the account up.
 */
fun interface FixedAccountPreparer {
    fun prepare(email: String, password: String): Boolean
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
            HelperResponse(ok = true, workoutId = logger.log(email, password, workout))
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
            val created = preparer.prepare(email, password)
            HelperResponse(ok = true, created = created, removed = reset.reset(email))
        }
        else -> HelperResponse(ok = false, error = "unknown operation")
    }

    private inline fun withTestUser(request: HelperRequest, action: (String) -> HelperResponse): HelperResponse {
        val email = request.email?.trim()
        if (email.isNullOrEmpty()) return HelperResponse(ok = false, error = "email is missing")
        if (!isTestUser(email)) return HelperResponse(ok = false, error = "not a test user: only @example.com addresses are accepted")
        return action(email)
    }

    companion object {
        /** DES-001 §10: a test user's email ends in `@example.com`, letter case ignored. */
        fun isTestUser(email: String): Boolean = email.lowercase().endsWith("@example.com")

        /** FLC-046: a fixed test account's local part holds `+fixed-`. */
        fun isFixedAccount(email: String): Boolean =
            isTestUser(email) && email.lowercase().substringBefore('@').contains(HelperProtocol.FIXED_ACCOUNT_TAG)
    }
}
