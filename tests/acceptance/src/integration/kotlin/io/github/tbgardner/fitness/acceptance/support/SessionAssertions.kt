package io.github.tbgardner.fitness.acceptance.support

import io.github.tbgardner.fitness.shared.auth.SessionState
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/*
 * "Logged in" and "not logged in" as TST-001 test_data defines them (Q-TASK-39-3). "Not logged in" is three facts: the action is
 * rejected (each test asserts the result), no tokens are issued or stored (checked here: the results carry no tokens by type, the
 * in-memory token storage stays empty and the session state stays signed out), and the account's status is unchanged or changed
 * only from pending to verified (each test asserts it with the admin call). Messages never hold an email or a code.
 */

/** No tokens are stored and the session state is signed out. */
suspend fun assertNoTokensAndSignedOut(app: App) {
    assertNull(app.storage.read(), "no tokens are stored")
    assertEquals(SessionState.SignedOut, app.client.session.value, "the session state is signed out")
}

/** The tokens are stored and the session state is signed in as [email]. */
suspend fun assertSignedInAs(app: App, email: String) {
    assertNotNull(app.storage.read(), "the tokens are stored")
    val session = assertIs<SessionState.SignedIn>(app.client.session.value, "the session state is signed in")
    assertTrue(session.email.equals(email, ignoreCase = true), "the session is the account's")
}

/** The account's status, read with the admin get-user call, is [expected]. */
fun assertStatus(expected: AccountStatus, email: String, what: String) {
    assertEquals(expected, UserPoolAdmin.status(email), what)
}
