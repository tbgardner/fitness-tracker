package io.github.tbgardner.fitness.shared.auth

/** The providers a user can sign in with (CP-004). */
enum class SignInProvider { Apple, Google }

/**
 * What the provider sign-in needs to know about the user pool's sign-in address (ARCH-004 §3.1 "Configuration"): the host of the
 * address ([authDomain]), the app client ([clientId]) and the address the sheet returns to ([redirectUri], ARCH-004 D-7).
 * [identityProviderNames] are Cognito's names of the providers; a dev build with `testProviders` passes the stand-in's names (D-8).
 * [startPage] is the address of the sign-in start page (ARCH-004 D-11): with it [ProviderSignIn.beginProviderSignIn] gives
 * `<startPage>#<the authorize parameters>`; without it (the local fake of the test harness) the authorize address itself.
 * None of these is a secret.
 */
data class ProviderSignInConfig(
    val authDomain: String,
    val clientId: String,
    val redirectUri: String,
    val identityProviderNames: Map<SignInProvider, String> = mapOf(
        SignInProvider.Apple to "SignInWithApple",
        SignInProvider.Google to "Google",
    ),
    val startPage: String? = null,
)

/**
 * The state kept from [ProviderSignIn.beginProviderSignIn] until the callback (ARCH-004 §3.1). [retry] is false at first and
 * true when the begin was made for the one silent retry of D-3, so that the retry stays one even when the page reloads.
 * Its [toString] never shows the verifier or the state.
 */
data class PendingProviderSignIn(val provider: SignInProvider, val state: String, val codeVerifier: String, val retry: Boolean = false) {
    override fun toString(): String = "PendingProviderSignIn($provider, retry=$retry)"
}

/**
 * Where the pending sign-in is kept: in memory on the mobile apps, in session storage on the web (ARCH-004 §3.1). The platform
 * supplies it, as it supplies the [TokenStorage].
 */
interface PendingProviderSignInStorage {
    suspend fun read(): PendingProviderSignIn?

    suspend fun write(pending: PendingProviderSignIn)

    suspend fun clear()
}

/** A [PendingProviderSignInStorage] in memory, for the mobile apps and for tests. */
class InMemoryPendingProviderSignInStorage : PendingProviderSignInStorage {
    private var pending: PendingProviderSignIn? = null

    override suspend fun read(): PendingProviderSignIn? = pending

    override suspend fun write(pending: PendingProviderSignIn) {
        this.pending = pending
    }

    override suspend fun clear() {
        pending = null
    }
}

/** The result of [ProviderSheet.open] (ARCH-004 §3.1 "The provider sheet"). */
sealed interface ProviderSheetResult {
    /** The sheet returned [address], the next callback address. */
    data class Callback(val address: String) : ProviderSheetResult

    /** The user closed the sheet, or cancelled the system's consent alert. */
    data object Closed : ProviderSheetResult

    /** The sheet could not open. */
    data object CouldNotOpen : ProviderSheetResult
}

/**
 * The browser sheet the platform supplies (ARCH-004 §3.1): Custom Tabs, `ASWebAuthenticationSession`, or on the web a redirect
 * follower. [ProviderSignIn] uses it only for the one silent retry of D-3.
 */
interface ProviderSheet {
    suspend fun open(address: String): ProviderSheetResult
}

/** The address to open, and the state that was kept for the callback. */
data class ProviderSignInStart(val address: String, val pending: PendingProviderSignIn)

/** The provider sign-in of ARCH-004 §3.1, next to the [CognitoClient], which keeps every password operation. */
interface ProviderSignIn {
    /** Builds the authorize address of [provider] with PKCE and state, and keeps the pending sign-in in the storage. */
    suspend fun beginProviderSignIn(provider: SignInProvider): ProviderSignInStart

    /**
     * Handles the callback address: on success the tokens are stored and the session is signed in, as after
     * [CognitoClient.signIn]. Failure is [AuthError.ProviderCancelled] or [AuthError.ProviderFailed].
     */
    suspend fun completeProviderSignIn(callback: String): AuthResult<AuthSuccess.SignedIn>
}

/**
 * Creates the provider sign-in for [cognito], which must come from the [CognitoClient] factory, so that a sign-in becomes its
 * session. [sheet] is required, with no default, so no client can skip the retry of D-3.
 */
fun ProviderSignIn(
    cognito: CognitoClient,
    config: ProviderSignInConfig,
    pendingStorage: PendingProviderSignInStorage,
    sheet: ProviderSheet,
): ProviderSignIn {
    require(cognito is DefaultCognitoClient) { "The provider sign-in needs the client made by CognitoClient()" }
    return DefaultProviderSignIn(config, pendingStorage, sheet, cognito::adoptTokens)
}
