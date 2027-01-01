@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * How the ui cases of "See the time between sets afterwards" (CP-006/US-7, TST-006 TC-7.x.x) find the times between sets of a
 * saved workout. The words are those of ARCH-010 §3.2: "<m:ss> since the last set" and "<m:ss> since the last set of <exercise name>".
 * UXD-006 §5 puts the time between the two sets (for the first set of a later exercise: under the headings, naming the exercise
 * before), so the time of a set is the one that stands above its row, below the row of the set before.
 */
object SetTimeTexts {
    /** The words of ARCH-006 §3.2, which the app shows until PLAN-010/TASK-18 is merged (FLC-202). */
    fun sinceSet(time: String, n: Int) = "$time since set $n"

    /** The words of CP-010/US-9.AC-3, which replace "since set <n>": ARCH-010 §3.2, "<m:ss> since the last set". */
    fun sinceTheLastSet(time: String) = "$time since the last set"

    fun sinceLastSetOf(time: String, exercise: String) = "$time since the last set of $exercise"

    /** Any time between sets, in whatever form ARCH-006 §3.2 gives it. */
    val ANY = Regex("""\d+:\d{2} since """)
}

/** Back Squat, Dumbbell Fly and Lat Pulldown as the API stores them (ids and groups of ARCH-006-catalogue.yaml). */
object SavedLifts {
    val backSquat = Lift.BACK_SQUAT
    val dumbbellFly = Lift(RestExercises.DUMBBELL_FLY)
    val latPulldown = Lift(RestExercises.LAT_PULLDOWN)
}

/** [at] on 2026-12-28 in the zone of this harness, UTC+2 (the day of the cases of US-7). */
fun setTime(hour: Int, minute: Int, second: Int): Instant =
    LocalDateTime(2026, 12, 28, hour, minute, second).toInstant(FixedTime.UTC_PLUS_2)

/** A set 5 × [weightKg] finished at [finishedAt] (none: a set without a set time, as one saved before this change). */
fun setOf(weightKg: Double, finishedAt: Instant? = null, drop: Boolean = false) = SetDto(5, weightKg, drop, finishedAt)

/** One exercise of a saved workout of the fake API. */
class SavedExercise(val id: String, val name: String, val group: MuscleGroup, val sets: List<SetDto>)

