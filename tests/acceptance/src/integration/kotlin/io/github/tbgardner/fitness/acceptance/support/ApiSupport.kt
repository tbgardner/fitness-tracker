package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.AccessToken
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlin.test.assertEquals
import kotlin.test.fail
import kotlin.time.Duration.Companion.minutes

/** The message of a 409 DUPLICATE_NAME answer (DES-001.openapi.yaml createExercise; SPEC-001/US-7.AC-3). */
const val DUPLICATE_NAME_MESSAGE = "An exercise with this name already exists"

/** An HTTP answer of the API: status and parsed JSON body (null when the body is empty). */
class ApiResponse(val status: Int, val body: JsonElement?) {
    val code: String? get() = (body as? JsonObject)?.get("code")?.jsonPrimitive?.content
    val message: String? get() = (body as? JsonObject)?.get("message")?.jsonPrimitive?.content
    override fun toString(): String = "ApiResponse(status=$status, code=$code)"
}

/** An exercise as listExercises returns it (DES-001.openapi.yaml Exercise). */
data class ExerciseView(val id: String, val name: String, val mainMuscleGroup: String, val secondaryMuscleGroup: String?, val source: String)

/** One catalogue exercise of DES-001-catalogue.yaml. */
data class CatalogueExercise(val id: String, val name: String, val main: String)

/** The approved catalogue, read from DES-001-catalogue.yaml (TST-001 test_data: "The catalogue comes from DES-001-catalogue.yaml"). */
object Catalogue {
    val exercises: List<CatalogueExercise> by lazy {
        val file = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { File(it, "sdlc/artifacts/fitness-tracker/DES-001-catalogue.yaml") }
            .firstOrNull { it.isFile } ?: fail("DES-001-catalogue.yaml not found above ${File("").absoluteFile}")
        val line = Regex("""^\s*-\s*\{\s*id:\s*([^,]+?),\s*name:\s*([^,]+?),\s*main:\s*(\w+)""")
        file.readLines().mapNotNull { line.find(it) }.map { CatalogueExercise(it.groupValues[1], it.groupValues[2], it.groupValues[3]) }
    }
}

/** A verified, logged-in test user calling the dev API with its access token (TST-001 levels: integration). */
class ApiUser(val email: String, private val app: App) {
    private val http = HttpClient.newHttpClient()

    private suspend fun token(): String {
        val t = app.client.accessToken()
        return (t as? AuthResult.Success<AccessToken>)?.value?.value ?: fail("given: no access token for the logged-in user")
    }

    suspend fun call(method: String, path: String, body: JsonElement? = null, authorized: Boolean = true): ApiResponse {
        require(DevStack.API_URL.isNotEmpty()) { "the dev stack is not configured (acceptance.apiUrl)" }
        val builder = HttpRequest.newBuilder(URI.create(DevStack.API_URL.trimEnd('/') + path))
            .header("Content-Type", "application/json")
            .method(method, if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body.toString()))
        if (authorized) builder.header("Authorization", "Bearer ${token()}")
        val answer = http.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        val text = answer.body()
        return ApiResponse(answer.statusCode(), if (text.isNullOrBlank()) null else Json.parseToJsonElement(text))
    }

    suspend fun listExercises(): List<ExerciseView> {
        val answer = call("GET", "/exercises")
        assertEquals(200, answer.status, "listExercises answers 200")
        return answer.body!!.jsonArray.map { it.toExercise() }
    }

    suspend fun createExercise(name: String, main: String, secondary: String? = null): ApiResponse = call(
        "POST",
        "/exercises",
        buildJsonObject {
            put("name", name)
            put("mainMuscleGroup", main)
            if (secondary != null) put("secondaryMuscleGroup", secondary)
        },
    )

    /** Logs a workout; [sets] are (reps, weightKg) pairs of one exercise. Returns the new workout's id. */
    suspend fun logWorkout(performedAt: String, exerciseId: String, sets: List<Pair<Int, Double>>): String {
        val answer = call("POST", "/workouts", workoutBody(performedAt, exerciseId, sets))
        assertEquals(201, answer.status, "given: the workout is logged")
        return answer.body!!.jsonObject.getValue("id").jsonPrimitive.content
    }

    fun workoutBody(performedAt: String, exerciseId: String, sets: List<Pair<Int, Double>>): JsonObject = buildJsonObject {
        put("performedAt", performedAt)
        put(
            "exercises",
            buildJsonArray {
                add(
                    buildJsonObject {
                        put("exerciseId", exerciseId)
                        put(
                            "sets",
                            buildJsonArray { sets.forEach { (r, w) -> add(buildJsonObject { put("reps", r); put("weightKg", w) }) } },
                        )
                    },
                )
            },
        )
    }

    suspend fun previousPerformance(exerciseId: String, before: String, excludeWorkoutId: String?): ApiResponse {
        fun enc(s: String) = URLEncoder.encode(s, Charsets.UTF_8)
        val query = "before=${enc(before)}" + (excludeWorkoutId?.let { "&excludeWorkoutId=${enc(it)}" } ?: "")
        return call("GET", "/exercises/${enc(exerciseId)}/previous-performance?$query")
    }

    /** Ends the test: account deletion (AP-8) where the API has it; the fixture's admin delete is the fallback (TST-001 test_data). */
    suspend fun deleteAccount() {
        try {
            call("POST", "/profile/deletion", buildJsonObject { put("confirmEmail", email) })
        } catch (_: Exception) {
            // The admin delete in SignUpFixture.close is the fallback.
        }
    }

    private fun JsonElement.toExercise(): ExerciseView {
        val o = jsonObject
        return ExerciseView(
            o.getValue("id").jsonPrimitive.content,
            o.getValue("name").jsonPrimitive.content,
            o.getValue("mainMuscleGroup").jsonPrimitive.content,
            o["secondaryMuscleGroup"]?.takeIf { it !is JsonNull }?.jsonPrimitive?.content,
            o.getValue("source").jsonPrimitive.content,
        )
    }
}

/** A new verified, logged-in user of this test (public sign-up, newest code, then sign-in), removed when the test ends. */
suspend fun SignUpFixture.apiUser(caseEmail: String = "lifter@example.com"): ApiUser {
    val account = verifiedAccount(caseEmail)
    val app = App()
    assertEquals(
        AuthResult.Success(AuthSuccess.SignedIn),
        app.client.signIn(account.email, CASE_PASSWORD),
        "given: the logged-in user",
    )
    return ApiUser(account.email, app).also { onClose { it.deleteAccount() } }
}

/** Runs an API test with its own users; each user's account is deleted (admin delete as fallback) at the end. */
fun apiTest(block: suspend SignUpFixture.() -> Unit): Unit = runBlocking {
    withTimeout(10.minutes) { SignUpFixture().use { it.block() } }
}

fun JsonArray.names(): List<String> = map { it.jsonObject.getValue("name").jsonPrimitive.content }
