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

fun latencyReport(samples: List<Sample>): LatencyReport =
    LatencyReport(
        all = latency(samples.map { it.millis }),
        cold = latency(samples.filter { it.coldWindow }.map { it.millis }),
        perOperation = samples.groupBy { it.operation }.mapValues { (_, s) -> latency(s.map { it.millis })!! },
        errors = samples.count { it.status >= 500 },
        throttled = samples.count { it.status == 429 },
    )

/** NFR-1 holds if every operation's p95 and the overall p95, cold starts included, are under the limit and nothing failed. */
fun nfr1Verdict(report: LatencyReport): Boolean {
    val all = report.all ?: return false
    return report.errors == 0 && report.throttled == 0 && all.p95 < P95_LIMIT_MS && report.perOperation.values.all { it.p95 < P95_LIMIT_MS }
}

/** Approximate list prices, eu-central-1, USD. Confirm in the AWS Pricing Calculator (DES-001 §11). */
object Prices {
    const val API_GATEWAY_PER_MILLION_REQUESTS = 1.20
    const val LAMBDA_PER_MILLION_REQUESTS = 0.20
    const val LAMBDA_PER_GB_SECOND = 0.0000166667
    /** SnapStart: restore charge per GB of snapshot restored, per cold start; the cache charge is ignored (small, see the report). */
    const val SNAPSTART_RESTORE_PER_GB = 0.0000028
    const val DYNAMODB_PER_MILLION_WRITE_UNITS = 1.4846
    const val DYNAMODB_PER_MILLION_READ_UNITS = 0.2969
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

data class CostProjection(
    val workoutsPerMonth: Double,
    val requests: Double,
    val lines: Map<String, Double>,
) {
    val totalUsd: Double get() = lines.values.sum()
}

/**
 * Projects the monthly cost at the usage target from the usage of one session.
 * [coldStartsPerMonth] is the number of Lambda restores; [storageGb] the data kept (DES-001 §11: below 1 GB).
 */
fun projectMonthlyCost(
    session: SessionUsage,
    workoutsPerMonth: Double = targetWorkoutsPerMonth(),
    coldStartsPerMonth: Double = 3000.0,
    storageGb: Double = 1.0,
): CostProjection {
    val requests = session.requests * workoutsPerMonth
    val lambdaGbSeconds = session.lambdaSeconds * workoutsPerMonth * Prices.LAMBDA_MEMORY_GB
    val lines = linkedMapOf(
        "API Gateway" to requests / 1e6 * Prices.API_GATEWAY_PER_MILLION_REQUESTS,
        "Lambda" to requests / 1e6 * Prices.LAMBDA_PER_MILLION_REQUESTS + lambdaGbSeconds * Prices.LAMBDA_PER_GB_SECOND +
            coldStartsPerMonth * Prices.LAMBDA_MEMORY_GB * Prices.SNAPSTART_RESTORE_PER_GB,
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
