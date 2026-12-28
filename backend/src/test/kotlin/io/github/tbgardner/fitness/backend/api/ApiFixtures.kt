package io.github.tbgardner.fitness.backend.api

import com.amazonaws.services.lambda.runtime.ClientContext
import com.amazonaws.services.lambda.runtime.CognitoIdentity
import com.amazonaws.services.lambda.runtime.Context
import com.amazonaws.services.lambda.runtime.LambdaLogger
import io.github.tbgardner.fitness.backend.deletion.AccountDisabler
import io.github.tbgardner.fitness.backend.deletion.DeletionStarter
import io.github.tbgardner.fitness.backend.deletion.RequestAccountDeletion
import io.github.tbgardner.fitness.backend.exercise.Catalogue
import io.github.tbgardner.fitness.backend.exercise.CreateExercise
import io.github.tbgardner.fitness.backend.exercise.CreateResult
import io.github.tbgardner.fitness.backend.exercise.ExerciseStore
import io.github.tbgardner.fitness.backend.exercise.ListExercises
import io.github.tbgardner.fitness.backend.profile.AcceptPrivacyNotice
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.backend.profile.EnsureProfile
import io.github.tbgardner.fitness.backend.profile.GetProfile
import io.github.tbgardner.fitness.backend.profile.NoticeGate
import io.github.tbgardner.fitness.backend.profile.PrivacyVersionRecorder
import io.github.tbgardner.fitness.backend.profile.ProfileStore
import io.github.tbgardner.fitness.backend.rest.GetRestSettings
import io.github.tbgardner.fitness.backend.rest.KeepResult
import io.github.tbgardner.fitness.backend.rest.KeptRest
import io.github.tbgardner.fitness.backend.rest.RestSettingsReader
import io.github.tbgardner.fitness.backend.rest.RestStore
import io.github.tbgardner.fitness.backend.rest.SetRestTime
import io.github.tbgardner.fitness.backend.rest.SetRestTimer
import io.github.tbgardner.fitness.backend.workout.ChangeResult
import io.github.tbgardner.fitness.backend.workout.CreateWorkout
import io.github.tbgardner.fitness.backend.workout.DeleteWorkout
import io.github.tbgardner.fitness.backend.workout.GetPreviousPerformance
import io.github.tbgardner.fitness.backend.workout.GetWorkout
import io.github.tbgardner.fitness.backend.workout.ListPersonalRecords
import io.github.tbgardner.fitness.backend.workout.ListWorkouts
import io.github.tbgardner.fitness.backend.workout.SetTimes
import io.github.tbgardner.fitness.backend.workout.TimedWorkout
import io.github.tbgardner.fitness.backend.workout.UpdateWorkout
import io.github.tbgardner.fitness.backend.workout.VisibleExercises
import io.github.tbgardner.fitness.backend.workout.WorkoutStore
import io.github.tbgardner.fitness.shared.calculation.previousPerformance
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Profile
import io.github.tbgardner.fitness.shared.model.Workout
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import kotlin.time.Clock
import kotlin.time.Instant

const val USER_ID = "00000000-0000-4000-8000-000000000001"
const val EMAIL = "lifter@example.com"
val SIGNED_UP_AT = Instant.parse("2026-11-19T16:45:00Z")
val NOW = Instant.parse("2026-12-07T08:00:00Z")

val ACCESS_CLAIMS = mapOf("token_use" to "access", "sub" to USER_ID, "username" to USER_ID)

class InMemoryProfileStore : ProfileStore {
    val items = mutableMapOf<String, Profile>()

    override fun find(userId: String) = items[userId]

    override fun create(profile: Profile): Boolean = items.putIfAbsent(profile.userId, profile) == null

    override fun delete(userId: String) {
        items.remove(userId)
    }
}

class FakeAccounts(
    private val accounts: MutableMap<String, Account> = mutableMapOf(USER_ID to Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT)),
) : AccountDirectory,
    PrivacyVersionRecorder {
    val asked = mutableListOf<String>()
    val recorded = mutableListOf<Pair<String, String>>()

    override fun record(username: String, version: String) {
        recorded += username to version
        accounts[username] = accounts.getValue(username).copy(privacyNoticeVersion = version)
    }

    override fun find(username: String): Account? {
        asked += username
        return accounts[username]
    }
}

val fixedClock = object : Clock {
    override fun now() = NOW
}

