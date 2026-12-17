package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.e2eTest
import org.junit.Test
import kotlin.test.assertEquals

/** The browser tab title of the web app (SPEC-002/US-9.AC-2), the full web app against dev (TST-002 e2e). */
class TabTitleE2eTest {
    @Test
    fun `tst_002_tc_9_2_1 the title of the browser tab is Liftbook`() = e2eTest("TC-9.2.1") { _, newVisitor ->
        // Given the web app open in a browser (the login screen is shown, so the app has started)
        val visitor = newVisitor("TC-9.2.1")
        visitor.seeLoginScreen()
        visitor.screenshot("tab-title")

        // When the user looks at the browser tab
        val title = visitor.tabTitle()

        // Then its title is "Liftbook"
        assertEquals("Liftbook", title, "the title of the browser tab")
    }
}
