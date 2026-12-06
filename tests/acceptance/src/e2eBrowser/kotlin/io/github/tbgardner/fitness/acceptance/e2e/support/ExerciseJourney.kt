package io.github.tbgardner.fitness.acceptance.e2e.support

import com.microsoft.playwright.Page

/*
 * How the browser e2e tests find things on the workout and exercise screens. SPEC-001 names what the screens show (US-5, US-6,
 * US-7) but not their buttons, fields or labels; everything below that the Spec does not give is a PROPOSAL (PLAN-001/TASK-21
 * Q-TASK-21-1), in this one object, the same words as the ui level's ExerciseTexts and the other e2e platforms.
 */
object ExerciseTexts {
    const val NEW_WORKOUT = "New workout"
    const val ADD_EXERCISE = "Add exercise"
    const val CREATE_EXERCISE = "Create exercise"
    const val NAME_FIELD = "Name"
    const val MAIN_GROUP_FIELD = "Main muscle group"
    const val SECONDARY_GROUP_FIELD = "Secondary muscle group"
    const val SAVE = "Save"
    const val ADD_SET = "Add set"

    fun previousOfSet(number: Int) = "Previous performance set $number"

    fun group(name: String) = name.replaceFirstChar { it.uppercase() }
}

/** From the signed-in screen to the exercise picker: starts a new workout and chooses to add an exercise. */
fun Visitor.openExercisePicker() {
    click(ExerciseTexts.NEW_WORKOUT)
    click(ExerciseTexts.ADD_EXERCISE)
}

/** Picks [group] (a group's name such as "shoulders") in the form's selector with the label [selector]. */
fun Visitor.chooseGroup(selector: String, group: String) {
    field(selector).click()
    page.getByText(ExerciseTexts.group(group), Page.GetByTextOptions().setExact(true)).last().click()
}

/** The create-exercise form from the picker, filled and saved (SPEC-001/US-7.AC-1). */
fun Visitor.createExercise(name: String, main: String, secondary: String?) {
    click(ExerciseTexts.CREATE_EXERCISE)
    fill(ExerciseTexts.NAME_FIELD, name)
    chooseGroup(ExerciseTexts.MAIN_GROUP_FIELD, main)
    if (secondary != null) chooseGroup(ExerciseTexts.SECONDARY_GROUP_FIELD, secondary)
    click(ExerciseTexts.SAVE)
}
