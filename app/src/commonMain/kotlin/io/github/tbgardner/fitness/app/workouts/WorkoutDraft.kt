@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutExerciseInputDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.draft.DraftSet
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import io.github.tbgardner.fitness.shared.model.PerformedAt
import io.github.tbgardner.fitness.shared.model.WorkoutSet
import io.github.tbgardner.fitness.shared.rest.isCurrent
import io.github.tbgardner.fitness.shared.rest.keepSetTimes
import io.github.tbgardner.fitness.shared.validation.addExerciseViolation
import io.github.tbgardner.fitness.shared.validation.addSetViolation
import io.github.tbgardner.fitness.shared.validation.isEmptySet
import io.github.tbgardner.fitness.shared.validation.isValidReps
import io.github.tbgardner.fitness.shared.validation.isValidWeight
import io.github.tbgardner.fitness.shared.validation.setsToSave
import io.github.tbgardner.fitness.shared.validation.validatePerformedAt
import io.github.tbgardner.fitness.shared.validation.withFirstDropOff
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

// What the user has entered on the log-workout screen (SPEC-001/US-4), kept as typed, so that nothing is lost or rewritten
// when saving fails (US-4.AC-7). The business rules are the shared validators' (DES-001 §7, D-1).

private val DATE_TIME_FORMAT = Regex("""(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2})""")
private val WHOLE_NUMBER = Regex("""\d+""")

// Up to 2 decimals, checked on the text (SPEC-001/BR-4). A comma is read as the decimal point: some keyboards offer only it.
private val WEIGHT_NUMBER = Regex("""\d+([.,]\d{0,2})?|[.,]\d{1,2}""")

/** The reps typed in [text], or null when it is not a whole number from 1 to 100 (SPEC-001/BR-4). */
internal fun repsOf(text: String): Int? = text.trim().takeIf(WHOLE_NUMBER::matches)?.toIntOrNull()?.takeIf { isValidReps(it) }

/** The weight in kg typed in [text], or null when it is not a number SPEC-001/BR-4 allows. */
internal fun weightOf(text: String, bodyweight: Boolean = false): Double? =
    text.trim().takeIf(WEIGHT_NUMBER::matches)?.replace(',', '.')?.toDoubleOrNull()?.takeIf { isValidWeight(it, bodyweight) }

/** The "Date and time" field's text, "yyyy-MM-dd HH:mm" (DES-001 §3.2). */
internal fun dateTimeText(dateTime: LocalDateTime): String {
    fun Int.pad(length: Int = 2) = toString().padStart(length, '0')
    return with(dateTime) { "${year.pad(4)}-${(month.ordinal + 1).pad()}-${day.pad()} ${hour.pad()}:${minute.pad()}" }
}

/**
 * One set as typed. A set of a [bodyweight] exercise starts with added weight 0, which that kind accepts (CP-005/BR-2,
 * ARCH-005 D-3); any other weight must be above 0.
 */
internal class SetDraft(val bodyweight: Boolean = false) {
    var reps by mutableStateOf("")
    var weight by mutableStateOf(if (bodyweight) "0" else "")

    /** The set is a drop of the set before it (CP-005/BR-5, ARCH-005 D-2). Only sets from the second on offer the button. */
    var drop by mutableStateOf(false)

    /** The set is finished (ARCH-006 D-2): marked once, when its field was left in a current workout; a set that is added is not. */
    var finished by mutableStateOf(false)

    /** The set time (ARCH-006 D-7): in whole seconds, only for a set finished with the rest timer on; kept when the set is corrected. */
    var finishedAt by mutableStateOf<Instant?>(null)

    /** A save was tried with this set on screen: from then on an empty field shows its error too. */
    var saveTried by mutableStateOf(false)

    /** The set as the shared rules read it (CP-005/BR-3): added weight 0 on a bodyweight set with no reps is no weight. */
    fun asDraft(): DraftSet = DraftSet(reps, if (reps.isBlank() && bodyweight && weightOf(weight, true) == 0.0) "" else weight, drop)

    /** No reps and no weight (for a bodyweight set: no added weight either): the set is left out when saving (CP-005/BR-3). */
    val isEmpty: Boolean get() = isEmptySet(asDraft())

    /** The last set is complete when it would be saved as typed: the next set may then appear (CP-005/US-2.AC-1, AC-2). */
    val isComplete: Boolean get() = toSet() != null

    val repsError: Boolean get() = !isEmpty && (saveTried || reps.isNotBlank()) && repsOf(reps) == null

