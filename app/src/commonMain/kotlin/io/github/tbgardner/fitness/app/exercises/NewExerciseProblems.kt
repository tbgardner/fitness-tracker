package io.github.tbgardner.fitness.app.exercises

import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.exercise_error_duplicate_name
import io.github.tbgardner.fitness.app.resources.exercise_error_main_group_missing
import io.github.tbgardner.fitness.app.resources.exercise_error_name_missing
import io.github.tbgardner.fitness.app.resources.exercise_error_secondary_same_as_main
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.validation.ViolationType
import io.github.tbgardner.fitness.shared.validation.validateNewExercise
import org.jetbrains.compose.resources.StringResource

/**
 * The messages that block the create-exercise form, none when it may be sent: the shared module's checks (SPEC-001/BR-6,
 * US-7.AC-3, AC-4, AC-6, AC-9) and a main muscle group, which the contract requires. [existingNames] are the names the
 * picker lists; the API checks again.
 */
internal fun newExerciseProblems(
    name: String,
    main: MuscleGroup?,
    secondary: MuscleGroup?,
    existingNames: List<String>,
): List<StringResource> {
    // Without a main group only the name can be checked: no secondary group is passed, so any main group serves.
    val violations = validateNewExercise(name, main ?: MuscleGroup.CHEST, secondary.takeIf { main != null }, existingNames)
    val problems =
        violations.map {
            when (it.type) {
                ViolationType.NAME_MISSING -> Res.string.exercise_error_name_missing
                ViolationType.SECONDARY_SAME_AS_MAIN -> Res.string.exercise_error_secondary_same_as_main
                ViolationType.DUPLICATE_NAME -> Res.string.exercise_error_duplicate_name
                else -> Res.string.auth_error_unexpected
            }
        }
    return if (main == null) problems + Res.string.exercise_error_main_group_missing else problems
}
