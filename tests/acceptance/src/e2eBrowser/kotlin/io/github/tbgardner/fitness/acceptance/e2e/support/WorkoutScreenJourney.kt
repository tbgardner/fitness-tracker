package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.PlaywrightException
import com.microsoft.playwright.options.AriaRole
import java.util.regex.Pattern

/*
 * The steps of the workout screen that PLAN-010 adds or moves (ARCH-010 §3.2) for the browser e2e level, as extensions of [Visitor]:
 * a window of 400 px, a menu or a closed exercise opened first, going back, and the closing of a hint. Each does nothing where the
 * screen has no such thing, so the same step works on the screen of today and on the new one.
 */

/** The texts of the workout screen that PLAN-010 adds or moves (ARCH-010 §3.2). */
object WorkoutScreenText {
    const val MORE = "More"
    const val BACK = "Back"
    const val CANCEL = "Cancel"
    const val DISCARD_WORKOUT = "Discard workout"
    const val DISCARD_CHANGES = "Discard changes"
    const val DELETE_WORKOUT = "Delete workout"
    const val REMOVE_EXERCISE = "Remove exercise"

    /** The width of the window that stands for a phone: the phone layout of every screen (TST-010 e2e, CP-010/NFR-3). */
    const val PHONE_WIDTH = 400
    const val PHONE_HEIGHT = 800

    fun moreFor(exercise: String) = "More for $exercise"

    fun remove(exercise: String) = "Remove $exercise"

    /** The five hints, with the words of §3.2: each bubble is a button that says exactly its text. */
    val HINTS = listOf(
        "Drop set. Links this set to the one above, when you go on with less weight and no rest.",
        "Next field. From reps to weight, then on to the next set or exercise.",
        "Add set. Adds one more set to this exercise.",
        "Swipe to remove. Pull a set to the left and it\u2019s gone.",
        "Set done. Closes the keyboard and, with the rest timer on, starts your rest.",
    )
}

/** "<exercise> set <n> reps" and "<exercise> set <n> weight (kg)": the exercise a set's field belongs to. */
private val SET_FIELD_LABEL = Regex("^(.+) set \\d+ (reps|weight \\(kg\\))$")

/** Playwright turns a Pattern into a JavaScript regular expression, which has no \Q...\E: escape by hand. */
private fun String.escapedForScript(): String = replace(Regex("""[.*+?^${'$'}{}()|\[\]\\]""")) { "\\" + it.value }

private fun Visitor.button(name: Pattern): Locator = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(name))

private fun Visitor.button(name: String, exact: Boolean = true): Locator =
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(name).setExact(exact))

/** The window of a phone: 400 px wide, as TC-3.1.2's second row and the cases of the phone layout need. */
fun Visitor.usePhoneWindow() = setWindowSize(WorkoutScreenText.PHONE_WIDTH, WorkoutScreenText.PHONE_HEIGHT)

/** How long the next hint is waited for after one was closed: the page's accessibility tree follows the canvas a moment later. */
private const val NEXT_HINT_MS = 500.0
private const val NEXT_HINT_POLL_MS = 100.0

/** The words of the hint on the screen, or null when there is none. */
private fun Visitor.shownHint(): String? = WorkoutScreenText.HINTS.firstOrNull { button(it).count() > 0 }

/** Clicks the bubble that says [text]; false when it went by itself before the click, with the thing it points at (D-7). */
private fun Visitor.clickHint(text: String): Boolean = try {
    button(text).clickByMouse()
    true
} catch (e: PlaywrightException) {
    if (button(text).count() > 0) throw e
    false
}

/**
 * Closes the hint when one is shown, by a click on its bubble (ARCH-010 D-7: the whole bubble is a button; a tap on it goes nowhere
 * else), and waits until it is gone. The next hint can follow at once, when its moment is there already (D-7): it is closed the same
 * way, until none is left. A closed hint never comes back, so one that does fails the test. Tells whether there was one. It does not
 * wait for a first one to come: every step of [Visitor] that presses or types calls it first, so a hint that has appeared never stands
 * between the user and the control.
 */
