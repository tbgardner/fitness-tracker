@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.calculation

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import io.github.tbgardner.fitness.shared.model.MuscleGroup.ARMS
import io.github.tbgardner.fitness.shared.model.MuscleGroup.BACK
import io.github.tbgardner.fitness.shared.model.MuscleGroup.CHEST
import io.github.tbgardner.fitness.shared.model.MuscleGroup.CORE
import io.github.tbgardner.fitness.shared.model.MuscleGroup.LEGS
import io.github.tbgardner.fitness.shared.model.MuscleGroup.SHOULDERS
import io.github.tbgardner.fitness.shared.model.PerformanceItem
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.Workout
import io.github.tbgardner.fitness.shared.model.WorkoutExercise
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// Unit tests of PLAN-001/TASK-8 (SPEC-001/BR-1, BR-2, BR-3, BR-5). Each case of TST-001 has one test named after it;
// the other tests cover the remaining branches (DES-001 §10: 100% of the business rules).
class CalculationsTest {
    // Catalogue exercises (DES-001-catalogue.yaml).
    private val barbellBenchPress = catalogue("barbell-bench-press", "Barbell Bench Press", CHEST, ARMS)
    private val barbellRow = catalogue("barbell-row", "Barbell Row", BACK, ARMS)
    private val backSquat = catalogue("back-squat", "Back Squat", LEGS, CORE)
    private val barbellCurl = catalogue("barbell-curl", "Barbell Curl", ARMS, null)

    private val squat = backSquat.id
    private val saved = Instant.parse("2026-03-10T12:00:00Z")

    private fun catalogue(id: String, name: String, main: MuscleGroup, secondary: MuscleGroup?) =
        Exercise(id, name, main, secondary, ExerciseSource.CATALOGUE)

    private fun at(text: String) = PerformedAt.parse(text)

    private fun item(workoutId: String, performedAt: String, vararg sets: WorkoutSet, exerciseId: String = squat) =
        PerformanceItem(exerciseId, workoutId, at(performedAt), sets.toList())

    private fun workout(id: String, performedAt: String, exercises: List<Exercise>) = Workout(
        id = id,
        performedAt = at(performedAt),
        exercises = exercises.map { WorkoutExercise(it.id, listOf(WorkoutSet(reps = 5, weightKg = 20.0))) },
        mainMuscleGroups = mainMuscleGroups(exercises),
        createdAt = saved,
        updatedAt = saved,
    )

    // ── SPEC-001/BR-5 calendar dots ──

    @Test
    fun tc_8_1_1_dayShowsOneDotPerMainMuscleGroupInFixedOrder() {
        val workouts = listOf(workout("w1", "2026-03-03T18:00:00+01:00", listOf(barbellCurl, backSquat, barbellBenchPress)))

        assertEquals(mapOf(LocalDate(2026, 3, 3) to listOf(CHEST, LEGS, ARMS)), calendarDots(workouts))
    }

    @Test
    fun tc_8_2_1_secondaryMuscleGroupsProduceNoDots() {
        val workouts = listOf(workout("w1", "2026-03-03T18:00:00+01:00", listOf(barbellBenchPress, barbellRow)))

        assertEquals(mapOf(LocalDate(2026, 3, 3) to listOf(CHEST, BACK)), calendarDots(workouts))
    }

    @Test
    fun calendarDotsMergeAllWorkoutsOfADayAndKeepDaysApart() {
        val workouts =
            listOf(
                workout("w1", "2026-03-03T08:00:00+01:00", listOf(barbellBenchPress)),
                workout("w2", "2026-03-03T19:00:00+01:00", listOf(barbellBenchPress, barbellRow)),
                workout("w3", "2026-03-05T19:00:00+01:00", listOf(backSquat)),
            )

        assertEquals(
            mapOf(LocalDate(2026, 3, 3) to listOf(CHEST, BACK), LocalDate(2026, 3, 5) to listOf(LEGS)),
            calendarDots(workouts),
        )
    }

