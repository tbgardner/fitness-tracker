@file:OptIn(ExperimentalTestApi::class, ExperimentalWasmJsInterop::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import io.github.tbgardner.fitness.app.App
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.SecureTokenStorage
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/*
 * The ui harness of PLAN-007/TASK-4 (TST-007 strategy ui): App() on the real web token storage ([SecureTokenStorage]) and the
 * real Cognito client, whose HTTP answers are faked at the browser's `fetch` ([CognitoAnswers]): a sign-in, a refresh that works
 * and a refresh that is refused. The app can be closed and started again on the same browser storage ([WebApp.close],
 * [WebApp.open]), and the storage can be read and emptied ([BrowserTokens]). The API is [DraftApi], as in the other ui tests.
 *
 * The storage the web keeps the remembered login in is the browser's own, so the helpers read the keys of ARCH-007 §3.1 in
 * `localStorage` and, for the app as it is before ARCH-007 is built, in `sessionStorage` too.
 */

/** The keys of the web's remembered login (ARCH-007 §3.1). `endsAt` is written by ARCH-007's storage, not by the app as it is. */
object TokenKeys {
    const val REFRESH_TOKEN = "fitness.auth.refreshToken"
    const val USER_ID = "fitness.auth.userId"
    const val EMAIL = "fitness.auth.email"
    const val ENDS_AT = "fitness.auth.endsAt"
    val ALL = listOf(REFRESH_TOKEN, USER_ID, EMAIL, ENDS_AT)
}

/** What the browser's storage holds of the remembered login. */
object BrowserTokens {
    /** The value of [key], or null: looked up in `localStorage` first, then in `sessionStorage`. */
    fun get(key: String): String? = localGet(key) ?: sessionGet(key)

    fun set(key: String, value: String) = localSet(key, value)

    /** Every key of the remembered login that holds a value, by key. */
    fun all(): Map<String, String> = TokenKeys.ALL.mapNotNull { key -> get(key)?.let { key to it } }.toMap()

    /** Empties the storage, in both places: each test starts with nothing in it. */
    fun clear() = TokenKeys.ALL.forEach {
        localRemove(it)
        sessionRemove(it)
    }
}

/** The refresh token the faked sign-in gives, and the one the faked refresh keeps (a refresh gives no new one). */
object FakedTokens {
    const val REFRESH_TOKEN = "made-up-refresh-token"
    const val USER_ID = "user-1"
    const val EMAIL = "user@example.com"
}

/** The Cognito answers of `fetch`, faked for one test: [install] first, [restore] after, in a `finally`. */
object CognitoAnswers {
    /** Answers the sign-in as it works; a refresh works, or with [refreshRefused] is refused as Cognito refuses an ended login. */
    fun install(refreshRefused: Boolean = false, email: String = FakedTokens.EMAIL) =
        fakeFetch(refreshRefused, FakedTokens.USER_ID, email, FakedTokens.REFRESH_TOKEN)

    /** From now on a refresh is refused (true) or works (false). */
    fun refuseRefresh(refused: Boolean) = setRefused(refused)

    /** How many refreshes reached Cognito. */
    fun refreshes(): Int = countOf("refresh")

    fun signIns(): Int = countOf("signIn")

    fun restore() = restoreFetch()
}

/**
 * App() with the real storage and Cognito client, closed and started again: the browser storage outlives every start, as the
 * browser's does, while a start's in-memory state (the access token, the session) does not.
 */
class WebApp(private val test: ComposeUiTest) {
    private var running by mutableStateOf<CognitoClient?>(null)
    private var composed = false

    /** The API of the app's screens, the same for every start. */
    val api = DraftApi()

    val isOpen: Boolean get() = running != null

    /** Starts the app: a new real Cognito client on the real [SecureTokenStorage]. A stored login is signed in as it starts. */
    suspend fun open() {
        check(!isOpen) { "the app is open: close it first" }
        loadAppMessages()
        val client = CognitoClient(CognitoConfig("eu-central-1", "eu-central-1_test", "test-client"), SecureTokenStorage())
        running = client
        if (!composed) {
            composed = true
            val store = InMemoryDraftStore()
            test.setContent {
                running?.let { client ->
                    key(client) {
                        App(
                            cognitoClient = client,
                            apiClient = api.client {
                                (client.accessToken() as? AuthResult.Success)?.value?.value
                            },
                            draftStore = store,
                        )
                    }
                }
            }
        }
        test.waitForIdle()
    }

    /** Closes the app, as when the tab is closed: nothing of its memory is left, the browser storage is. */
    fun close() {
        running = null
        test.waitForIdle()
    }

    /** Waits in real time, giving the browser the turns its `fetch` answers need, until [condition] holds. */
    suspend fun await(what: String, seconds: Int = 10, condition: () -> Boolean) {
        repeat(seconds * 20) {
            test.waitForIdle()
            if (condition()) return
            withContext(Dispatchers.Default) { delay(50) }
        }
        error("$what did not happen within $seconds seconds")
    }
}

private fun fakeFetch(refreshRefused: Boolean, userId: String, email: String, refreshToken: String): Unit = js(
    """{
    const token = (claims) => 'x.' + btoa(JSON.stringify(claims)).replace(/=+$/, '') + '.x';
    const state = { refused: refreshRefused, counts: { refresh: 0, signIn: 0 } };
    globalThis.cognitoFake = state;
    const result = (withRefreshToken) => ({ AuthenticationResult: Object.assign({
        AccessToken: token({ exp: 4000000000 }), IdToken: token({ sub: userId, email: email }) },
        withRefreshToken ? { RefreshToken: refreshToken } : {}) });
    if (!globalThis.realFetch) globalThis.realFetch = globalThis.fetch;
    globalThis.fetch = async (url, init) => {
        const request = new Request(url, init);
        // The app's own files, such as its string resources, are fetched as ever.
        if (!request.url.startsWith('https://cognito-idp.')) return globalThis.realFetch(url, init);
        const operation = request.headers.get('X-Amz-Target').split('.')[1];
        const body = JSON.parse(await request.text());
        let answer = {};
        if (operation === 'InitiateAuth' && body.AuthFlow === 'REFRESH_TOKEN_AUTH') {
            state.counts.refresh++;
            if (state.refused) {
                return new Response(JSON.stringify({ __type: 'NotAuthorizedException', message: 'Refresh Token has expired' }), { status: 400 });
            }
            answer = result(false);
        } else if (operation === 'InitiateAuth') {
            answer = { ChallengeName: 'PASSWORD_VERIFIER', ChallengeParameters: {
                SRP_B: 'ab'.repeat(384), SALT: 'cd'.repeat(16), SECRET_BLOCK: btoa('block'), USER_ID_FOR_SRP: userId } };
        } else if (operation === 'RespondToAuthChallenge') {
            state.counts.signIn++;
            answer = result(true);
        }
        return new Response(JSON.stringify(answer), { status: 200 });
    };
    }""",
)

private fun setRefused(refused: Boolean): Unit = js("{ globalThis.cognitoFake.refused = refused; }")

private fun countOf(name: String): Int = js("globalThis.cognitoFake.counts[name]")

private fun restoreFetch(): Unit =
    js("{ if (globalThis.realFetch) globalThis.fetch = globalThis.realFetch; delete globalThis.cognitoFake; }")

private fun localGet(key: String): String? = js("globalThis.localStorage.getItem(key)")

private fun localSet(key: String, value: String): Unit = js("globalThis.localStorage.setItem(key, value)")

private fun localRemove(key: String): Unit = js("globalThis.localStorage.removeItem(key)")

private fun sessionGet(key: String): String? = js("globalThis.sessionStorage.getItem(key)")

private fun sessionRemove(key: String): Unit = js("globalThis.sessionStorage.removeItem(key)")
