@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.shared.rest

import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.model.InstantIso8601Serializer
import kotlinx.serialization.Serializable
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

// The timer store of ARCH-006 §3.1, D-1 and D-5.

/** A change of the timer's state that the server hasn't confirmed (D-5). */
@Serializable
data class PendingTimer(
    val on: Boolean,
    @Serializable(with = InstantIso8601Serializer::class)
    val changedAt: Instant,
)

/** A change of an exercise's own rest time that the server hasn't confirmed (D-5). */
@Serializable
data class PendingRestTime(
    val seconds: Int,
    @Serializable(with = InstantIso8601Serializer::class)
    val changedAt: Instant,
)

/** The changes the server hasn't confirmed: the timer's state and own rest times by exercise id. */
@Serializable
data class PendingRestChanges(val timer: PendingTimer? = null, val times: Map<String, PendingRestTime> = emptyMap())

/**
 * What the device keeps for one account (ARCH-006 §3.1): the last [settings] the server answered, the [pending] changes, and the
 * one [rest] of the account on this device, or none.
 */
data class UserTimer(val settings: RestSettingsDto? = null, val pending: PendingRestChanges = PendingRestChanges(), val rest: Rest? = null)

/**
 * The timer store (ARCH-006 §3.1), per user id, in app-private storage beside the drafts. It never throws for the caller: a write
 * that fails is lost without a message, and a document with an unknown format or that can't be read is ignored and removed. Nothing
 * of it is logged (ARCH-006 §9).
 *
 * One flag belongs to the device and not to an account: whether Fiare has asked for notifications (D-4). [clear] keeps it.
 */
interface TimerStore {
    /** The kept timer data of [userId]; empty when there is none. */
    suspend fun read(userId: String): UserTimer

    /** Replaces everything kept for [userId]. */
    suspend fun write(userId: String, timer: UserTimer)

    /** Nothing of [userId] is left on the device. The device flag stays. */
    suspend fun clear(userId: String)

    /** Whether Fiare has asked for notifications on this device. */
    suspend fun notificationsAsked(): Boolean

    suspend fun setNotificationsAsked(asked: Boolean)
}

/** For tests: timer data kept in memory. */
class InMemoryTimerStore : TimerStore {
    private val timers = mutableMapOf<String, UserTimer>()
    private var asked = false

    override suspend fun read(userId: String): UserTimer = timers[userId] ?: UserTimer()

    override suspend fun write(userId: String, timer: UserTimer) {
        if (timer == UserTimer()) timers.remove(userId) else timers[userId] = timer
    }

    override suspend fun clear(userId: String) {
        timers.remove(userId)
    }

    override suspend fun notificationsAsked(): Boolean = asked

    override suspend fun setNotificationsAsked(asked: Boolean) {
        this.asked = asked
    }
}
