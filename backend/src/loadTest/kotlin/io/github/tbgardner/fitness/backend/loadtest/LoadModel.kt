package io.github.tbgardner.fitness.backend.loadtest

import kotlin.math.ceil

// PLAN-001/TASK-52: the load test's measurements and the cost projection (SPEC-001/NFR-1, NFR-4; DES-001 §8, §11, D-3).
// Pure code, unit-tested. The runner (LoadTest.kt) feeds it what it measured against the dev stack.

/** The usage target of SPEC-001/NFR-1 and NFR-4 (Q-4): 100 users, 4 workouts a week each. */
const val TARGET_USERS = 100
const val TARGET_WORKOUTS_PER_WEEK_PER_USER = 4

/** The load test simulates ten times the target (DES-001 §8, TST-001 nfr_approach NFR-1). */
const val LOAD_FACTOR = 10
const val WEEKS_PER_MONTH = 52.0 / 12.0
const val P95_LIMIT_MS = 500L
const val MONTHLY_BUDGET_USD = 10.0

/** Workouts a month at the usage target. */
fun targetWorkoutsPerMonth(): Double = TARGET_USERS * TARGET_WORKOUTS_PER_WEEK_PER_USER * WEEKS_PER_MONTH

/** One answered request: the operation, the HTTP status, the time the client waited, and whether it was the first of a burst. */
data class Sample(val operation: String, val status: Int, val millis: Long, val coldWindow: Boolean = false)

/** Nearest-rank percentile of [values]: the smallest value with at least [percent] % of the values at or below it. */
fun percentile(values: List<Long>, percent: Double): Long {
    require(values.isNotEmpty()) { "no values" }
    require(percent in 0.0..100.0) { "percent out of range" }
    val sorted = values.sorted()
    val rank = ceil(percent / 100.0 * sorted.size).toInt().coerceIn(1, sorted.size)
    return sorted[rank - 1]
}

data class Latency(val count: Int, val p50: Long, val p95: Long, val max: Long)

fun latency(values: List<Long>): Latency? =
    if (values.isEmpty()) null else Latency(values.size, percentile(values, 50.0), percentile(values, 95.0), values.max())

/** p95 per operation, for all requests and for the requests of the cold window (the first burst, when environments start). */
data class LatencyReport(val all: Latency?, val cold: Latency?, val perOperation: Map<String, Latency>, val errors: Int, val throttled: Int)

fun latencyReport(samples: List<Sample>): LatencyReport = LatencyReport(
    all = latency(samples.map { it.millis }),
    cold = latency(samples.filter { it.coldWindow }.map { it.millis }),
    perOperation = samples.groupBy { it.operation }.mapValues { (_, s) -> latency(s.map { it.millis })!! },
    // every answer that is not 2xx (401, 404, 5xx, no answer, bad answer) is a failure; 429 is counted on its own
    errors = samples.count { it.status !in 200..299 && it.status != 429 },
    throttled = samples.count { it.status == 429 },
)

/**
 * NFR-1 holds if every operation's p95, the overall p95 and the p95 of the cold window (the first burst, when execution
 * environments start) are under the limit and nothing failed (Q-TASK-52-2, option a). The cold window is a small sample, so its
 * p95 is close to its slowest request. A run with no cold window fails: it did not measure cold starts.
 */
fun nfr1Verdict(report: LatencyReport): Boolean {
    val all = report.all ?: return false
    val cold = report.cold ?: return false
    return report.errors == 0 &&
        report.throttled == 0 &&
        all.p95 < P95_LIMIT_MS &&
        cold.p95 < P95_LIMIT_MS &&
        report.perOperation.values.all { it.p95 < P95_LIMIT_MS }
}

/** Approximate list prices, eu-central-1, USD. Confirm in the AWS Pricing Calculator (DES-001 §11). */
object Prices {
    const val API_GATEWAY_PER_MILLION_REQUESTS = 1.20
    const val LAMBDA_PER_MILLION_REQUESTS = 0.20
    const val LAMBDA_PER_GB_SECOND = 0.0000166667

    // SnapStart on the Java runtime has no restore or cache charge (PLAN-001/TASK-52 review F-5), so cold starts add nothing here.
    // On-demand DynamoDB prices after the late-2024 reduction; still confirm in the AWS Pricing Calculator.
    const val DYNAMODB_PER_MILLION_WRITE_UNITS = 0.7423
    const val DYNAMODB_PER_MILLION_READ_UNITS = 0.1484
    const val DYNAMODB_STORAGE_PER_GB_MONTH = 0.3050
    const val DYNAMODB_PITR_PER_GB_MONTH = 0.2280
    const val LAMBDA_MEMORY_GB = 1.0
}