    val weightError: Boolean get() = !isEmpty && (saveTried || weight.isNotBlank()) && weightOf(weight, bodyweight) == null

    fun toSet(): SetDto? {
        val reps = repsOf(reps) ?: return null
        val weight = weightOf(weight, bodyweight) ?: return null
        return SetDto(reps, weight, drop, finishedAt)
    }
}

/** A workout exercise being entered; the position of a set in [sets] is its number. */
internal class ExerciseDraft(val exercise: ExerciseDto) {
    val sets = mutableStateListOf<SetDraft>()

    /** The sets to save: the empty ones left out, by the shared function (CP-005/BR-3); numbered 1…n by their place. */
    fun setsToSave(): List<SetDraft> {
        val kept = setsToSave(sets.map(SetDraft::asDraft)).size
        return sets.filterNot { it.isEmpty }.also { check(it.size == kept) }
    }

    /** The drop marks of [setsToSave], by the shared function: the first set kept has none (ARCH-005 D-2). */
    fun dropsToSave(): List<Boolean> = setsToSave(sets.map(SetDraft::asDraft)).map { it.drop }

    /**
     * Removes [set]; the marks are put right by the shared function, so a set that becomes the first is no drop (CP-005/US-5.AC-5, AC-6).
     * Returns what "Undo" needs to put exactly that back (ARCH-010 D-5), or null when [set] is not in the exercise.
     */
    fun removeSet(set: SetDraft): RemovedSet? {
        val index = sets.indexOf(set)
        if (index < 0) return null
        val heir = sets.getOrNull(index + 1)
        val removed = RemovedSet(set, index, heir, heir?.drop ?: false)
        sets.remove(set)
        val first = sets.firstOrNull() ?: return removed
        // Only the marks are read: the reps and weight here are placeholders for the shared function's sets.
        val marks = withFirstDropOff(sets.map { WorkoutSet(1, 1.0, it.drop) })
        first.drop = marks.first().drop
        return removed
    }

    /**
     * "Undo" of [removeSet] (ARCH-010 D-5): the set itself, with its times and marks, goes back to its old place, or to the end when the
     * exercise is shorter now. The mark the set after it lost by becoming the first comes back with it, when it still follows it.
     */
    fun restoreSet(removed: RemovedSet) {
        val at = removed.index.coerceAtMost(sets.size)
        sets.add(at, removed.set)
        removed.heir?.takeIf { sets.getOrNull(at + 1) === it }?.drop = removed.heirDrop
    }
}

/**
 * A set taken out of an exercise, with what "Undo" needs (ARCH-010 D-5): the set itself (its reps, weight, drop mark and set time), its
 * place [index], and the set [heir] that followed it with its drop mark as it was, which the removal may have cleared.
 */
internal class RemovedSet(val set: SetDraft, val index: Int, val heir: SetDraft?, val heirDrop: Boolean)

/** An exercise taken out of a workout, with what "Undo" needs (ARCH-010 D-5): the exercise with its sets, its place and whether it was open. */
internal class RemovedExercise(val entry: ExerciseDraft, val index: Int, val wasOpen: Boolean)

/**
 * The moment a new workout starts at (CP-001/US-4.AC-2, CP-002/US-3.AC-2): [now], or, when [day] is a past day of the calendar,
 * that day at the time of now, with the offset the zone had then. A workout can't be dated in the future (CP-001/BR-10), so a
 * future [day] gives [now].
 */
internal fun newWorkoutMoment(day: LocalDate?, now: Instant, timeZone: TimeZone): Instant {
    val local = now.toLocalDateTime(timeZone)
    return if (day == null || day >= local.date) now else LocalDateTime(day, local.time).toInstant(timeZone)
}

/**
 * A new workout. Its date and time is the moment it starts at, [openedAt], in [timeZone] (SPEC-001/US-4.AC-2, DES-001 D-8).
 * A saved workout opened for viewing or editing ([saved], SPEC-001/US-8.AC-4) starts with its own date and time and offset.
 */
