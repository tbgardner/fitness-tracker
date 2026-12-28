@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.getString
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui tests of PLAN-006/TASK-15 (US-6, the rest time of each exercise) find things. The words are those of ARCH-006 §3.2:
 * the switch "Rest timer"; the rest time drawn "<m:ss>" with the label "Rest time of <exercise name>: <m:ss>"; the row under the
 * exercise's name, the group "Rest time of <exercise name>", with the buttons "15 seconds less" and "15 seconds more"; the rest row,
 * the group "Rest, time left" whose value is "<m:ss>". The buttons of the two rows have the same labels: those of the change row are
 * found inside their group, as §3.2 says.
 */
object RestTexts {
    const val SWITCH = "Rest timer"
    const val LESS = "15 seconds less"
    const val MORE = "15 seconds more"
    const val TIME_LEFT = "Rest, time left"
    const val REST_OVER = "Rest over"

    fun timeOf(exercise: String) = "Rest time of $exercise"

    fun labelOf(exercise: String, time: String) = "${timeOf(exercise)}: $time"
}

/** Whole seconds as the app draws a rest time: 180 is "3:00", 15 is "0:15". */
fun mmss(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** Catalogue exercises that the cases of US-6 add besides [FakeExercises] (ids and names of ARCH-006-catalogue.yaml). */
object RestExercises {
    const val LAT_PULLDOWN = "Lat Pulldown"
    const val DUMBBELL_FLY = "Dumbbell Fly"

    val latPulldown = ExerciseDto("lat-pulldown", LAT_PULLDOWN, MuscleGroup.BACK, null, ExerciseSource.CATALOGUE)
    val dumbbellFly = ExerciseDto("dumbbell-fly", DUMBBELL_FLY, MuscleGroup.CHEST, null, ExerciseSource.CATALOGUE)

    /** A custom exercise that the user made before this change. */
    fun custom(id: String, name: String) = ExerciseDto(id, name, MuscleGroup.LEGS, null, ExerciseSource.CUSTOM)
}

private fun SemanticsNode.descriptionText(): String = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")

private fun drawnRestTime(exercise: String): SemanticsMatcher =
    hasContentDescription("${RestTexts.timeOf(exercise)}: ", substring = true) and hasClickAction()

/** The rest time shown next to [exercise], as drawn ("3:00"), or null when none is shown. */
fun ComposeUiTest.restTimeOf(exercise: String): String? {
    val prefix = "${RestTexts.timeOf(exercise)}: "
    return onAllNodes(hasContentDescription(prefix, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        .map { it.descriptionText() }.firstOrNull { it.contains(prefix) }?.substringAfter(prefix)?.trim()
}

/** Waits until a rest time is shown next to [exercise] and returns it. */
fun ComposeUiTest.waitForRestTimeOf(exercise: String): String {
    waitUntil("a rest time is shown next to $exercise", 5_000) { restTimeOf(exercise) != null }
    return checkNotNull(restTimeOf(exercise))
}

/** No rest time is shown next to [exercise]: not by its label and not drawn as a time of the rest row's kind. */
fun ComposeUiTest.assertNoRestTimeOf(exercise: String, vararg timesNotShown: String) {
    assertNull(restTimeOf(exercise), "no rest time is shown next to $exercise")
    assertTrue(
        onAllNodes(hasContentDescription(RestTexts.timeOf(exercise), substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().isEmpty(),
        "nothing named \"${RestTexts.timeOf(exercise)}\" is shown",
    )
    // A time drawn on its own, as the rest time is, whatever its label: matched whole, so that "12:00" is not "2:00"
    timesNotShown.forEach { time ->
        assertTrue(onAllNodes(hasText(time), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(), "\"$time\" is not shown")
    }
}

private fun changeRow(exercise: String) = hasContentDescription(RestTexts.timeOf(exercise))

private fun ComposeUiTest.changeRowOpen(exercise: String): Boolean =
    onAllNodes(changeRow(exercise), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

private fun ComposeUiTest.openChangeRow(exercise: String) {
    if (changeRowOpen(exercise)) return
    waitForRestTimeOf(exercise)
    onNode(drawnRestTime(exercise)).performClick()
    waitForIdle()
    assertTrue(changeRowOpen(exercise), "a tap on the rest time of $exercise opens the row that changes it")
}

private fun ComposeUiTest.closeChangeRow(exercise: String) {
    if (!changeRowOpen(exercise)) return
    onNode(drawnRestTime(exercise)).performClick()
    waitForIdle()
}

/** Taps [button] of the row that changes the rest time of [exercise] [times] times, each tap one step of 0:15. */
fun ComposeUiTest.tapRestTime(exercise: String, button: String, times: Int = 1) {
    openChangeRow(exercise)
    repeat(times) {
        onNode(hasContentDescription(button) and hasAnyAncestor(changeRow(exercise)), useUnmergedTree = true).performClick()
        waitForIdle()
    }
    closeChangeRow(exercise)
}

/** Changes the rest time next to [exercise] from [from] to [to] seconds, by taps of 0:15 on the row under its name. */
fun ComposeUiTest.changeRestTime(exercise: String, from: Int, to: Int) {
    val steps = (to - from) / 15
    tapRestTime(exercise, if (steps < 0) RestTexts.LESS else RestTexts.MORE, kotlin.math.abs(steps))
    assertEquals(mmss(to), restTimeOf(exercise), "the rest time next to $exercise after the change")
}

private fun switchMatcher() = isToggleable() and (hasText(RestTexts.SWITCH) or hasContentDescription(RestTexts.SWITCH))

/** Whether the switch "Rest timer" is shown and on; null when it is not shown. */
fun ComposeUiTest.restTimerSwitchOn(): Boolean? =
    onAllNodes(switchMatcher()).fetchSemanticsNodes().firstOrNull()?.config?.getOrNull(SemanticsProperties.ToggleableState)
        ?.let { it == ToggleableState.On }

fun ComposeUiTest.assertRestTimerSwitch(on: Boolean) {
    waitUntil("the switch \"${RestTexts.SWITCH}\" is shown", 5_000) { restTimerSwitchOn() != null }
    assertEquals(on, restTimerSwitchOn(), "the switch \"${RestTexts.SWITCH}\" is ${if (on) "on" else "off"}")
}

/** Turns the switch "Rest timer" with a tap. */
fun ComposeUiTest.pressRestTimerSwitch() {
    waitUntil("the switch \"${RestTexts.SWITCH}\" is shown", 5_000) { restTimerSwitchOn() != null }
    onNode(switchMatcher()).performClick()
    waitForIdle()
}

private fun SemanticsNode.allText(): List<String> = buildList {
    config.getOrNull(SemanticsProperties.StateDescription)?.let { add(it) }
    config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
    children.forEach { addAll(it.allText()) }
}

/** The time left that the group "Rest, time left" shows ("2:41"), or null when no rest row is shown. */
fun ComposeUiTest.restTimeLeft(): String? {
    val clock = Regex("""\b\d+:\d{2}\b""")
    return onAllNodes(hasContentDescription(RestTexts.TIME_LEFT), useUnmergedTree = true).fetchSemanticsNodes()
        .firstNotNullOfOrNull { node -> node.allText().firstNotNullOfOrNull { clock.find(it)?.value } }
}

/** Waits until a rest runs, and returns the time left it shows. */
fun ComposeUiTest.waitForRestTimeLeft(): String {
    waitUntil("the group \"${RestTexts.TIME_LEFT}\" shows a time", 5_000) { restTimeLeft() != null }
    return checkNotNull(restTimeLeft())
}

/**
 * Finishes set [set] of [lift] as a user does: types reps and weight and leaves the weight field (ARCH-006 D-2: leaving a field
 * finishes a complete set in a current workout).
 */
fun ComposeUiTest.finishSet(lift: Lift, set: Int, reps: String = "5", weight: String = "100") {
    fill(lift, set, reps, weight)
    leaveWeight(lift, set)
}

private val ERROR_WORDS = Regex("""(?i)error|went wrong|failed|not saved|try again|connection|offline""")

/**
 * No error is shown now: none of the app's error messages (every string resource whose name has "error"), no node with an error
 * state, no assertive announcement but "Rest over", and no text that talks about a failure or a connection.
 */
suspend fun ComposeUiTest.assertNoErrorShown() {
    Res.allStringResources.filterKeys { "error" in it }.values.map { getString(it) }.filter { '%' !in it }
        .forEach { assertNotShownText(it) }
    assertTrue(
        onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Error), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
        "no node is in an error state",
    )
    val alerts = liveRegions().filter { it.mode == LiveRegionMode.Assertive && it.text != RestTexts.REST_OVER }
    assertTrue(alerts.isEmpty(), "nothing but \"${RestTexts.REST_OVER}\" is announced as an alert: $alerts")
    val failureTexts = messageTexts().filter { ERROR_WORDS.containsMatchIn(it) }
    assertTrue(failureTexts.isEmpty(), "no text talks about an error or a connection: $failureTexts")
}

/** The picker's choice of [name] (its search field is shown): searches for it and chooses it. */
fun ComposeUiTest.chooseInPicker(name: String) {
    val search = hasSetTextAction() and (hasText(WorkoutTexts.SEARCH_EXERCISES) or hasContentDescription(WorkoutTexts.SEARCH_EXERCISES))
    waitUntil("the exercise picker is shown", 5_000) { onAllNodes(search).fetchSemanticsNodes().isNotEmpty() }
    replaceValue(WorkoutTexts.SEARCH_EXERCISES, name)
    onNode(hasText(name) and hasClickAction() and !hasSetTextAction()).performClick()
    waitForIdle()
}

/**
 * Makes the exercise [name] from the workout, in the picker's create form with [group] as the main muscle group, and adds it
 * (CP-005/US-7 of the first product: the form of ExerciseTexts).
 */
fun ComposeUiTest.createAndAddExercise(name: String, group: MuscleGroup = MuscleGroup.LEGS) {
    scrollToAndClick(hasText(WorkoutTexts.ADD_EXERCISE) and hasClickAction())
    click(ExerciseTexts.CREATE_EXERCISE)
    enter(ExerciseTexts.NAME_FIELD, name)
    onAllNodes(hasText(ExerciseTexts.MAIN_GROUP_FIELD) or hasContentDescription(ExerciseTexts.MAIN_GROUP_FIELD))[0].performClick()
    waitForIdle()
    onAllNodes(hasText(ExerciseTexts.group(group)) and hasClickAction()).onLast().performClick()
    waitForIdle()
    click(ExerciseTexts.SAVE)
    chooseInPicker(name)
}