fun backSquatOf(vararg sets: SetDto) = SavedExercise("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS, sets.toList())

fun dumbbellFlyOf(vararg sets: SetDto) = SavedExercise("dumbbell-fly", RestExercises.DUMBBELL_FLY, MuscleGroup.CHEST, sets.toList())

fun latPulldownOf(vararg sets: SetDto) = SavedExercise("lat-pulldown", RestExercises.LAT_PULLDOWN, MuscleGroup.BACK, sets.toList())

/** A saved workout of 2026-12-28 at 18:00 (UTC+2) with [exercises], each with the sets and set times given. */
fun savedWorkoutWithSetTimes(id: String, vararg exercises: SavedExercise): WorkoutDto {
    val performedAt = PerformedAt.parse("2026-12-28T18:00:00+02:00")
    return WorkoutDto(
        id = id,
        performedAt = performedAt,
        localDate = performedAt.localDate,
        exercises = exercises.map { WorkoutExerciseDto(it.id, it.sets, it.name, it.group) },
        createdAt = performedAt.instant,
        updatedAt = performedAt.instant,
    )
}

/** The saved workout of TC-7.1.1: Back Squat, sets finished at 18:00:00, 18:03:20 and 18:06:50. */
fun savedWorkoutOfTc711(id: String): WorkoutDto = savedWorkoutWithSetTimes(
    id,
    backSquatOf(
        setOf(100.0, setTime(18, 0, 0)),
        setOf(105.0, setTime(18, 3, 20)),
        setOf(110.0, setTime(18, 6, 50)),
    ),
)

private fun SemanticsNode.words(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

private class Shown(val text: String, val bounds: Rect)

/** Every time between sets on the screen now, with its place (the unmerged tree, so a row that merges its children is not one). */
private fun ComposeUiTest.timeLabels(): List<Shown> = onAllNodes(
    SemanticsMatcher("a time between sets") {
        it.words().any(SetTimeTexts.ANY::containsMatchIn)
    },
    true,
)
    .fetchSemanticsNodes()
    .flatMap { node -> node.words().filter(SetTimeTexts.ANY::containsMatchIn).map { Shown(it, node.boundsInRoot) } }
    .distinctBy { it.text to it.bounds }

private val repsFieldLabel = Regex(""".+ set \d+ reps""")

private fun ComposeUiTest.repsFieldTops(): List<Float> = onAllNodes(
    SemanticsMatcher("a reps field") { SemanticsActions.SetText in it.config && it.words().any(repsFieldLabel::matches) },
).fetchSemanticsNodes().map { it.boundsInRoot.top }

/** The time between sets of [set] of [lift], as drawn ("3:20 since the last set"), or null when the set shows none. */
fun ComposeUiTest.timeBetweenSetsOf(lift: Lift, set: Int): String? {
    val label = lift.reps(set)
    assertTrue(reachable(hasSetTextAction() and (hasText(label) or hasContentDescription(label))), "set $set of ${lift.name} is shown")
    // A set below the window's edge has clipped, empty bounds (a saved workout of two exercises is taller than the window): it is
    // scrolled into view first, with the line above it, which is how a user reads it.
    onAllNodes(hasSetTextAction() and (hasText(label) or hasContentDescription(label)))[0].performScrollTo()
    waitForIdle()
    val top = onAllNodes(
        hasSetTextAction() and (hasText(label) or hasContentDescription(label)),
    ).fetchSemanticsNodes().first().boundsInRoot.top
    val rows = repsFieldTops().sorted()
    val before = rows.lastOrNull { it < top } ?: Float.NEGATIVE_INFINITY
    return timeLabels()
        .filter { !it.bounds.isEmpty && it.bounds.top < top && it.bounds.top >= before }
        .minByOrNull { top - it.bounds.top }?.text
}

/** Waits until the workout shows set [set] of [lift]. */
fun ComposeUiTest.waitForSavedSet(lift: Lift, set: Int) = waitForField(lift.reps(set))

fun ComposeUiTest.assertTimeBetweenSets(lift: Lift, set: Int, expected: String) {
    assertEquals(expected, timeBetweenSetsOf(lift, set), "the time shown at set $set of ${lift.name}; ${screenReading()}")
}

/**
 * Set [set] of [lift] says that it came [time] after the set before: "<m:ss> since the last set" (CP-010/US-9.AC-3, ARCH-010 §3.2), or
 * until PLAN-010/TASK-18 is merged "<m:ss> since set <n>" with the number of the set before (FLC-202). TST-010 TC-9.3.1 accepts
 * only the first.
 */
fun ComposeUiTest.assertTimeSinceTheLastSet(lift: Lift, set: Int, time: String) {
    val accepted = listOf(SetTimeTexts.sinceTheLastSet(time), SetTimeTexts.sinceSet(time, set - 1))
    val shown = timeBetweenSetsOf(lift, set)
    assertTrue(shown in accepted, "the time shown at set $set of ${lift.name} is one of $accepted, not $shown; ${screenReading()}")
}

fun ComposeUiTest.assertNoTimeBetweenSets(lift: Lift, set: Int) {
    assertNull(timeBetweenSetsOf(lift, set), "set $set of ${lift.name} shows no time between sets; ${screenReading()}")
}

/** No time between sets is shown anywhere on the screen. */
fun ComposeUiTest.assertNoTimesBetweenSetsOnScreen() {
    assertEquals(emptyList(), timeLabels().map { it.text }, "no time between sets is shown")
}

/** What is on the screen, for the message of a failed assertion: every time between sets with its place, and the tops of the reps fields. */
private fun ComposeUiTest.screenReading(): String =
    "times: ${timeLabels().map { it.text to it.bounds }}, reps fields at ${repsFieldTops().sorted()}"
