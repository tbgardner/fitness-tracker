package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage

@Composable
internal actual fun rememberSecureTokenStorage(): SecureTokenStorage {
    val context = LocalContext.current.applicationContext
    return remember(context) { SecureTokenStorage(context) }
}
