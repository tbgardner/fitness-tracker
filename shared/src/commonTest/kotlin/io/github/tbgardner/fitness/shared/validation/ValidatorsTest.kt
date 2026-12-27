@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.validation

import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Validators of DES-001 §7 (PLAN-001/TASK-11; BR-6 whitespace: PLAN-001/TASK-10; weight per kind, empty sets, drops: PLAN-005/TASK-9).
 * Tests named `tc_…` are the unit-level cases of TST-001 with their exact data (dots, hyphens and spaces are not valid in a method
 * name on every target). The others cover every remaining branch.
 */
class ValidatorsTest {
    // ── SPEC-001/BR-4: set limits ──

    /** CP-005/BR-2: reps 1 / weight 0.01, reps 100 / weight 1000 and reps 8 / weight 62.55 show no error. */
    @Test
    fun validRepsAndWeightShowNoError() {
        val examples = listOf(1 to 0.01, 100 to 1000.0, 8 to 62.55)
        for ((reps, weight) in examples) {
            assertTrue(isValidReps(reps), "reps $reps")
            assertTrue(isValidReps(reps.toDouble()), "reps $reps as entered")
            assertTrue(isValidWeight(weight), "weight $weight")
            assertEquals(emptyList(), validateSet(WorkoutSet(reps, weight), "$.exercises[0].sets[0]"), "set $reps × $weight")
        }
    }

    /** CP-005/BR-2: reps 0, 101, 7.5 and weight 0, -5, 1000.01, 62.555 show an error and block saving, for a weighted exercise. */
    @Test
    fun invalidRepsOrWeightShowAnErrorAndBlockSaving() {
        for (reps in listOf(0, 101)) {
            assertFalse(isValidReps(reps), "reps $reps")
            assertFalse(isValidReps(reps.toDouble()), "reps $reps as entered")
            val set = WorkoutSet(reps = reps, weightKg = 62.5)
            val expected = listOf(Violation(ViolationType.REPS_INVALID, "$.exercises[0].sets[0].reps"))
            assertEquals(expected, validateSet(set, "$.exercises[0].sets[0]"))
            assertEquals(listOf(ErrorCode.VALIDATION_ERROR), workoutWith(set).map { it.code }, "workout with reps $reps can't be saved")
        }
        assertFalse(isValidReps(7.5), "reps 7.5")
        for (weight in listOf(0.0, -5.0, 1000.01, 62.555)) {
            assertFalse(isValidWeight(weight), "weight $weight")
            val set = WorkoutSet(reps = 8, weightKg = weight)
            val expected = listOf(Violation(ViolationType.WEIGHT_INVALID, "$.exercises[0].sets[0].weightKg"))
            assertEquals(expected, validateSet(set, "$.exercises[0].sets[0]"))
            assertEquals(listOf(ErrorCode.VALIDATION_ERROR), workoutWith(set).map { it.code }, "workout with weight $weight can't be saved")
        }
    }

    /** CP-005/BR-2: a bodyweight exercise takes added weight 0, and still not a negative, a too high or a too fine weight. */
    @Test
    fun aBodyweightExerciseTakesAddedWeightZero() {
        assertTrue(isValidWeight(0.0, bodyweight = true))
        assertTrue(isValidWeight(-0.0, bodyweight = true))
        assertTrue(isValidWeight(12.5, bodyweight = true))
        assertTrue(isValidWeight(1000.0, bodyweight = true))
        for (weight in listOf(-5.0, -0.01, 1000.01, 62.555, 0.001, Double.NaN, Double.POSITIVE_INFINITY)) {
            assertFalse(isValidWeight(weight, bodyweight = true), "weight $weight")
        }
        val field = "$.exercises[0].sets[0]"
        assertEquals(emptyList(), validateSet(WorkoutSet(reps = 8, weightKg = 0.0), field, bodyweight = true))
        assertEquals(
            listOf(Violation(ViolationType.WEIGHT_INVALID, "$field.weightKg")),
            validateSet(WorkoutSet(reps = 8, weightKg = 0.0), field, bodyweight = false),
        )
        // A caller that passes no kind gets the rule of weighted exercises.
        assertFalse(isValidWeight(0.0))
        assertEquals(validateSet(WorkoutSet(reps = 8, weightKg = 0.0), field, bodyweight = false), validateSet(WorkoutSet(8, 0.0), field))
    }