internal class WorkoutDraft(
    val openedAt: Instant,
    private val timeZone: TimeZone,
    private val saved: PerformedAt? = null,
    /** The id the workout is saved under, made when the draft is made and kept with it (ARCH-005 D-1). */
    @OptIn(ExperimentalUuidApi::class) val id: String = Uuid.random().toString(),
) {
    private val openedText = dateTimeText(saved?.dateTime ?: openedAt.toLocalDateTime(timeZone))

    /** The draft equals its start: no exercise, and the date and time as it was opened. Nothing is kept for it (CP-005/US-1.AC-3). */
    val isAtStart: Boolean get() = exercises.isEmpty() && dateTime == openedText

    var dateTime by mutableStateOf(openedText)

    val exercises = mutableStateListOf<ExerciseDraft>()

    /**
     * The one open exercise of the phone layout, or null when none is (ARCH-010 D-4, CP-010/US-8). Opening is no change to the
     * workout: nothing here marks it as changed. The wide layout ignores it and shows every exercise open.
     */
    var openEntry by mutableStateOf<ExerciseDraft?>(null)

    /**
     * The entry of [exercise]: the one already there (SPEC-001/BR-8, US-4.AC-6), else a new last one. Either one is opened
     * (CP-010/US-8.AC-1). Null when the workout is full and nothing was added (BR-11, US-4.AC-10).
     */
    fun addExercise(exercise: ExerciseDto): ExerciseDraft? {
        exercises.firstOrNull { it.exercise.id == exercise.id }?.let { return it.also { entry -> openEntry = entry } }
        if (addExerciseViolation(exercises.size) != null) return null
        return ExerciseDraft(exercise).also {
            exercises += it
            openEntry = it
        }
    }

    /** A saved workout starts as an overview, open only when it has one exercise (ARCH-010 D-4, CP-010/US-8.AC-3). */
    fun openOnlyExercise() {
        openEntry = exercises.singleOrNull()
    }

    /**
     * Whether "Undo" of a set removed from [entry] is still possible (ARCH-010 D-5): the exercise is still in the workout and has
     * room for a set (50 sets, CP-001/BR-11).
     */
    fun canRestoreSet(entry: ExerciseDraft): Boolean {
        val at = exercises.indexOf(entry)
        return at >= 0 && addSetViolation(at, entry.sets.size) == null
    }

    /**
     * Removes [entry] from the workout (ARCH-010 D-5). Returns what "Undo" needs to put it back: the exercise itself with its sets, its
     * place and whether it was the open one; null when it is not in the workout.
     */
    fun removeExercise(entry: ExerciseDraft): RemovedExercise? {
        val index = exercises.indexOf(entry)
        if (index < 0) return null
        val wasOpen = openEntry === entry
        exercises.removeAt(index)
        // The open exercise is removed: the others stay closed (CP-010/US-8, edge cases).
        if (wasOpen) openEntry = null
        return RemovedExercise(entry, index, wasOpen)
    }

    /**
     * Whether "Undo" of a removed exercise is still possible (ARCH-010 D-5): it was not added again, and the workout has room for it
     * (40 exercises, CP-001/BR-8, BR-11).
     */
    fun canRestoreExercise(removed: RemovedExercise): Boolean =
        exercises.none { it === removed.entry || it.exercise.id == removed.entry.exercise.id } &&
            addExerciseViolation(exercises.size) == null

    /**
     * "Undo" of [removeExercise]: the exercise goes back to its old place, or to the end when the workout is shorter now, with its
     * sets, and open if it was open.
     */
    fun restoreExercise(removed: RemovedExercise) {
        exercises.add(removed.index.coerceAtMost(exercises.size), removed.entry)
        if (removed.wasOpen) openEntry = removed.entry
    }

    /** Adds a set to [entry]; false when it is full and nothing was added (SPEC-001/BR-11, US-4.AC-11). */
    fun addSet(entry: ExerciseDraft): Boolean {
        if (addSetViolation(exercises.indexOf(entry), entry.sets.size) != null) return false
        entry.sets += SetDraft(entry.exercise.bodyweight)
        return true
    }

    /**
     * The next set after [set] was left (CP-005/US-2.AC-1 to AC-5): an empty set below the last one when [set] is the last, it is
     * complete and the exercise has fewer than 50 sets. Silent at 50: no message. False when nothing was added.
     */
    fun addNextSet(entry: ExerciseDraft, set: SetDraft): Boolean {
        if (entry.sets.lastOrNull() !== set || !set.isComplete) return false
        return addSet(entry)
    }

    /**
     * A field of [set] was left (ARCH-006 D-2, CP-006/BR-1): in a current workout, a set that is complete and not yet finished is
     * marked finished, and with the rest timer on ([timerOn]) it also gets its set time, [now] in whole seconds. A set that is
     * finished already, or a workout that is not current, is left as it is. True when the set was marked.
     */
    fun finishSet(set: SetDraft, now: Instant, timerOn: Boolean): Boolean {
        if (set.finished || !set.isComplete) return false
        val at = performedAt() ?: return false
        if (!isCurrent(at.instant, now)) return false
        set.finished = true
        if (timerOn) set.finishedAt = Instant.fromEpochSeconds(now.epochSeconds)
        return true
    }

    /**
     * The moment the "Date and time" field names, with the zone's offset at that moment (D-8), or null when its text is not
     * a date and time.
     */
    fun performedAt(): PerformedAt? {
        val text = dateTime.trim()
        val parts = DATE_TIME_FORMAT.matchEntire(text)?.destructured ?: return null
        val (year, month, day, hour, minute) = parts
        val local =
            try {
                LocalDateTime(year.toInt(), month.toInt(), day.toInt(), hour.toInt(), minute.toInt())
            } catch (e: IllegalArgumentException) {
                return null
            }
        // The untouched default keeps the offset of the moment it was taken from: when clocks go back, a local time happens twice.
        if (text == openedText && saved != null) return saved
        val moment = if (text == openedText) openedAt else local.toInstant(timeZone)
        return PerformedAt(local, timeZone.offsetAt(moment))
    }

    /** What stops saving at [now]; empty when [toInput] can be sent. The sets' own errors show at their fields. */
    fun problems(now: Instant): List<WorkoutProblem> {
        val problems = mutableListOf<WorkoutProblem>()
        val performedAt = performedAt()
        if (performedAt == null) {
            problems += WorkoutProblem.InvalidDateTime
        } else if (validatePerformedAt(performedAt, now, Duration.ZERO) != null) {
            problems += WorkoutProblem.FutureDate
        }
        if (exercises.isEmpty()) problems += WorkoutProblem.NoExercises
        exercises.filter { it.setsToSave().isEmpty() }.forEach { problems += WorkoutProblem.NoSets(it.exercise.name) }
        if (exercises.any { entry -> entry.setsToSave().any { it.toSet() == null } }) problems += WorkoutProblem.InvalidSet
        return problems
    }

    /** The request of createWorkout, or null while something entered is not valid. */
    fun toInput(applyRule: Boolean = true): WorkoutInputDto? {
        val performedAt = performedAt() ?: return null
        val entries =
            exercises.map { entry ->
                val kept = entry.setsToSave()
                val drops = entry.dropsToSave()
                val sets = kept.mapIndexedNotNull { index, set -> set.toSet()?.copy(drop = drops[index]) }
                if (sets.size != kept.size) return null
                WorkoutExerciseInputDto(entry.exercise.id, sets)
            }
        // The shared rule decides whether the set times are kept (ARCH-006 D-7, CP-006/BR-1).
        val input = WorkoutInputDto(performedAt, entries)
        return if (applyRule) keepSetTimes(input) else input
    }
}

