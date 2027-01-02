@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollToNode
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceResultDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutSummaryDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.Dispatchers
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui tests of the drops (CP-005/US-5) and the exercise cards (CP-005/US-6, US-4.AC-11) find things (TST-005 strategy ui).
 * The words are those of ARCH-005 §3.2:
 *  - the drop button: drawn "Drop", accessibility label "<exercise> set <n> is a drop of set <n - 1>", from set 2 on, with an on/off
 *    state (a toggle state or a selected state of the node);
 *  - the card: the name, then "<Main>, <secondary>" (the secondary group in lower case), " · Custom" after it for the user's own
 *    exercise; the muscle picture has no label.
 * "Remove <exercise> set <n>" is the existing control that removes a set of a saved workout being edited (ScreenLabels.removeSet,
 * a proposal of DES-001 §3.2 that ARCH-005 §3.2 doesn't change).
 */

object DropTexts {
    /** The accessibility label of the drop button of set [n] (n >= 2). */
    fun dropOf(exercise: String, n: Int) = "$exercise set $n is a drop of set ${n - 1}"

    fun removeSet(exercise: String, n: Int) = "Remove $exercise set $n"

    /** The part every drop button's label has. */
    const val DROP_LABEL_PART = " is a drop of set "
}

object CardTexts {
    const val CUSTOM = "Custom"

    /** The line under the name: "<Main>, <secondary>", or "<Main>" without a secondary group; " · Custom" for the user's own. */
    fun groupsLine(main: MuscleGroup, secondary: MuscleGroup?, custom: Boolean = false): String {
        val groups = ExerciseTexts.group(main) + (secondary?.let { ", " + ExerciseTexts.group(it).lowercase() } ?: "")
        return if (custom) "$groups · $CUSTOM" else groups
    }
}

/** The catalogue of ARCH-005-catalogue.yaml: the rows of [CATALOGUE] with the three renamed exercises and Push-Up. */
val CARD_CATALOGUE: List<CatalogueRow> = CATALOGUE.map {
    when (it.id) {
        "weighted-dip" -> it.copy(name = "Dip")
        "weighted-pull-up" -> it.copy(name = "Pull-Up")
        "weighted-chin-up" -> it.copy(name = "Chin-Up")
        else -> it
    }
} + CatalogueRow("push-up", "Push-Up", MuscleGroup.CHEST, MuscleGroup.ARMS)

private val BODYWEIGHT_IDS = setOf("weighted-dip", "push-up", "weighted-pull-up", "weighted-chin-up")

/**
 * The API faked from the contract for the exercise picker: listExercises answers the catalogue of ARCH-005 and [custom];
 * the calendar reads [workouts]; every other call answers an empty answer.
 */
class CardApi(val custom: MutableList<ExerciseDto> = mutableListOf(), val workouts: MutableList<WorkoutDto> = mutableListOf()) {
    private val json = headersOf(HttpHeaders.ContentType, ContentType.Application.Json.toString())

    private fun exercises(): List<ExerciseDto> = CARD_CATALOGUE.map {
        ExerciseDto(it.id, it.name, it.main, it.secondary, ExerciseSource.CATALOGUE, bodyweight = it.id in BODYWEIGHT_IDS)
    } + custom

    fun client(): FitnessApiClient = FitnessApiClient(
        baseUrl = "https://api.example.com",
        tokenProvider = AccessTokenProvider { "fake-access-token" },
        // The test and the app share the browser's one thread, and the helpers never yield it (as in FakeApi).
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = Dispatchers.Unconfined
                addHandler { request ->
                    val path = request.url.encodedPath.trimEnd('/')
                    val id = path.removePrefix("/workouts/").takeIf { path.startsWith("/workouts/") }
                    when {
                        path == "/exercises" && request.method == HttpMethod.Get ->
                            respond(ApiJson.encodeToString(ListSerializer(ExerciseDto.serializer()), exercises()), HttpStatusCode.OK, json)
                        path.endsWith("/previous-performance") ->
                            respond(
                                ApiJson.encodeToString(PreviousPerformanceResultDto.serializer(), PreviousPerformanceResultDto(null)),
                                HttpStatusCode.OK,
                                json,
                            )
                        path == "/workouts" && request.method == HttpMethod.Get -> {
                            val from = LocalDate.parse(request.url.parameters["from"]!!)
                            val to = LocalDate.parse(request.url.parameters["to"]!!)
                            val inRange = workouts.filter { it.localDate in from..to }.sortedBy { it.performedAt.instant }
                            val summaries = inRange.map { w ->
                                WorkoutSummaryDto(
                                    w.id,
                                    w.performedAt,
                                    w.localDate,
                                    w.exercises.map { it.mainMuscleGroup }.distinct().sortedBy { it.ordinal },
                                    w.exercises.map { it.exerciseName },
                                )
                            }
                            respond(
                                ApiJson.encodeToString(ListSerializer(WorkoutSummaryDto.serializer()), summaries),
                                HttpStatusCode.OK,
                                json,
                            )
                        }
                        id != null && request.method == HttpMethod.Get ->
                            workouts.firstOrNull { it.id == id }?.let { respond(ApiJson.encodeToString(it), HttpStatusCode.OK, json) }
                                ?: respond("""{"code":"NOT_FOUND","message":"no such workout"}""", HttpStatusCode.NotFound, json)
                        else -> respond(otherAnswer(request.method, request.url.encodedPath), HttpStatusCode.OK, json)
                    }
                }
            },
        ),
    )
}

