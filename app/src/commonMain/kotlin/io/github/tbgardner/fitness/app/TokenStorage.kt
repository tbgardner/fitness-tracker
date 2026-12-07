package io.github.tbgardner.fitness.app

import androidx.compose.runtime.Composable
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage

/**
 * The platform's secure token storage of D-11 (PLAN-001/TASK-27): Android Keystore, iOS Keychain, on the web memory and
 * session storage. Each platform builds it its own way (Android needs the app's `Context`), so it is created here.
 */
@Composable
internal expect fun rememberSecureTokenStorage(): SecureTokenStorage
