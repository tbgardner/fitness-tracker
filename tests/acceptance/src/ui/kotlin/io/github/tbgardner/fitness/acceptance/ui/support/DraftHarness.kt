@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.ProfileDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.rest.TimerStore
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * The ui harness of PLAN-005/TASK-5 (TST-005 strategy ui): the app started again on one draft store, sessions of two users on
 * one store, an API fake that answers, fails, has no connection or never answers and counts its requests, the clock at
 * 2026-12-25 18:05 ([FixedTime.DRAFT_NOW]) and a window of a given size ([WindowWidth], [WindowHeight]).
 *
 * The helpers that find controls ([startNewWorkout], [addExercise], [enterSet], [saveWorkout], [openDay], ...) are those of the
 * other ui support files. They look for words that exist before and after this change (ARCH-005 §3.2 keeps "Log workout",
 * "Add exercise", "Add set to <exercise>", "<exercise> set <n> reps", "Save workout", "Calendar day <date>"), and none of
 * them reads a word that only the new app has.
 */

/** The ids of the two users of a case with two users on one device (ARCH-005 §3.1: drafts are kept per user id). */
object DraftUsers {
    const val FIRST_EMAIL = "user@example.com"
    const val FIRST_ID = "user-1"
    const val SECOND_EMAIL = "other@example.com"
    const val SECOND_ID = "user-2"
    const val PASSWORD = "Lift2026"

    /** A client in which the second email is the second user. */
    fun cognito(): FakeCognitoClient = FakeCognitoClient().also { it.userIds[SECOND_EMAIL] = SECOND_ID }
}

/**
 * The app on one [store] that is started, closed and started again, as a case that "closes and opens the app" needs, and
 * that two users on one device need (two sessions on one store). The store outlives every composition: closing the app drops
 * its composition, its in-memory state and its session, not the store.
 *
 * The test window is [widthDp] by [heightDp] dp when given (the wide cases: [WindowWidth.WIDER] by [WindowHeight.WIDE]).
 */
class RestartableApp(
    private val test: ComposeUiTest,
    store: DraftStore = InMemoryDraftStore(),
    private val widthDp: Int? = null,
    private val heightDp: Int? = null,
    private val allowWide: Boolean = widthDp != null && widthDp >= WindowWidth.WIDE,
    private val device: DeviceAppearance = DeviceAppearance.Dark,
) {
    private class Run(
        val cognito: CognitoClient,
        val api: FitnessApiClient,
        val clock: Clock,
        val zone: kotlinx.datetime.TimeZone,
        val device: Device,
    )

    /**
     * The device the app runs on: its stores outlive every composition, and its rest alert is what the app is given. A second
     * device is another [Device] (stores of its own) given to [switchTo] while the app is closed.
     */
    var onDevice: Device = Device(drafts = store)
        private set

    /** The store of workout drafts of the device the app runs on. */
    val store: DraftStore get() = onDevice.drafts

    /** The timer store of the device the app runs on. */
    val timers: TimerStore get() = onDevice.timers

    /** The rest alert of the device the app runs on. */
    val alert: FakeRestAlert get() = onDevice.alert

    /** What the test sets about the phone of the device the app runs on: hints, keyboard, text size, way back (PLAN-010/TASK-6). */
    val phone: Phone get() = onDevice.phone

    /** The lifecycle of the device the app runs on: the test puts the app in the background and brings it back. */
    val lifecycle: DeviceLifecycle get() = onDevice.lifecycle

    /** Moves to another device, with stores of its own; the app must be closed. */
    fun switchTo(other: Device) {
        check(!isOpen) { "the app is open: close it first" }
        onDevice = other
    }

    private var running by mutableStateOf<Run?>(null)
    private var composed = false
    private var fontsLoaded = false

    /** Whether the app is open (started and not closed). */
    val isOpen: Boolean get() = running != null

    /**
     * Opens the app, a new composition on the same store, with [cognito] (a client that is signed out) and [api]. The time
     * is [clock] ([FixedTime.DRAFT_NOW] by default) in UTC+2. The string resources are read first (see [startLoggedInApp]).
     */
    suspend fun open(cognito: CognitoClient, api: FitnessApiClient, clock: Clock = FixedTime.clock(FixedTime.DRAFT_NOW)) {
        check(!isOpen) { "the app is open: close it first" }
        Res.allStringResources.values.forEach { getString(it) }
        running = Run(cognito, api, clock, FixedTime.UTC_PLUS_2, onDevice)
        if (!composed) {
            composed = true
            test.setContent {
                fontsLoaded = appFontsLoaded()
                running?.let { run ->
                    key(run) {
                        AppWindow(
                            cognito = run.cognito,
                            api = run.api,
                            widthDp = widthDp,
                            allowWide = allowWide,
                            clock = run.clock,
                            timeZone = run.zone,
                            appearance = device,
                            heightDp = heightDp,
                            draftStore = run.device.drafts,
                            timerStore = run.device.timers,
                            restAlert = run.device.alert,
                            lifecycleOwner = run.device.lifecycle,
                            phone = run.device.phone,
                        )
                    }
                }
            }
        }
        test.waitForIdle()
        test.awaitAppFonts { fontsLoaded }
    }

    /** Opens the app and logs in as [email]. */
    suspend fun openAndLogIn(
        cognito: CognitoClient,
        api: FitnessApiClient,
        email: String = DraftUsers.FIRST_EMAIL,
        clock: Clock = FixedTime.clock(FixedTime.DRAFT_NOW),
    ) {
        open(cognito, api, clock)
        test.logInAs(email, DraftUsers.PASSWORD)
        test.waitForIdle()
    }

    /** Closes the app: its composition is dropped, as when the user closes the app or the tab. The store is kept. */
    fun close() {
        running = null
        test.waitForIdle()
    }
}

