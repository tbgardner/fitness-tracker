package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Locator
import com.microsoft.playwright.Page
import com.microsoft.playwright.options.AriaRole
import com.microsoft.playwright.options.WaitForSelectorState
import io.github.tbgardner.fitness.acceptance.e2e.WorkoutTexts
import kotlin.test.assertTrue

/*
 * How the browser e2e tests find things on the exercise screens. The words DES-001 §3.2 gives are WorkoutTexts (LogWorkoutE2eTest.kt).
 * What §3.2 does not give is a PROPOSAL (PLAN-001/TASK-21 Q-TASK-21-1), in this one object. The ui level (ExerciseScreens.kt) and the
 * Android and iOS tests (ExerciseE2eTest.kt) have their own copies of the same words; one answer is applied to all four.
 */
object ExerciseTexts {
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME_FIELD = "Name"
    const val MAIN_GROUP_FIELD = "Main muscle group"
    const val SECONDARY_GROUP_FIELD = "Secondary muscle group"
    const val SAVE = "Save"

    const val DATE_TIME = "Date and time" // DES-001 §3.2

    /** The workout's "Date and time" field takes "yyyy-MM-dd HH:mm" (Q-TASK-21-1 proposal). */
    const val DATE_FORMAT_EXAMPLE = "2026-03-10 18:00"

    fun previousOfSet(number: Int) = "Previous performance set $number"

    fun group(name: String) = name.replaceFirstChar { it.uppercase() }
}

/** From the signed-in screen to the exercise picker: "Log workout", then "Add exercise" (DES-001 §3.2). */
fun Visitor.openExercisePicker() {
    startNewWorkout()
    click(WorkoutTexts.ADD_EXERCISE)
}

/** Picks [group] (a group's name such as "shoulders") in the form's selector with the label [selector]. */
fun Visitor.chooseGroup(selector: String, group: String) {
    val options = page.getByText(ExerciseTexts.group(group), Page.GetByTextOptions().setExact(true))
    // Every list shows every group, so another group's name tells when this list has closed again.
    val other = page.getByText(ExerciseTexts.group(if (group == "core") "legs" else "core"), Page.GetByTextOptions().setExact(true))
    val otherBefore = other.count()
    // The group's name can be on the screen already, such as in the other selector: the open list adds one more.
    val before = options.count()
    field(selector).clickByMouse()
    waitUntil("the list of \"$selector\" shows $group") { options.count() > before }
    options.last().clickByMouse()
    // A list that is still closing would be counted as "on the screen already" by the next choice.
    waitUntil("the list of \"$selector\" has closed") { other.count() <= otherBefore }
}

/** The create-exercise form from the picker, filled and saved (SPEC-001/US-7.AC-1). */
fun Visitor.createExercise(name: String, main: String, secondary: String?) {
    click(ExerciseTexts.CREATE_EXERCISE)
    fill(ExerciseTexts.NAME_FIELD, name)
    chooseGroup(ExerciseTexts.MAIN_GROUP_FIELD, main)
    if (secondary != null) chooseGroup(ExerciseTexts.SECONDARY_GROUP_FIELD, secondary)
    click(ExerciseTexts.SAVE)
}

/** The picker is shown again: its search field is there and the create form's Name field is gone. */
fun Visitor.seePickerAfterSave() {
    // The form stays open while the save request runs (it shows the errors), so wait for it to close
    page.getByLabel(ExerciseTexts.NAME_FIELD, Page.GetByLabelOptions().setExact(true)).first()
        .waitFor(Locator.WaitForOptions().setState(WaitForSelectorState.HIDDEN))
    field(WorkoutTexts.SEARCH_EXERCISES).waitFor()
}

/**
 * Searches the picker for [name] and waits for its list row, the button named [name]. Not page text: the search field holds
 * the typed name, and its element matches by text.
 */
fun Visitor.seeRowInPicker(name: String) {
    fill(WorkoutTexts.SEARCH_EXERCISES, name)
    page.getByRole(AriaRole.BUTTON, Page.GetByRoleOptions().setName(name).setExact(true)).first().waitFor()
}

/** The text of the previous-performance cell of set [number], once it shows something or after a short wait for an empty one. */
fun Visitor.previousCell(number: Int): String {
    val cell = page.getByLabel(ExerciseTexts.previousOfSet(number), Page.GetByLabelOptions().setExact(true)).first()
    cell.waitFor()
    return cell.textContent().orEmpty().also { assertTrue(it.isNotBlank(), "the previous-performance cell of set $number shows its sets") }
}
