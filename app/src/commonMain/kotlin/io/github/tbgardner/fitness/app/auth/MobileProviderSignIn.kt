package io.github.tbgardner.fitness.app.auth

import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import io.github.tbgardner.fitness.shared.auth.ProviderSignIn

/** The callback address of the Android and iOS apps (ARCH-004 D-7), used when the build gives no `fitness.redirectUrl`. */
internal const val MOBILE_REDIRECT_ADDRESS = "fiare://auth/callback"

/**
 * The call behind the two provider buttons on Android and iOS (PLAN-004/TASK-33, ARCH-004 §3.1 "The provider sheet", D-7): begins
 * the sign-in, opens its address in the platform's [sheet] and maps what the sheet returns, the same way for every platform:
 * a callback goes to `completeProviderSignIn`, *Closed* is [AuthError.ProviderCancelled], *CouldNotOpen* is
 * [AuthError.ProviderFailed]. The screen the user started from shows the message of either (UXD-004 §3), so cancel and failure
 * end where they began. A failure of `beginProviderSignIn` itself reaches the caller, which shows a failed sign-in.
 */
internal fun mobileProviderSignInLauncher(providerSignIn: ProviderSignIn, sheet: ProviderSheet): ProviderSignInLauncher =
    ProviderSignInLauncher { provider ->
        val address = providerSignIn.beginProviderSignIn(provider).address
        when (val result = sheet.open(address)) {
            is ProviderSheetResult.Callback -> providerSignIn.completeProviderSignIn(result.address)
            ProviderSheetResult.Closed -> AuthResult.Failure(AuthError.ProviderCancelled)
            ProviderSheetResult.CouldNotOpen -> AuthResult.Failure(AuthError.ProviderFailed)
        }
    }

/**
 * The sign-in start page of ARCH-004 D-11 and §3.1: `https://<web host>/sign-in-start.html`, where the web host is [authDomain]
 * without its leading `auth.`. Null when [authDomain] doesn't start with `auth.` (the local fake of the test harness): the
 * authorize address is then opened directly.
 */
fun signInStartPage(authDomain: String): String? = authDomain.takeIf {
    it.startsWith("auth.") && it.length > "auth.".length
}?.let { "https://${it.removePrefix("auth.")}/sign-in-start.html" }
