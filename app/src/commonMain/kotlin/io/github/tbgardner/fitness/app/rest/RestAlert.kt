@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.compositionLocalOf
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Whether alerts for the end of a rest are possible (ARCH-006 §3.1). */
enum class RestAlertState {
    NotAsked,
    Allowed,
    Refused,

    /** Android: allowed, but the phone may deliver the alert late (ARCH-006 D-3). */
    AllowedMaybeLate,

    /** The web. */
    NotAvailable,
}

/**
 * The rest alert (ARCH-006 §3.1): one interface with a part per platform, handed to the app like the provider sheet. It alerts
 * the user that a rest has ended while the app is not on screen. Nothing of it is logged (ARCH-006 §9).
 */
interface RestAlert {
    /** Whether alerts are not asked, allowed, refused, allowed but possibly late, or not available. */
    suspend fun state(): RestAlertState

    /** Shows the phone's question and returns the new state. */
    suspend fun ask(): RestAlertState

    /** Schedules an alert for [endsAt] that names [exerciseName]; it replaces the alert scheduled before. */
    suspend fun schedule(endsAt: Instant, exerciseName: String)

    /** Nothing is scheduled, and a shown alert is removed. */
    suspend fun cancel()

    /** Opens the phone's settings page for the state above. */
    suspend fun openSettings()

    /** Vibrates once. */
    fun vibrate()
}

/** The rest alert of a platform that has none, and the default: it does nothing and says "not available". */
object UnavailableRestAlert : RestAlert {
    override suspend fun state(): RestAlertState = RestAlertState.NotAvailable

    override suspend fun ask(): RestAlertState = RestAlertState.NotAvailable

    override suspend fun schedule(endsAt: Instant, exerciseName: String) = Unit

    override suspend fun cancel() = Unit

    override suspend fun openSettings() = Unit

    override fun vibrate() = Unit
}

/** The rest alert of the app, for the rest keeper of ARCH-006 §3.1 and the screens. */
internal val LocalRestAlert = compositionLocalOf<RestAlert> { UnavailableRestAlert }
