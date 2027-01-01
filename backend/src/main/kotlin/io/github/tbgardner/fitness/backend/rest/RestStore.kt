package io.github.tbgardner.fitness.backend.rest

import kotlin.time.Instant

/** The rest settings of one user as they are kept (ARCH-006 §5.2): whether the rest timer is on, and the own rest times by exercise id. */
data class KeptRest(val timerOn: Boolean, val own: Map<String, Int>)

/** How a keep ended. Only [KEPT] stored anything. */
enum class KeepResult { KEPT, NEWER_KEPT, NO_PROFILE }

interface RestStore {
    /** Everything kept for [userId], read consistently (ARCH-006 AP-1). An account that never changed anything has the timer off and no own times. */
    fun read(userId: String): KeptRest

    /**
     * Keeps the timer setting unless a newer one is kept; the user's profile must exist (ARCH-006 AP-2, ARCH-001 §9
     * "Deleted accounts").
     */
    fun keepTimer(userId: String, on: Boolean, changedAt: Instant): KeepResult

    /** Keeps the own rest time of [exerciseId] by the same rule as [keepTimer]. */
    fun keepTime(userId: String, exerciseId: String, seconds: Int, changedAt: Instant): KeepResult
}
