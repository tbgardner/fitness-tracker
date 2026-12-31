package io.github.tbgardner.fitness.shared.draft

import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class MapDocuments : DraftDocuments {
    val texts = mutableMapOf<String, String>()
    var failWrites = false
    var failReads = false

    override fun read(userId: String): String? {
        check(!failReads)
        return texts[userId]
    }

    override fun write(userId: String, text: String) {
        check(!failWrites)
        texts[userId] = text
    }

    override fun delete(userId: String) {
        texts.remove(userId)
    }
}

/** D-5, CP-005/BR-1: the store's rules, for the in-memory store and the document store alike. */
class DraftStoreTest {
    private val documents = MapDocuments()
    private val stores = listOf<() -> DraftStore>({ InMemoryDraftStore() }, { DocumentDraftStore(documents) })

    private fun draft(kind: DraftKind, id: String = "w-1", status: DraftStatus = DraftStatus.EDITING) = WorkoutDraft(
        kind = kind,
        workoutId = id,
        date = "2026-12-26",
        time = "18:30",
        openedAt = 1_000,
        exercises = listOf(
            DraftExercise("bench-press", "Bench press", listOf(MuscleGroup.CHEST), false, listOf(DraftSet("5", "82.5", true))),
        ),
        original = if (kind == DraftKind.EDIT) DraftContent("2026-12-25", "18:00", emptyList()) else null,
        status = status,
        errorCode = if (status == DraftStatus.NOT_SAVED) "internal_error" else null,
    )

    @Test
    fun atMostOneDraftOfEachKindPerUser() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", draft(DraftKind.NEW, "a"))
            store.write("u1", draft(DraftKind.NEW, "b", DraftStatus.NOT_SAVED))
            store.write("u1", draft(DraftKind.EDIT, "c"))
            assertEquals(UserDrafts(draft(DraftKind.NEW, "b", DraftStatus.NOT_SAVED), draft(DraftKind.EDIT, "c")), store.read("u1"))
            assertEquals(UserDrafts(), store.read("u2"))
        }
    }

    @Test
    fun removeTakesAwayOnlyThatKind() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", draft(DraftKind.NEW))
            store.write("u1", draft(DraftKind.EDIT, "c"))
            store.remove("u1", DraftKind.NEW)
            assertEquals(UserDrafts(edit = draft(DraftKind.EDIT, "c")), store.read("u1"))
            store.remove("u1", DraftKind.EDIT)
            assertEquals(UserDrafts(), store.read("u1"))
        }
    }

    @Test
    fun clearRemovesOnlyThatUsersDrafts() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", draft(DraftKind.NEW))
            store.write("u2", draft(DraftKind.NEW, "b"))
            store.clear("u1")
            assertEquals(UserDrafts(), store.read("u1"))
            assertEquals(UserDrafts(draft(DraftKind.NEW, "b")), store.read("u2"))
        }
        assertTrue(documents.texts.keys == setOf("u2"))
    }

    @Test
    fun anUnreadableDocumentIsIgnoredAndRemoved() = runTest {
        for (text in listOf(
            "{not json",
            "",
            """{"format":2,"drafts":[]}""",
            """{"drafts":[]}""",
            """{"format":1,"drafts":[{"kind":"other"}]}""",
            "[]",
        )) {
            documents.texts["u1"] = text
            val store = DocumentDraftStore(documents)
            assertEquals(UserDrafts(), store.read("u1"), text)
            assertNull(documents.texts["u1"], text)
            // And a new draft can be written over it.
            documents.texts["u1"] = text
            store.write("u1", draft(DraftKind.NEW))
            assertEquals(UserDrafts(draft(DraftKind.NEW)), store.read("u1"))
        }
    }

    @Test
    fun aDocumentThatCannotBeReadOrWrittenIsNoErrorForTheCaller() = runTest {
        val store = DocumentDraftStore(documents)
        documents.failWrites = true
        store.write("u1", draft(DraftKind.NEW))
        store.remove("u1", DraftKind.EDIT)
        assertEquals(UserDrafts(), store.read("u1"))
        documents.failWrites = false
        documents.texts["u1"] = "x"
        documents.failReads = true
        assertEquals(UserDrafts(), store.read("u1"))
        assertNull(documents.texts["u1"])
    }

    @Test
    fun theFileNameIsSafeForAnyUserId() {
        assertEquals("drafts-1a2b-3c.json", draftFileName("1a2b-3c"))
        assertEquals("drafts-x2e2e2f61.json", draftFileName("../a"))
        assertEquals("drafts-x.json", draftFileName(""))
    }

    private fun twoExercises(open: String?) = draft(DraftKind.NEW).copy(
        exercises = listOf(
            DraftExercise("squat", "Squat", listOf(MuscleGroup.LEGS), false),
            DraftExercise("bench-press", "Bench press", listOf(MuscleGroup.CHEST), false),
        ),
        openExerciseId = open,
    )

    @Test
    fun openExerciseIdIsKeptAndOpensThatExercise() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", twoExercises("squat"))
            val read = store.read("u1").new!!
            assertEquals("squat", read.openExerciseId)
            assertEquals("squat", read.openExercise?.id)
        }
    }

    @Test
    fun aDraftWithoutOpenExerciseIdOpensItsLastExercise() = runTest {
        for (make in stores) {
            val store = make()
            store.write("u1", twoExercises(null))
            val read = store.read("u1").new!!
            assertNull(read.openExerciseId)
            assertEquals("bench-press", read.openExercise?.id)
        }
        assertNull(draft(DraftKind.NEW).copy(exercises = emptyList()).openExercise)
    }

    @Test
    fun anIdThatIsNotInTheWorkoutCountsAsMissing() {
        assertEquals("bench-press", twoExercises("gone").openExercise?.id)
    }

    @Test
    fun aDocumentWrittenBeforeThisChangeStillReads() = runTest {
        documents.texts["u1"] = """{"format":1,"drafts":[{"kind":"new","workoutId":"w-1","date":"2026-12-26","time":"18:30",""" +
            """"openedAt":1000,"exercises":[{"id":"squat","name":"Squat","muscleGroups":["legs"],"bodyweight":false,"sets":[]},""" +
            """{"id":"bench-press","name":"Bench press","muscleGroups":["chest"],"bodyweight":false,"sets":[]}],"status":"editing"}]}"""
        val read = DocumentDraftStore(documents).read("u1").new!!
        assertNull(read.openExerciseId)
        assertEquals("bench-press", read.openExercise?.id)
    }
}
