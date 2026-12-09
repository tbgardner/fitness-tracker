package io.github.tbgardner.fitness.backend.loadtest

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.random.Random
import kotlin.system.exitProcess

// PLAN-001/TASK-52: load test of the deployed dev API at 10x the usage target, and the monthly cost projection.
// Run by `./gradlew :backend:loadTest` (needs the dev stack's ApiUrl and test users' access tokens, see ENV_* below).
// No token, email or response body is ever printed (DES-001 §9, D-12: CI logs are public).

/** The dev stack's `ApiUrl` output. */
const val ENV_API_URL = "LOAD_TEST_API_URL"

/** Path of a file with one access token a line, one line per simulated user. The tokens are secrets: never print them. */
const val ENV_TOKENS_FILE = "LOAD_TEST_TOKENS_FILE"

/** Optional: concurrent users (default 8). This is not the request rate: see [ENV_RATE]. */
const val ENV_CONCURRENCY = "LOAD_TEST_CONCURRENCY"

/**
 * Optional: requests a second over all users (default 10, at most 15, below the HTTP API's steady 20 requests/second, DES-001 §9).
 * One day at 10x the target is about 0.07 requests/second, so the test plays that day compressed; the report names the rate.
 */
const val ENV_RATE = "LOAD_TEST_RATE"

/** Optional: path to write the JSON-free text report to (default: standard output only). */
const val ENV_REPORT = "LOAD_TEST_REPORT"

/** Status recorded for a request without an answer (timeout, closed connection); counted with the 5xx errors. */
private const val TRANSPORT_FAILURE = 599
private const val EXERCISES_PER_WORKOUT = 5
private const val SETS_PER_EXERCISE = 3

/** Requests of the opening burst that are counted as the cold window: every user's first session starts at once. */
private const val COLD_BURST_REQUESTS = 3

/** Sessions to run: the workouts of one day at 10x the target (the sessions a month at 10x, spread over 30 days). */
fun sessionsAtLoadFactor(): Int = Math.round(targetWorkoutsPerMonth() * LOAD_FACTOR / 30.0).toInt()

/**
 * DynamoDB units of one operation (DES-001 §5.3 single-table design; one 1 KB write unit, one 4 KB strongly consistent read unit,
 * halved for an eventually consistent query). An upper bound taken from the item counts, not measured: the table's own
 * ConsumedCapacity metric in CloudWatch is the check (see the report).
 */
fun unitsOf(operation: String): Pair<Double, Double> = when (operation) {
    "getProfile" -> 0.0 to 1.0
    "listExercises" -> 0.0 to 2.0
    "listWorkouts" -> 0.0 to 4.0
    "getPreviousPerformance" -> 0.0 to 1.0
    // workout item + one performance item per exercise, each at most 1 KB, in one transaction (twice the units)
    "createWorkout" -> 2.0 * (1 + EXERCISES_PER_WORKOUT) to 1.0
    "getWorkout" -> 0.0 to 1.0
    "listPersonalRecords" -> 0.0 to 4.0
    else -> 0.0 to 0.0
}

/** An answer that is not 2xx, or an answer that is not what the contract says: ends the session; the sample is already recorded. */
private class RequestFailed(message: String) : Exception(message)

/** Status recorded for a 2xx answer whose body is not the shape the contract promises. */
private const val BAD_ANSWER = 598

private class Client(private val baseUrl: String, private val samples: MutableList<Sample>, private val pacer: Pacer? = null) {
    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()

    fun call(token: String, operation: String, method: String, path: String, body: String? = null, cold: Boolean = false): String {
        val builder = HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(15))
            .header("authorization", "Bearer $token").header("accept", "application/json")
        val publisher = if (body == null) HttpRequest.BodyPublishers.noBody() else HttpRequest.BodyPublishers.ofString(body)
        if (body != null) builder.header("content-type", "application/json")
        val request = builder.method(method, publisher).build()
        pacer?.await()
        val start = System.nanoTime()
        val response = try {
            http.send(request, HttpResponse.BodyHandlers.ofString())
        } catch (e: java.io.IOException) {
            // A request that never got an answer counts as a failure (status 599), and ends its session.
            samples += Sample(operation, TRANSPORT_FAILURE, (System.nanoTime() - start + 999_999) / 1_000_000, cold)
            throw e
        }
        val millis = (System.nanoTime() - start + 999_999) / 1_000_000
        samples += Sample(operation, response.statusCode(), millis, cold)
        if (response.statusCode() !in 200..299) throw RequestFailed("$operation answered ${response.statusCode()}")
        return response.body()
    }

    /** Records that the answer of [operation] had an unexpected shape, and ends the session. */
    fun badAnswer(operation: String): Nothing {
        samples += Sample(operation, BAD_ANSWER, 0)
        throw RequestFailed("$operation answered an unexpected body")
    }
}