    @Test
    fun aWorkoutChecksEachExerciseWithItsKind() {
        val performedAt = PerformedAt.parse("2027-03-10T18:00:00Z")
        val now = Instant.parse("2027-03-10T18:00:00Z")
        val exercises =
            listOf(
                WorkoutExercise("weighted-pull-up", listOf(WorkoutSet(8, 0.0))),
                WorkoutExercise("back-squat", listOf(WorkoutSet(5, 0.0))),
            )
        val bodyweight = setOf("weighted-pull-up")
        assertEquals(
            listOf(Violation(ViolationType.WEIGHT_INVALID, "$.exercises[1].sets[0].weightKg")),
            validateWorkout(performedAt, exercises, now, Duration.ZERO, bodyweight),
        )
        assertEquals(2, validateWorkout(performedAt, exercises, now, Duration.ZERO).size)
        val input =
            WorkoutInputDto(performedAt, listOf(WorkoutExerciseInputDto("weighted-pull-up", listOf(SetDto(8, 0.0)))))
        assertEquals(emptyList(), validateWorkout(input, now, Duration.ZERO, bodyweight))
        assertEquals(1, validateWorkout(input, now, Duration.ZERO).size)
    }

    // ── CP-005/BR-5: drops ──

    @Test
    fun aDropOnTheFirstSetIsRefusedAndOnAnyOtherSetIsAllowed() {
        val performedAt = PerformedAt.parse("2027-03-10T18:00:00Z")
        val now = Instant.parse("2027-03-10T18:00:00Z")
        val ok = listOf(WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0), WorkoutSet(8, 80.0, drop = true))))
        assertEquals(emptyList(), validateWorkout(performedAt, ok, now, Duration.ZERO))
        val bad = ok + WorkoutExercise("barbell-row", listOf(WorkoutSet(5, 100.0, drop = true)))
        assertEquals(
            listOf(Violation(ViolationType.DROP_ON_FIRST_SET, "$.exercises[1].sets[0].drop")),
            validateWorkout(performedAt, bad, now, Duration.ZERO),
        )
        assertEquals(ErrorCode.VALIDATION_ERROR, ViolationType.DROP_ON_FIRST_SET.code)
        // The DTO keeps the mark.
        val input = WorkoutInputDto(performedAt, listOf(WorkoutExerciseInputDto("back-squat", listOf(SetDto(5, 100.0, drop = true)))))
        assertEquals(
            listOf(Violation(ViolationType.DROP_ON_FIRST_SET, "$.exercises[0].sets[0].drop")),
            validateWorkout(input, now, Duration.ZERO),
        )
    }

    // ── CP-005/BR-3: empty sets ──

    @Test
    fun anEmptySetHasNoRepsAndNoWeight() {
        assertTrue(isEmptySet(DraftSet()))
        assertTrue(isEmptySet(DraftSet(reps = "  ", weight = " ", drop = true)))
        assertFalse(isEmptySet(DraftSet(reps = "5")))
        assertFalse(isEmptySet(DraftSet(weight = "0")))
        assertFalse(isEmptySet(DraftSet(reps = "8", weight = "0")))
    }

    @Test
    fun emptySetsAreLeftOutAndTheOthersKeepTheirOrder() {
        val a = DraftSet("5", "100")
        val b = DraftSet("5", "105")
        assertEquals(listOf(a, b), setsToSave(listOf(a, DraftSet(), b, DraftSet())))
        assertEquals(emptyList(), setsToSave(listOf(DraftSet(), DraftSet(drop = true))))
        assertEquals(emptyList(), setsToSave(emptyList()))
    }

    @Test
    fun theFirstSetKeepsNoDropMarkAndTheOthersKeepTheirs() {
        val first = DraftSet("5", "100", drop = true)
        val drop = DraftSet("8", "80", drop = true)
        val plain = DraftSet("5", "105")
        assertEquals(listOf(first.copy(drop = false), drop, plain), setsToSave(listOf(first, drop, plain)))
        // The set before a mark is left out: the next one becomes first and loses its mark.
        assertEquals(listOf(drop.copy(drop = false), plain), setsToSave(listOf(DraftSet(drop = true), drop, plain)))
        assertEquals(
            listOf(WorkoutSet(5, 100.0), WorkoutSet(8, 80.0, drop = true)),
            withFirstDropOff(listOf(WorkoutSet(5, 100.0, drop = true), WorkoutSet(8, 80.0, drop = true))),
        )
        assertEquals(listOf(WorkoutSet(5, 100.0)), withFirstDropOff(listOf(WorkoutSet(5, 100.0))))
        assertEquals(emptyList(), withFirstDropOff(emptyList()))
    }

    @Test
    fun repsAsEnteredMustBeAFiniteWholeNumber() {
        assertTrue(isValidReps(50.0))
        assertFalse(isValidReps(Double.NaN))
        assertFalse(isValidReps(Double.POSITIVE_INFINITY))
        assertFalse(isValidReps(-1.0))
    }

    @Test
    fun weightMustBeAFiniteNumberWithAtMostTwoDecimals() {
        assertTrue(isValidWeight(82.5))
        assertTrue(isValidWeight(0.1))
        assertTrue(isValidWeight(999.99))
        assertFalse(isValidWeight(0.001))
        assertFalse(isValidWeight(999.999))
        assertFalse(isValidWeight(Double.NaN))
        assertFalse(isValidWeight(Double.POSITIVE_INFINITY))
        assertFalse(isValidWeight(Double.NEGATIVE_INFINITY))
    }

    @Test
    fun theSmallestWeightIsOneHundredthOfAKg() {
        assertTrue(isValidWeight(0.01))
        for (weight in listOf(0.000000001, 1e-12, Double.MIN_VALUE, 0.004, 0.005, 0.009, -0.0)) {
            assertFalse(isValidWeight(weight), "weight $weight")
        }
        assertEquals(
            listOf(Violation(ViolationType.WEIGHT_INVALID, "$.exercises[0].sets[0].weightKg")),
            validateSet(WorkoutSet(reps = 8, weightKg = 0.000000001), "$.exercises[0].sets[0]"),
        )
    }

    @Test
    fun theLargestWeightIs1000Kg() {
        assertTrue(isValidWeight(1000.0))
        assertTrue(isValidWeight(999.99))
        assertFalse(isValidWeight(1000.000001))
        assertFalse(isValidWeight(1000.001))
    }

    @Test
    fun aSetWithBadRepsAndWeightNamesBothFields() {
        assertEquals(
            listOf(
                Violation(ViolationType.REPS_INVALID, "$.exercises[2].sets[1].reps"),
                Violation(ViolationType.WEIGHT_INVALID, "$.exercises[2].sets[1].weightKg"),
            ),
            validateSet(WorkoutSet(reps = 0, weightKg = 0.0), "$.exercises[2].sets[1]"),
        )
    }

    // ── SPEC-001/BR-10 and DES-001 D-8: no future dates ──

    /** TC-4.9.1 (SPEC-001/US-4.AC-9): at 10 March 2027, 18:00, a workout dated 19:00 is blocked with the future-date message. */
    @Test
    fun tc_4_9_1_aWorkoutDatedAfterTheCurrentTimeIsBlocked() {
        val violation = validatePerformedAt(PerformedAt.parse("2027-03-10T19:00:00Z"), Instant.parse("2027-03-10T18:00:00Z"), Duration.ZERO)
        assertEquals(Violation(ViolationType.FUTURE_DATE, "$.performedAt"), violation)
        assertEquals(ErrorCode.FUTURE_DATE, violation?.code)
        assertEquals("Workouts can't be dated in the future", violation?.message)
    }

    /** TC-4.9.2 (SPEC-001/US-4.AC-9): at 10 March 2027, 18:00, a workout dated exactly 18:00 is allowed. */
    @Test
    fun tc_4_9_2_aWorkoutDatedExactlyAtTheCurrentTimeIsAllowed() {
        val performedAt = PerformedAt.parse("2027-03-10T18:00:00Z")
        val currentTime = Instant.parse("2027-03-10T18:00:00Z")
        assertNull(validatePerformedAt(performedAt, currentTime, Duration.ZERO))
        val exercises = listOf(WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0))))
        assertEquals(emptyList(), validateWorkout(performedAt, exercises, currentTime, Duration.ZERO))
    }

    @Test
    fun theFutureDateCheckComparesUtcInstantsNotLocalTimes() {
        // 19:30 in UTC+2 is 17:30 UTC: in the past, although the local clock reads later than 18:00.
        assertNull(validatePerformedAt(PerformedAt.parse("2027-03-10T19:30:00+02:00"), now, Duration.ZERO))
        // 13:30 in UTC-5 is 18:30 UTC: in the future, although the local clock reads earlier than 18:00.
        val inNewYork = PerformedAt.parse("2027-03-10T13:30:00-05:00")
        assertEquals(ViolationType.FUTURE_DATE, validatePerformedAt(inNewYork, now, Duration.ZERO)?.type)
    }

    @Test
    fun theBackendAllowsFiveMinutesOfClockDifference() {
        assertEquals(5.minutes, SERVER_CLOCK_TOLERANCE)
        assertNull(validatePerformedAt(PerformedAt.parse("2027-03-10T18:05:00Z"), now, SERVER_CLOCK_TOLERANCE))
        val justPastTolerance = PerformedAt.parse("2027-03-10T18:05:01Z")
        assertEquals(ViolationType.FUTURE_DATE, validatePerformedAt(justPastTolerance, now, SERVER_CLOCK_TOLERANCE)?.type)
        assertEquals(ViolationType.FUTURE_DATE, validatePerformedAt(PerformedAt.parse("2027-03-10T18:00:01Z"), now, Duration.ZERO)?.type)
    }

    @Test
    fun aNegativeClockToleranceIsRejected() {
        assertFailsWith<IllegalArgumentException> {
            validatePerformedAt(PerformedAt.parse("2027-03-10T18:00:00Z"), Instant.parse("2027-03-10T18:00:00Z"), (-1).minutes)
        }
    }

    // ── SPEC-001/BR-7, BR-8, BR-11: content, one entry per exercise, size ──

    @Test
    fun aCompleteWorkoutHasNoViolations() {
        val exercises =
            listOf(
                WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(8, 82.5), WorkoutSet(6, 85.25))),
                WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0))),
            )
        assertEquals(emptyList(), validateWorkout(past, exercises, now, Duration.ZERO))
    }

    @Test
    fun aWorkoutWithoutExercisesIsBlocked() {
        val violations = validateWorkout(past, emptyList(), now, Duration.ZERO)
        assertEquals(listOf(Violation(ViolationType.NO_EXERCISES, "$.exercises")), violations)
        assertEquals(ErrorCode.VALIDATION_ERROR, violations.single().code)
    }

    @Test
    fun anExerciseWithoutSetsIsBlocked() {
        val exercises = listOf(WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0))), WorkoutExercise("barbell-row", emptyList()))
        assertEquals(listOf(Violation(ViolationType.NO_SETS, "$.exercises[1].sets")), validateWorkout(past, exercises, now, Duration.ZERO))
    }

    @Test
    fun anExerciseListedTwiceIsReportedAtTheRepeatedEntry() {
        val exercises =
            listOf(
                WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(8, 82.5))),
                WorkoutExercise("back-squat", listOf(WorkoutSet(5, 100.0))),
                WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(6, 85.0))),
            )
        val violations = validateWorkout(past, exercises, now, Duration.ZERO)
        assertEquals(listOf(Violation(ViolationType.DUPLICATE_EXERCISE, "$.exercises[2].exerciseId")), violations)
        assertEquals(ErrorCode.DUPLICATE_EXERCISE, violations.single().code)
    }

    @Test
    fun aWorkoutCanHave40ExercisesButNot41() {
        assertEquals(emptyList(), validateWorkout(past, exercises(40), now, Duration.ZERO))
        val violations = validateWorkout(past, exercises(41), now, Duration.ZERO)
        assertEquals(listOf(Violation(ViolationType.TOO_MANY_EXERCISES, "$.exercises")), violations)
        assertEquals("A workout can have at most 40 exercises", violations.single().message)
    }

    @Test
    fun anExerciseCanHave50SetsButNot51() {
        assertEquals(emptyList(), validateWorkout(past, listOf(WorkoutExercise("back-squat", sets(50))), now, Duration.ZERO))
        val violations = validateWorkout(past, listOf(WorkoutExercise("back-squat", sets(51))), now, Duration.ZERO)
        assertEquals(listOf(Violation(ViolationType.TOO_MANY_SETS, "$.exercises[0].sets")), violations)
        assertEquals("An exercise can have at most 50 sets", violations.single().message)
    }

    @Test
    fun addingAnExerciseStopsAt40() {
        assertNull(addExerciseViolation(39))
        val violation = addExerciseViolation(40)
        assertEquals(Violation(ViolationType.TOO_MANY_EXERCISES, "$.exercises"), violation)
        assertEquals("A workout can have at most 40 exercises", violation?.message)
    }

    @Test
    fun addingASetStopsAt50() {
        assertNull(addSetViolation(exerciseIndex = 3, setCount = 49))
        val violation = addSetViolation(exerciseIndex = 3, setCount = 50)
        assertEquals(Violation(ViolationType.TOO_MANY_SETS, "$.exercises[3].sets"), violation)
        assertEquals("An exercise can have at most 50 sets", violation?.message)
    }

    @Test
    fun everyViolationOfAWorkoutIsReportedInInputOrder() {
        val exercises =
            listOf(
                WorkoutExercise("barbell-bench-press", listOf(WorkoutSet(8, 82.5), WorkoutSet(6, 85.25), WorkoutSet(101, 85.0))),
                WorkoutExercise("barbell-bench-press", emptyList()),
            )
        assertEquals(
            listOf(
                Violation(ViolationType.FUTURE_DATE, "$.performedAt"),
                Violation(ViolationType.REPS_INVALID, "$.exercises[0].sets[2].reps"),
                Violation(ViolationType.DUPLICATE_EXERCISE, "$.exercises[1].exerciseId"),
                Violation(ViolationType.NO_SETS, "$.exercises[1].sets"),
            ),
            validateWorkout(PerformedAt.parse("2027-03-11T09:00:00+01:00"), exercises, now, Duration.ZERO),
        )
    }

    @Test
    fun theApiWorkoutInputIsValidatedTheSameWay() {
        val input =
            WorkoutInputDto(
                performedAt = PerformedAt.parse("2027-03-10T18:04:00Z"),
                exercises = listOf(
                    WorkoutExerciseInputDto("barbell-bench-press", listOf(SetDto(8, 82.5), SetDto(6, 62.555))),
                    WorkoutExerciseInputDto("barbell-bench-press", listOf(SetDto(5, 80.0))),
                ),
            )
        assertEquals(
            listOf(
                Violation(ViolationType.WEIGHT_INVALID, "$.exercises[0].sets[1].weightKg"),
                Violation(ViolationType.DUPLICATE_EXERCISE, "$.exercises[1].exerciseId"),
            ),
            validateWorkout(input, now, SERVER_CLOCK_TOLERANCE),
        )
        assertEquals(
            listOf(Violation(ViolationType.NO_EXERCISES, "$.exercises")),
            validateWorkout(WorkoutInputDto(past, emptyList()), now, Duration.ZERO),
        )
    }

    // ── SPEC-001/BR-6 and US-7.AC-4: custom exercises ──

    /** TC-7.4.1 (SPEC-001/US-7.AC-4): main and secondary muscle group both legs is blocked with the message of the AC. */
    @Test
    fun tc_7_4_1_theSameMainAndSecondaryMuscleGroupIsBlocked() {
        val violations = validateNewExercise("Sissy Squat", MuscleGroup.LEGS, MuscleGroup.LEGS, listOf("Back Squat"))
        assertEquals(listOf(Violation(ViolationType.SECONDARY_SAME_AS_MAIN, "$.secondaryMuscleGroup")), violations)
        assertEquals("Secondary muscle group must differ from the main one", violations.single().message)
        assertEquals(ErrorCode.VALIDATION_ERROR, violations.single().code)
    }

    @Test
    fun aDifferentOrNoSecondaryMuscleGroupIsAllowed() {
        assertEquals(emptyList(), validateNewExercise("Sled Push", MuscleGroup.LEGS, null, listOf("Back Squat")))
        assertEquals(emptyList(), validateNewExercise("Landmine Press", MuscleGroup.SHOULDERS, MuscleGroup.CHEST, emptyList()))
    }

    @Test
    fun exerciseNamesAreComparedIgnoringCase() {
        assertEquals("barbell bench press", normaliseExerciseName("Barbell Bench Press"))
        assertEquals(normaliseExerciseName("LANDMINE PRESS"), normaliseExerciseName("Landmine Press"))
        val catalogueAndOwn = listOf("Back Squat", "Barbell Bench Press", "Landmine Press")
        for (name in listOf("barbell bench press", "LANDMINE PRESS")) {
            val violations = validateNewExercise(name, MuscleGroup.CHEST, null, catalogueAndOwn)
            assertEquals(listOf(Violation(ViolationType.DUPLICATE_NAME, "$.name")), violations, name)
            assertEquals(ErrorCode.DUPLICATE_NAME, violations.single().code)
            assertEquals("An exercise with this name already exists", violations.single().message)
        }
        assertEquals(emptyList(), validateNewExercise("Hip Thrust", MuscleGroup.LEGS, null, catalogueAndOwn))
    }

    // ── SPEC-001/BR-6 (v5): whitespace in exercise names (PLAN-001/TASK-10) ──

    /** TC-7.6.3 (SPEC-001/US-7.AC-6): the name with other whitespace characters before and after is a duplicate. */
    @Test
    fun tc_7_6_3_aNameWithOtherWhitespaceBeforeAndAfterIsADuplicate() {
        val catalogue = listOf("Barbell Bench Press")
        val examples = listOf("\u3000Barbell Bench Press\u3000", "\u2003barbell bench press\n", " \t\u00A0Barbell Bench Press")
        for (name in examples) {
            val violations = validateNewExercise(name, MuscleGroup.CHEST, null, catalogue)
            assertEquals(listOf(Violation(ViolationType.DUPLICATE_NAME, "$.name")), violations, name)
            assertEquals("An exercise with this name already exists", violations.single().message)
        }
    }

    /** TC-7.6.4 (SPEC-001/US-7.AC-6): a zero-width space U+200B is not whitespace, so the name is not a duplicate. */
    @Test
    fun tc_7_6_4_aZeroWidthSpaceIsNotWhitespace() {
        val name = "\u200BBarbell Bench Press"
        assertEquals(emptyList(), validateNewExercise(name, MuscleGroup.CHEST, null, listOf("Barbell Bench Press")))
        assertEquals(name, exerciseNameToSave(name))
    }

    /** TC-7.9.1 (SPEC-001/US-7.AC-9): an empty name, or one of only whitespace, is blocked as a missing name. */
    @Test
    fun tc_7_9_1_anEmptyOrWhitespaceOnlyNameIsMissing() {
        for (name in listOf("", "   ", "\t", "\u00A0", " \t\u00A0\u3000")) {
            val violations = validateNewExercise(name, MuscleGroup.LEGS, null, listOf("Back Squat"))
            assertEquals(listOf(Violation(ViolationType.NAME_MISSING, "$.name")), violations, "name ${name.map { it.code }}")
            assertEquals(ErrorCode.VALIDATION_ERROR, violations.single().code)
        }
    }

    @Test
    fun theWhiteSpaceSetIsExactlyTheUnicodeWhiteSpaceProperty() {
        // Unicode PropList.txt, White_Space: 25 code points.
        val expected = listOf(0x09, 0x0A, 0x0B, 0x0C, 0x0D, 0x20, 0x85, 0xA0, 0x1680) + (0x2000..0x200A) +
            listOf(0x2028, 0x2029, 0x202F, 0x205F, 0x3000)
        assertEquals(expected.map { it.toChar() }.toSet(), UNICODE_WHITE_SPACE)
        assertEquals(25, UNICODE_WHITE_SPACE.size)
        for (code in 0..0xFFFF) {
            val char = code.toChar()
            assertEquals(code in expected, isUnicodeWhiteSpace(char), "U+${code.toString(16).padStart(4, '0')}")
        }
    }

    @Test
    fun everyWhiteSpaceCharacterIsTrimmedBeforeAndAfter() {
        for (ws in UNICODE_WHITE_SPACE) {
            val label = "U+${ws.code.toString(16).padStart(4, '0')}"
            assertEquals("Landmine Press", exerciseNameToSave("${ws}Landmine Press$ws"), label)
            assertEquals("landmine press", normaliseExerciseName("${ws}${ws}LANDMINE PRESS$ws"), label)
            assertEquals("", exerciseNameToSave("$ws"), label)
            val missing = validateNewExercise("$ws", MuscleGroup.LEGS, null, emptyList())
            assertEquals(listOf(Violation(ViolationType.NAME_MISSING, "$.name")), missing, label)
            assertEquals(
                listOf(Violation(ViolationType.DUPLICATE_NAME, "$.name")),
                validateNewExercise("${ws}barbell bench press$ws", MuscleGroup.CHEST, null, listOf("Barbell Bench Press")),
                label,
            )
        }
    }

    @Test
    fun charactersOutsideTheWhiteSpaceSetAreNotTrimmed() {
        // Kotlin's isWhitespace may count U+001C to U+001F; U+180E, U+200B and U+FEFF are format characters, not White_Space.
        for (code in listOf(0x1C, 0x1D, 0x1E, 0x1F, 0x180E, 0x200B, 0xFEFF)) {
            val other = code.toChar()
            assertEquals("${other}Landmine Press$other", exerciseNameToSave("${other}Landmine Press$other"), "U+${code.toString(16)}")
        }
    }

    @Test
    fun whitespaceInsideTheNameIsKeptAsItIs() {
        for (name in listOf("Barbell  Bench Press", "Barbell\tBench Press", "Barbell\u00A0Bench Press", "Barbell\u3000Bench Press")) {
            assertEquals(name, exerciseNameToSave(" $name\u3000"))
            assertEquals(name.lowercase(), normaliseExerciseName("\t$name "))
            assertEquals(emptyList(), validateNewExercise(name, MuscleGroup.CHEST, null, listOf("Barbell Bench Press")), name)
        }
        assertEquals(listOf("Bench Press", " bench press ", "BENCH PRESS").map(::normaliseExerciseName).toSet(), setOf("bench press"))
        assertFalse(normaliseExerciseName("Bench  Press") == normaliseExerciseName("Bench Press"))
    }

    @Test
    fun theNameToSaveKeepsLetterCaseAndTheExistingNamesAreTrimmedToo() {
        assertEquals("Landmine Press", exerciseNameToSave(" Landmine Press "))
        assertEquals("iSO Lateral Row", exerciseNameToSave("\u00A0iSO Lateral Row\n"))
        assertEquals(
            listOf(Violation(ViolationType.DUPLICATE_NAME, "$.name")),
            validateNewExercise("Landmine Press", MuscleGroup.SHOULDERS, null, listOf("\u3000landmine press ")),
        )
    }

    @Test
    fun theNameKeyIsLowerCasedWithLocaleIndependentRules() {
        // Locale-independent: "I" lower-cases to "i" (not the Turkish dotless ı), whatever the device's locale.
        assertEquals("incline press", normaliseExerciseName("INCLINE PRESS"))
    }

    @Test
    fun aMissingNameIsReportedWithOtherViolationsButNotAsADuplicate() {
        assertEquals(
            listOf(
                Violation(ViolationType.NAME_MISSING, "$.name"),
                Violation(ViolationType.SECONDARY_SAME_AS_MAIN, "$.secondaryMuscleGroup"),
            ),
            validateNewExercise(ExerciseInputDto("\u2003 ", MuscleGroup.LEGS, MuscleGroup.LEGS), listOf("", " ")),
        )
    }

    @Test
    fun theApiExerciseInputIsValidatedTheSameWay() {
        assertEquals(
            listOf(
                Violation(ViolationType.SECONDARY_SAME_AS_MAIN, "$.secondaryMuscleGroup"),
                Violation(ViolationType.DUPLICATE_NAME, "$.name"),
            ),
            validateNewExercise(ExerciseInputDto("back squat", MuscleGroup.LEGS, MuscleGroup.LEGS), listOf("Back Squat")),
        )
        assertEquals(emptyList(), validateNewExercise(ExerciseInputDto("Sled Push", MuscleGroup.LEGS), listOf("Back Squat")))
    }

    // ── Error codes of the contract ──

    @Test
    fun everyViolationTypeCarriesItsContractErrorCode() {
        val expected =
            mapOf(
                ViolationType.REPS_INVALID to ErrorCode.VALIDATION_ERROR,
                ViolationType.WEIGHT_INVALID to ErrorCode.VALIDATION_ERROR,
                ViolationType.DROP_ON_FIRST_SET to ErrorCode.VALIDATION_ERROR,
                ViolationType.NO_EXERCISES to ErrorCode.VALIDATION_ERROR,
                ViolationType.NO_SETS to ErrorCode.VALIDATION_ERROR,
                ViolationType.TOO_MANY_EXERCISES to ErrorCode.VALIDATION_ERROR,
                ViolationType.TOO_MANY_SETS to ErrorCode.VALIDATION_ERROR,
                ViolationType.DUPLICATE_EXERCISE to ErrorCode.DUPLICATE_EXERCISE,
                ViolationType.FUTURE_DATE to ErrorCode.FUTURE_DATE,
                ViolationType.NAME_MISSING to ErrorCode.VALIDATION_ERROR,
                ViolationType.SECONDARY_SAME_AS_MAIN to ErrorCode.VALIDATION_ERROR,
                ViolationType.DUPLICATE_NAME to ErrorCode.DUPLICATE_NAME,
            )
        assertEquals(expected, ViolationType.entries.associateWith { it.code })
    }

    private fun workoutWith(set: WorkoutSet): List<Violation> =
        validateWorkout(past, listOf(WorkoutExercise("barbell-bench-press", listOf(set))), now, Duration.ZERO)

    private fun exercises(count: Int): List<WorkoutExercise> = List(count) { WorkoutExercise("exercise-$it", listOf(WorkoutSet(10, 20.0))) }

    private fun sets(count: Int): List<WorkoutSet> = List(count) { WorkoutSet(5, 100.0) }

    private companion object {
        /** Current time in the tests that need one. */
        val now: Instant = Instant.parse("2027-03-10T18:00:00Z")

        /** A workout time before [now]. */
        val past: PerformedAt = PerformedAt.parse("2027-03-10T09:30:00+02:00")
    }
}
