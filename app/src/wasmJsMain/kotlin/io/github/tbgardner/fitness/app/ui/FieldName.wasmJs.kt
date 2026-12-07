package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal actual fun Modifier.fieldName(label: String): Modifier = semantics { contentDescription = label }
