package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import java.util.regex.Pattern

/*
 * How the browser e2e tests of PLAN-005 find things after the app or the tab is closed: the calendar, a day's sets and the drop
 * button. The words are those of ARCH-005 §3.2 (Screen texts); none is made up here.
 */
object DraftTexts {
    const val PREVIOUS_MONTH = "Previous month"
    const val NEXT_MONTH = "Next month"
    const val DROP_SET = "Drop set"

    /** The text of a set on the calendar: "<reps> × <weight>", for example "5 × 105". */
    fun set(reps: Int, weight: String) = "$reps × $weight"

    /** The text of a set with added weight 0: "<reps> reps", for example "8 reps" ("1 rep"). */
    fun setWithoutWeight(reps: Int) = if (reps == 1) "1 rep" else "$reps reps"

    /** The accessibility label of the drop button of set [n] (from set 2 on). */
    fun dropButton(exercise: String, n: Int) = "$exercise set $n is a drop of set ${n - 1}"
}

/** The calendar is shown: the month header's two buttons, labelled "Previous month" and "Next month". */
fun Visitor.seeCalendarMonth() {
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(DraftTexts.PREVIOUS_MONTH)).first().waitFor()
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(DraftTexts.NEXT_MONTH)).first().waitFor()
}

/** The selected day's workout: the group "Workout <HH:mm>" (any time), which holds the time, the exercise names and the sets. */
fun Visitor.workoutOfSelectedDay(): Locator = page.getByLabel(Pattern.compile("^Workout \\d{2}:\\d{2}$")).first()

/** Selects [isoDate] on the calendar (its cell, with whatever part follows the date) and waits for its workout to show. */
fun Visitor.selectDay(isoDate: String) {
    dayCellOf(isoDate).first().clickByMouse()
    workoutOfSelectedDay().waitFor()
}

/** The text of a set (for example "5 × 105") is shown inside the selected day's workout. Waits for it. */
fun Visitor.seeSetOfSelectedDay(text: String) {
    workoutOfSelectedDay().getByText(text, Locator.GetByTextOptions().setExact(true)).first().waitFor()
}

/** Selects [isoDate] and waits for each set text in [sets] in its workout. */
fun Visitor.seeSetsOfDay(isoDate: String, vararg sets: String) {
    selectDay(isoDate)
    sets.forEach(::seeSetOfSelectedDay)
}

/** The group "Drop set" is shown around a set and its drops, on the selected day. */
fun Visitor.seeDropSetOfSelectedDay() {
    workoutOfSelectedDay().getByLabel(DraftTexts.DROP_SET, Locator.GetByLabelOptions().setExact(true)).first().waitFor()
}

/** The drop button of set [n] of [exercise] on the log-workout screen (accessibility label, from set 2 on). */
fun Visitor.dropButton(exercise: String, n: Int): Locator =
    page.getByLabel(Pattern.compile("^${DraftTexts.dropButton(exercise, n)}, (on|off)$")).first()

/** The button's label ends with its state: Compose passes no `aria-pressed` or `aria-checked` on to the page. */
private fun Locator.isOn(): Boolean = getAttribute("aria-label").orEmpty().endsWith(", on")

/** Presses the drop button of set [n] and waits for it to say that it is on. */
fun Visitor.pressDrop(exercise: String, n: Int) {
    val button = dropButton(exercise, n)
    button.clickByMouse()
    page.waitForCondition { button.isOn() }
}

/** The drop button of set [n] is on (waits for it). */
fun Visitor.seeDropOn(exercise: String, n: Int) {
    val button = dropButton(exercise, n)
    button.waitFor()
    page.waitForCondition { button.isOn() }
}
