package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * A request from the platform to open the workout: the tap on a rest alert (ARCH-006 D-3, CP-006/US-5.AC-2). It carries no data. It
 * stays pending until the signed-in shell takes it, so a tap that starts the app (nothing is shown yet) is not lost.
 */
class OpenWorkoutRequest {
    var pending: Boolean by mutableStateOf(false)
        private set

    fun request() {
        pending = true
    }

    fun consume() {
        pending = false
    }
}

/** The platform's request to open the workout; none by default. */
internal val LocalOpenWorkoutRequest = compositionLocalOf<OpenWorkoutRequest?> { null }
