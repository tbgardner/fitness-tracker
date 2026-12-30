package io.github.tbgardner.fitness.acceptance.harness

import io.github.tbgardner.fitness.acceptance.support.Catalogue
import io.github.tbgardner.fitness.acceptance.support.MadeUpUser
import io.github.tbgardner.fitness.acceptance.support.OldExercise
import io.github.tbgardner.fitness.acceptance.support.OldSet
import io.github.tbgardner.fitness.acceptance.support.REST_EXERCISE_PREFIX
import io.github.tbgardner.fitness.acceptance.support.REST_TIMER_SORT_KEY
import io.github.tbgardner.fitness.acceptance.support.apiTest
import io.github.tbgardner.fitness.acceptance.support.apiTestAs
import io.github.tbgardner.fitness.acceptance.support.asOtherUser
import io.github.tbgardner.fitness.acceptance.support.inSecondSession
import io.github.tbgardner.fitness.acceptance.support.putOldFormWorkout
import io.github.tbgardner.fitness.acceptance.support.putRestItems
import io.github.tbgardner.fitness.acceptance.support.restSortKeys
import io.github.tbgardner.fitness.acceptance.support.sortKeysOf
import io.github.tbgardner.fitness.acceptance.support.sub
import io.github.tbgardner.fitness.shared.api.SetDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Harness smoke tests of PLAN-006/TASK-7 (no case id). They prove each new part of the integration harness on dev and use no
 * operation of this change, so they pass before getRestSettings, setRestTimer and setRestTime are deployed. They use the fixed
 * accounts that exist (no sign-up, no deletion of an account) and made-up user ids with the test prefix.
 */
class RestHarnessSmokeTest {
    private val changedAt = "2026-12-28T10:00:00Z"

    @Test
    fun `rest harness smoke test two sessions of one account have their own tokens and read the same data`() = apiTest {
        val before = api.listExercises().map { it.id }
        inSecondSession {
            assertEquals(email, this@apiTest.email, "the second session is the same account")
            assertNotEquals(
                this@apiTest.app.client.accessToken(),
                app.client.accessToken(),
                "the second session has its own tokens",
            )
            assertEquals(before, api.listExercises().map { it.id }, "the second session reads the same account's data")
        }
    }

    @Test
    fun `rest harness smoke test two users each have rest items that the other does not see`() = apiTest("user@example.com") {
        val mine = sub()
        putRestItems(on = true, times = mapOf("barbell-bench-press" to 150), changedAt = changedAt)
        val theirs =
            asOtherUser("other@example.com") {
                putRestItems(on = false, times = mapOf("deadlift" to 240), changedAt = changedAt)
                sub() to restSortKeys(sub())
            }
        assertNotEquals(mine, theirs.first, "the two users are two accounts")
        assertEquals(
            listOf(REST_EXERCISE_PREFIX + "barbell-bench-press", REST_TIMER_SORT_KEY).sorted(),
            restSortKeys(mine),
            "the first user's partition holds the first user's rest items",
        )
        assertEquals(
            listOf(REST_EXERCISE_PREFIX + "deadlift", REST_TIMER_SORT_KEY).sorted(),
            theirs.second,
            "the second user's partition holds the second user's rest items",
        )
    }

    @Test
    fun `rest harness smoke test the fixture of a fixed account removes its rest items and keeps its profile`() {
        val key = "RestHarnessSmokeTest.fixture"
        apiTestAs("user@example.com", fresh = false, key) {
            // The API creates a user's profile on the first request that needs it, and putRestItems writes past the API.
            api.getProfile()
            assertTrue("PROFILE" in sortKeysOf(sub()), "given: the profile is in the table")
            putRestItems(on = true, times = mapOf("barbell-bench-press" to 150, "deadlift" to 90), changedAt = changedAt)
            assertEquals(3, restSortKeys(sub()).size, "given: the rest items are in the table")
        }
        // The same fixed account, prepared again for its next test: no rest item is left, the profile is.
        apiTestAs("user@example.com", fresh = false, key) {
            val keys = sortKeysOf(sub())
            assertEquals(emptyList(), restSortKeys(sub()), "the fixture removed the rest items")
            assertTrue("PROFILE" in keys, "the fixture kept the profile")
        }
    }

