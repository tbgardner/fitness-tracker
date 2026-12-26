package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.DevStack
import io.github.tbgardner.fitness.acceptance.e2e.support.answeredApiRequests
import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import io.github.tbgardner.fitness.acceptance.e2e.support.pageAddress
import io.github.tbgardner.fitness.acceptance.e2e.support.plainRequest
import org.junit.Test
import kotlin.test.assertTrue

/**
 * Smoke test of the address helpers of the browser e2e harness (PLAN-003/TASK-4, no case id): the first screen, the address of the
 * page, the requests of a log-in from the browser's network log (to the API address of the dev stack outputs) and a plain request.
 * It proves the helpers reach the app; it asserts no product behaviour of a case.
 */
class AddressesSmokeE2eTest {
    @Test
    fun `smoke the address helpers read the page address, list the requests of a log-in and make a plain request`() =
        e2eTest("addresses-smoke") { accounts, newVisitor ->
            val visitor = newVisitor("addresses-smoke")
            visitor.seeLoginScreen()
            assertTrue(visitor.pageAddress().startsWith(DevStack.WEB_APP_URL), "the page address is the web address")

            val email = accounts.fixedEmail("smoke@example.com")
            visitor.logInAsFixed(accounts, email, "Lift2026")
            visitor.screenshot("signed-in")

            val api = visitor.answeredApiRequests()
            assertTrue(api.isNotEmpty(), "the log-in made requests to the API address ${DevStack.API_URL}")
            assertTrue(api.all { it.status != null }, "each API request has an answer")

            val plain = plainRequest(DevStack.WEB_APP_URL)
            assertTrue(plain.status in 200..399, "a plain request to the web address is answered (${plain.status})")
        }
}