/** What the services that don't scale with requests cost a month, from DES-001 §11 (upper end of each estimate). */
object FixedCosts {
    const val COGNITO = 0.0
    const val S3_AND_CLOUDFRONT = 0.50
    const val CLOUDWATCH = 1.00
    const val KMS_DEV_ONLY = 1.00
}

/** Usage of one workout session (the scenario of LoadTest.kt), measured or counted by the runner. */
data class SessionUsage(
    val requests: Double,
    /** Billed Lambda time, in seconds a session, upper-bounded by the client-side time of every request (rounded up to 1 ms). */
    val lambdaSeconds: Double,
    val writeUnits: Double,
    val readUnits: Double,
)

data class CostProjection(val workoutsPerMonth: Double, val requests: Double, val lines: Map<String, Double>) {
    val totalUsd: Double get() = lines.values.sum()
}

/**
 * Projects the monthly cost at the usage target from the usage of one session.
 * [storageGb] is the data kept (DES-001 §11: below 1 GB).
 */
fun projectMonthlyCost(
    session: SessionUsage,
    workoutsPerMonth: Double = targetWorkoutsPerMonth(),
    storageGb: Double = 1.0,
): CostProjection {
    val requests = session.requests * workoutsPerMonth
    val lambdaGbSeconds = session.lambdaSeconds * workoutsPerMonth * Prices.LAMBDA_MEMORY_GB
    val lines = linkedMapOf(
        "API Gateway" to requests / 1e6 * Prices.API_GATEWAY_PER_MILLION_REQUESTS,
        "Lambda" to requests / 1e6 * Prices.LAMBDA_PER_MILLION_REQUESTS + lambdaGbSeconds * Prices.LAMBDA_PER_GB_SECOND,
        "DynamoDB requests" to session.writeUnits * workoutsPerMonth / 1e6 * Prices.DYNAMODB_PER_MILLION_WRITE_UNITS +
            session.readUnits * workoutsPerMonth / 1e6 * Prices.DYNAMODB_PER_MILLION_READ_UNITS,
        "DynamoDB storage and PITR" to storageGb * (Prices.DYNAMODB_STORAGE_PER_GB_MONTH + Prices.DYNAMODB_PITR_PER_GB_MONTH),
        "Cognito" to FixedCosts.COGNITO,
        "S3 and CloudFront" to FixedCosts.S3_AND_CLOUDFRONT,
        "CloudWatch" to FixedCosts.CLOUDWATCH,
        "KMS (dev only)" to FixedCosts.KMS_DEV_ONLY,
    )
    return CostProjection(workoutsPerMonth, requests, lines)
}

fun nfr4Verdict(projection: CostProjection): Boolean = projection.totalUsd <= MONTHLY_BUDGET_USD

/** Highest request rate the load test may use: the HTTP API's steady rate is 20 requests/second (DES-001 §9); stay under it. */
const val MAX_RATE_PER_SECOND = 15.0
const val DEFAULT_RATE_PER_SECOND = 10.0

/**
 * Spaces requests at [ratePerSecond] across all threads, so the load has a stated rate and does not trip the API's throttling
 * (PLAN-001/TASK-52 review F-1). [nanoTime] and [sleepNanos] are injected for tests.
 */
class Pacer(
    ratePerSecond: Double,
    private val nanoTime: () -> Long = System::nanoTime,
    private val sleepNanos: (Long) -> Unit = { java.util.concurrent.locks.LockSupport.parkNanos(it) },
) {
    private val intervalNanos = (1e9 / ratePerSecond).toLong()
    private var nextSlot: Long? = null

    init {
        require(ratePerSecond > 0 && ratePerSecond <= MAX_RATE_PER_SECOND) { "rate must be in (0, $MAX_RATE_PER_SECOND] requests/second" }
    }

    /** Blocks until this request's slot; slots are [intervalNanos] apart, the first is now. */
    fun await() {
        val wait =
            synchronized(this) {
                val now = nanoTime()
                val slot = maxOf(now, nextSlot ?: now)
                nextSlot = slot + intervalNanos
                slot - now
            }
        if (wait > 0) sleepNanos(wait)
    }
}
