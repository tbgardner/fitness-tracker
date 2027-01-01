package io.github.tbgardner.fitness.app.workouts

import io.github.tbgardner.fitness.shared.validation.addSetViolation

/**
 * Where "Next field" of the keyboard bar goes (ARCH-010 D-3, CP-010/US-5.AC-1, AC-3): the field [reps] of [set] in [entry]. A null [set]
 * is the set that leaving the weight adds (the last set is complete and the exercise has room): it exists once the field was left.
 */
internal data class NextField(val entry: ExerciseDraft, val set: SetDraft?, val reps: Boolean)

/** The first field of the set with nothing in it: the reps, else the weight; null when both have something. */
internal fun SetDraft.firstEmptyField(): Boolean? = when {
    reps.isBlank() -> true
    weight.isBlank() -> false
    else -> null
}

/**
 * The field "Next field" goes to from [from], or null when there is none and the icon is disabled. From the reps: the weight of the same
 * set. From the weight: the reps of the next set, which leaving the weight may add; after the last set, the first empty field of the
 * next exercise below that has one, whether it is open or closed. Only the order of [draft] counts, not what is open.
 */
internal fun nextField(draft: WorkoutDraft, from: SetField): NextField? {
    val entry = from.entry
    val at = entry.sets.indexOf(from.set)
    if (at < 0) return null
    if (from.reps) return NextField(entry, from.set, reps = false)
    entry.sets.getOrNull(at + 1)?.let { return NextField(entry, it, reps = true) }
    val index = draft.exercises.indexOf(entry)
    if (index < 0) return null
    // Leaving the weight of the last set adds the next one (draft.addNextSet), so there is a set to go to.
    if (from.set.isComplete && addSetViolation(index, entry.sets.size) == null) return NextField(entry, null, reps = true)
    for (below in draft.exercises.drop(index + 1)) {
        for (set in below.sets) {
            val reps = set.firstEmptyField() ?: continue
            return NextField(below, set, reps)
        }
    }
    return null
}