fun handler(
    store: ProfileStore = InMemoryProfileStore(),
    accounts: AccountDirectory = FakeAccounts(),
    exercises: ExerciseStore = InMemoryExerciseStore(store),
    disabler: AccountDisabler = AccountDisabler {},
    starter: DeletionStarter = DeletionStarter {},
    workouts: WorkoutStore = InMemoryWorkoutStore(store),
    recorder: PrivacyVersionRecorder = accounts as? PrivacyVersionRecorder ?: PrivacyVersionRecorder { _, _ -> },
    rest: RestStore = InMemoryRestStore(store),
): ApiHandler {
    val ensureProfile = EnsureProfile(store, accounts, fixedClock)
    val catalogue = Catalogue.bundled()
    val visibleExercises = VisibleExercises(catalogue, exercises)
    val restSettings = RestSettingsReader(catalogue, rest)
    return ApiHandler(
        apiRouter(
            GetProfile(ensureProfile),
            ListExercises(catalogue, exercises),
            CreateExercise(catalogue, exercises, ensureProfile),
            RequestAccountDeletion(disabler, starter),
            CreateWorkout(visibleExercises, workouts, ensureProfile, fixedClock),
            GetWorkout(visibleExercises, workouts),
            UpdateWorkout(visibleExercises, workouts, ensureProfile, fixedClock),
            DeleteWorkout(workouts),
            GetPreviousPerformance(visibleExercises, workouts),
            ListWorkouts(visibleExercises, workouts),
            ListPersonalRecords(visibleExercises, workouts),
            GetRestSettings(restSettings),
            SetRestTimer(restSettings, rest, ensureProfile, fixedClock),
            SetRestTime(restSettings, rest, visibleExercises, ensureProfile, fixedClock),
            AcceptPrivacyNotice(store, accounts, recorder, ensureProfile, fixedClock),
            NoticeGate(store, accounts),
        ),
    )
}

/** The outcomes of the DynamoDB transaction, in memory: it looks for the profile in [profiles] and locks the name keys. */
class InMemoryExerciseStore(private val profiles: ProfileStore) : ExerciseStore {
    val items = mutableMapOf<String, MutableList<Exercise>>()
    val nameKeys = mutableSetOf<Pair<String, String>>()

    override fun list(userId: String): List<Exercise> = items[userId].orEmpty()

    override fun create(userId: String, exercise: Exercise, nameKey: String): CreateResult {
        if (profiles.find(userId) == null) return CreateResult.NO_PROFILE
        if (!nameKeys.add(userId to nameKey)) return CreateResult.NAME_TAKEN
        items.getOrPut(userId) { mutableListOf() } += exercise
        return CreateResult.CREATED
    }
}

/** The rest items, in memory, with the rule of the DynamoDB condition: kept unless the item there is newer. It looks for the profile in [profiles]. */
class InMemoryRestStore(private val profiles: ProfileStore) : RestStore {
    val timers = mutableMapOf<String, Pair<Boolean, Instant>>()
    val times = mutableMapOf<Pair<String, String>, Pair<Int, Instant>>()

    override fun read(userId: String) = KeptRest(
        timers[userId]?.first ?: false,
        times.filterKeys {
            it.first == userId
        }.entries.associate { it.key.second to it.value.first },
    )

    override fun keepTimer(userId: String, on: Boolean, changedAt: Instant): KeepResult {
        if (profiles.find(userId) == null) return KeepResult.NO_PROFILE
        if (timers[userId]?.second?.let { it > changedAt } == true) return KeepResult.NEWER_KEPT
        timers[userId] = on to changedAt
        return KeepResult.KEPT
    }

    override fun keepTime(userId: String, exerciseId: String, seconds: Int, changedAt: Instant): KeepResult {
        if (profiles.find(userId) == null) return KeepResult.NO_PROFILE
        if (times[userId to exerciseId]?.second?.let { it > changedAt } == true) return KeepResult.NEWER_KEPT
        times[userId to exerciseId] = seconds to changedAt
        return KeepResult.KEPT
    }
}

/** The outcomes of the DynamoDB transaction, in memory: it looks for the profile in [profiles]. */
class InMemoryWorkoutStore(private val profiles: ProfileStore) : WorkoutStore {
    val items = mutableMapOf<Pair<String, String>, Workout>()

    /** The set times of the workouts (ARCH-006 D-7), as stored with the workout item. */
    val setTimes = mutableMapOf<Pair<String, String>, SetTimes>()

    override fun find(userId: String, workoutId: String) = items[userId to workoutId]