/** Starts the app with the fake API at 2026-12-25 18:05 (UTC+2) and logs in: "a logged-in user". */
suspend fun ComposeUiTest.startCardApp(api: CardApi) {
    loadAppMessages()
    setAppContent(
        FakeCognitoClient(),
        api.client(),
        clock = FixedTime.clock(FixedTime.DRAFT_NOW),
        timeZone = FixedTime.UTC_PLUS_2,
    )
    logInAs("user@example.com", "Lift2026")
}

// ---- Drops -----------------------------------------------------------------------------------------------------------------

private fun dropNodes(exercise: String, n: Int) = hasContentDescription(DropTexts.dropOf(exercise, n))

private fun ComposeUiTest.dropNode(exercise: String, n: Int): SemanticsNode {
    val nodes = onAllNodes(dropNodes(exercise, n)).fetchSemanticsNodes()
    assertTrue(nodes.isNotEmpty(), "the drop button \"${DropTexts.dropOf(exercise, n)}\" is shown")
    return nodes.first()
}

/** Whether the drop button's node says it is on: a toggle state On or a selected state. Fails when it has no on/off state at all. */
private fun SemanticsNode.dropIsOn(label: String): Boolean {
    val toggle = config.getOrNull(SemanticsProperties.ToggleableState)
    val selected = config.getOrNull(SemanticsProperties.Selected)
    assertTrue(toggle != null || selected != null, "the drop button \"$label\" has an on/off state")
    return toggle == ToggleableState.On || selected == true
}

fun ComposeUiTest.assertDropOn(exercise: String, n: Int) {
    val label = DropTexts.dropOf(exercise, n)
    assertTrue(dropNode(exercise, n).dropIsOn(label), "\"$label\" is on: set $n is a drop")
}

fun ComposeUiTest.assertDropOff(exercise: String, n: Int) {
    val label = DropTexts.dropOf(exercise, n)
    assertTrue(!dropNode(exercise, n).dropIsOn(label), "\"$label\" is off: set $n is not a drop")
}

fun ComposeUiTest.assertNoDropControl(exercise: String, n: Int) {
    assertEquals(
        0,
        onAllNodes(dropNodes(exercise, n)).fetchSemanticsNodes().size,
        "set $n of $exercise has no drop button",
    )
}

/** Whether any drop button is on the screen: a node whose label has the drop button's wording, or a button drawn "Drop". */
fun ComposeUiTest.anyDropControlShown(): Boolean = onAllNodes(
    hasContentDescription(DropTexts.DROP_LABEL_PART, substring = true) or (hasText("Drop") and !hasSetTextAction()),
    useUnmergedTree = true,
).fetchSemanticsNodes().isNotEmpty()

fun ComposeUiTest.markAsDrop(exercise: String, n: Int) = pressControl(DropTexts.dropOf(exercise, n))

