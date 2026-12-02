package io.github.tbgardner.fitness.shared.auth

/** "Logged in" as the [CognitoClient] publishes it (DES-001 §3.1 "Session"). */
sealed interface SessionState {
    data object SignedOut : SessionState

    /** Signed in as the user with [userId] (the token's `sub`) and [email]. */
    data class SignedIn(val userId: String, val email: String) : SessionState
}