fun Visitor.closeHint(): Boolean {
    val closed = mutableSetOf<String>()
    var hint = shownHint()
    while (hint != null) {
        val shown: String = hint
        check(shown !in closed) { "the hint was closed and is shown again: $shown" }
        if (clickHint(shown)) closed += shown
        waitUntil("the hint is closed: $shown") { button(shown).count() == 0 }
        var waited = 0.0
        hint = shownHint()
        while (hint == null && waited < NEXT_HINT_MS) {
            page.waitForTimeout(NEXT_HINT_POLL_MS)
            waited += NEXT_HINT_POLL_MS
            hint = shownHint()
        }
    }
    return closed.isNotEmpty()
}

/** Before a field is used: a hint is closed, and the exercise of a set's field is opened when it is closed. */
internal fun Visitor.prepareField(label: String) {
    closeHint()
    val exercise = SET_FIELD_LABEL.matchEntire(label)?.groupValues?.get(1) ?: return
    if (page.getByLabel(label, Page.GetByLabelOptions().setExact(true)).count() == 0) openExercise(exercise)
}

/**
 * The card of a closed exercise: a button named by the exercise and the summary of its sets, "2 sets · 10 × 82.5, 8 × 92.5",
 * "1 set · …" or "No sets yet" (§3.2).
 */
private fun Visitor.closedExercise(exercise: String): Locator =
    button(Pattern.compile("^" + exercise.escapedForScript() + "[,\\s]+(\\d+ sets? · |No sets yet).*$", Pattern.DOTALL))

/** Opens the exercise when it is closed (a click on its card); does nothing when it is open or the screen has no cards. */
fun Visitor.openExercise(exercise: String) {
    closeHint()
    if (closedExercise(exercise).count() == 0) return
    closedExercise(exercise).clickByMouse()
    waitUntil("the exercise $exercise is open") { closedExercise(exercise).count() == 0 }
}

/**
 * Clicks [entry] of a menu: the menu is opened first with the icon named [menu] when [entry] is not shown, as on the new screen; on
 * the screen of today the entry is a button and is clicked at once. Both are found by their whole name: "More" alone is the workout's
 * menu, "More for Back Squat" an exercise's, which comes first in the wide layout.
 */
fun Visitor.clickInMenu(entry: String, menu: String = WorkoutScreenText.MORE) {
    closeHint()
    if (button(entry).count() == 0) {
        button(menu).clickByMouse()
        closeHint()
    }
    button(entry).clickByMouse()
}

fun Visitor.discardWorkout() = clickInMenu(WorkoutScreenText.DISCARD_WORKOUT)

fun Visitor.discardChanges() = clickInMenu(WorkoutScreenText.DISCARD_CHANGES)

fun Visitor.deleteWorkout() = clickInMenu(WorkoutScreenText.DELETE_WORKOUT)

/** Removes the exercise: its button on the screen of today, else the entry "Remove exercise" in its menu, after it is opened. */
fun Visitor.removeExercise(exercise: String) {
    closeHint()
    if (button(WorkoutScreenText.remove(exercise)).count() > 0) {
        click(WorkoutScreenText.remove(exercise))
    } else {
        openExercise(exercise)
        clickInMenu(WorkoutScreenText.REMOVE_EXERCISE, WorkoutScreenText.moreFor(exercise))
    }
}

/**
 * Goes back: with "Cancel" where the screen of today has it, else with the icon "Back". "Back" is also the name of a muscle group on
 * today's exercise picker, so "Cancel" is looked for first; the new screens have no "Cancel" beside their bar's "Back".
 */
fun Visitor.goBack() {
    closeHint()
    click(if (button(WorkoutScreenText.CANCEL).count() > 0) WorkoutScreenText.CANCEL else WorkoutScreenText.BACK)
}