/** What the fake API [DraftApi] does with a request. */
sealed interface ApiBehaviour {
    /** Answers as the contract says. */
    data object Succeeds : ApiBehaviour

    /** Answers with [status] and the contract's error body `{"code", "message"}`. */
    data class Fails(val status: HttpStatusCode, val code: String, val message: String = code) : ApiBehaviour

    /** No connection: the call fails as one without a network does. */
    data object NoConnection : ApiBehaviour

    /** The request arrives and is never answered. */
    data object NeverAnswers : ApiBehaviour

    /** The request arrives and waits; it is answered as the contract says once the test calls [release] (PLAN-005/TASK-26). */
    class Held : ApiBehaviour {
        private val gate = CompletableDeferred<Unit>()
        suspend fun await() = gate.await()
        fun release() {
            gate.complete(Unit)
        }
    }
}

/** One request that reached the fake API. [body] is the request's body as sent, for example a workout as JSON. */
data class ApiRequest(val method: HttpMethod, val path: String, val body: String)

/**
 * The API faked from the contract for the cases of PLAN-005 (TST-005 strategy ui): a success, an error, no connection, or no
 * answer. [behaviour] is what every request gets; [saveBehaviour], when set, is what createWorkout and updateWorkout get
 * instead, so that a case can have a calendar that loads and a save that fails or hangs. Tests change both between steps.
 * Every request is counted, also one that fails or never gets an answer.
 *
 * On a success createWorkout and updateWorkout store the workout, so that the calendar lists it; the exercises are those of
 * [FakeExercises]; [workouts] and [records] are what the calendar and the PR screen read.
 */
class DraftApi(val workouts: MutableList<WorkoutDto> = mutableListOf(), val records: MutableList<PersonalRecordDto> = mutableListOf()) {
    var behaviour: ApiBehaviour = ApiBehaviour.Succeeds
    var saveBehaviour: ApiBehaviour? = null

    /** With it, getPreviousPerformance answers from [workouts] as the API does: the latest earlier workout with the exercise. */
    var derivePrevious = false

    /**
     * Exercises that the API lists besides [FakeExercises] (PLAN-006/TASK-15): catalogue exercises a case needs, and the custom
     * exercises of the user, also one made through createExercise. A case that adds none sees the list as before.
     */
    val extraExercises = mutableListOf<ExerciseDto>()

    private fun allExercises(): List<ExerciseDto> = FakeExercises.all + extraExercises

    /** The rest settings per account (PLAN-006/TASK-6): a case that sets none gets the predefined answer. */
    val rest = RestSettingsBook { serverClock.now() }

    /** The server's now for the rest settings' rule that a moment in the future counts as now (ARCH-006 D-5); a case may set its own. */
    var serverClock: Clock = Clock.System

    /** Every request, in the order it arrived. */
    val requests = mutableListOf<ApiRequest>()

    /** The requests that save a workout: createWorkout (POST /workouts) and updateWorkout (PUT /workouts/<id>). */
    val saveRequests: List<ApiRequest> get() = requests.filter { isSave(it.method, it.path) }

    val createCalls: Int get() = requests.count { it.method == HttpMethod.Post && it.path == "/workouts" }
    val updateCalls: Int get() = requests.count { it.method == HttpMethod.Put && it.path.startsWith("/workouts/") }

    /** The number of requests that save a workout (createWorkout and updateWorkout). */
    val saveCalls: Int get() = saveRequests.size

    /** The bodies of the requests to delete the account (requestAccountDeletion), as sent. */
    val deletions = mutableListOf<String>()

