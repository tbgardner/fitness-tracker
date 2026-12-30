@file:OptIn(ExperimentalResourceApi::class, ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.text.font.FontWeight
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.barlow_condensed_bold
import io.github.tbgardner.fitness.app.resources.barlow_condensed_semibold
import io.github.tbgardner.fitness.app.resources.inter_medium
import io.github.tbgardner.fitness.app.resources.inter_regular
import io.github.tbgardner.fitness.app.resources.inter_semibold
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.preloadFont

/** Whether the app's own fonts are loaded; until then the browser measures texts in a substitute font. */
@Composable
internal fun appFontsLoaded(): Boolean = listOf(
    preloadFont(Res.font.barlow_condensed_semibold, FontWeight.SemiBold),
    preloadFont(Res.font.barlow_condensed_bold, FontWeight.Bold),
    preloadFont(Res.font.inter_regular, FontWeight.Normal),
    preloadFont(Res.font.inter_medium, FontWeight.Medium),
    preloadFont(Res.font.inter_semibold, FontWeight.SemiBold),
).all { it.value != null }

/** Waits, in real time, until the app is drawn in its own fonts, so that what a test measures is what users see. */
internal suspend fun ComposeUiTest.awaitAppFonts(loaded: () -> Boolean) {
    repeat(500) {
        waitForIdle()
        if (loaded()) return
        withContext(Dispatchers.Default) { delay(10) }
    }
    error("the app's fonts are not loaded after 5 s")
}
