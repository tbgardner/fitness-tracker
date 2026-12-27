package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyReceiver

internal actual fun SemanticsPropertyReceiver.switchLabel(label: String, on: Boolean) {
    // Compose joins the parts with ", " in the page's aria-label.
    this[SemanticsProperties.ContentDescription] = listOf(label, if (on) "on" else "off")
}