/** Waits until the field with [label] is shown (a saved workout is opened with an answer of the API). */
fun ComposeUiTest.waitForField(label: String) {
    // The field of an exercise that is shown closed: the card is opened first, as a user does.
    openExerciseOfFieldIfClosed(label)
    waitUntil("the field \"$label\" is shown", 5_000) {
        onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label))).fetchSemanticsNodes().isNotEmpty()
    }
}

/** The reps and weight of set [n] as entered, for example (8.0, 60.0) -> "8" and "60". */
fun ComposeUiTest.assertSet(exercise: String, n: Int, reps: Int, weightKg: Int) {
    assertEquals(
        reps.toDouble(),
        setValue(exercise, WorkoutTexts.reps(exercise, n)).toDoubleOrNull(),
        "reps of set $n of $exercise",
    )
    assertEquals(
        weightKg.toDouble(),
        setValue(exercise, WorkoutTexts.weight(exercise, n)).toDoubleOrNull(),
        "weight of set $n of $exercise",
    )
}

/** The sets of [exercise] shown: how many sets have their reps field. */
fun ComposeUiTest.setCountOf(exercise: String): Int = (1..60).count {
    onAllNodes(hasSetTextAction() and hasContentDescriptionOrText(WorkoutTexts.reps(exercise, it))).fetchSemanticsNodes().isNotEmpty()
}

private fun hasContentDescriptionOrText(label: String) = hasText(label) or hasContentDescription(label)

// ---- Cards -----------------------------------------------------------------------------------------------------------------

/** What a screen reader reads at a card: its texts and its labels, in the merged tree. */
data class CardReading(val texts: List<String>, val labels: List<String>)

private fun cardMatcher(name: String) = hasText(name) and !hasSetTextAction()

/** The readings of every card whose text holds [name] (two for "Pull-Up" with a custom one). */
fun ComposeUiTest.cardReadings(name: String): List<CardReading> = onAllNodes(cardMatcher(name)).fetchSemanticsNodes().map { node ->
    CardReading(
        texts = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text },
        labels = node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty(),
    )
}

/** The reading of the one card named [name]. */
fun ComposeUiTest.cardReading(name: String): CardReading {
    val readings = cardReadings(name)
    assertEquals(1, readings.size, "the number of cards named \"$name\"")
    return readings.single()
}

/** The names of the catalogue's exercises (and [extra]) that are listed as cards now, scrolling the list to each when needed. */
fun ComposeUiTest.listedCards(extra: List<String> = emptyList()): List<String> = (CARD_CATALOGUE.map { it.name } + extra).filter { name ->
    fun composed() = onAllNodes(cardMatcher(name)).fetchSemanticsNodes().isNotEmpty()
    composed() ||
        onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().indices.any { index ->
            try {
                onAllNodes(hasScrollToNodeAction())[index].performScrollToNode(cardMatcher(name))
                waitForIdle()
                composed()
            } catch (_: AssertionError) {
                false
            }
        }
}.sorted()

/** How many pixels of the muscle picture have the colour of each group at full strength and at the secondary strength. */
class PictureColours(val full: Map<MuscleGroup, Int>, val lighter: Map<MuscleGroup, Int>)

/** A group's colour counts as drawn from this many pixels, and as not drawn below [ABSENT]: edges of other shapes may touch a colour. */
const val PICTURE_PRESENT = 20
const val PICTURE_ABSENT = 10

private fun Color.channels() = intArrayOf((red * 255).roundToInt(), (green * 255).roundToInt(), (blue * 255).roundToInt())

private fun close(a: IntArray, b: IntArray, tolerance: Int) = a.indices.all { abs(a[it] - b[it]) <= tolerance }

private fun groupColour(group: MuscleGroup): Color = when (group) {
    MuscleGroup.CHEST -> AppTheme.chest
    MuscleGroup.BACK -> AppTheme.back
    MuscleGroup.LEGS -> AppTheme.legs
    MuscleGroup.SHOULDERS -> AppTheme.shoulders
    MuscleGroup.ARMS -> AppTheme.arms
    MuscleGroup.CORE -> AppTheme.core
}

