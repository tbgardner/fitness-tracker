package io.github.tbgardner.fitness.app

import io.github.tbgardner.fitness.app.auth.mobileProviderSignInLauncher
import io.github.tbgardner.fitness.shared.auth.AuthError
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.AuthSuccess
import io.github.tbgardner.fitness.shared.auth.PendingProviderSignIn
import io.github.tbgardner.fitness.shared.auth.ProviderSheet
import io.github.tbgardner.fitness.shared.auth.ProviderSheetResult
import io.github.tbgardner.fitness.shared.auth.ProviderSignIn
import io.github.tbgardner.fitness.shared.auth.ProviderSignInStart
import io.github.tbgardner.fitness.shared.auth.SignInProvider
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the phone's sheet returns is mapped the same way on Android and iOS (PLAN-004/TASK-33, ARCH-004 §3.1, D-7). */
class MobileProviderSignInTest {
    private class FakeProviderSignIn : ProviderSignIn {
        val completed = mutableListOf<String>()

        override suspend fun beginProviderSignIn(provider: SignInProvider) =
            ProviderSignInStart("https://auth.example.com/oauth2/authorize?p=$provider", PendingProviderSignIn(provider, "s", "v"))

        override suspend fun completeProviderSignIn(callback: String): AuthResult<AuthSuccess.SignedIn> {
            completed += callback
            return AuthResult.Success(AuthSuccess.SignedIn)
        }
    }

    private class FakeSheet(private val result: ProviderSheetResult) : ProviderSheet {
        val opened = mutableListOf<String>()

        override suspend fun open(address: String): ProviderSheetResult = result.also { opened += address }
    }

    @Test
    fun aCallbackIsCompletedAndTheSheetOpenedTheAuthorizeAddress() = runTest {
        val signIn = FakeProviderSignIn()
        val sheet = FakeSheet(ProviderSheetResult.Callback("fiare://auth/callback?code=c&state=s"))

        val result = mobileProviderSignInLauncher(signIn, sheet).signIn(SignInProvider.Google)

        assertEquals(AuthResult.Success(AuthSuccess.SignedIn), result)
        assertEquals(listOf("fiare://auth/callback?code=c&state=s"), signIn.completed)
        assertEquals(listOf("https://auth.example.com/oauth2/authorize?p=Google"), sheet.opened)
    }

    @Test
    fun aClosedSheetIsProviderCancelledAndCompletesNothing() = runTest {
        val signIn = FakeProviderSignIn()

        val result = mobileProviderSignInLauncher(signIn, FakeSheet(ProviderSheetResult.Closed)).signIn(SignInProvider.Apple)

        assertEquals(AuthResult.Failure(AuthError.ProviderCancelled), result)
        assertEquals(emptyList(), signIn.completed)
    }

    @Test
    fun aSheetThatCouldNotOpenIsProviderFailed() = runTest {
        val signIn = FakeProviderSignIn()

        val result = mobileProviderSignInLauncher(signIn, FakeSheet(ProviderSheetResult.CouldNotOpen)).signIn(SignInProvider.Apple)

        assertEquals(AuthResult.Failure(AuthError.ProviderFailed), result)
        assertEquals(emptyList(), signIn.completed)
    }
}
