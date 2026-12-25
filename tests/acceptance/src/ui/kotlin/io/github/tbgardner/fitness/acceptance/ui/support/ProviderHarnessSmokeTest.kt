@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Harness smoke test (PLAN-004/TASK-7; no case id): opens the login screen with the faked client and API, with the provider
 * client's result set, and finds the existing "Log in" button and its fields the way the ui cases will run. It asserts
 * nothing of the provider buttons, which the implementing tasks add.
 */
class ProviderHarnessSmokeTest {
    @Test
    fun `provider harness smoke test login screen with the faked provider client`() = runComposeUiTest {
        val cognito = startLoginScreen(ProviderOutcome.Cancelled)
        assertEquals(ProviderOutcome.Cancelled, cognito.providerOutcome, "the faked provider result is kept")
        button(AuthTexts.LOG_IN).assertExists("the \"Log in\" button is found")
        field(AuthTexts.EMAIL).assertExists("the email field is found")
        field(AuthTexts.PASSWORD).assertExists("the password field is found")
        scanAccessibility()
        assertTouchTargetsAtLeast48dp(AuthTexts.LOG_IN)
        assertMessageKeyNotShown("auth_error_invalid_credentials")
    }
}