    @Test
    fun `rest harness smoke test the catalogue reader reads rest where the file has it and null where it has none`() {
        val lines =
            listOf(
                "  - { id: barbell-bench-press,        name: Barbell Bench Press,        main: chest,     secondary: arms, rest: 180 }",
                "  - { id: weighted-dip,               name: Dip,                        main: chest,     secondary: arms, bodyweight: true, rest: 120 }",
                "  - { id: dumbbell-fly,               name: Dumbbell Fly,               main: chest,     secondary: null, rest: 60 }",
                "  - { id: cable-crossover,            name: Cable Crossover,            main: chest,     secondary: null }",
            )
        val read = Catalogue.parseCatalogue(lines)
        assertEquals(listOf(180, 120, 60, null), read.map { it.rest })
        assertEquals(listOf("barbell-bench-press", "weighted-dip", "dumbbell-fly", "cable-crossover"), read.map { it.id })
        assertTrue(Catalogue.exercises.isNotEmpty(), "the product's catalogue file is read")
        assertTrue(Catalogue.exercises.all { it.rest == null || it.rest in setOf(60, 120, 180) }, "a rest time read is 60, 120 or 180")
    }

    @Test
    fun `rest harness smoke test a workout of the form of before this change is read back through getWorkout`() = apiTest {
        val id = "5d1b8a52-3f0c-4e7e-8a64-2c9d0e7f1a33"
        putOldFormWorkout(
            workoutId = id,
            performedAt = "2026-06-01T10:00:00Z",
            localDate = "2026-06-01",
            exercises = listOf(OldExercise("back-squat", listOf(OldSet(5, 100.0), OldSet(3, 80.0, drop = true)))),
            mainMuscleGroups = listOf("legs"),
        )

        val sets = api.getWorkout(id).exercises.single().sets

        assertEquals(listOf(SetDto(5, 100.0), SetDto(3, 80.0, drop = true)), sets, "the sets read as they were put, with no finishedAt")
        assertTrue(sets.all { it.finishedAt == null }, "a set of the old form has no set time")
    }

    @Test
    fun `rest harness smoke test the deletion of a user's data on a made-up user id removes every item of it and no other`() {
        MadeUpUser.use { id ->
            MadeUpUser.use { neighbour ->
                val put = MadeUpUser.putItems(id)
                MadeUpUser.putItems(neighbour)
                assertEquals(
                    listOf("PROFILE", REST_EXERCISE_PREFIX + "barbell-bench-press", REST_TIMER_SORT_KEY).sorted(),
                    put,
                    "given: the made-up user has a profile and its rest items",
                )

                MadeUpUser.deleteAll(id)

                assertEquals(emptyList(), MadeUpUser.remaining(id), "no item of the made-up user is left")
                assertEquals(3, MadeUpUser.remaining(neighbour).size, "another made-up user's items are untouched")
            }
        }
    }

    @Test
    fun `rest harness smoke test the helper refuses a user id without the test prefix`() {
        val realLooking = "0b5f3c1e-6a52-4f0e-9d3a-5a1f7e2c9b10"
        assertFailsWith<IllegalArgumentException> { MadeUpUser.deleteAll(realLooking) }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.deleteProfile(realLooking) }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.remaining(realLooking) }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.putItems(realLooking) }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.requireMadeUp("") }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.requireMadeUp(MadeUpUser.PREFIX) }
        assertFailsWith<IllegalArgumentException> { MadeUpUser.requireMadeUp(MadeUpUser.PREFIX + "x#y") }
        MadeUpUser.requireMadeUp(MadeUpUser.newId())
    }
}
