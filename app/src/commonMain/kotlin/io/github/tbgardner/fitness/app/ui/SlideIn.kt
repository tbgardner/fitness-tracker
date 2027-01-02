package io.github.tbgardner.fitness.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/** Whether a screen opened on top slides in from the right: on iPhones, as iOS does (UXD-010 §4); not on Android or the web. */
internal expect val slidesInFromRight: Boolean

/**
 * [content] slides in from the right when it is first shown, on the platforms that do so ([slidesInFromRight]) and unless the device
 * asks for less motion (UXD-010 §5 "Reduced motion"); otherwise it is simply there.
 */
@Composable
internal fun SlideIn(content: @Composable () -> Unit) {
    val slides = slidesInFromRight && !rememberReducedMotion()
    val progress = remember { Animatable(if (slides) 1f else 0f) }
    LaunchedEffect(Unit) { if (progress.value > 0f) progress.animateTo(0f, tween(durationMillis = SLIDE_MILLIS)) }
    Box(Modifier.graphicsLayer { translationX = size.width * progress.value }) { content() }
}

private const val SLIDE_MILLIS = 350
