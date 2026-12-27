package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.AuthenticationServices.ASPresentationAnchor
import platform.AuthenticationServices.ASWebAuthenticationPresentationContextProvidingProtocol
import platform.AuthenticationServices.ASWebAuthenticationSession
import platform.AuthenticationServices.ASWebAuthenticationSessionErrorCodeCanceledLogin
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIWindow
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * The iOS provider sheet (PLAN-004/TASK-33, ARCH-004 D-7): `ASWebAuthenticationSession` with the callback scheme `fiare`, not
 * ephemeral, so that the system remembers Apple's and Google's own sign-in. The system asks the user's consent first (it names
 * Fiare's sign-in address); cancelling that alert, like closing the sheet, ends with `ASWebAuthenticationSessionErrorCodeCanceledLogin`,
 * which is [ProviderSheetResult.Closed]. Any other error, or a session that does not start, is [ProviderSheetResult.CouldNotOpen].
 */
@OptIn(ExperimentalForeignApi::class)
internal class WebAuthenticationSheet : ProviderSheet {
    // ASWebAuthenticationSession keeps its presentation context provider weakly, and the session must outlive `open`'s start.
    private val anchorProvider = AnchorProvider()
    private var session: ASWebAuthenticationSession? = null

    override suspend fun open(address: String): ProviderSheetResult {
        val url = NSURL.URLWithString(address) ?: return ProviderSheetResult.CouldNotOpen
        return suspendCancellableCoroutine { continuation ->
            val started =
                ASWebAuthenticationSession(
                    uRL = url,
                    callbackURLScheme = CALLBACK_SCHEME,
                    completionHandler = { callbackUrl: NSURL?, error: NSError? ->
                        session = null
                        val result =
                            when {
                                callbackUrl?.absoluteString != null -> ProviderSheetResult.Callback(callbackUrl.absoluteString!!)
                                error?.code == ASWebAuthenticationSessionErrorCodeCanceledLogin -> ProviderSheetResult.Closed
                                else -> ProviderSheetResult.CouldNotOpen
                            }
                        if (continuation.isActive) continuation.resume(result)
                    },
                )
            started.presentationContextProvider = anchorProvider
            started.prefersEphemeralWebBrowserSession = false
            session = started
            continuation.invokeOnCancellation { started.cancel() }
            if (!started.start()) {
                session = null
                if (continuation.isActive) continuation.resume(ProviderSheetResult.CouldNotOpen)
            }
        }
    }

    private class AnchorProvider :
        NSObject(),
        ASWebAuthenticationPresentationContextProvidingProtocol {
        override fun presentationAnchorForWebAuthenticationSession(session: ASWebAuthenticationSession): ASPresentationAnchor =
            UIApplication.sharedApplication.keyWindow ?: UIWindow()
    }

    private companion object {
        const val CALLBACK_SCHEME = "fiare"
    }
}
