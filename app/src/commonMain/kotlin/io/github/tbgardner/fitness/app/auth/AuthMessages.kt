package io.github.tbgardner.fitness.app.auth

import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_account_exists
import io.github.tbgardner.fitness.app.resources.auth_error_expired_code
import io.github.tbgardner.fitness.app.resources.auth_error_invalid_code
import io.github.tbgardner.fitness.app.resources.auth_error_invalid_credentials
import io.github.tbgardner.fitness.app.resources.auth_error_network
import io.github.tbgardner.fitness.app.resources.auth_error_password_rule
import io.github.tbgardner.fitness.app.resources.auth_error_provider_cancelled
import io.github.tbgardner.fitness.app.resources.auth_error_provider_failed
import io.github.tbgardner.fitness.app.resources.auth_error_too_many_attempts
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.auth_info_session_expired
import io.github.tbgardner.fitness.shared.auth.AuthError
import org.jetbrains.compose.resources.StringResource

/** The message resource of each auth error (DES-001 §3.1 "Message resources"). */
internal val AuthError.message: StringResource
    get() = when (this) {
        AuthError.InvalidCredentials -> Res.string.auth_error_invalid_credentials
        AuthError.AccountExists -> Res.string.auth_error_account_exists
        AuthError.PasswordRule -> Res.string.auth_error_password_rule
        AuthError.InvalidCode -> Res.string.auth_error_invalid_code
        AuthError.ExpiredCode -> Res.string.auth_error_expired_code
        AuthError.TooManyAttempts -> Res.string.auth_error_too_many_attempts
        AuthError.SessionExpired -> Res.string.auth_info_session_expired
        AuthError.Network -> Res.string.auth_error_network
        AuthError.Unexpected -> Res.string.auth_error_unexpected
        AuthError.ProviderCancelled -> Res.string.auth_error_provider_cancelled
        AuthError.ProviderFailed -> Res.string.auth_error_provider_failed
    }
