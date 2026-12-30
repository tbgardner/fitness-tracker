package io.github.tbgardner.fitness.acceptance.helper

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.readLine
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.Dispatchers

/** The kind of a stored code (DES-001 §10): a verification code (`VERIFY#`) or a password-reset code (`RESET#`). */
enum class CodeKind { VERIFY, RESET }

/** An account's status in the dev user pool, read with AdminGetUser (TST-001 test_data). */
enum class AccountStatus {
    /** Signed up, not verified (Cognito UNCONFIRMED). */
    PENDING,

    /** Verified (Cognito CONFIRMED). */
    VERIFIED,

    /** No account for the email. */
    NONE,

    /** Any other Cognito status. TST-001 has no case for it; a test that gets it should fail. */
    OTHER,
}

/**
 * A code the dev code catcher stored. [storedAt] is the UTC instant of its sort key, so "a new code was stored after the action"
 * is "the newest code's [storedAt] changed". [toString] never shows the code: CI logs are public (DES-001 §9).
 */
class StoredCode(val code: String, val storedAt: String) {
    override fun toString(): String = "StoredCode(storedAt=$storedAt, code=******)"

    override fun equals(other: Any?): Boolean = other is StoredCode && other.code == code && other.storedAt == storedAt

    override fun hashCode(): Int = 31 * code.hashCode() + storedAt.hashCode()
}

/** The helper answered with an error; the message never holds an email address or a code. */
open class AcceptanceHelperException(message: String) : Exception(message)

/** FLC-047: the month's test sign-ups reached the cap, so the helper signed up no new user; the test should be skipped. */
class SignUpCapReachedException(message: String) : AcceptanceHelperException(message)

/** The helper's host as seen from this platform: the runner's loopback address (on the Android emulator, 10.0.2.2). */
expect val defaultHelperHost: String

/**
 * The acceptance helper (tests/acceptance-helper/server), which runs on the CI runner with the test role (DES-001 §9, Q-10). Only
 * test users (emails ending in `@example.com`, DES-001 §10) are accepted. Every call opens one connection.
 */
class AcceptanceHelper(private val host: String = defaultHelperHost, private val port: Int = HelperProtocol.DEFAULT_PORT) {
    /** Fails if the helper is not reachable. */
    suspend fun ping() {
        call(HelperRequest(HelperProtocol.OP_PING))
    }

    /** The newest stored code of [email] and [kind], or null when none is stored. */
    suspend fun newestCode(email: String, kind: CodeKind): StoredCode? {
        val response = call(HelperRequest(HelperProtocol.OP_NEWEST_CODE, email = email, kind = kind.name))
        val code = response.code ?: return null
        return StoredCode(code, response.storedAt.orEmpty())
    }

    /** The status of [email]'s account in the dev user pool (AdminGetUser). */
    suspend fun accountStatus(email: String): AccountStatus {
        val response = call(HelperRequest(HelperProtocol.OP_ACCOUNT_STATUS, email = email))
        return AccountStatus.valueOf(response.status ?: throw AcceptanceHelperException("no status in the response"))
    }

    /** Removes [email]'s account from the dev user pool (AdminDeleteUser); false when there was none. */
    suspend fun deleteUser(email: String): Boolean {
        val response = call(HelperRequest(HelperProtocol.OP_DELETE_USER, email = email))
        return response.deleted ?: throw AcceptanceHelperException("no result in the response")
    }

    /**
     * Logs [workout] for the test user [email] through the API (FLC-004): the helper signs in with [password] (the test data's)
     * and calls createWorkout. Returns the new workout's id. Works against dev once the Cognito client and createWorkout exist.
     */
    suspend fun logWorkout(email: String, password: String, workout: HelperWorkout): String {
        val response = call(HelperRequest(HelperProtocol.OP_LOG_WORKOUT, email = email, password = password, workout = workout))
        return response.workoutId ?: throw AcceptanceHelperException("no workout id in the response")
    }

    /**
     * Sets rest settings of the test user [email] through the API (PLAN-006/TASK-8): see [HelperProtocol.OP_SET_REST_SETTINGS]. The
     * helper signs in with [password] (the test data's).
     */
    suspend fun setRestSettings(email: String, password: String, settings: HelperRestSettings): HelperRestKept {
        val request = HelperRequest(HelperProtocol.OP_SET_REST_SETTINGS, email = email, password = password, restSettings = settings)
        return call(request).restKept ?: throw AcceptanceHelperException("no result in the response")
    }

    /**
     * The user's own rest time of [exerciseId], [seconds] long: 15 makes the rest of 0:15 that the e2e cases wait for (ARCH-006 §8).
     * Answers what the API kept.
     */
    suspend fun setRestTime(email: String, password: String, exerciseId: String, seconds: Int) =
        setRestSettings(email, password, HelperRestSettings(exerciseId = exerciseId, seconds = seconds))

