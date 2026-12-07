package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.Modifier

/**
 * Names a text field [label] where the platform does not take the name from the label drawn in the field: the web. On
 * Android and iOS the drawn label names it, and a content description would be read instead of what the field holds.
 */
internal expect fun Modifier.fieldName(label: String): Modifier