    @Test
    fun calendarDotsUseTheLocalDateNotTheUtcDate() {
        // 23:30 at UTC+2 on 1 March is 21:30 UTC; at UTC−5, 23:30 on 1 March is 04:30 UTC on 2 March (D-8).
        val workouts =
            listOf(
                workout("w1", "2026-03-01T23:30:00+02:00", listOf(barbellRow)),
                workout("w2", "2026-03-01T23:30:00-05:00", listOf(backSquat)),
            )

        assertEquals(mapOf(LocalDate(2026, 3, 1) to listOf(BACK, LEGS)), calendarDots(workouts))
    }

    @Test
    fun calendarDotsOfNoWorkoutsAreEmpty() {
        assertEquals(emptyMap(), calendarDots(emptyList()))
    }

    @Test
    fun mainMuscleGroupsAreDistinctAndInTheFixedOrderOfAllSixGroups() {
        val exercises = MuscleGroup.entries.reversed().flatMap { group ->
            listOf(catalogue("$group-1", "A", group, CHEST), catalogue("$group-2", "B", group, null))
        }

        assertEquals(listOf(CHEST, BACK, LEGS, SHOULDERS, ARMS, CORE), mainMuscleGroups(exercises))
    }

    // ── SPEC-001/BR-1 set score ──

    @Test
    fun setScoreIsWeightTimesReps() {
        assertEquals(500.0, setScore(WorkoutSet(reps = 5, weightKg = 100.0)))
        assertEquals(640.0, setScore(WorkoutSet(reps = 8, weightKg = 80.0)))
    }

    @Test
    fun setScoreOfAWeightWithDecimalsIsExact() {
        // 20.1 × 3 in plain Double arithmetic is 60.300000000000004.
        assertEquals(60.3, setScore(WorkoutSet(reps = 3, weightKg = 20.1)))
        assertEquals(0.01, setScore(WorkoutSet(reps = 1, weightKg = 0.01)))
        assertEquals(100_000.0, setScore(WorkoutSet(reps = 100, weightKg = 1000.0)))
    }

    // ── SPEC-001/BR-2 personal record ──