/** The draft of a saved [workout], opened for viewing or editing (SPEC-001/US-8.AC-4), with its sets as saved. */
internal fun savedWorkoutDraft(workout: WorkoutDto, openedAt: Instant, timeZone: TimeZone): WorkoutDraft {
    // It keeps the saved workout's id: the changes to it are kept under that id (CP-005/US-1.AC-5).
    val draft = WorkoutDraft(openedAt, timeZone, workout.performedAt, id = workout.id)
    workout.exercises.forEach { saved ->
        // Only the id and the name of the exercise are used by the screen; the rest of the exercise is not in a workout.
        val exercise = ExerciseDto(
            id = saved.exerciseId,
            name = saved.exerciseName,
            mainMuscleGroup = saved.mainMuscleGroup,
            secondaryMuscleGroup = null,
            source = ExerciseSource.CATALOGUE,
            bodyweight = saved.bodyweight,
        )
        val entry = ExerciseDraft(exercise)
        saved.sets.forEach { set ->
            entry.sets += SetDraft(exercise.bodyweight).apply {
                reps = set.reps.toString()
                drop = set.drop
                // The times the workout was opened with are sent again (ARCH-006 D-7, CP-006/US-7.AC-6).
                finishedAt = set.finishedAt
                weight = set.weightKg.let { if (it == it.toLong().toDouble()) it.toLong().toString() else it.toString() }
            }
        }
        draft.exercises += entry
    }
    draft.openOnlyExercise()
    return draft
}

/** Why a workout can't be saved. */
internal sealed interface WorkoutProblem {
    data object InvalidDateTime : WorkoutProblem

    data object FutureDate : WorkoutProblem

    data object NoExercises : WorkoutProblem

    data class NoSets(val exerciseName: String) : WorkoutProblem

    /** A set's reps or weight is missing or not allowed; its field says so. */
    data object InvalidSet : WorkoutProblem
}
