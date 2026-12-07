package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage

@Composable
internal actual fun rememberSecureTokenStorage(): SecureTokenStorage = remember { SecureTokenStorage() }
