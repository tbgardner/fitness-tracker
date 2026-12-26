package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.InMemoryPendingProviderSignInStorage
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import io.github.tbgardner.fitness.shared.auth.ProviderSignIn
import io.github.tbgardner.fitness.shared.auth.ProviderSignInConfig
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlin.test.fail

/** The address the mobile clients return to (ARCH-004 D-7). */
const val MOBILE_REDIRECT_URI = "fiare://auth/callback"

/** The stand-in's identity providers in the dev pool (ARCH-004 D-8). */
val STAND_IN_PROVIDER_NAMES = mapOf(SignInProvider.Apple to "TestApple", SignInProvider.Google to "TestGoogle")

/** The user name prefixes Cognito makes for them (ARCH-004 D-8). */
val STAND_IN_USER_NAME_PREFIX = mapOf(SignInProvider.Apple to "TestApple_", SignInProvider.Google to "TestGoogle_")

/**
 * The [ProviderSheet] of the harness: a redirect follower (ARCH-004 §3.1 "The provider sheet"). `open` follows Cognito's redirects
 * to the stand-in's page, fills it for the account of the sign-in in progress (the way a provider that remembers the user answers
 * the silent retry of D-3 without asking again) and returns the callback address.
 */
class RedirectFollowerSheet(private val driver: StandInPageDriver) : ProviderSheet {
    /** Set by [ProviderApp] before each sign-in. */
    var account: StandInAccount? = null
    var action: PageAction = PageAction.SIGN_IN

    /** The addresses opened through the sheet, by [ProviderSignIn] for the retry; a test of the retry counts them. */
    var opened: Int = 0
        private set

    override suspend fun open(address: String): ProviderSheetResult {
        opened++
        val who = account ?: return ProviderSheetResult.CouldNotOpen
        return try {
            ProviderSheetResult.Callback(driver.drive(address, who, action))
        } catch (_: StandInException) {
            ProviderSheetResult.CouldNotOpen
        } catch (_: java.io.IOException) {
            ProviderSheetResult.CouldNotOpen
        }
    }
}

/**
 * One instance of the app with the provider sign-in (TST-001 levels: integration): the COMP-1 Cognito client, a [ProviderSignIn]
 * built over it with the harness's [RedirectFollowerSheet] (ARCH-004 §3.1 requires the sheet), and no browser. [signIn] does what
 * the app does: beginProviderSignIn, open the address (here: follow the redirects and submit the stand-in's page), then pass the
 * callback to completeProviderSignIn.
 */
class ProviderApp(val storage: InMemoryTokenStorage = InMemoryTokenStorage()) {
    val client: CognitoClient = CognitoClient(DevPool.cognitoConfig, storage)
    private val driver = StandInPageDriver()
    val sheet = RedirectFollowerSheet(driver)
    val providerSignIn: ProviderSignIn =
        ProviderSignIn(
            client,
            ProviderSignInConfig(
                authDomain = DevStack.AUTH_DOMAIN.ifEmpty { fail("the dev stack has no AuthDomain (acceptance.authDomain)") },
                clientId = DevStack.MOBILE_APP_CLIENT_ID,
                redirectUri = MOBILE_REDIRECT_URI,
                identityProviderNames = STAND_IN_PROVIDER_NAMES,
            ),
            InMemoryPendingProviderSignInStorage(),
            sheet,
        )

    /** "An app restart": a new app that keeps the token storage. */
    fun restart(): ProviderApp = ProviderApp(storage)

    /** The whole sign-in with [account] on the stand-in's page; [action] is the button pressed (Cancel and Fail give a callback with an error). */
    suspend fun signIn(
        provider: SignInProvider,
        account: StandInAccount,
        action: PageAction = PageAction.SIGN_IN,
    ): AuthResult<AuthSuccess.SignedIn> {
        sheet.account = account
        sheet.action = action
        val callback = callbackFor(provider, account, action)
        return providerSignIn.completeProviderSignIn(callback)
    }

    /** beginProviderSignIn and the redirects up to the callback address, without completing: for cases that change the callback. */
    suspend fun callbackFor(provider: SignInProvider, account: StandInAccount, action: PageAction = PageAction.SIGN_IN): String {
        val start = providerSignIn.beginProviderSignIn(provider)
        return driver.drive(start.address, account, action)
    }
}
