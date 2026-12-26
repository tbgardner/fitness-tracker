package io.github.tbgardner.fitness.shared.validation

import io.github.tbgardner.fitness.shared.api.ErrorCode

/**
 * A broken business rule: [type] says which one, [field] is the JSON path of the offending input, in the form the API's
 * `Error.field` uses (e.g. `$.exercises[0].sets[1].reps`).
 */
data class Violation(val type: ViolationType, val field: String) {
    /** The contract's error code (DES-001.openapi.yaml, `Error.code`). */
    val code: ErrorCode get() = type.code

    /** The message SPEC-001 fixes for this rule, or null where SPEC-001 does not give the exact text. */
    val message: String? get() = type.message
}

/**
 * The kinds of [Violation], each with its error code from the contract and, where SPEC-001 gives the exact text, its message.
 */
enum class ViolationType(val code: ErrorCode, val message: String?) {
    /** SPEC-001/BR-4: reps is not a whole number from 1 to 100. */
    REPS_INVALID(ErrorCode.VALIDATION_ERROR, null),

    /** SPEC-001/BR-4: weight is not a number greater than 0 and at most 1000 kg with up to 2 decimals. */
    WEIGHT_INVALID(ErrorCode.VALIDATION_ERROR, null),

    /** CP-005/BR-5, ARCH-005 D-2: the first set of an exercise is marked as a drop. */
    DROP_ON_FIRST_SET(ErrorCode.VALIDATION_ERROR, null),

    /** SPEC-001/BR-7: the workout has no workout exercise. */
    NO_EXERCISES(ErrorCode.VALIDATION_ERROR, null),

    /** SPEC-001/BR-7: a workout exercise has no set. */
    NO_SETS(ErrorCode.VALIDATION_ERROR, null),

    /** SPEC-001/BR-11, US-4.AC-10: more than 40 workout exercises. */
    TOO_MANY_EXERCISES(ErrorCode.VALIDATION_ERROR, "A workout can have at most 40 exercises"),

    /** SPEC-001/BR-11, US-4.AC-11: more than 50 sets in a workout exercise. */
    TOO_MANY_SETS(ErrorCode.VALIDATION_ERROR, "An exercise can have at most 50 sets"),

    /** SPEC-001/BR-8: an exercise appears more than once in the workout. */
    DUPLICATE_EXERCISE(ErrorCode.DUPLICATE_EXERCISE, null),

    /** SPEC-001/BR-10, US-4.AC-9: the workout is dated later than the current time. */
    FUTURE_DATE(ErrorCode.FUTURE_DATE, "Workouts can't be dated in the future"),

    /** SPEC-001/BR-6, US-7.AC-9: the exercise name is empty, or only whitespace. SPEC-001 does not give the exact text. */
    NAME_MISSING(ErrorCode.VALIDATION_ERROR, null),

    /** SPEC-001/US-7.AC-4: the secondary muscle group is the same as the main one. */
    SECONDARY_SAME_AS_MAIN(ErrorCode.VALIDATION_ERROR, "Secondary muscle group must differ from the main one"),

    /** SPEC-001/BR-6, US-7.AC-3: an exercise with this name (same name key: trimmed, case-insensitive) already exists for the user. */
    DUPLICATE_NAME(ErrorCode.DUPLICATE_NAME, "An exercise with this name already exists"),
}