    override fun findTimed(userId: String, workoutId: String) =
        items[userId to workoutId]?.let { TimedWorkout(it, setTimes[userId to workoutId].orEmpty()) }

    override fun listByLocalDate(userId: String, from: LocalDate, to: LocalDate) =
        items.filterKeys { it.first == userId }.values.filter { it.localDate in from..to }

    override fun create(userId: String, workout: Workout) = createTimed(userId, workout, emptyList())

    override fun createTimed(userId: String, workout: Workout, setTimes: SetTimes): Boolean {
        if (profiles.find(userId) == null) return false
        items[userId to workout.id] = workout
        this.setTimes[userId to workout.id] = setTimes
        return true
    }

    override fun update(userId: String, previous: Workout, updated: Workout) = updateTimed(userId, previous, updated, emptyList())

    override fun updateTimed(userId: String, previous: Workout, updated: Workout, setTimes: SetTimes): ChangeResult {
        if (profiles.find(userId) == null) return ChangeResult.NO_PROFILE
        if (items[userId to previous.id] != previous) return ChangeResult.CHANGED
        items[userId to previous.id] = updated
        this.setTimes[userId to previous.id] = setTimes
        return ChangeResult.DONE
    }

    override fun delete(userId: String, previous: Workout): ChangeResult {
        if (items[userId to previous.id] != previous) return ChangeResult.CHANGED
        items.remove(userId to previous.id)
        return ChangeResult.DONE
    }

    override fun performanceItems(userId: String) = items.filterKeys { it.first == userId }.values.flatMap { workout ->
        workout.exercises.map { PerformanceItem(it.exerciseId, workout.id, workout.performedAt, it.sets) }
    }

    override fun previousPerformance(userId: String, exerciseId: String, before: PerformedAt, excludeWorkoutId: String?) =
        previousPerformance(
            items.filterKeys { it.first == userId }.values.flatMap { workout ->
                workout.exercises.map { PerformanceItem(it.exerciseId, workout.id, workout.performedAt, it.sets) }
            },
            exerciseId,
            before,
            excludeWorkoutId,
        )
}

/** An API Gateway HTTP API event, payload format 2.0, as far as the router reads it. */
fun event(
    claims: Map<String, String>? = ACCESS_CLAIMS,
    routeKey: String = "GET /profile",
    body: String? = null,
    pathParameters: Map<String, String>? = null,
    queryParameters: Map<String, String>? = null,
): String = buildJsonObject {
    put("version", "2.0")
    if (pathParameters != null) putJsonObject("pathParameters") { pathParameters.forEach { put(it.key, it.value) } }
    if (queryParameters != null) putJsonObject("queryStringParameters") { queryParameters.forEach { put(it.key, it.value) } }
    put("routeKey", routeKey)
    if (body != null) put("body", body)
    putJsonObject("headers") { put("authorization", "Bearer header.payload.signature") }
    putJsonObject("requestContext") {
        put("requestId", "request-1")
        if (claims != null) {
            putJsonObject("authorizer") { putJsonObject("jwt") { putJsonObject("claims") { claims.forEach { put(it.key, it.value) } } } }
        }
    }
}.toString()

class Answer(val status: Int, val body: String, val raw: JsonObject, val log: String)

fun ApiHandler.call(event: String = event()): Answer {
    val output = ByteArrayOutputStream()
    val logged = StringBuilder()
    handleRequest(event.byteInputStream(), output, FakeContext(logged))
    val raw = Json.parseToJsonElement(output.toString(Charsets.UTF_8)).jsonObject
    return Answer(raw.getValue("statusCode").jsonPrimitive.int, raw.getValue("body").jsonPrimitive.content, raw, logged.toString())
}

private class FakeContext(private val sink: StringBuilder) : Context {
    override fun getLogger(): LambdaLogger = object : LambdaLogger {
        override fun log(message: String) {
            sink.append(message)
        }

        override fun log(message: ByteArray) {
            sink.append(message.decodeToString())
        }
    }

    override fun getAwsRequestId() = "invocation"

    override fun getLogGroupName() = "group"

    override fun getLogStreamName() = "stream"

    override fun getFunctionName() = "api"

    override fun getFunctionVersion() = "1"

    override fun getInvokedFunctionArn() = "arn:aws:lambda:eu-central-1:000000000000:function:api"

    override fun getIdentity(): CognitoIdentity? = null

    override fun getClientContext(): ClientContext? = null

    override fun getRemainingTimeInMillis() = 10_000

    override fun getMemoryLimitInMB() = 1024
}