    /** The workouts the API stored, as the app sent them. */
    val created = mutableListOf<WorkoutInputDto>()
    val updated = mutableListOf<Pair<String, WorkoutInputDto>>()

    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun isSave(method: HttpMethod, path: String) =
        (method == HttpMethod.Post && path == "/workouts") || (method == HttpMethod.Put && path.startsWith("/workouts/"))

    /**
     * The client of [account]: the rest settings it reads and writes are the account's own (a second device of the same account
     * uses the same [account]; another user uses another one). [tokenProvider] gives the access token of each request; a test that
     * has a real Cognito client passes its own (PLAN-007/TASK-4).
     */
    fun client(
        account: String = DEFAULT_ACCOUNT,
        tokenProvider: AccessTokenProvider = AccessTokenProvider { "fake-access-token" },
    ): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = tokenProvider,
        // The test and the app share the browser's one thread, and the helpers never yield it: the fake answers on the calling
        // coroutine, so the answer is there when waitForIdle() returns (as in FakeWorkoutApi).
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    val body = request.body.toByteArray().decodeToString()
                    requests += ApiRequest(request.method, path, body)
                    val how = (if (isSave(request.method, path)) saveBehaviour else null) ?: behaviour
                    when (how) {
                        ApiBehaviour.NoConnection -> throw kotlinx.io.IOException("no connection")
                        ApiBehaviour.NeverAnswers -> awaitCancellation()
                        is ApiBehaviour.Held -> {
                            how.await()
                            answer(
                                request.method,
                                path,
                                request.url.parameters["from"],
                                request.url.parameters["to"],
                                body,
                                request.url.parameters["before"],
                                request.url.parameters["excludeWorkoutId"],
                                account,
                            )
                        }
                        is ApiBehaviour.Fails -> respond(
                            """{"code":"${how.code}","message":"${how.message}"}""",
                            how.status,
                            json,
                        )
                        ApiBehaviour.Succeeds -> answer(
                            request.method,
                            path,
                            request.url.parameters["from"],
                            request.url.parameters["to"],
                            body,
                            request.url.parameters["before"],
                            request.url.parameters["excludeWorkoutId"],
                            account,
                        )
                    }
                }
            },
        ),
    )

    private fun MockRequestHandleScope.answer(
        method: HttpMethod,
        path: String,
        from: String?,
        to: String?,
        body: String,
        before: String?,
        exclude: String?,
        account: String,
    ): io.ktor.client.request.HttpResponseData {
        val id = path.removePrefix("/workouts/").takeIf { path.startsWith("/workouts/") }
        return when {
            path == "/rest-settings" && method == HttpMethod.Get -> respond(ApiJson.encodeToString(rest.settings(account)), headers = json)
            path == "/rest-settings/timer" && method == HttpMethod.Put -> {
                val sent = ApiJson.decodeFromString<RestTimerInputDto>(body)
                respond(ApiJson.encodeToString(rest.setTimer(account, sent.on, sent.changedAt)), headers = json)
            }
            path.startsWith("/rest-settings/exercises/") && method == HttpMethod.Put -> {
                val exerciseId = path.removePrefix("/rest-settings/exercises/")
                val sent = ApiJson.decodeFromString<RestTimeInputDto>(body)
                when {
                    !rest.knows(exerciseId) && extraExercises.none { it.id == exerciseId } ->
                        respond("""{"code":"NOT_FOUND","message":"no such exercise"}""", HttpStatusCode.NotFound, json)
                    sent.seconds !in 15..600 || sent.seconds % 15 != 0 ->
                        respond(
                            """{"code":"VALIDATION_ERROR","message":"seconds","field":"seconds"}""",
                            HttpStatusCode.UnprocessableEntity,
                            json,
                        )
                    else -> respond(ApiJson.encodeToString(rest.setTime(account, exerciseId, sent.seconds, sent.changedAt)), headers = json)
                }
            }
            path == "/exercises" && method == HttpMethod.Post -> {
                val sent = ApiJson.decodeFromString<ExerciseInputDto>(body)
                val created = ExerciseDto(
                    id = "custom-" + sent.name.trim().lowercase().replace(' ', '-'),
                    name = sent.name.trim(),
                    mainMuscleGroup = sent.mainMuscleGroup,
                    secondaryMuscleGroup = sent.secondaryMuscleGroup,
                    source = ExerciseSource.CUSTOM,
                )
                extraExercises += created
                respond(ApiJson.encodeToString(created), HttpStatusCode.Created, json)
            }
            path == "/exercises" -> respond(ApiJson.encodeToString(allExercises()), headers = json)
            path.endsWith("/previous-performance") -> respond(
                ApiJson.encodeToString(
                    PreviousPerformanceResultDto.serializer(),
                    PreviousPerformanceResultDto(previousFor(path, before, exclude)),
                ),
                headers = json,
            )
            path == "/profile" && method == HttpMethod.Get -> respond(
                ApiJson.encodeToString(
                    ProfileDto(
                        userId = "00000000-0000-4000-8000-000000000001",
                        email = DraftUsers.FIRST_EMAIL,
                        privacyNoticeVersion = "1",
                        privacyAcceptedAt = Instant.parse("2026-03-01T10:00:00Z"),
                    ),
                ),
                headers = json,
            )
            // requestAccountDeletion: recorded and answered 202 with the contract's AccountDeletionAccepted body (ARCH-004); no
            // account is deleted (PLAN-005/TASK-27). The user is not an Apple account, so appleAccessRemoved is true.
            path == "/profile/deletion" && method == HttpMethod.Post -> {
                deletions += body
                respond("""{"appleAccessRemoved":true}""", HttpStatusCode.Accepted, json)
            }
            path == "/personal-records" ->
                respond(ApiJson.encodeToString(ListSerializer(PersonalRecordDto.serializer()), records), headers = json)
            path == "/workouts" && method == HttpMethod.Post -> {
                // The app sends the workout's own id with a new workout (ARCH-005 D-1): a repeat replaces, as the contract says.
                val sent = ApiJson.decodeFromString<CreateWorkoutInputDto>(body)
                val input = WorkoutInputDto(sent.performedAt, sent.exercises)
                created += input
                val workout = stored(sent.id ?: NEW_ID, input)
                workouts.removeAll { it.id == workout.id }
                workouts += workout
                respond(ApiJson.encodeToString(workout), HttpStatusCode.Created, json)
            }
            path == "/workouts" && method == HttpMethod.Get -> {
                val range = LocalDate.parse(from!!)..LocalDate.parse(to!!)
                val inRange = workouts.filter { it.localDate in range }.sortedBy { it.performedAt.instant }
                respond(
                    ApiJson.encodeToString(ListSerializer(WorkoutSummaryDto.serializer()), inRange.map(::summary)),
                    headers = json,
                )
            }
            id != null && method == HttpMethod.Get ->
                workouts.firstOrNull { it.id == id }?.let { respond(ApiJson.encodeToString(it), headers = json) }
                    ?: respond("""{"code":"NOT_FOUND","message":"no such workout"}""", HttpStatusCode.NotFound, json)
            id != null && method == HttpMethod.Put -> {
                val input = ApiJson.decodeFromString<WorkoutInputDto>(body)
                updated += id to input
                val workout = stored(id, input)
                val at = workouts.indexOfFirst { it.id == id }
                if (at >= 0) workouts[at] = workout
                respond(ApiJson.encodeToString(workout), headers = json)
            }
            id != null && method == HttpMethod.Delete -> {
                workouts.removeAll { it.id == id }
                respond("", HttpStatusCode.NoContent)
            }
            else -> respond("[]", headers = json)
        }
    }

    private fun previousFor(path: String, before: String?, exclude: String?): PreviousPerformanceDto? {
        if (!derivePrevious || before == null) return null
        val exerciseId = path.removeSuffix("/previous-performance").substringAfterLast('/')
        val limit = PerformedAt.parse(before).instant
        val workout =
            workouts.filter { it.id != exclude && it.performedAt.instant < limit && it.exercises.any { e -> e.exerciseId == exerciseId } }
                .maxByOrNull { it.performedAt.instant } ?: return null
        // The contract's performance items carry no set time (ARCH-006 D-7).
        val sets = workout.exercises.first { it.exerciseId == exerciseId }.sets.map { it.copy(finishedAt = null) }
        return PreviousPerformanceDto(workout.id, workout.performedAt, sets)
    }

    private fun stored(id: String, input: WorkoutInputDto) = WorkoutDto(
        id = id,
        performedAt = input.performedAt,
        localDate = input.performedAt.localDate,
        exercises = input.exercises.map { entry ->
            val exercise = allExercises().first { it.id == entry.exerciseId }
            WorkoutExerciseDto(entry.exerciseId, entry.sets, exercise.name, exercise.mainMuscleGroup)
        },
        createdAt = input.performedAt.instant,
        updatedAt = input.performedAt.instant,
    )

    private fun summary(workout: WorkoutDto) = WorkoutSummaryDto(
        id = workout.id,
        performedAt = workout.performedAt,
        localDate = workout.localDate,
        mainMuscleGroups = workout.exercises.map { it.mainMuscleGroup }.distinct().sortedBy { it.ordinal },
        exerciseNames = workout.exercises.map { it.exerciseName },
    )

    private companion object {
        const val DEFAULT_ACCOUNT = "account"
        const val NEW_ID = "7c1f0c5e-0b8e-4c52-9a3f-2f6b1f0c5e05"
    }
}
