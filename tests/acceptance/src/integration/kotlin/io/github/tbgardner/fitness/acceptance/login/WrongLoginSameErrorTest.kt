package io.github.tbgardner.fitness.acceptance.login

import io.github.tbgardner.fitness.acceptance.support.AccountStatus
import io.github.tbgardner.fitness.acceptance.support.App
import io.github.tbgardner.fitness.acceptance.support.assertNoTokensAndSignedOut
import io.github.tbgardner.fitness.acceptance.support.assertStatus
import io.github.tbgardner.fitness.acceptance.support.signUpTest
import io.github.tbgardner.fitness.acceptance.support.wrongPassword
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import kotlin.test.Test
import kotlin.test.assertEquals

/** Login errors (SPEC-001/US-2.AC-2, US-2.AC-6): the same generic error, and nobody is logged in. */
class WrongLoginSameErrorTest {
    @Test
    fun tc_2_2_1_wrongPasswordAndUnknownEmailGiveTheSameGenericLoginError() = signUpTest {
        // Given a verified user user@example.com
        val user = verifiedAccount("user@example.com")
        val unknown = unknownEmail("unknown@example.com")
        val app = App()

        // When a login is attempted with (a) the right email and a wrong password, (b) an unknown email
        val wrongPassword = app.client.signIn(user.email, wrongPassword(1))
        val unknownEmail = app.client.signIn(unknown, wrongPassword(1))

        // Then both attempts fail with the same generic error and the user is not logged in
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), wrongPassword, "(a) the generic login error")
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), unknownEmail, "(b) the same generic login error")
        assertNoTokensAndSignedOut(app)
        assertStatus(AccountStatus.VERIFIED, user.email, "the user's account is unchanged")
        assertStatus(AccountStatus.NONE, unknown, "the unknown email still has no account")
    }

    @Test
    fun tc_2_6_1_loginToAnUnverifiedAccountGivesTheSameGenericLoginError() = signUpTest {
        // Given unverified@example.com signed up with password Lift2026 but never entered the code
        val pending = pendingAccount("unverified@example.com")
        val app = pending.app.restart()

        // When a login is attempted with unverified@example.com and Lift2026
        val result = app.client.signIn(pending.email, pending.password)

        // Then login fails with the same generic error as TC-2.2.1, the user is not logged in and the account stays unverified
        assertEquals(AuthResult.Failure(AuthError.InvalidCredentials), result, "the same generic login error")
        assertNoTokensAndSignedOut(app)
        assertStatus(AccountStatus.PENDING, pending.email, "the account stays unverified")
    }
}
