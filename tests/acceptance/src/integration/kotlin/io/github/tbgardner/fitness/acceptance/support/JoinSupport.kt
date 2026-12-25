package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import software.amazon.awssdk.services.cognitoidentityprovider.model.UserNotFoundException
import java.util.Base64
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail

/** The error code of the notice gate (ARCH-004 D-4). */
const val NOTICE_REQUIRED_CODE = "PRIVACY_NOTICE_REQUIRED"

/** The day of the join cases' workout (TST-004 test_data: Deadlift 1 x 5 at 100 kg). */
val JOIN_WORKOUT_DAY = LocalDate(2025, 3, 10)

/** The `sub` claim of the access token of [client]'s session: the account the session is in (TST-004/Q-2: "no second account" = the same `sub`). Never prints a token. */
suspend fun CognitoClient.sessionSub(): String {
    val token = assertIs<AuthResult.Success<*>>(accessToken(), "the session has an access token").value as AccessToken
    val payload = token.value.split('.').getOrNull(1) ?: fail("the access token is not a JWT")
    val json = String(Base64.getUrlDecoder().decode(payload))
    return Json.parseToJsonElement(json).jsonObject["sub"]?.jsonPrimitive?.content ?: fail("the access token has no sub")
}

/** A password account (a fixed account of TST-004 test_data) with one logged workout, logged in. */
class PasswordWithWorkout(val email: String, val sub: String, val app: App)

/**
 * Makes [email] a verified password account with its data removed (FixedAccounts, TST-001 test_data), logs in, logs one Deadlift
 * workout (1 set of 5 at 100 kg; TST-004 test_data) and returns the account with its `sub`.
 */
suspend fun passwordAccountWithDeadlift(email: String): PasswordWithWorkout {
    FixedAccounts.prepare(email, CASE_PASSWORD)
    val app = App()
    assertIs<AuthResult.Success<*>>(app.client.signIn(email, CASE_PASSWORD), "given: the password account logs in")
    val sub = assertNotNull(ProviderAccounts.read(email), "given: the password account exists").sub
    assertEquals(sub, app.client.sessionSub(), "given: the password session is in the account")
    ApiOf(app).use { it.createWorkout(workoutInput("2025-03-10T10:00:00Z", exerciseInput("deadlift", 5 to 100.0))) }
    return PasswordWithWorkout(email, sub, app)
}

/** A client of the HTTP API for the session of [app]. */
@Suppress("FunctionName")
fun ApiOf(app: App) = io.github.tbgardner.fitness.shared.api.FitnessApiClient(
    io.github.tbgardner.fitness.acceptance.DevStack.API_URL,
    io.github.tbgardner.fitness.shared.api.AccessTokenProvider { (app.client.accessToken() as? AuthResult.Success)?.value?.value },
)

/** Asserts the session of [client] with [api] is in the account [sub], with no notice step and with the Deadlift workout. */
suspend fun assertInAccountWithWorkout(
    client: CognitoClient,
    api: io.github.tbgardner.fitness.shared.api.FitnessApiClient,
    sub: String,
    what: String,
) {
    assertEquals(sub, client.sessionSub(), "$what: the session is in the same account (the same sub)")
    val workouts = api.listWorkouts(JOIN_WORKOUT_DAY, JOIN_WORKOUT_DAY)
    assertTrue(workouts.any { "Deadlift" in it.exerciseNames }, "$what: the Deadlift workout is shown: $workouts")
}

/** Removes the Cognito user named [username] when it exists (the stand-in's user of an earlier run: the new-user cases begin by deleting what the last left, ARCH-004 D-8). */
fun ProviderAccounts.deleteIfExists(username: String) {
    try {
        DevPool.cognito.adminDeleteUser { it.userPoolId(DevPool.cognitoConfig.userPoolId).username(username) }
    } catch (_: UserNotFoundException) {
        // Nothing left by the last run.
    }
}
