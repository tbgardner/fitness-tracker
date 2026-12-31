@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "Save, discard and delete from the top bar" and of the alert of a failed save (CP-010/US-3; TST-010 TC-3.x.x)
 * find things. Every word is one of ARCH-010 §3.2 or of the earlier Architectures that §3.2 keeps: the icon "Save workout", the icon
 * "More" and its entries "Discard workout", "Discard changes" and "Delete workout", the alert's button "OK" and "Delete workout
 * instead", and today's messages ("Add at least one exercise.", "Workouts can't be dated in the future", "Add at least one set to
 * <exercise>.", "Reps must be a whole number from 1 to 100."). The alert is told from a line of the screen by its button "OK": a
 * message of the screen has none. Where a thing is drawn is measured on the drawn screen, as in RoomForSetsScreens.
 */
object TopBarTexts {
    const val SAVE_WORKOUT = WorkoutTexts.SAVE_WORKOUT
    const val OK = "OK"
    const val NO_EXERCISES = "Add at least one exercise." // CP-010/US-3.AC-4, ARCH-010 §3.2
    const val FUTURE_DATE = HistoryTexts.FUTURE_DATE
    const val REPS_MESSAGE = "Reps must be a whole number from 1 to 100." // the message at a wrong reps field, as today
    const val DELETE_INSTEAD = HistoryTexts.DELETE_INSTEAD
    const val TOMORROW = "2026-12-26 18:05" // today is 2026-12-25 18:05 (FixedTime.DRAFT_NOW)
}

// ---- The check mark of the top bar -----------------------------------------------------------------------------------------

private fun saveControl() = named(TopBarTexts.SAVE_WORKOUT) and hasClickAction()

/** How many buttons on the screen are named "Save workout": the check mark of the top bar must be the only one. */
fun ComposeUiTest.saveButtonCount(): Int = onAllNodes(saveControl()).fetchSemanticsNodes().size

/**
 * The check mark "Save workout" is the only save button and is visible at the right of the top bar: it lies inside the bar that holds
 * "Back", in the right half of the window, and inside the window.
 */
fun ComposeUiTest.assertSaveIconInTopBar(where: String) {
    assertEquals(1, saveButtonCount(), "$where: \"${TopBarTexts.SAVE_WORKOUT}\" is the only save button")
    val bar = requireTopBar()
    val window = windowSize()
    val icon = onNode(saveControl()).getBoundsInRoot()
    assertTrue(
        icon.top >= bar.top - 0.5.dp && icon.bottom <= bar.bottom + 0.5.dp,
        "$where: the check mark at $icon is in the top bar at $bar",
    )
    assertTrue(icon.left >= window.left + window.width / 2, "$where: the check mark at $icon is at the right of the top bar")
    assertTrue(icon.right <= window.right + 0.5.dp && icon.top >= window.top, "$where: the check mark at $icon is visible")
}

/** The user chooses the check mark once and the screen settles. */
fun ComposeUiTest.pressSaveIcon() {
    assertTrue(saveButtonCount() > 0, "the check mark \"${TopBarTexts.SAVE_WORKOUT}\" is on the screen")
    onNode(saveControl()).performClick()
    waitForIdle()
}

// ---- The menu of the top bar -----------------------------------------------------------------------------------------------

private val MENU_ENTRIES = listOf(UnfinishedTexts.DISCARD_WORKOUT, UnsavedTexts.DISCARD_CHANGES, HistoryTexts.DELETE_WORKOUT)

/** Opens the menu of the top bar; fails when the screen has no icon "More". */
fun ComposeUiTest.openTopBarMenu() {
    assertTrue(openWorkoutMenu(), "the top bar has the menu \"${WorkoutControlTexts.MORE}\"")
}

/** Chooses [entry] in the menu of the top bar, which is opened first; fails when the screen has no such menu. */
fun ComposeUiTest.chooseInTopBarMenu(entry: String) {
    openTopBarMenu()
    pressMenuEntry(entry)
}

/** Of the three entries of the menu of the top bar, those that the open menu offers. */
fun ComposeUiTest.menuEntriesOffered(): List<String> = MENU_ENTRIES.filter { hasControl(it) }

/**
 * The entry [entry] of the open menu has words and an icon: its text is drawn, and its pixels differ from the entry's own
 * background in the space before or after the text, where the icon is drawn.
 */
