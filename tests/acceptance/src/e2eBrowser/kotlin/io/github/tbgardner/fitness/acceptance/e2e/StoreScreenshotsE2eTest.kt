package io.github.tbgardner.fitness.acceptance.e2e

import io.github.tbgardner.fitness.acceptance.e2e.support.StoreScreenshots
import org.junit.Test
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The store screenshots (SPEC-002/US-10.AC-1, US-10.AC-3, DES-002 D-11): the screenshot evidence of the Android and iOS e2e runs,
 * copied by the workflows into a pipeline output, and the pipeline check `check-visual-refresh.sh screenshots`. They read that output;
 * they open no browser and need no dev stack. Case IDs also exist in TST-001, so those names start with TST-002 (TC-10.3.2 is new, so its name starts with the case ID).
 */
class StoreScreenshotsE2eTest {
    private fun expectedFiles() = StoreScreenshots.SCREENS.map { "$it.png" }.sorted()

    @Test
    fun `tst_002_tc_10_1_1 the PM has screenshots of the restyled screens for the Google Play listing and the App Store listing`() {
        // Given every screen is restyled, When the screenshots are made (the e2e runs saved them and the workflows copied them)
        val output = StoreScreenshots.output()

        // Then the PM has screenshots for the Google Play listing (android) and for the App Store listing (ios), taken from the e2e runs
        for (store in StoreScreenshots.STORES) {
            for (screen in StoreScreenshots.SCREENS) {
                val file = File(output, "$store/$screen.png")
                assertTrue(StoreScreenshots.isPng(file), "$store has a screenshot of $screen: ${file.path}")
            }
        }
    }

    @Test
    fun `tst_002_tc_10_3_1 each store has exactly three screenshots, Calendar, log workout and PRs, in the sizes the store requires`() {
        // Given the Android and iOS end-to-end runs, When the screenshots are made
        // Then each store has exactly three screenshots: Calendar, log workout (with previous performance) and PRs
        for (store in StoreScreenshots.STORES) {
            assertEquals(expectedFiles(), StoreScreenshots.filesOf(store), "the screenshots of $store")
        }
        // in the sizes the store requires for one phone size: the pipeline check of the sizes passes
        val check = StoreScreenshots.runCheck()
        assertEquals(0, check.status, "check-visual-refresh.sh screenshots: ${check.output}")
    }

    @Test
    fun `tc_10_3_2 there are no web screenshots`() {
        // Given the screenshots made for the stores, When the set is checked for the web app
        val output = StoreScreenshots.output()
        val stores = output.listFiles()?.filter { it.isDirectory }?.map { it.name }?.sorted().orEmpty()
        val everyFile = output.walkTopDown().filter { it.isFile }.map { it.relativeTo(output).path }.toList()

        // Then there are no web screenshots: the output holds the two stores' folders only, and no file is named after the web
        assertEquals(StoreScreenshots.STORES.sorted(), stores, "the folders of the store screenshots output")
        assertTrue(everyFile.none { it.contains("web", ignoreCase = true) }, "no file is named after the web app: $everyFile")
    }
}
