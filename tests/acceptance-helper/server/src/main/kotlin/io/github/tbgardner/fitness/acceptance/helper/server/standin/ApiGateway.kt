package io.github.tbgardner.fitness.acceptance.helper.server.standin

import io.github.tbgardner.fitness.acceptance.helper.HelperWorkout
import io.github.tbgardner.fitness.acceptance.helper.server.WorkoutLogger
import io.github.tbgardner.fitness.acceptance.helper.server.toInput
import io.github.tbgardner.fitness.backend.api.ApiResponse
import io.github.tbgardner.fitness.backend.api.Router
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.util.UUID

/** The routes of DES-001.openapi.yaml, as API Gateway names them (`GET /workouts/{workoutId}`). */
private val ROUTES = listOf(
    "GET /profile",
    "PUT /profile/privacy-notice",
    "POST /profile/deletion",
    "GET /exercises",
    "POST /exercises",
    "GET /exercises/{exerciseId}/previous-performance",
    "GET /workouts",
    "POST /workouts",
    "GET /workouts/{workoutId}",
    "PUT /workouts/{workoutId}",
    "DELETE /workouts/{workoutId}",
    "GET /personal-records",
)

/**
 * What API Gateway's HTTP API does in front of COMP-6 (DES-001 §6): picks the route, runs the JWT authorizer (a missing or invalid
 * token gets 401 `{"message":"Unauthorized"}`, a token without the scope 403 `{"message":"Forbidden"}`), and hands the router an
 * event of payload format 2.0 with the token's claims. Answers `null` for a request that is no route of the API.
 */
class ApiGateway(private val router: Router, private val verifier: TokenVerifier) {
    fun handle(method: String, path: String, query: Map<String, String>, authorization: String?, body: String): ApiResponse? {
        val (routeKey, pathParameters) = match(method, path) ?: return null
        val claims = authorization?.takeIf { it.startsWith("Bearer ") }?.let { verifier.verify(it.removePrefix("Bearer ").trim()) }
            ?: return ApiResponse(401, """{"message":"Unauthorized"}""")
        if (claims.string("scope")?.split(' ')?.contains(API_SCOPE) != true) return ApiResponse(403, """{"message":"Forbidden"}""")
        return router.route(event(routeKey, pathParameters, query, body, claims)) { }
    }

    /** Runs [routeKey] as the user whose [claims] are given; for the helper's logWorkout. */
    fun invoke(routeKey: String, body: String, claims: JsonObject): ApiResponse =
        router.route(event(routeKey, emptyMap(), emptyMap(), body, claims)) { }

    private fun event(routeKey: String, pathParameters: Map<String, String>, query: Map<String, String>, body: String, claims: JsonObject) =
        buildJsonObject {
            put("routeKey", routeKey)
            putJsonObject("pathParameters") { pathParameters.forEach { (k, v) -> put(k, v) } }
            putJsonObject("queryStringParameters") { query.forEach { (k, v) -> put(k, v) } }
            if (body.isNotEmpty()) put("body", body)
            put("isBase64Encoded", false)
            putJsonObject("requestContext") {
                put("requestId", UUID.randomUUID().toString())
                putJsonObject("authorizer") { putJsonObject("jwt") { put("claims", claims) } }
            }
        }.toString()

    private fun match(method: String, path: String): Pair<String, Map<String, String>>? {
        val segments = path.trim('/').split('/')
        for (route in ROUTES) {
            val (routeMethod, routePath) = route.split(' ')
            val pattern = routePath.trim('/').split('/')
            if (routeMethod != method || pattern.size != segments.size) continue
            val parameters = HashMap<String, String>()
            val fits = pattern.indices.all { i ->
                if (pattern[i].startsWith("{")) {
                    parameters[pattern[i].trim('{', '}')] = segments[i]
                    true
                } else {
                    pattern[i] == segments[i]
                }
            }
            if (fits) return route to parameters
        }
        return null
    }
}

/** logWorkout of the acceptance helper, through the in-process API as the test user (FLC-004): the user's password is checked first. */
class StandInWorkoutLogger(private val state: StandInState, private val gateway: ApiGateway, private val tokens: TokenIssuer) :
    WorkoutLogger {
    override fun log(email: String, password: String, workout: HelperWorkout): String {
        val user = state.user(email)?.takeIf { it.confirmed && it.enabled && it.password == password }
            ?: throw IllegalStateException("sign-in failed: InvalidCredentials")
        val claims = checkNotNull(tokens.verify(tokens.authenticationResult(user, null).string("AccessToken")!!))
        val response = gateway.invoke("POST /workouts", ApiJson.encodeToString(WorkoutInputDto.serializer(), workout.toInput()), claims)
        check(response.status == 201) { "createWorkout answered ${response.status}" }
        return ApiJson.decodeFromString(WorkoutDto.serializer(), response.body).id
    }
}
