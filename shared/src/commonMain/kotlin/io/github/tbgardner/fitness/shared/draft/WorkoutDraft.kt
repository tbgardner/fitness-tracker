package io.github.tbgardner.fitness.shared.draft

import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// The draft model of ARCH-005 §3.1. Everything the user types is kept as typed (text), so that a half-typed value survives.

/** The two kinds of draft (CP-005/BR-1): an unfinished new workout, and the unsaved changes of a saved one. */
@Serializable
enum class DraftKind {
    @SerialName("new")
    NEW,

    @SerialName("edit")
    EDIT,
}

/** Where a draft stands (ARCH-005 §3.1): being edited, being saved, or not saved (with the server's error code, if any). */
@Serializable
enum class DraftStatus {
    @SerialName("editing")
    EDITING,

    @SerialName("saving")
    SAVING,

    @SerialName("notSaved")
    NOT_SAVED,
}

/**
 * A set as typed, with its drop mark. [finished] and [finishedAt] (epoch seconds) are the set's finish mark and set time
 * (ARCH-006 D-2, D-7); both are optional, so a draft written by an earlier build still opens: with no [finished], a complete set
 * counts as finished.
 */
@Serializable
data class DraftSet(
    val reps: String = "",
    val weight: String = "",
    val drop: Boolean = false,
    val finished: Boolean? = null,
    val finishedAt: Long? = null,
)

/** An exercise with what the screen needs to show it without a connection. */
@Serializable
data class DraftExercise(
    val id: String,
    val name: String,
    val muscleGroups: List<MuscleGroup>,
    val bodyweight: Boolean,
    val sets: List<DraftSet> = emptyList(),
)

/** The content of a workout as typed: the date and time, and the exercises. */
@Serializable
data class DraftContent(val date: String, val time: String, val exercises: List<DraftExercise>)

/**
 * One draft. [openedAt] is the moment it was opened, in epoch milliseconds, and [date] and [time] are as typed. [original] is,
 * for an edit draft, the saved workout it started from. [openExerciseId] is the open exercise of a new workout (ARCH-010 D-4);
 * it is optional, and an id that is not in [exercises] counts as missing.
 */
@Serializable
data class WorkoutDraft(
    val kind: DraftKind,
    val workoutId: String,
    val date: String,
    val time: String,
    val openedAt: Long,
    val exercises: List<DraftExercise> = emptyList(),
    val original: DraftContent? = null,
    val status: DraftStatus = DraftStatus.EDITING,
    val errorCode: String? = null,
    val openExerciseId: String? = null,
) {
    /**
     * The exercise the screen opens (ARCH-010 D-4): the one named by [openExerciseId] when it is still in the workout,
     * otherwise, as for a draft written by an earlier build, the last one. Null when there are no exercises.
     */
    val openExercise: DraftExercise?
        get() = exercises.firstOrNull { it.id == openExerciseId } ?: exercises.lastOrNull()
}

/** The drafts kept for one user: at most one of each kind. */
data class UserDrafts(val new: WorkoutDraft? = null, val edit: WorkoutDraft? = null) {
    operator fun get(kind: DraftKind): WorkoutDraft? = if (kind == DraftKind.NEW) new else edit
}