/** One workout session of a user, with the calls the app makes to log a workout and look at it again (US-4, US-5, US-8). */
private fun session(client: Client, token: String, random: Random, cold: Boolean, created: MutableList<Pair<String, String>>) {
    var calls = 0
    fun cold() = cold && calls++ < COLD_BURST_REQUESTS
    client.call(token, "getProfile", "GET", "/profile", cold = cold())
    val ids =
        try {
            val exercises = Json.parseToJsonElement(client.call(token, "listExercises", "GET", "/exercises", cold = cold())) as JsonArray
            exercises.map { it.jsonObject.getValue("id").jsonPrimitive.content }.shuffled(random).take(EXERCISES_PER_WORKOUT)
        } catch (e: RuntimeException) {
            client.badAnswer("listExercises")
        }
    val today = LocalDate.now(ZoneOffset.UTC)
    client.call(token, "listWorkouts", "GET", "/workouts?from=${today.minusDays(30)}&to=$today", cold = cold())
    val performedAt = OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1)
    for (id in ids) {
        client.call(token, "getPreviousPerformance", "GET", "/exercises/$id/previous-performance?before=$performedAt", cold = cold())
    }
    val body = workoutBody(ids, performedAt.minusDays(random.nextLong(0, 300)).withNano(0), random)
    val answer = client.call(token, "createWorkout", "POST", "/workouts", body, cold = cold())
    val id =
        try {
            Json.parseToJsonElement(answer).jsonObject.getValue("id").jsonPrimitive.content
        } catch (e: RuntimeException) {
            client.badAnswer("createWorkout")
        }
    created += token to id
    client.call(token, "getWorkout", "GET", "/workouts/$id")
    client.call(token, "listPersonalRecords", "GET", "/personal-records")
}

fun workoutBody(exerciseIds: List<String>, performedAt: OffsetDateTime, random: Random): String {
    val exercises = exerciseIds.joinToString(",") { id ->
        val sets = (1..SETS_PER_EXERCISE).joinToString(",") {
            """{"reps":${random.nextInt(3, 12)},"weightKg":${random.nextInt(20, 140)}}"""
        }
        """{"exerciseId":"$id","sets":[$sets]}"""
    }
    return """{"performedAt":"$performedAt","exercises":[$exercises]}"""
}

private fun fmt(l: Latency?) = if (l == null) "-" else "n=${l.count} p50=${l.p50} ms p95=${l.p95} ms max=${l.max} ms"

fun renderReport(
    report: LatencyReport,
    sessions: Int,
    users: Int,
    cost: CostProjection,
    usage: SessionUsage,
    rate: Double = DEFAULT_RATE_PER_SECOND,
    possiblyLeaked: Int = 0,
): String = buildString {
    appendLine(
        "# Load test: one day at ${LOAD_FACTOR}x the usage target ($sessions workout sessions, $users users), paced at $rate requests/second",
    )
    if (possiblyLeaked >
        0
    ) {
        appendLine("warning: $possiblyLeaked createWorkout request(s) got no usable answer; their workouts may remain in dev")
    }
    appendLine("NFR-1 (p95 < $P95_LIMIT_MS ms: overall, per operation and cold window): ${if (nfr1Verdict(report)) "PASS" else "FAIL"}")
    appendLine("all requests:   ${fmt(report.all)}")
    appendLine("cold window:    ${fmt(report.cold)}")
    appendLine("5xx, no answer or bad answer: ${report.errors}, 429: ${report.throttled}")
    report.perOperation.toSortedMap().forEach { (op, l) -> appendLine("  $op: ${fmt(l)}") }
    appendLine()
    appendLine(
        "# Monthly cost at the usage target (${"%.0f".format(cost.workoutsPerMonth)} workouts, ${"%.0f".format(cost.requests)} requests)",
    )
    appendLine(
        "per session: ${"%.1f".format(
            usage.requests,
        )} requests, ${"%.2f".format(usage.lambdaSeconds)} Lambda s (upper bound: client time), " +
            "${"%.0f".format(usage.writeUnits)} write units, ${"%.0f".format(usage.readUnits)} read units",
    )
    cost.lines.forEach { (k, v) -> appendLine("  $k: $${"%.2f".format(v)}") }
    appendLine(
        "total: $${"%.2f".format(
            cost.totalUsd,
        )} (limit $${"%.2f".format(MONTHLY_BUDGET_USD)}): ${if (nfr4Verdict(cost)) "PASS" else "FAIL"}",
    )
    appendLine(
        "Prices are approximate list prices (eu-central-1). Cross-check the usage with Cost Explorer after the run (DES-001 §8 NFR-4).",
    )
}