fun ComposeUiTest.assertEntryHasIconAndWords(entry: String) {
    val entryNode = onAllNodes(named(entry) and hasClickAction()).onLast()
    val entryBox = entryNode.getBoundsInRoot()
    val words = onAllNodes(hasText(entry), useUnmergedTree = true).onLast().getBoundsInRoot()
    assertTrue(words.right > words.left, "the entry \"$entry\" has words")
    val image = entryNode.captureToImage()
    val pixels = image.toPixelMap()
    val perDp = image.width / (entryBox.right - entryBox.left).value
    val middle = image.height / 2
    val reference = pixels[1, middle]

    fun differs(x: Int): Boolean = (0 until image.height).any { y ->
        val c = pixels[x.coerceIn(0, image.width - 1), y]
        abs(c.red - reference.red) + abs(c.green - reference.green) + abs(c.blue - reference.blue) > 0.15f
    }
    val textLeft = ((words.left - entryBox.left).value * perDp).toInt()
    val textRight = ((words.right - entryBox.left).value * perDp).toInt()
    val before = (2 until (textLeft - 2)).any { differs(it) }
    val after = ((textRight + 2) until (image.width - 2)).any { differs(it) }
    assertTrue(before || after, "the entry \"$entry\" has an icon next to its words")
}

// ---- The alert -------------------------------------------------------------------------------------------------------------

/** Waits until the alert is shown with [message]: the message stands with a button "OK" (a line of the screen has none). */
fun ComposeUiTest.waitForAlert(message: String) {
    waitUntil("the alert says \"$message\"", 5_000) { shown(message) && hasControl(TopBarTexts.OK) }
}

/** The alert says [message] and has its button "OK". */
fun ComposeUiTest.assertAlertSays(message: String) {
    waitForAlert(message)
    assertTrue(hasControl(TopBarTexts.OK), "the alert has the button \"${TopBarTexts.OK}\"")
}

/** The user chooses "OK" in the alert. */
fun ComposeUiTest.pressAlertOk() {
    waitUntil("the alert's \"${TopBarTexts.OK}\" is shown", 5_000) { hasControl(TopBarTexts.OK) }
    onAllNodes(named(TopBarTexts.OK) and hasClickAction()).onLast().performClick()
    waitForIdle()
    scanAccessibility()
}

/** The alert is gone: neither [message] nor its button "OK" is on the screen. */
fun ComposeUiTest.assertAlertGone(message: String) {
    assertTrue(!shown(message), "the alert is gone: \"$message\" is not shown")
    assertTrue(!hasControl(TopBarTexts.OK), "the alert is gone: its button \"${TopBarTexts.OK}\" is not shown")
}

// ---- A workout of six exercises --------------------------------------------------------------------------------------------

/** The six exercises of the cases, in the order they are added. */
val SIX_LIFTS: List<Lift> = listOf(
    Lift.BACK_SQUAT,
    Lift(FakeExercises.BENCH_PRESS),
    Lift(FakeExercises.BARBELL_ROW),
    Lift.BELT_SQUAT,
    Lift(FakeExercises.numbered(1)),
    Lift(FakeExercises.numbered(2)),
)

/** Adds [lift] to the workout shown, with its first set. */
fun ComposeUiTest.addLift(lift: Lift) {
    addExercise(lift.name)
    if (!hasSet(lift, 1)) addSet(lift.name)
}

/**
 * From Calendar: a new workout of the [SIX_LIFTS], each with one set of [reps] × 100, the first one's reps being [firstReps]. The
 * last exercise is the one that is open and shown.
 */
fun ComposeUiTest.enterSixExercises(firstReps: String = "5", reps: String = "5") {
    startNewWorkout()
    SIX_LIFTS.forEach { addLift(it) }
    SIX_LIFTS.forEachIndexed { index, lift ->
        // an exercise that is shown closed is opened first, as a user does, so that its fields are there
        openExerciseIfClosed(lift.name)
        fill(lift, 1, if (index == 0) firstReps else reps, "100")
    }
    // the last exercise is the one open and in view
    openExerciseIfClosed(SIX_LIFTS.last().name)
}

/** The workout the app sent: each exercise's id with its sets, in order. */
fun WorkoutInputDto.exercisesWithSets(): List<Pair<String, List<Pair<Int, Double>>>> =
    exercises.map { it.exerciseId to it.sets.map { set -> set.reps to set.weightKg } }

/** What the six exercises of [enterSixExercises] are saved as, with [reps] × 100 in each. */
fun sixExercisesSaved(reps: Int = 5): List<Pair<String, List<Pair<Int, Double>>>> =
    SIX_LIFTS.map { lift -> FakeExercises.all.first { it.name == lift.name }.id to listOf(reps to 100.0) }
