package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.semantics.SemanticsPropertyReceiver

/**
 * Names a control that is on or off with [label]. On Android and iOS the system says the state itself. Compose passes no state on to a
 * web page (1.10.3 writes neither `aria-checked` nor `aria-pressed`), so there the name ends with ", on" or ", off".
 */
internal expect fun SemanticsPropertyReceiver.switchLabel(label: String, on: Boolean)