    /** Turns the rest timer of the test user [email] on or off. Answers what the API kept. */
    suspend fun setRestTimer(email: String, password: String, on: Boolean) =
        setRestSettings(email, password, HelperRestSettings(timerOn = on))

    /**
     * Removes all of the fixed test account [email]'s data except its profile (FLC-046): its workouts, performance items, custom
     * exercises and name locks. Returns how many items were removed. The helper refuses an email that is not a fixed account's.
     */
    suspend fun resetUserData(email: String): Int {
        val response = call(HelperRequest(HelperProtocol.OP_RESET_USER_DATA, email = email))
        return response.removed ?: throw AcceptanceHelperException("no result in the response")
    }

    /**
     * Prepares the fixed test account [email] for a test (FLC-046, TST-001 test_data): verified, signing in with [password], and
     * with no data. Returns true when the account had to be signed up.
     */
    suspend fun prepareFixedAccount(email: String, password: String): Boolean {
        val response = call(HelperRequest(HelperProtocol.OP_PREPARE_FIXED_ACCOUNT, email = email, password = password))
        return response.created ?: throw AcceptanceHelperException("no result in the response")
    }

    /** The month's count of sign-ups in the dev pool (FLC-047). */
    suspend fun signUpsThisMonth(): Int {
        val response = call(HelperRequest(HelperProtocol.OP_SIGN_UPS_THIS_MONTH))
        return response.count ?: throw AcceptanceHelperException("no count in the response")
    }

    /** The access code of the stand-in provider's page (ARCH-004 D-8). A secret: type it into the page, never print it. */
    suspend fun testProviderAccessCode(): String {
        val response = call(HelperRequest(HelperProtocol.OP_TEST_PROVIDER_ACCESS_CODE))
        return response.code ?: throw AcceptanceHelperException("no access code in the response")
    }

    /**
     * Resets the notice-step provider account [accountId] of [provider] to "not accepted" (FLC-077, ARCH-004 D-8), so its next sign-in
     * meets the notice step: its accepted privacy-notice version and its profile go, the account stays. Returns how many of the two were
     * removed; 0 when the account has no user yet. The helper refuses every account but [ProviderAccounts.noticeStep].
     */
    suspend fun resetProviderNotice(provider: StandInProvider, accountId: String): Int =
        resetProvider(HelperProtocol.OP_RESET_PROVIDER_NOTICE, provider, accountId)

    /**
     * [resetUserData] for the provider account [accountId] of [provider] (FLC-077, FLC-078): removes its workouts and custom exercises,
     * never the user. Returns how many items were removed; 0 when the account has no user yet. The helper refuses every account but
     * [ProviderAccounts.userDataReset], which holds more accounts than [resetProviderNotice] accepts.
     */
    suspend fun resetProviderUserData(provider: StandInProvider, accountId: String): Int =
        resetProvider(HelperProtocol.OP_RESET_PROVIDER_USER_DATA, provider, accountId)

    /**
     * Whether the new-user provider account [accountId] of [provider] has a user in the dev user pool (FLC-080, AdminGetUser). Read-only:
     * it never deletes or changes the user. The helper refuses every account but [ProviderAccounts.newUsers].
     */
    suspend fun providerUserExists(provider: StandInProvider, accountId: String): Boolean {
        val request = HelperRequest(HelperProtocol.OP_PROVIDER_USER_EXISTS, provider = provider.identityProvider, accountId = accountId)
        return call(request).exists ?: throw AcceptanceHelperException("no result in the response")
    }

    private suspend fun resetProvider(op: String, provider: StandInProvider, accountId: String): Int {
        val response = call(HelperRequest(op, provider = provider.identityProvider, accountId = accountId))
        return response.removed ?: throw AcceptanceHelperException("no result in the response")
    }

    private suspend fun call(request: HelperRequest): HelperResponse {
        val line = exchange(HelperProtocol.json.encodeToString(HelperRequest.serializer(), request))
        val response = HelperProtocol.json.decodeFromString(HelperResponse.serializer(), line)
        val error = response.error
        if (!response.ok && error != null && error.startsWith(HelperProtocol.SIGN_UP_CAP_ERROR)) {
            throw SignUpCapReachedException(error.removePrefix(HelperProtocol.SIGN_UP_CAP_ERROR).removePrefix(": "))
        }
        if (!response.ok) throw AcceptanceHelperException(response.error ?: "the helper refused the request")
        return response
    }

    private suspend fun exchange(requestLine: String): String {
        SelectorManager(Dispatchers.Default).use { selector ->
            aSocket(selector).tcp().connect(host, port).use { socket ->
                val output = socket.openWriteChannel(autoFlush = true)
                output.writeStringUtf8(requestLine + "\n")
                return socket.openReadChannel().readLine()
                    ?: throw AcceptanceHelperException("the helper closed the connection without an answer")
            }
        }
    }
}