    @Test
    fun tc_9_2_1_prIsTheSetWithTheHighestScore() {
        val items =
            listOf(item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0), WorkoutSet(reps = 8, weightKg = 80.0)))

        val pr = personalRecord(items)

        assertEquals(
            PersonalRecord(squat, "w1", at("2026-03-01T18:00:00+01:00"), setNumber = 2, set = WorkoutSet(reps = 8, weightKg = 80.0)),
            pr,
        )
        assertEquals(640.0, pr?.setScore)
    }

    @Test
    fun earlierWorkoutWinsATie() {
        val items =
            listOf(
                item("w3", "2026-03-03T18:00:00+01:00", WorkoutSet(reps = 4, weightKg = 125.0)),
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0)),
            )

        val pr = personalRecord(items)

        assertEquals(
            PersonalRecord(squat, "w1", at("2026-03-01T18:00:00+01:00"), setNumber = 1, set = WorkoutSet(reps = 5, weightKg = 100.0)),
            pr,
        )
        assertEquals(500.0, pr?.setScore)
    }

    @Test
    fun lowestSetNumberWinsATieInOneWorkout() {
        val items =
            listOf(
                item(
                    "w1",
                    "2026-03-01T18:00:00+01:00",
                    WorkoutSet(reps = 5, weightKg = 80.0),
                    WorkoutSet(reps = 5, weightKg = 100.0),
                    WorkoutSet(reps = 5, weightKg = 100.0),
                ),
            )

        val pr = personalRecord(items)

        assertEquals(2, pr?.setNumber)
        assertEquals(WorkoutSet(reps = 5, weightKg = 100.0), pr?.set)
    }

    // ── CP-005/BR-4 PR order (PLAN-005/TASK-9) ──

    /** TST-005 TC-4.9.1, examples 1 and 2: equal scores, the earlier workout, then the lower set number. */
    @Test
    fun tst_005_tc_4_9_1_tiesOfWeightedSetsGoToTheEarlierWorkoutThenTheLowerSetNumber() {
        val earlier = item("w1", "2026-12-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0))
        val later = item("w2", "2026-12-08T18:00:00+01:00", WorkoutSet(reps = 10, weightKg = 50.0))
        val pr = personalRecord(listOf(later, earlier))
        assertEquals(PersonalRecord(squat, "w1", at("2026-12-01T18:00:00+01:00"), 1, WorkoutSet(reps = 5, weightKg = 100.0)), pr)

        val oneWorkout =
            item("w3", "2026-12-01T18:00:00+01:00", WorkoutSet(reps = 10, weightKg = 50.0), WorkoutSet(reps = 5, weightKg = 100.0))
        val prOfOne = personalRecord(listOf(oneWorkout))
        assertEquals(1, prOfOne?.setNumber)
        assertEquals(WorkoutSet(reps = 10, weightKg = 50.0), prOfOne?.set)
    }

    /** TST-005 TC-4.9.1, examples 3 and 4: with score 0 the most reps win, and equal reps go to the earlier workout. */
    @Test
    fun tst_005_tc_4_9_1_atScoreZeroTheMostRepsWinThenTheEarlierWorkout() {
        val pullUp = "pull-up"
        val eight = item("w1", "2026-12-01T18:00:00+01:00", WorkoutSet(reps = 8, weightKg = 0.0), exerciseId = pullUp)
        val twelve = item("w2", "2026-12-08T18:00:00+01:00", WorkoutSet(reps = 12, weightKg = 0.0), exerciseId = pullUp)
        val prMost = personalRecord(listOf(eight, twelve))
        assertEquals("w2", prMost?.workoutId)
        assertEquals(12, prMost?.set?.reps)
        assertEquals(0.0, prMost?.setScore)

        val twelveEarlier = item("w3", "2026-12-01T18:00:00+01:00", WorkoutSet(reps = 12, weightKg = 0.0), exerciseId = pullUp)
        assertEquals("w3", personalRecord(listOf(twelve, twelveEarlier))?.workoutId)
    }

    @Test
    fun aScoreAboveZeroNeverUsesRepsToBreakATie() {
        // 5 × 100 and 10 × 50 have the same score: reps don't decide, the earlier workout does.
        val items =
            listOf(
                item("w2", "2026-12-08T18:00:00+01:00", WorkoutSet(reps = 10, weightKg = 50.0)),
                item("w1", "2026-12-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0)),
            )
        assertEquals("w1", personalRecord(items)?.workoutId)
    }

    @Test
    fun aDropTakesPartInThePrOrderLikeAnySet() {
        val items = listOf(item("w1", "2026-12-01T18:00:00+01:00", WorkoutSet(5, 100.0), WorkoutSet(8, 80.0, drop = true)))
        val pr = personalRecord(items)
        assertEquals(2, pr?.setNumber)
        assertEquals(WorkoutSet(8, 80.0, drop = true), pr?.set)
    }

    // ── ARCH-005 D-4: the text of a set ──

    @Test
    fun aSetIsWrittenWithRepsAndWeight() {
        assertEquals("5 × 105", setText(WorkoutSet(5, 105.0)))
        assertEquals("8 × 82.5", setText(8, 82.5))
        assertEquals("6 × 85.25", setText(6, 85.25))
        assertEquals("3 × 20.1", setText(3, 20.1))
        assertEquals("10 × 0.05", setText(10, 0.05))
        assertEquals("1 × 0.5", setText(1, 0.5))
        assertEquals("100 × 1000", setText(100, 1000.0))
    }

    @Test
    fun aSetWithAddedWeightZeroIsWrittenAsReps() {
        assertEquals("8 reps", setText(WorkoutSet(8, 0.0)))
        assertEquals("1 rep", setText(WorkoutSet(1, 0.0)))
        assertEquals("12 reps", setText(12, 0.0))
    }

    @Test
    fun prTieOnDateTimeUsesTheUtcInstantNotTheLocalTime() {
        // 19:00 at UTC+3 (16:00 UTC) is earlier than 18:00 at UTC+1 (17:00 UTC).
        val items =
            listOf(
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0)),
                item("w2", "2026-03-01T19:00:00+03:00", WorkoutSet(reps = 4, weightKg = 125.0)),
            )

        assertEquals("w2", personalRecord(items)?.workoutId)
    }

    @Test
    fun prTieOfScoresWithDecimalWeightsIsATie() {
        // 20.1 × 3 and 60.3 × 1 are both 60.3; as Doubles the first is 60.300000000000004 and would win without exact scores.
        val items =
            listOf(
                item("w3", "2026-03-03T18:00:00+01:00", WorkoutSet(reps = 3, weightKg = 20.1)),
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 1, weightKg = 60.3)),
            )

        assertEquals("w1", personalRecord(items)?.workoutId)
    }

    @Test
    fun prOfNoSetsIsNull() {
        assertNull(personalRecord(emptyList()))
        assertNull(personalRecord(listOf(item("w1", "2026-03-01T18:00:00+01:00"))))
    }

    @Test
    fun prOfItemsOfSeveralExercisesIsRejected() {
        val items =
            listOf(
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0)),
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 60.0), exerciseId = barbellRow.id),
            )

        assertFailsWith<IllegalArgumentException> { personalRecord(items) }
    }

    @Test
    fun personalRecordsGivesOnePrPerExerciseWithSets() {
        val items =
            listOf(
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0)),
                item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 60.0), exerciseId = barbellRow.id),
                item("w2", "2026-03-03T18:00:00+01:00", WorkoutSet(reps = 8, weightKg = 80.0)),
                item("w2", "2026-03-03T18:00:00+01:00", exerciseId = barbellCurl.id),
            )

        val prs = personalRecords(items)

        assertEquals(setOf(squat, barbellRow.id), prs.keys)
        assertEquals(WorkoutSet(reps = 8, weightKg = 80.0), prs.getValue(squat).set)
        assertEquals(WorkoutSet(reps = 5, weightKg = 60.0), prs.getValue(barbellRow.id).set)
    }

    // ── SPEC-001/BR-3 previous performance ──

    private val march1 = item("w1", "2026-03-01T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 100.0))
    private val march8 = item("w8", "2026-03-08T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 105.0))
    private val march10 = item("w10", "2026-03-10T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 110.0))
    private val rowMarch5 = item("r5", "2026-03-05T18:00:00+01:00", WorkoutSet(reps = 5, weightKg = 60.0), exerciseId = barbellRow.id)

    @Test
    fun previousPerformanceIsTheLatestEarlierWorkoutWithTheExercise() {
        val items = listOf(march10, march1, rowMarch5, march8)

        assertSame(march8, previousPerformance(items, squat, before = at("2026-03-09T18:00:00+01:00")))
    }

    @Test
    fun previousPerformanceForAnEditedPastWorkoutIgnoresLaterWorkoutsAndTheWorkoutItself() {
        // SPEC-001/US-5.AC-4: editing the 8 March workout shows 1 March, not 10 March and not 8 March itself.
        val items = listOf(march1, march8, march10, rowMarch5)

        assertSame(march1, previousPerformance(items, squat, before = march8.performedAt, excludeWorkoutId = "w8"))
    }

    @Test
    fun previousPerformanceExcludesTheWorkoutItselfEvenIfItIsEarlier() {
        // The workout's own items are skipped by id, e.g. while its date is being changed to a later one.
        val items = listOf(march1, march8)

        assertSame(march1, previousPerformance(items, squat, before = at("2026-03-09T18:00:00+01:00"), excludeWorkoutId = "w8"))
    }

    @Test
    fun previousPerformanceIsStrictlyBeforeTheWorkoutTimeByUtcInstant() {
        // 8 March 18:00 at UTC+1 is 17:00 UTC; 8 March 19:00 at UTC+2 is the same instant.
        assertNull(previousPerformance(listOf(march8), squat, before = at("2026-03-08T19:00:00+02:00")))
        assertSame(march8, previousPerformance(listOf(march8), squat, before = at("2026-03-08T19:00:01+02:00")))
    }

    @Test
    fun previousPerformanceIsNullTheFirstTime() {
        assertNull(previousPerformance(listOf(rowMarch5, march10), squat, before = at("2026-03-09T18:00:00+01:00")))
        assertNull(previousPerformance(emptyList(), squat, before = at("2026-03-09T18:00:00+01:00")))
    }
}
