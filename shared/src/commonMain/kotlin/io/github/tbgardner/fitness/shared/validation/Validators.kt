@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.validation

import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlin.math.abs
import kotlin.math.round
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Validators of DES-001 §7 (D-1): the business rules SPEC-001/BR-4, BR-6, BR-7, BR-8, BR-10 and BR-11, written once and used
// by the clients (instant feedback) and the backend (authoritative, 422/409). Each returns the violations it finds, in input
// order, with the contract's error codes; an empty list means the input is valid.

/** SPEC-001/BR-4: lowest allowed reps. */
const val MIN_REPS = 1

/** SPEC-001/BR-4: highest allowed reps. */
const val MAX_REPS = 100

/** SPEC-001/BR-4: highest allowed weight in kg (the lowest must be greater than 0). */
const val MAX_WEIGHT_KG = 1000.0

/** SPEC-001/BR-11: most workout exercises in a workout. */
const val MAX_EXERCISES_PER_WORKOUT = 40

/** SPEC-001/BR-11: most sets in a workout exercise. */
const val MAX_SETS_PER_EXERCISE = 50

/** DES-001 D-8: the backend's future-date check allows this much clock difference between device and server. */
val SERVER_CLOCK_TOLERANCE: Duration = 5.minutes

private const val HUNDREDTHS_PER_KG = 100.0

// A weight read into a Double is not exact (62.55 is 62.549999…). A weight has at most 2 decimals when its value in
// hundredths of a kg is a whole number up to this rounding error. Far above the error of a Double up to 1000 kg
// (about 1e-11 hundredths), far below the smallest step a user can type with 2 decimals (1 hundredth).
private const val HUNDREDTHS_TOLERANCE = 1e-6

private const val PERFORMED_AT_FIELD = "$.performedAt"
private const val EXERCISES_FIELD = "$.exercises"
private const val SECONDARY_MUSCLE_GROUP_FIELD = "$.secondaryMuscleGroup"
private const val NAME_FIELD = "$.name"

/** SPEC-001/BR-4: reps is a whole number from 1 to 100. */
fun isValidReps(reps: Int): Boolean = reps >= MIN_REPS && reps <= MAX_REPS

/**
 * SPEC-001/BR-4 for a value as entered, which may have decimals: reps is a whole number from 1 to 100.
 *
 * This is the only check that sees a value such as 7.5: [WorkoutSet.reps] and the API's `SetDto.reps` are `Int`, so
 * [validateSet] and [validateWorkout] cannot. Clients must check the entered value with this function before they build
 * a [WorkoutSet]. At the backend, a reps value that is not an integer fails deserialisation and the schema check (422)
 * before these validators run.
 */
fun isValidReps(reps: Double): Boolean = reps % 1.0 == 0.0 && reps >= MIN_REPS && reps <= MAX_REPS

/**
 * SPEC-001/BR-4: weight is a number greater than 0 and at most 1000 kg, with up to 2 decimals.
 *
 * With at most 2 decimals, "greater than 0" means at least 0.01 kg: the weight must be a whole number of hundredths of a
 * kg, and that number must be at least 1. So a weight between 0 and 0.01 (e.g. 0.000000001 or 0.005) is rejected.
 * NaN and infinities are rejected; 1000 is allowed and anything above it is not.
 *
 * The decimals are checked on a Double, up to a rounding error of 1e-6 hundredths of a kg, so a value with many more
 * decimals that is that close to a whole number of hundredths, at least 1 (e.g. 62.5500000001), passes. A user can't
 * type such a value with 2 decimals; a check of the exact decimal text would need the raw input, before it is read into
 * a Double.
 */
fun isValidWeight(weightKg: Double): Boolean = isValidWeight(weightKg, bodyweight = false)

/**
 * CP-005/BR-2 with ARCH-005 D-3: [isValidWeight] for an exercise of a given kind. For a [bodyweight] exercise the weight is the
 * added weight, which may be 0; every other rule is the same. A caller that doesn't know the kind passes false.
 */
fun isValidWeight(weightKg: Double, bodyweight: Boolean): Boolean =
    (bodyweight && weightKg == 0.0) || (weightKg > 0.0 && weightKg <= MAX_WEIGHT_KG && isWholeNumberOfHundredths(weightKg))

/** True when [weightKg] is a whole number of hundredths of a kg, at least 1, up to [HUNDREDTHS_TOLERANCE]. */
private fun isWholeNumberOfHundredths(weightKg: Double): Boolean {
    val hundredths = weightKg * HUNDREDTHS_PER_KG
    val nearest = round(hundredths)
    return nearest >= 1.0 && abs(hundredths - nearest) < HUNDREDTHS_TOLERANCE
}

/**
 * SPEC-001/BR-4 for one set. [field] is the JSON path of the set, e.g. `$.exercises[0].sets[1]`; the violations name
 * its `reps` and `weightKg`.
 *
 * [WorkoutSet.reps] is an `Int`, so a reps value entered with decimals never reaches this function: clients must reject
 * it with [isValidReps] (Double) before they build the [WorkoutSet].
 */
