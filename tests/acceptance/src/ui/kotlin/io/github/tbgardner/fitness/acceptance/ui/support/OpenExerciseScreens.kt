@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.shared.draft.DraftKind
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.UserDrafts
import io.github.tbgardner.fitness.shared.draft.WorkoutDraft
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime

/*
 * How the ui cases of "Only the current exercise is open" (CP-010/US-8; TST-010 TC-8.x.x) find things. Every word is one of
 * ARCH-010 §3.2: a closed exercise is one card, a button with the exercise's name and "<n> sets · <reps> × <kg>, ..." and the state
 * "Collapsed"; an open exercise has the fields of its sets and the plus "Add set to <exercise name>". Nothing here reads a word
 * that only the new screen has without saying what it expects: a screen of today has no closed card, so the helpers fail there
 * with a message about the missing behaviour.
 */

/** The card of a closed [exercise]: a button with its name and the state "Collapsed". */
fun closedCardMatcher(exercise: String): SemanticsMatcher = named(exercise) and hasClickAction() and !hasSetTextAction() and
    SemanticsMatcher("is collapsed") { it.config.getOrNull(SemanticsProperties.StateDescription) == WorkoutControlTexts.COLLAPSED }

private fun SemanticsNode.words(): List<String> = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
    config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

/** The plus "Add set to <exercise name>" of an open [exercise]. */
fun openExercisePlus(exercise: String): SemanticsMatcher = named(WorkoutTexts.addSet(exercise)) and hasClickAction()

/** What a screen reader reads at the card of the closed [exercise], or null when the exercise is not shown closed. */
fun ComposeUiTest.closedCardWords(exercise: String): List<String>? {
    if (!reachable(closedCardMatcher(exercise))) return null
    return onAllNodes(closedCardMatcher(exercise)).fetchSemanticsNodes().first().words()
}

/** Whether a field of a set of [exercise] is in the accessibility tree: the sets of a closed exercise are not. */
fun ComposeUiTest.hasAnySetField(exercise: String): Boolean = onAllNodes(
    hasSetTextAction() and (hasText("$exercise set ", substring = true) or hasContentDescription("$exercise set ", substring = true)),
).fetchSemanticsNodes().isNotEmpty()

/**
 * [exercise] is closed: its card says "Collapsed" and, when [says] is given, that line (the card's words hold it); none of its sets
 * is on the screen.
 */
fun ComposeUiTest.assertExerciseClosed(exercise: String, says: String? = null) {
    val words = closedCardWords(exercise)
    assertNotNull(words, "$exercise is closed: it is a card with the state \"${WorkoutControlTexts.COLLAPSED}\"")
    if (says != null) {
        assertTrue(words.any { it.contains(says) }, "the closed card of $exercise says \"$says\"; it reads $words")
    }
    assertTrue(!hasAnySetField(exercise), "$exercise is closed: none of its sets is on the screen")
}

/** [exercise] is open: it is no closed card, and its plus "Add set to <exercise name>" is on the screen. */
fun ComposeUiTest.assertExerciseOpen(exercise: String) {
    assertTrue(onAllNodes(closedCardMatcher(exercise)).fetchSemanticsNodes().isEmpty(), "$exercise is open: it is not a closed card")
    val plus = openExercisePlus(exercise)
    assertTrue(reachable(plus), "$exercise is open: the plus \"${WorkoutTexts.addSet(exercise)}\" is on the screen")
}

/** The user taps the card of the closed [exercise]. */
fun ComposeUiTest.tapClosedExercise(exercise: String) {
    assertTrue(reachable(closedCardMatcher(exercise)), "$exercise is shown as a closed card")
    onAllNodes(closedCardMatcher(exercise))[0].performClick()
    waitForIdle()
}

/** Whether the name [exercise] is drawn fully inside the window (the test's window, else the root). */
fun ComposeUiTest.isNameInSight(exercise: String): Boolean {
    val window = windowSize()
    val nodes = onAllNodes(hasText(exercise) or hasContentDescription(exercise), useUnmergedTree = true)
    return (0 until nodes.fetchSemanticsNodes().size).any { i ->
        val box = nodes[i].getBoundsInRoot()
        box.right > box.left && box.bottom > box.top && box.top >= window.top - 0.5.dp && box.bottom <= window.bottom + 0.5.dp
    }
}

/**
 * Adds the exercise [name] as [addExercise] does, with the button pressed by its click action: in a window as low as a phone's, the
 * button of the screen of today lies half under the last "Add set" plus and a touch at its place chooses the plus instead.
 */
fun ComposeUiTest.addExerciseByAction(name: String) {
    val button = named(WorkoutTexts.ADD_EXERCISE) and hasClickAction()
    waitUntil("the \"${WorkoutTexts.ADD_EXERCISE}\" button is shown", 5_000) { onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
    onAllNodes(button)[0].performSemanticsAction(SemanticsActions.OnClick) { it() }
    waitForIdle()
    val search = hasSetTextAction() and named(WorkoutTexts.SEARCH_EXERCISES)
    if (onAllNodes(search).fetchSemanticsNodes().isNotEmpty()) {
        onNode(search).performTextClearance()
        onNode(search).performTextInput(name)
        waitForIdle()
        onNode(hasText(name) and hasClickAction() and !hasSetTextAction()).performClick()
        waitForIdle()
    }
}

/**
 * Adds [lift] to the workout and gives it [sets] sets (an added exercise may already hold its first set; "Add set" only makes the
 * missing ones), each filled with [reps] × [weight].
 */
fun ComposeUiTest.addExerciseWithSets(lift: Lift, sets: Int, reps: String?, weight: String?) {
    addExerciseByAction(lift.name)
    if (!hasSet(lift, 1)) addSet(lift.name)
    while (setCountOf(lift.name) < sets) addSet(lift.name)
    (1..sets).forEach { fill(lift, it, reps, weight) }
}

/**
 * A store of drafts that starts with the document an earlier build of the app wrote for [userId] (ARCH-005 §3.1: one JSON document
 * per user, `format` 1). It is read with the public model of the shared module, as the app reads it; writes after that are kept in
 * memory, as the in-memory store of the other cases does.
 */
class EarlierBuildDraftStore(private val userId: String, document: String) : DraftStore {
    private var current: UserDrafts = Json { ignoreUnknownKeys = true }.let { json ->
        val document = json.parseToJsonElement(document).jsonObject
        assertEquals(1, document["format"]?.jsonPrimitive?.int, "the document is of format 1")
        val drafts = document.getValue("drafts").jsonArray.map { json.decodeFromJsonElement(WorkoutDraft.serializer(), it) }
        UserDrafts(new = drafts.firstOrNull { d -> d.kind == DraftKind.NEW }, edit = drafts.firstOrNull { d -> d.kind == DraftKind.EDIT })
    }

    override suspend fun read(userId: String): UserDrafts = if (userId == this.userId) current else UserDrafts()

    override suspend fun write(userId: String, draft: WorkoutDraft) {
        if (userId != this.userId) return
        current = if (draft.kind == DraftKind.NEW) current.copy(new = draft) else current.copy(edit = draft)
    }

    override suspend fun remove(userId: String, kind: DraftKind) {
        if (userId != this.userId) return
        current = if (kind == DraftKind.NEW) current.copy(new = null) else current.copy(edit = null)
    }

    override suspend fun clear(userId: String) {
        if (userId == this.userId) current = UserDrafts()
    }
}
