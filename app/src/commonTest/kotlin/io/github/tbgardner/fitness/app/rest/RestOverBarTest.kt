@file:OptIn(ExperimentalTime::class, ExperimentalTestApi::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The bar of an over rest on the screens that are not the workout (PLAN-006/TASK-30): nothing while the rest runs, one button after. */
class RestOverBarTest {
    private val start = Instant.parse("2026-12-28T16:00:00Z")

    private class Fixed(val at: Instant) : Clock {
        override fun now() = at
    }

    private val settings = RestSettingsDto(true, emptyMap(), 60, emptyMap())
    private val server = object : RestServer {
        override suspend fun settings() = settings

        override suspend fun setTimer(input: RestTimerInputDto) = settings

        override suspend fun setTime(exerciseId: String, input: RestTimeInputDto) = settings
    }

    private fun bar(elapsedSeconds: Int, check: ComposeUiTest.(opened: () -> Int) -> Unit) = runComposeUiTest {
        val clock = Fixed(start + elapsedSeconds.seconds)
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, clock, CoroutineScope(Job()))
        keeper.start("w1", "back-squat", "Back Squat", 1, start)
        var opened = 0
        setContent {
            ProvideAppTheme { CompositionLocalProvider(LocalClock provides clock) { RestOverBar(keeper, onOpen = { opened++ }) } }
        }
        waitForIdle()
        check { opened }
    }

    @Test
    fun `while the rest runs the bar shows nothing`() = bar(elapsedSeconds = 30) {
        onAllNodes(hasText("Rest over")).assertCountEquals(0)
        onAllNodes(hasText("0:30")).assertCountEquals(0)
    }

    @Test
    fun `once the rest is over the bar is one button that opens the workout`() = bar(elapsedSeconds = 700) { opened ->
        onAllNodes(hasText("Rest over") and hasClickAction()).assertCountEquals(1)
        onAllNodes(hasText("Restart")).assertCountEquals(0)
        onNode(hasText("Rest over") and hasClickAction()).performClick()
        assertEquals(1, opened())
    }
}