fun validateSet(set: WorkoutSet, field: String, bodyweight: Boolean = false): List<Violation> {
    val violations = mutableListOf<Violation>()
    if (!isValidReps(set.reps)) violations += Violation(ViolationType.REPS_INVALID, "$field.reps")
    if (!isValidWeight(set.weightKg, bodyweight)) violations += Violation(ViolationType.WEIGHT_INVALID, "$field.weightKg")
    return violations
}

/** CP-005/BR-3: a set as typed with no reps and no weight (for a bodyweight exercise: no reps and no added weight). */
fun isEmptySet(set: DraftSet): Boolean = set.reps.isBlank() && set.weight.isBlank()

/**
 * CP-005/BR-3, BR-5 with ARCH-005 D-2: the sets to save from the sets as typed. Empty sets are left out, the other sets keep
 * their order (their number is their place in the result, 1…n), and the first set's drop mark is taken off: a drop belongs to
 * the set before it, and the first set has none. Every other mark stays. Also the rule after a set is removed.
 */
fun setsToSave(sets: List<DraftSet>): List<DraftSet> =
    sets.filterNot(::isEmptySet).mapIndexed { index, set -> if (index == 0 && set.drop) set.copy(drop = false) else set }

/** The first set's drop mark taken off, as [setsToSave] does for a list of saved sets (after a set is removed, ARCH-005 D-2). */
fun withFirstDropOff(sets: List<WorkoutSet>): List<WorkoutSet> =
    sets.mapIndexed { index, set -> if (index == 0 && set.drop) set.copy(drop = false) else set }

/**
 * SPEC-001/BR-10 with DES-001 D-8: a workout may be dated any moment up to [now], compared as UTC instants.
 * The clients use no [clockTolerance]; the backend passes [SERVER_CLOCK_TOLERANCE]. A negative tolerance is rejected.
 */
fun validatePerformedAt(performedAt: PerformedAt, now: Instant, clockTolerance: Duration): Violation? {
    require(!clockTolerance.isNegative()) { "clockTolerance must not be negative: $clockTolerance" }
    return if (performedAt.instant > now + clockTolerance) Violation(ViolationType.FUTURE_DATE, PERFORMED_AT_FIELD) else null
}

/** SPEC-001/BR-11, US-4.AC-10: the violation that stops adding one more exercise to a workout that has [exerciseCount]. */
fun addExerciseViolation(exerciseCount: Int): Violation? =
    if (exerciseCount >= MAX_EXERCISES_PER_WORKOUT) Violation(ViolationType.TOO_MANY_EXERCISES, EXERCISES_FIELD) else null

/**
 * SPEC-001/BR-11, US-4.AC-11: the violation that stops adding one more set to the workout exercise at [exerciseIndex]
 * that has [setCount].
 */
fun addSetViolation(exerciseIndex: Int, setCount: Int): Violation? =
    if (setCount >= MAX_SETS_PER_EXERCISE) Violation(ViolationType.TOO_MANY_SETS, setsField(exerciseIndex)) else null

/**
 * A workout about to be saved: date/time (SPEC-001/BR-10), required content (BR-7), workout size (BR-11), one entry per
 * exercise (BR-8, reported at the repeated entry) and every set (BR-4).
 * [now] and [clockTolerance] are as in [validatePerformedAt]. [bodyweightExerciseIds] are the exercises of the workout that are
 * bodyweight exercises (CP-005/BR-2); a caller that passes none gets the rule for weighted exercises everywhere. A drop mark on
 * the first set of an exercise is refused (CP-005/BR-5, ARCH-005 D-2).
 */
fun validateWorkout(
    performedAt: PerformedAt,
    exercises: List<WorkoutExercise>,
    now: Instant,
    clockTolerance: Duration,
    bodyweightExerciseIds: Set<String> = emptySet(),
): List<Violation> {
    val violations = mutableListOf<Violation>()
    validatePerformedAt(performedAt, now, clockTolerance)?.let { violations += it }
    if (exercises.isEmpty()) violations += Violation(ViolationType.NO_EXERCISES, EXERCISES_FIELD)
    if (exercises.size > MAX_EXERCISES_PER_WORKOUT) violations += Violation(ViolationType.TOO_MANY_EXERCISES, EXERCISES_FIELD)
    val seenExerciseIds = mutableSetOf<String>()
    for ((exerciseIndex, exercise) in exercises.withIndex()) {
        if (!seenExerciseIds.add(exercise.exerciseId)) {
            violations += Violation(ViolationType.DUPLICATE_EXERCISE, "$EXERCISES_FIELD[$exerciseIndex].exerciseId")
        }
        if (exercise.sets.isEmpty()) violations += Violation(ViolationType.NO_SETS, setsField(exerciseIndex))
        if (exercise.sets.size > MAX_SETS_PER_EXERCISE) violations += Violation(ViolationType.TOO_MANY_SETS, setsField(exerciseIndex))
        for ((setIndex, set) in exercise.sets.withIndex()) {
            val setField = "${setsField(exerciseIndex)}[$setIndex]"
            violations += validateSet(set, setField, exercise.exerciseId in bodyweightExerciseIds)
            if (set.drop && setIndex == 0) violations += Violation(ViolationType.DROP_ON_FIRST_SET, "$setField.drop")
        }
    }
    return violations
}

