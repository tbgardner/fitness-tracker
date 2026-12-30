@file:OptIn(ExperimentalTime::class, ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)

package io.github.tbgardner.fitness.app.rest

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import io.github.tbgardner.fitness.shared.api.RestSettingsDto
import io.github.tbgardner.fitness.shared.api.RestTimeInputDto
import io.github.tbgardner.fitness.shared.api.RestTimerInputDto
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.startRest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** The rest row at 360 dp: no text of it is cut with "10:00" or with "Rest over" (definition of done of PLAN-006/TASK-23). */
class RestRowFitTest {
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

    private fun SemanticsNode.layout(): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    private fun fits(restSeconds: Int, elapsedSeconds: Int, shown: String) = runComposeUiTest {
        val now = start + elapsedSeconds.seconds
        val clock = Fixed(now)
        val keeper = RestKeeper("u1", InMemoryTimerStore(), server, clock, CoroutineScope(Job()))
        val rest = startRest("w1", "back-squat", "Back Squat", 1, restSeconds, start)
        setContent {
            ProvideAppTheme {
                CompositionLocalProvider(LocalClock provides clock) {
                    // The window is 360 dp wide, with the screen's 8 dp at each side; the card adds 16 dp of padding.
                    Box(Modifier.width(344.dp)) { Card { RestRow(rest, keeper) } }
                }
            }
        }
        waitForIdle()
        val node = onNode(hasText(shown) and SemanticsMatcher("has a text layout") { it.layout() != null }).fetchSemanticsNode()
        val layout = checkNotNull(node.layout())
        assertEquals(shown, layout.layoutInput.text.text)
        // didOverflowWidth is not used: with softWrap off it compares the text with the space it was offered, not with the text's length.
        val needed = layout.getLineRight(0) - layout.getLineLeft(0)
        val offered = layout.layoutInput.constraints.maxWidth
        assertTrue(needed <= offered, "\"$shown\" needs $needed px of the $offered px it gets at 360 dp")
        assertEquals(1, layout.lineCount, "\"$shown\" stays on one line")
    }

    @Test
    fun `10-00 is not cut in the rest row at 360 dp`() = fits(restSeconds = 600, elapsedSeconds = 0, shown = "10:00")

    @Test
    fun `Rest over is not cut in the rest row at 360 dp`() = fits(restSeconds = 60, elapsedSeconds = 61, shown = "Rest over")
}
