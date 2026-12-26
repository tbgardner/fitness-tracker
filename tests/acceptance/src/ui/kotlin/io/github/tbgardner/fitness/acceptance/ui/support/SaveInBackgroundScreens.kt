@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.CreateWorkoutInputDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "Save in the background" (CP-005/US-3, TST-005 TC-3.x.1) find things. Every word is one of ARCH-005 §3.2:
 * the day cell's label part ", Saving" or ", Not saved", the workout's "Not saved" with "Try again" and "Open workout", and the
 * calendar's "Log workout" / "Continue workout" button. The messages of the log-workout screen are the app's string resources
 * `workout_error_not_saved` and `workout_error_future_date`, read as the app words them.
 */
object SaveTexts {
    const val SAVING = "Saving"
    const val NOT_SAVED = "Not saved"
    const val TRY_AGAIN = "Try again"
    const val OPEN_WORKOUT = "Open workout"
    const val CONTINUE_WORKOUT = "Continue workout"
    const val SAVED_SET = "5 × 100"
}

/** The parts of the label of the day cell of [isoDate] after its date: "Saving", "Not saved", "Today" and the dots. */
fun ComposeUiTest.cellStateParts(isoDate: String): List<String>? = dayCellParts()[isoDate]?.drop(1)

/** Waits until the cell of [isoDate] has the part [state] in its label. */
fun ComposeUiTest.waitForCellState(isoDate: String, state: String) {
    waitUntil("the cell of $isoDate says \"$state\"", 5_000) { cellStateParts(isoDate)?.contains(state) == true }
}

/** A new workout with Back Squat, set 1 of [reps] × [weight], dated [dateTime] ("yyyy-MM-dd HH:mm") when given, not yet saved. */
fun ComposeUiTest.enterNewWorkout(reps: String = "5", weight: String = "100", dateTime: String? = null) {
    val lift = Lift.BACK_SQUAT
    startWorkoutWith(lift, sets = 1)
    fill(lift, 1, reps, weight)
    if (dateTime != null) replaceValue(WorkoutTexts.DATE_TIME, dateTime)
}

/** Enters the workout of the cases (Back Squat, 5 × 100) and saves it. */
fun ComposeUiTest.enterAndSaveNewWorkout(dateTime: String? = null) {
    enterNewWorkout(dateTime = dateTime)
    saveWorkout()
}

/** Set 1 of Back Squat holds [reps] and [weight] as entered. */
fun ComposeUiTest.assertBackSquatSet1(reps: String = "5", weight: String = "100") {
    val lift = Lift.BACK_SQUAT
    waitForField(lift.reps(1))
    assertEquals(reps, repsOf(lift, 1), "the reps of set 1 of ${lift.name}")
    assertEquals(weight, weightOf(lift, 1), "the weight of set 1 of ${lift.name}")
}

/** How many nodes of the screen show [text] (not a field). */
fun ComposeUiTest.textCount(text: String): Int =
    onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size

/** The "Log workout" button of the calendar itself (not the one of an empty month or of the day panel). */
fun ComposeUiTest.calendarStartButton(): SemanticsNodeInteraction = onNode(
    hasText(NavigationTexts.LOG_WORKOUT) and
        !hasAnyAncestor(hasContentDescription(NavigationTexts.EMPTY_MONTH)) and
        !hasAnyAncestor(hasContentDescription(NavigationTexts.DAY_PANEL)),
)

/** The workout of the fake API that the server would hold after it stored the save the app sent first: same id, same content. */
fun storedBySave(api: DraftApi, date: String = "2026-12-25", time: String = "18:05"): WorkoutDto {
    val sent = ApiJson.decodeFromString<CreateWorkoutInputDto>(api.saveRequests.first().body)
    return savedWorkout(
        checkNotNull(sent.id) { "the save carries the workout's id" },
        "${date}T$time:00+02:00",
        Triple("back-squat", FakeExercises.BACK_SQUAT, MuscleGroup.LEGS),
        sets = listOf(SetDto(reps = 5, weightKg = 100.0)),
    )
}

fun ComposeUiTest.assertCalendarShown() {
    assertTrue(dayCellParts().isNotEmpty(), "the calendar is shown: its day cells are there")
}
