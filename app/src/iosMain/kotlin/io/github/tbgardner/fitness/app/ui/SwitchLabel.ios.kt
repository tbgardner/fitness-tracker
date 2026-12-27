package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription

internal actual fun SemanticsPropertyReceiver.switchLabel(label: String, on: Boolean) {
    contentDescription = label
}