/**
 * The colours of the muscle picture on the card of the exercise named [name]: the card is the node of the merged tree that holds
 * the name (found in the unmerged tree as the first ancestor that merges its descendants and is at least as high as the picture,
 * UXD-005-theme.yaml muscle_picture.height). Its pixels are counted, except those under a text or a control of the card. The
 * secondary group is the group's colour at the theme's secondary opacity over the neutral grey or the card's own background.
 */
fun ComposeUiTest.pictureColours(name: String): PictureColours {
    val text = onAllNodes(cardMatcher(name), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
    assertNotNull(text, "the card of \"$name\" is shown")
    val minHeight = AppTheme.musclePictureHeight.value * text.layoutInfo.density.density
    var card: SemanticsNode? = text
    while (card != null && !(card.config.isMergingSemanticsOfDescendants && card.size.height >= minHeight)) card = card.parent
    assertNotNull(card, "the card of \"$name\" is one node, at least as high as its muscle picture")
    val cardId = card.id
    val area: Rect = card.boundsInRoot

    val masks = onAllNodes(
        SemanticsMatcher("a text or a control of the card") { node ->
            node.id != cardId &&
                area.contains(node.boundsInRoot.center) &&
                (node.config.contains(SemanticsProperties.Text) || node.config.contains(SemanticsActions.OnClick))
        },
        useUnmergedTree = true,
    ).fetchSemanticsNodes().map { it.boundsInRoot.inflate(3f) }

    // The pointer of the last click may rest on the card, whose hover overlay would darken the picture: it is taken away first.
    onRoot().performMouseInput { moveTo(Offset(-1f, -1f)) }
    waitForIdle()
    val image = onNode(SemanticsMatcher("the card of $name") { it.id == cardId }, useUnmergedTree = true).captureToImage().toPixelMap()

    val groups = MuscleGroup.entries
    val strength = AppTheme.musclePictureSecondaryOpacity
    val bases = listOf(AppTheme.musclePictureNeutral, AppTheme.surface, AppTheme.surfaceRaised, AppTheme.background).map { it.channels() }
    val fullColours = groups.associateWith { groupColour(it).channels() }
    val lighterColours = groups.associateWith { group ->
        val own = groupColour(group).channels()
        bases.map { base -> IntArray(3) { (own[it] * strength + base[it] * (1 - strength)).roundToInt() } }
    }
    val full = groups.associateWith { 0 }.toMutableMap()
    val lighter = groups.associateWith { 0 }.toMutableMap()
    for (y in 0 until image.height) {
        for (x in 0 until image.width) {
            if (masks.any { it.contains(Offset(area.left + x, area.top + y)) }) continue
            val pixel = image[x, y].channels()
            for (group in groups) {
                if (close(pixel, fullColours.getValue(group), 3)) {
                    full[group] = full.getValue(group) + 1
                } else if (lighterColours.getValue(group).any { close(pixel, it, 6) }) {
                    lighter[group] = lighter.getValue(group) + 1
                }
            }
        }
    }
    return PictureColours(full, lighter)
}

/**
 * Asserts the picture of [name]: [main] filled in, [secondary] lighter (when given), and no other group drawn, and neither is the
 * secondary group at full strength.
 */
fun ComposeUiTest.assertPicture(name: String, main: MuscleGroup, secondary: MuscleGroup?) {
    val colours = pictureColours(name)
    assertTrue(
        colours.full.getValue(main) >= PICTURE_PRESENT,
        "the picture of $name has $main filled in (${colours.full.getValue(main)} pixels at full strength)",
    )
    if (secondary != null) {
        assertTrue(
            colours.lighter.getValue(secondary) >= PICTURE_PRESENT,
            "the picture of $name has $secondary lighter (${colours.lighter.getValue(secondary)} pixels at the secondary strength)",
        )
        assertTrue(
            colours.full.getValue(secondary) < PICTURE_ABSENT,
            "the picture of $name has $secondary only lighter, not at full strength (${colours.full.getValue(secondary)} pixels)",
        )
    }
    MuscleGroup.entries.filter { it != main && it != secondary }.forEach { other ->
        assertTrue(
            colours.full.getValue(other) < PICTURE_ABSENT && colours.lighter.getValue(other) < PICTURE_ABSENT,
            "the picture of $name does not mark $other (${colours.full.getValue(other)} full, ${colours.lighter.getValue(other)} lighter)",
        )
    }
}
