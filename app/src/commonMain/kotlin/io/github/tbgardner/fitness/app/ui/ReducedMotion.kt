package io.github.tbgardner.fitness.app.ui

import androidx.compose.runtime.Composable

/** The device asks for less motion (UXD-005 §5 "Saving"): the saving ring then stands still. */
@Composable
internal expect fun rememberReducedMotion(): Boolean
