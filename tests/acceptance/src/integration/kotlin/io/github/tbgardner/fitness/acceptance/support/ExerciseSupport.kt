package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.ExerciseInputDto
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

/** The message of a 409 DUPLICATE_NAME answer (DES-001.openapi.yaml createExercise; SPEC-001/US-7.AC-3). */
const val DUPLICATE_NAME_MESSAGE = "An exercise with this name already exists"

/** One catalogue exercise of DES-001-catalogue.yaml. */
data class CatalogueExercise(val id: String, val name: String, val main: String, val rest: Int? = null)

/** The approved catalogue, read from contracts/catalogue.yaml, the product's copy of ARCH-001-catalogue.yaml (TST-001 test_data: "The catalogue comes from DES-001-catalogue.yaml"). */
object Catalogue {
    val exercises: List<CatalogueExercise> by lazy {
        val file =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .map { File(it, "contracts/catalogue.yaml") }
                .firstOrNull { it.isFile } ?: fail("contracts/catalogue.yaml not found above ${File("").absoluteFile}")
        parseCatalogue(file.readLines())
    }

    private val line = Regex("""^\s*-\s*\{\s*id:\s*([^,]+?),\s*name:\s*([^,]+?),\s*main:\s*(\w+)""")
    private val rest = Regex("""[,{]\s*rest:\s*(\d+)\s*[,}]""")

    /**
     * The entries of a catalogue file's lines. [CatalogueExercise.rest] is the entry's `rest` (the predefined rest time in seconds,
     * ARCH-006-catalogue.yaml), or null where the file has none (the catalogue of ARCH-005 and before).
     */
    fun parseCatalogue(lines: List<String>): List<CatalogueExercise> = lines.mapNotNull { text ->
        line.find(text)?.let {
            CatalogueExercise(it.groupValues[1], it.groupValues[2], it.groupValues[3], rest.find(text)?.groupValues?.get(1)?.toInt())
        }
    }
}

/** The wire name of a muscle group, as the catalogue file writes it. */
val MuscleGroup.wire: String get() = name.lowercase()

/** Creates a custom exercise; the main muscle group is given by its wire name, such as "shoulders". */
suspend fun ApiUser.create(name: String, main: String, secondary: String? = null): ExerciseDto = api.createExercise(
    ExerciseInputDto(
        name,
        MuscleGroup.valueOf(main.uppercase()),
        secondary?.let {
            MuscleGroup.valueOf(it.uppercase())
        },
    ),
)

/** The user's own custom exercises, from listExercises. */
suspend fun ApiUser.customExercises(): List<ExerciseDto> = api.listExercises().filter { it.source == ExerciseSource.CUSTOM }

/** Fails unless creating the exercise is blocked as a duplicate: 409, DUPLICATE_NAME and its message (SPEC-001/US-7.AC-3). */
suspend fun ApiUser.expectDuplicate(name: String, main: String) {
    val e = expectRejected(409, "creating \"$name\"") { create(name, main) }
    assertEquals(ErrorCode.DUPLICATE_NAME, e.error?.code)
    assertEquals(DUPLICATE_NAME_MESSAGE, e.error?.message)
}

/** The error of a rejected call, never null for a 4xx answer of the API. */
fun ApiException.errorOrFail() = assertNotNull(error, "the API's error body")

/**
 * Runs [block] as a second verified, logged-in user, while the calling test's own user still exists: the test's second fixed
 * account (FLC-046), kept like the first one.
 */
suspend fun <T> asOtherUser(caseEmail: String, block: suspend ApiUser.() -> T): T {
    var result: Result<T>? = null
    // The calling test is read here, on the test's thread: on Dispatchers.IO its frames are no longer on the stack (FLC-046).
    val testKey = FixedAccounts.callerKey()
    withContext(Dispatchers.IO) { apiTestAs(caseEmail, fresh = false, testKey) { result = runCatching { block() } } }
    return result!!.getOrThrow()
}
