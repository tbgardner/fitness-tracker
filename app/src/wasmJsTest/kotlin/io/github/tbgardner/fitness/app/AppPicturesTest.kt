@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class, ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PersonalRecordDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.JsAny
import kotlin.js.JsNumber
import kotlin.js.Promise
import kotlin.js.toInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * PLAN-007/TASK-15 (ARCH-007 D-2, CP-007/US-1.AC-3): takes the three pictures of the home page from the real app. It draws the
 * workout screen, the calendar and the records at phone size (780 × 1400 pixels at two pixels to the dp, so 390 × 700 dp), with
 * the made-up workouts below and faked answers, and has Chromium write each as a WebP file in `web/about/`.
 *
 * It does nothing in a normal test run, so that the pipeline stays as fast as it was: only `./gradlew :app:wasmJsBrowserTest -Pfitness.pictures=true` asks for
 * it (it sets `pictures` in the Karma client's configuration, see app/build.gradle.kts). Each test also asserts that no text of the
 * pictured screen holds an "@" (TST-007: no email address on the pictures).
 */
class AppPicturesTest {
    @Test
    fun workoutPicture() = picture("workout") {
        openApp()
        pressInView("Log workout")
        press("Add exercise")
        waitForNode(hasText("Lat Pulldown") and hasClickAction())
        press("Lat Pulldown")
        repeat(3) { press("Add set to Lat Pulldown") }
        waitForNode(hasText("8 × 65", substring = true))
        // The reps and weight of the previous workout stand next to the new ones: two sets are typed, the third is still empty.
        type("Lat Pulldown set 1 reps", "10")
        type("Lat Pulldown set 1 weight (kg)", "62.5")
        type("Lat Pulldown set 2 reps", "9")
        type("Lat Pulldown set 2 weight (kg)", "62.5")
        waitForNode(hasText("Save workout") and hasClickAction())
    }

    @Test
    fun calendarPicture() = picture("calendar") {
        openApp()
        waitForNode(dayCell("2026-12-25"))
        onNode(dayCell("2026-12-25")).performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick) { it() }
        waitForIdle()
        waitForNode(hasText("8 × 65", substring = true))
        onAllNodes(hasText("8 × 65", substring = true))[0].performScrollTo()
        waitForIdle()
    }

    @Test
    fun recordsPicture() = picture("records") {
        openApp()
        pressInView("PRs")
        waitForNode(hasText("Back Squat"))
    }

    /** Runs [show] on a phone-sized screen, checks the texts, and writes the picture [name].webp. */
    private fun picture(name: String, show: suspend ComposeUiTest.() -> Unit) =
        runSkikoComposeUiTest(size = Size(WIDTH_PX.toFloat(), HEIGHT_PX.toFloat()), density = Density(PIXELS_PER_DP)) {
            if (!picturesAsked()) return@runSkikoComposeUiTest
            show()
            waitForIdle()
            assertNoAtSign(onRoot(useUnmergedTree = true).fetchSemanticsNode())
            val image = onRoot().captureToImage()
            assertEquals(WIDTH_PX, image.width)
            assertEquals(HEIGHT_PX, image.height)
            val png = Image.makeFromBitmap(image.asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)!!.bytes
            val bytes = newBytes(png.size)
            png.forEachIndexed { i, b -> setByte(bytes, i, b.toInt() and 0xFF) }
            val size = saveAsWebp(bytes, "$name.webp", WEBP_QUALITY).await<JsNumber>().toInt()
            println("Picture $name.webp: $size bytes")
            assertTrue(size in 1..MAX_FILE_BYTES, "$name.webp has $size bytes")
        }

    private fun ComposeUiTest.assertNoAtSign(node: SemanticsNode) {
        val texts =
            listOfNotNull(
                node.config.getOrNull(SemanticsProperties.EditableText)?.text,
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" "),
                node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text },
            )
        texts.forEach { assertTrue('@' !in it, "A text on the picture holds an @: $it") }
        node.children.forEach { assertNoAtSign(it) }
    }

    private fun ComposeUiTest.openApp() {
        val now = Instant.parse("2026-12-28T08:30:00Z")
        val clock =
            object : Clock {
                override fun now() = now
            }
        setContent {
            App(
                cognitoClient = SignedInClient,
                apiClient = madeUpApi(),
                clock = clock,
                timeZone = TimeZone.of("UTC+2"),
                draftStore = InMemoryDraftStore(),
            )
        }
    }

    private fun dayCell(isoDate: String) = hasContentDescription("Calendar day $isoDate", substring = true) and hasClickAction()

    private fun ComposeUiTest.press(text: String) {
        val node = onNode(hasText(text) and hasClickAction())
        node.performScrollTo().performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.pressInView(text: String) {
        onNode(hasText(text) and hasClickAction()).performClick()
        waitForIdle()
    }

    private fun ComposeUiTest.type(label: String, value: String) {
        onNode(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).performTextReplacement(value)
        waitForIdle()
    }

    /** As in the other ui tests: on the web the mock API needs the test to yield. */
    private suspend fun ComposeUiTest.waitForNode(matcher: SemanticsMatcher) {
        repeat(500) {
            waitForIdle()
            if (onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()) return
            withContext(Dispatchers.Default) { delay(10) }
        }
        onNode(matcher).assertExists()
    }

    private companion object {
        const val PIXELS_PER_DP = 2f
        const val WIDTH_PX = 780
        const val HEIGHT_PX = 1400
        const val WEBP_QUALITY = 0.8

        /** The three files together stay under 800 kB (PLAN-007/TASK-15), so each stays under a third of it. */
        const val MAX_FILE_BYTES = 266_000
    }
}

