package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.backend.api.ApiHandler
import io.github.tbgardner.fitness.backend.api.EMAIL
import io.github.tbgardner.fitness.backend.api.FakeAccounts
import io.github.tbgardner.fitness.backend.api.InMemoryExerciseStore
import io.github.tbgardner.fitness.backend.api.InMemoryProfileStore
import io.github.tbgardner.fitness.backend.api.SIGNED_UP_AT
import io.github.tbgardner.fitness.backend.api.USER_ID
import io.github.tbgardner.fitness.backend.api.call
import io.github.tbgardner.fitness.backend.api.event
import io.github.tbgardner.fitness.backend.api.handler
import io.github.tbgardner.fitness.backend.profile.Account
import io.github.tbgardner.fitness.backend.profile.AccountDirectory
import io.github.tbgardner.fitness.shared.api.ApiJson
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.serialization.builtins.ListSerializer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// PLAN-001/TASK-31: createExercise (DES-001 AP-7, §9 "Deleted accounts"; SPEC-001/US-7, BR-6).
class CreateExerciseTest {
    private val profiles = InMemoryProfileStore()
    private val exercises = InMemoryExerciseStore(profiles)

    private fun api(accounts: FakeAccounts = FakeAccounts()) = handler(profiles, accounts, exercises)

    private fun ApiHandler.create(name: String, main: MuscleGroup = MuscleGroup.SHOULDERS) = call(
        event(routeKey = "POST /exercises", body = ApiJson.encodeToString(ExerciseInputDto.serializer(), ExerciseInputDto(name, main))),
    )

    private fun ApiHandler.customNames() =
        ApiJson.decodeFromString(ListSerializer(ExerciseDto.serializer()), call(event(routeKey = "GET /exercises")).body)
            .filter { it.source == ExerciseSource.CUSTOM }
            .map { it.name }

    @Test
    fun aDisabledOrUnknownUserWithoutAProfileIsNotFoundAndNothingIsStored() {
        val disabled = Account(false, EMAIL, "2026-11-01", SIGNED_UP_AT)

        for (accounts in listOf(mutableMapOf(USER_ID to disabled), mutableMapOf())) {
            val answer = api(FakeAccounts(accounts)).create("Landmine Press")

            assertEquals(404, answer.status)
            assertEquals("""{"code":"NOT_FOUND","message":"Not found"}""", answer.body)
            assertTrue(profiles.items.isEmpty() && exercises.items.isEmpty() && exercises.nameKeys.isEmpty())
        }
    }

    @Test
    fun anEnabledUserWithoutAProfileGetsOneAndTheExerciseIsCreated() {
        val answer = api().create("Landmine Press")

        assertEquals(201, answer.status)
        assertEquals(setOf(USER_ID), profiles.items.keys)
        assertEquals(listOf("Landmine Press"), exercises.list(USER_ID).map { it.name })
    }

    @Test
    fun aUserWithAProfileIsNotLookedUpInTheUserPool() {
        val accounts = FakeAccounts()
        val api = api(accounts)
        api.create("Landmine Press")
        accounts.asked.clear()

        api.create("Sled Push")

        assertEquals(emptyList<String>(), accounts.asked)
    }

    @Test
    fun aProfileThatIsDeletedAgainBeforeTheWriteIsNotFound() {
        val deleting =
            object : ExerciseStore {
                var attempts = 0

                override fun list(userId: String) = emptyList<Exercise>()

                override fun create(userId: String, exercise: Exercise, nameKey: String): CreateResult {
                    attempts++
                    return CreateResult.NO_PROFILE
                }
            }

        val answer = handler(profiles, FakeAccounts(), deleting).create("Landmine Press")

        assertEquals(404, answer.status)
        assertEquals(2, deleting.attempts)
    }

    @Test
    fun namesThatAreTheSameAfterTrimmingAndIgnoringCaseAreDuplicates() {
        val api = api()
        api.create("Landmine Press")
        val duplicates =
            listOf(
                "LANDMINE PRESS",
                " landmine press ",
                "\tLANDMINE PRESS",
                "Landmine Press\u00A0",
                "barbell bench press",
                "\tBarbell Bench Press\t",
                "\u00A0barbell bench press\u00A0",
            )

        for (name in duplicates) {
            val answer = api.create(name)

            assertEquals(409, answer.status, name)
            assertEquals("""{"code":"DUPLICATE_NAME","message":"An exercise with this name already exists"}""", answer.body, name)
        }
        assertEquals(listOf("Landmine Press"), api.customNames())
    }

    @Test
    fun otherInnerWhitespaceMakesAnotherName() {
        val api = api()
        api.create("Landmine Press")
        val names = listOf("Barbell  Bench Press", "Barbell\tBench Press", "Barbell\u00A0Bench Press", "Landmine  Press")

        for (name in names) assertEquals(201, api.create(name).status, name)

        assertEquals(listOf("Landmine Press") + names, api.customNames())
    }

    @Test
    fun theNameIsStoredTrimmedAndLockedByItsNameKey() {
        val api = api()

        val answer = api.create("\u00A0\tLandmine Press\u3000")

        assertEquals("Landmine Press", ApiJson.decodeFromString(ExerciseDto.serializer(), answer.body).name)
        assertEquals(listOf("Landmine Press"), api.customNames())
        assertEquals(setOf(USER_ID to "landmine press"), exercises.nameKeys)
    }

    @Test
    fun anEmptyNameAfterTrimmingIsRejectedOnNameAndNothingIsStored() {
        for (name in listOf("", "   ", "\t", "\u00A0")) {
            val answer = api().create(name)

            assertEquals(422, answer.status)
            assertEquals("""{"code":"VALIDATION_ERROR","message":"Invalid input","field":"$.name"}""", answer.body)
        }
        assertTrue(profiles.items.isEmpty() && exercises.items.isEmpty())
    }

    @Test
    fun theLengthLimitCountsTheTrimmedNamesCharacters() {
        val api = api()

        assertEquals(201, api.create("  ${"a".repeat(60)}  ").status)
        // 60 characters outside the Basic Multilingual Plane are 120 UTF-16 units.
        assertEquals(201, api.create("\uD83C\uDFCB".repeat(60)).status)
        assertEquals(422, api.create("b".repeat(61)).status)
    }

    // DES-001 §9 "Deleted accounts": the user is disabled between ensure-profile's put and its second read (REV-TASK-32-r1 F-3).
    @Test
    fun aUserDisabledBetweenTheProfilePutAndTheSecondReadGets404AndNothingIsStored() {
        val enabled = Account(true, EMAIL, "2026-11-01", SIGNED_UP_AT)
        var reads = 0
        val accounts = AccountDirectory { if (++reads == 1) enabled else enabled.copy(enabled = false) }

        val answer = handler(profiles, accounts, exercises).create("Sled Push", MuscleGroup.LEGS)

        assertEquals(404, answer.status)
        assertTrue(profiles.items.isEmpty() && exercises.items.isEmpty() && exercises.nameKeys.isEmpty())
    }
}
