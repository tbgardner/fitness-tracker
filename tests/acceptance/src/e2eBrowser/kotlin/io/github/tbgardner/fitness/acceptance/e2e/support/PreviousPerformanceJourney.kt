package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import java.util.function.BooleanSupplier
import java.util.regex.Pattern

/*
 * FLC-042: on the web, the previous performance of an exercise arrives after the exercise's entry is drawn, and what is drawn
 * below it can move when it does (the rows of earlier sets). A click on "Add set to ..." at the old place is lost. The helper
 * here waits for the answer, so the click is made on a button that has stopped moving. It is a wait for a shown result, not a sleep.
 */

private const val ANSWER_MS = 15_000.0
private const val ANSWER_POLL_MS = 100.0

private val MONTHS = "January|February|March|April|May|June|July|August|September|October|November|December"

/** "<day> <month>", the date of the earlier workout that a previous-performance column shows (DES-001 §3.2). */
private val EARLIER_DATE = Pattern.compile("^\\d{1,2} ($MONTHS)$")

/**
 * Waits until the previous performance of every exercise on the screen is shown: each entry (it has an "Add set to ..." button)
 * shows the first-time line or the date of an earlier workout. The sets of an earlier workout come with its date.
 */
fun Visitor.waitForPreviousPerformances() {
    val entries = page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(Pattern.compile("^Add set to ")))
    entries.first().waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.ATTACHED))
    val firstTime = page.getByText(Messages["workout_first_time"], Page.GetByTextOptions().setExact(true))
    val earlier = page.getByText(EARLIER_DATE)
    waitUntil("the previous performance of every exercise on the screen is shown") {
        firstTime.count() + earlier.count() >= entries.count()
    }
}

/** "Add set to <exercise>", pressed once the previous performance of every exercise on the screen is shown (FLC-042). */
fun Visitor.addSet(exercise: String) {
    waitForPreviousPerformances()
    click(WorkoutTexts.addSet(exercise))
}

/**
 * Makes the row of set [n] of [exercise] ready for typing. The first one is added with "Add set to <exercise>". A later one appears by
 * itself when the weight field of the complete set before it is left (CP-005/US-2.AC-1), here with the Tab key: pressing "Add set"
 * instead leaves the field too, so rows are added and scrolled while the next field is being clicked.
 */
fun Visitor.nextSet(exercise: String, n: Int) {
    if (n == 1) return addSet(exercise)
    page.keyboard().press("Tab")
    val reps = page.getByLabel(WorkoutTexts.reps(exercise, n), Page.GetByLabelOptions().setExact(true))
    waitUntil("set $n of $exercise appears after set ${n - 1} was left") { reps.count() > 0 }
}

/** Polls [condition] until it holds; fails after [ANSWER_MS]. */
internal fun Visitor.waitUntil(what: String, condition: BooleanSupplier) {
    var waited = 0.0
    while (!condition.asBoolean) {
        check(waited < ANSWER_MS) { "gave up waiting until $what" }
        page.waitForTimeout(ANSWER_POLL_MS)
        waited += ANSWER_POLL_MS
    }
}