fun main() {
    val apiUrl = System.getenv(ENV_API_URL)?.trimEnd('/') ?: fail("$ENV_API_URL is not set")
    val tokensFile = System.getenv(ENV_TOKENS_FILE) ?: fail("$ENV_TOKENS_FILE is not set")
    val tokens = Files.readAllLines(Path.of(tokensFile)).map { it.trim() }.filter { it.isNotEmpty() }
    if (tokens.isEmpty()) fail("$ENV_TOKENS_FILE holds no token")
    val concurrency = System.getenv(ENV_CONCURRENCY)?.toInt() ?: 8
    val rate = System.getenv(ENV_RATE)?.toDouble() ?: DEFAULT_RATE_PER_SECOND
    if (rate <= 0 || rate > MAX_RATE_PER_SECOND) fail("$ENV_RATE must be in (0, $MAX_RATE_PER_SECOND]")
    val sessions = sessionsAtLoadFactor()

    val samples = CopyOnWriteArrayList<Sample>()
    val created = CopyOnWriteArrayList<Pair<String, String>>()
    val client = Client(apiUrl, samples, Pacer(rate))
    val pool = Executors.newFixedThreadPool(concurrency)
    // The first `concurrency` sessions start together, so the API function has to start several execution environments at once.
    val futures = (0 until sessions).map { n ->
        pool.submit {
            try {
                session(client, tokens[n % tokens.size], Random(n), cold = n < concurrency, created)
            } catch (e: java.io.IOException) {
                // already counted as a failed request; the session ends here
            } catch (e: RequestFailed) {
                // already counted as a failed request; the session ends here
            } catch (e: Exception) {
                samples += Sample("session", BAD_ANSWER, 0)
            }
        }
    }
    try {
        futures.forEach { it.get() }
    } finally {
        // Whatever happened, stop the threads, remove the logged workouts and write the report.
        pool.shutdown()
        pool.awaitTermination(1, TimeUnit.MINUTES)
    }

    val measured = samples.toList()
    // Cleanup, not measured: the test removes the workouts it logged so that dev data does not grow with every run.
    val cleanupClient = Client(apiUrl, CopyOnWriteArrayList())
    created.forEach { (token, id) ->
        try {
            cleanupClient.call(token, "deleteWorkout", "DELETE", "/workouts/$id")
        } catch (e: java.io.IOException) {
            System.err.println("cleanup of one workout failed")
        } catch (e: RequestFailed) {
            System.err.println("cleanup of one workout failed")
        }
    }

    // A createWorkout without a usable answer may still have stored the workout, and the test can't know its id (review F-6).
    val possiblyLeaked = measured.count { it.operation == "createWorkout" && it.status !in 200..299 }
    val report = latencyReport(measured)
    val units = measured.map { unitsOf(it.operation) }
    val usage = SessionUsage(
        requests = measured.size.toDouble() / sessions,
        lambdaSeconds = measured.sumOf { it.millis } / 1000.0 / sessions,
        writeUnits = units.sumOf { it.first } / sessions,
        readUnits = units.sumOf { it.second } / sessions,
    )
    val cost = projectMonthlyCost(usage)
    val text = renderReport(report, sessions, tokens.size, cost, usage, rate, possiblyLeaked)
    print(text)
    System.getenv(ENV_REPORT)?.let { Files.writeString(Path.of(it), text) }
    if (!nfr1Verdict(report) || !nfr4Verdict(cost)) exitProcess(1)
}

private fun fail(message: String): Nothing {
    System.err.println(message)
    exitProcess(2)
}