// The made-up workouts of the pictures (UXD-007 §3, §5). Every name is a catalogue exercise.
private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

private fun exercise(id: String, name: String, group: MuscleGroup, secondary: MuscleGroup? = null) =
    ExerciseDto(id, name, group, secondary, ExerciseSource.CATALOGUE)

private val exercises =
    listOf(
        exercise("lat-pulldown", "Lat Pulldown", MuscleGroup.BACK, MuscleGroup.ARMS),
        exercise("barbell-bench-press", "Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
        exercise("back-squat", "Back Squat", MuscleGroup.LEGS, MuscleGroup.CORE),
        exercise("deadlift", "Deadlift", MuscleGroup.BACK, MuscleGroup.LEGS),
        exercise("overhead-press", "Overhead Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS),
        exercise("barbell-row", "Barbell Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    )

private fun at(date: String) = PerformedAt.parse("${date}T18:00:00+02:00")

private fun summary(date: String, groups: List<MuscleGroup>, names: List<String>) =
    WorkoutSummaryDto("w-$date", at(date), LocalDate.parse(date), groups, names)

/** The training days of December 2026: legs, chest, back and shoulders in turn. */
private val summaries =
    listOf(
        summary("2026-12-01", listOf(MuscleGroup.LEGS), listOf("Back Squat")),
        summary("2026-12-03", listOf(MuscleGroup.CHEST), listOf("Barbell Bench Press")),
        summary("2026-12-05", listOf(MuscleGroup.BACK), listOf("Deadlift", "Barbell Row")),
        summary("2026-12-08", listOf(MuscleGroup.LEGS), listOf("Back Squat")),
        summary("2026-12-10", listOf(MuscleGroup.SHOULDERS, MuscleGroup.CHEST), listOf("Overhead Press", "Barbell Bench Press")),
        summary("2026-12-12", listOf(MuscleGroup.BACK), listOf("Lat Pulldown", "Barbell Row")),
        summary("2026-12-15", listOf(MuscleGroup.LEGS), listOf("Back Squat")),
        summary("2026-12-17", listOf(MuscleGroup.CHEST), listOf("Barbell Bench Press")),
        summary("2026-12-19", listOf(MuscleGroup.BACK, MuscleGroup.SHOULDERS), listOf("Lat Pulldown", "Overhead Press")),
        summary("2026-12-22", listOf(MuscleGroup.LEGS), listOf("Back Squat")),
        summary("2026-12-25", listOf(MuscleGroup.BACK, MuscleGroup.CHEST), listOf("Lat Pulldown", "Barbell Bench Press")),
        summary("2026-12-27", listOf(MuscleGroup.SHOULDERS), listOf("Overhead Press")),
    )

/** The workout on 25 December, shown on the calendar. */
private val christmasWorkout =
    WorkoutDto(
        id = "w-2026-12-25",
        performedAt = at("2026-12-25"),
        localDate = LocalDate.parse("2026-12-25"),
        exercises =
        listOf(
            WorkoutExerciseDto(
                "lat-pulldown",
                listOf(SetDto(10, 60.0), SetDto(10, 60.0), SetDto(8, 65.0), SetDto(6, 65.0, drop = true)),
                "Lat Pulldown",
                MuscleGroup.BACK,
            ),
            WorkoutExerciseDto(
                "barbell-bench-press",
                listOf(SetDto(8, 80.0), SetDto(8, 80.0), SetDto(6, 85.0)),
                "Barbell Bench Press",
                MuscleGroup.CHEST,
            ),
        ),
        createdAt = Instant.parse("2026-12-25T17:00:00Z"),
        updatedAt = Instant.parse("2026-12-25T17:00:00Z"),
    )

/** The previous workout with Lat Pulldown, which stands next to the new sets. */
private val previousLatPulldown =
    PreviousPerformanceResultDto(
        PreviousPerformanceDto("w-2026-12-25", at("2026-12-25"), listOf(SetDto(10, 60.0), SetDto(10, 60.0), SetDto(8, 65.0))),
    )

private fun record(id: String, name: String, group: MuscleGroup, reps: Int, kg: Double, date: String) =
    PersonalRecordDto(id, name, group, reps, kg, reps * kg, "w-$date", at(date), 1)

private val records =
    listOf(
        record("back-squat", "Back Squat", MuscleGroup.LEGS, 5, 105.0, "2026-12-22"),
        record("barbell-bench-press", "Barbell Bench Press", MuscleGroup.CHEST, 5, 82.5, "2026-12-17"),
        record("deadlift", "Deadlift", MuscleGroup.BACK, 3, 140.0, "2026-12-05"),
        record("lat-pulldown", "Lat Pulldown", MuscleGroup.BACK, 8, 65.0, "2026-12-25"),
        record("overhead-press", "Overhead Press", MuscleGroup.SHOULDERS, 5, 52.5, "2026-12-27"),
        record("barbell-row", "Barbell Row", MuscleGroup.BACK, 8, 70.0, "2026-12-12"),
    )

private fun <T> body(serializer: KSerializer<T>, value: T) = ApiJson.encodeToString(serializer, value)

private fun madeUpApi() = FitnessApiClient(
    baseUrl = "https://api.example.com",
    tokenProvider = AccessTokenProvider { "fake-access-token" },
    engine =
    MockEngine { request ->
        val path = request.url.encodedPath
        when {
            path.endsWith("/exercises") -> respond(body(ListSerializer(ExerciseDto.serializer()), exercises), headers = json)
            path.endsWith("/lat-pulldown/previous-performance") ->
                respond(body(PreviousPerformanceResultDto.serializer(), previousLatPulldown), headers = json)
            path.endsWith("/previous-performance") ->
                respond(body(PreviousPerformanceResultDto.serializer(), PreviousPerformanceResultDto(null)), headers = json)
            path.endsWith("/workouts/w-2026-12-25") -> respond(body(WorkoutDto.serializer(), christmasWorkout), headers = json)
            path.endsWith("/workouts") -> respond(body(ListSerializer(WorkoutSummaryDto.serializer()), summaries), headers = json)
            path.endsWith("/personal-records") ->
                respond(body(ListSerializer(PersonalRecordDto.serializer()), records), headers = json)
            else -> respond("[]", headers = json)
        }
    },
)

/** Asks Karma's client configuration: only `./gradlew :app:wasmJsBrowserTest -Pfitness.pictures=true` sets `pictures`. */
@JsFun("() => !!(window.__karma__ && window.__karma__.config && window.__karma__.config.pictures)")
private external fun picturesAsked(): Boolean

@JsFun("(n) => new Uint8Array(n)")
private external fun newBytes(n: Int): JsAny

@JsFun("(bytes, i, value) => { bytes[i] = value; }")
private external fun setByte(bytes: JsAny, i: Int, value: Int)

/**
 * Has Chromium turn the PNG into WebP at [quality] and send it to the Karma server's picture writer (app/build.gradle.kts), which
 * writes `<folder>/<name>`. The promise holds the size of the WebP file.
 */
@JsFun(
    """async (png, name, quality) => {
        const bitmap = await createImageBitmap(new Blob([png], { type: 'image/png' }));
        const canvas = new OffscreenCanvas(bitmap.width, bitmap.height);
        canvas.getContext('2d').drawImage(bitmap, 0, 0);
        const webp = await canvas.convertToBlob({ type: 'image/webp', quality: quality });
        if (webp.type !== 'image/webp') throw new Error('This browser does not write WebP: ' + webp.type);
        const response = await fetch('/pictures/' + name, { method: 'POST', body: webp });
        if (!response.ok) throw new Error('The picture was not saved: ' + response.status);
        return webp.size;
    }""",
)
private external fun saveAsWebp(png: JsAny, name: String, quality: Double): Promise<JsNumber>