/** [validateWorkout] for the API's `WorkoutInput` (the backend's request body). */
fun validateWorkout(
    input: WorkoutInputDto,
    now: Instant,
    clockTolerance: Duration,
    bodyweightExerciseIds: Set<String> = emptySet(),
): List<Violation> {
    val exercises = mutableListOf<WorkoutExercise>()
    for (exercise in input.exercises) {
        val sets = mutableListOf<WorkoutSet>()
        for (set in exercise.sets) sets += WorkoutSet(set.reps, set.weightKg, set.drop)
        exercises += WorkoutExercise(exercise.exerciseId, sets)
    }
    return validateWorkout(input.performedAt, exercises, now, clockTolerance, bodyweightExerciseIds)
}

/**
 * The characters with the Unicode White_Space property (Unicode PropList.txt): SPEC-001 glossary "Whitespace", DES-001 §7.
 * Kept as an explicit list because Kotlin's `isWhitespace` may differ slightly from this set (for example for U+001C to
 * U+001F and U+0085). U+200B (zero-width space), U+180E and U+FEFF are not in the set.
 */
val UNICODE_WHITE_SPACE: Set<Char> =
    setOf(
        '\u0009', '\u000A', '\u000B', '\u000C', '\u000D', // tab, line feed, line tab, form feed, carriage return
        '\u0020', // space
        '\u0085', // next line
        '\u00A0', // no-break space
        '\u1680', // ogham space mark
        '\u2000', '\u2001', '\u2002', '\u2003', '\u2004', '\u2005', '\u2006', '\u2007', '\u2008', '\u2009', '\u200A',
        '\u2028', // line separator
        '\u2029', // paragraph separator
        '\u202F', // narrow no-break space
        '\u205F', // medium mathematical space
        '\u3000', // ideographic space
    )

/** True when [char] has the Unicode White_Space property ([UNICODE_WHITE_SPACE]). */
fun isUnicodeWhiteSpace(char: Char): Boolean = char in UNICODE_WHITE_SPACE

/**
 * SPEC-001/BR-6, US-7.AC-8: the name of a custom exercise as it is saved and shown: without leading and trailing whitespace
 * ([UNICODE_WHITE_SPACE]), letter case and whitespace inside the name kept as they are. An empty result means the name is
 * missing (US-7.AC-9).
 */
fun exerciseNameToSave(name: String): String = name.trim(::isUnicodeWhiteSpace)

/**
 * SPEC-001/BR-6 with DES-001 §5.2 and AP-7: the name key, the form of an exercise name that uniqueness is checked on (and the
 * `EXNAME#` key is built from): [exerciseNameToSave], then lower-cased with locale-independent rules. Whitespace inside the
 * name is not collapsed, so "Bench  Press" (two spaces) has another key than "Bench Press".
 */
fun normaliseExerciseName(name: String): String = exerciseNameToSave(name).lowercase()

/**
 * A custom exercise about to be created: the name is not empty after trimming (SPEC-001/BR-6, US-7.AC-9), the secondary muscle
 * group, when set, differs from the main one (US-7.AC-4), and no exercise in [existingNames] has the same name key (BR-6,
 * US-7.AC-3, US-7.AC-6). [existingNames] are the catalogue's names plus the user's own custom exercises' names. A missing
 * name is not also checked for duplicates.
 */
fun validateNewExercise(
    name: String,
    mainMuscleGroup: MuscleGroup,
    secondaryMuscleGroup: MuscleGroup?,
    existingNames: Iterable<String>,
): List<Violation> {
    val violations = mutableListOf<Violation>()
    val nameMissing = exerciseNameToSave(name).isEmpty()
    if (nameMissing) violations += Violation(ViolationType.NAME_MISSING, NAME_FIELD)
    if (secondaryMuscleGroup == mainMuscleGroup) violations += Violation(ViolationType.SECONDARY_SAME_AS_MAIN, SECONDARY_MUSCLE_GROUP_FIELD)
    if (!nameMissing && nameExists(name, existingNames)) violations += Violation(ViolationType.DUPLICATE_NAME, NAME_FIELD)
    return violations
}

/** [validateNewExercise] for the API's `ExerciseInput` (the backend's request body). */
fun validateNewExercise(input: ExerciseInputDto, existingNames: Iterable<String>): List<Violation> =
    validateNewExercise(input.name, input.mainMuscleGroup, input.secondaryMuscleGroup, existingNames)

private fun nameExists(name: String, existingNames: Iterable<String>): Boolean {
    val normalised = normaliseExerciseName(name)
    for (existing in existingNames) {
        if (normaliseExerciseName(existing) == normalised) return true
    }
    return false
}

private fun setsField(exerciseIndex: Int): String = "$EXERCISES_FIELD[$exerciseIndex].sets"
