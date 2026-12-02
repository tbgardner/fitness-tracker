package io.github.tbgardner.fitness.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.tbgardner.fitness.shared.api.AccessTokenProvider
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.AuthResult
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.auth.CognitoConfig
import io.github.tbgardner.fitness.shared.auth.InMemoryTokenStorage
import io.github.tbgardner.fitness.shared.platform

/**
 * Root composable shared by Android, iOS and web. Placeholder screen until the first UI task.
 *
 * The apps start it with the real clients (the defaults). ui tests start it with a faked [cognitoClient] (DES-001 §3.1: faked
 * by its public results) and an [apiClient] whose HTTP engine answers from DES-001.openapi.yaml (PLAN-001/TASK-6).
 */
@Composable
fun App(
    cognitoClient: CognitoClient = rememberDefaultCognitoClient(),
    apiClient: FitnessApiClient = rememberDefaultApiClient(cognitoClient),
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText("Fitness tracker (${platform.name})")
    }
}

/**
 * Interim build configuration. The dev and prod values (user pool id, app client id, API address from the CDK stack outputs)
 * are not passed into the app builds yet (open question Q-TASK-6-1); until then the values are empty. The region is the
 * Design's (DES-001 §1: eu-central-1).
 */
private object BuildConfiguration {
    val cognito = CognitoConfig(region = "eu-central-1", userPoolId = "", appClientId = "")
    const val API_BASE_URL = ""
}

/**
 * The real Cognito client (DES-001 §3.1), created once per composition. The in-memory token storage stands in until
 * PLAN-001/TASK-28 adds the platform secure storage of D-11.
 */
@Composable
private fun rememberDefaultCognitoClient(): CognitoClient = remember { CognitoClient(BuildConfiguration.cognito, InMemoryTokenStorage()) }

/** The real API client, sending the access token of [cognitoClient]; closed when it leaves the composition. */
@Composable
private fun rememberDefaultApiClient(cognitoClient: CognitoClient): FitnessApiClient {
    val client =
        remember(cognitoClient) {
            FitnessApiClient(
                baseUrl = BuildConfiguration.API_BASE_URL,
                tokenProvider = AccessTokenProvider { (cognitoClient.accessToken() as? AuthResult.Success)?.value?.value },
            )
        }
    DisposableEffect(client) { onDispose { client.close() } }
    return client
}
