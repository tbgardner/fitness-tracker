package io.github.tbgardner.fitness.app.ui

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIAction
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIMenuElementAttributesDestructive
import platform.UIKit.UIMenuElementAttributesDisabled
import platform.UIKit.accessibilityLabel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Apple's bar for a described top bar (PLAN-010/TASK-35, ARCH-010 D-1): its parts, their order, names, menu and callbacks. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosNavigationBarTest {
    private val log = mutableListOf<String>()

    private fun spec(
        title: String = "Log workout",
        action: TopBarAction? = TopBarAction(AppIcon.Check, "Save workout", { log += "save" }, main = true),
        menu: List<TopBarMenuEntry> = listOf(
            TopBarMenuEntry(AppIcon.Close, "Discard workout", { log += "discard" }),
            TopBarMenuEntry(AppIcon.Bin, "Delete workout", { log += "delete" }, removesForGood = true, enabled = false),
        ),
        menuEnabled: Boolean = true,
    ) = TopBarSpec(title, { log += "back" }, action, menu, menuEnabled)

    private fun bar(spec: TopBarSpec) = IosNavigationBar().also { it.show(spec) }

    private fun rightNames(bar: IosNavigationBar) = bar.item.rightBarButtonItems?.map { (it as UIBarButtonItem).accessibilityLabel }

    private fun UIAction.run() = performWithSender(null, target = null)

    @Test
    fun theBarHasBackTheTitleAndAtTheRightTheMenuNextToSave() {
        val bar = bar(spec())
        assertEquals("Log workout", bar.item.title)
        assertEquals("Back", bar.item.leftBarButtonItem?.accessibilityLabel)
        // The first right item is the rightmost: save at the edge, the menu next to it.
        assertEquals(listOf("Save workout", "More"), rightNames(bar))
    }

    @Test
    fun aBarWithoutActionOrMenuHasOnlyBack() {
        val bar = bar(spec(action = null, menu = emptyList()))
        assertNotNull(bar.item.leftBarButtonItem)
        assertTrue(bar.item.rightBarButtonItems.orEmpty().isEmpty())
    }

    @Test
    fun backAndSaveCallBack() {
        val bar = bar(spec())
        (bar.item.leftBarButtonItem?.primaryAction as UIAction).run()
        (bar.item.rightBarButtonItems!!.first() as UIBarButtonItem).primaryAction.let { (it as UIAction).run() }
        assertEquals(listOf("back", "save"), log)
    }

    @Test
    fun theMenuHasTheEntriesWithTheirWordsAndStates() {
        val bar = bar(spec())
        val menu = (bar.item.rightBarButtonItems!!.last() as UIBarButtonItem).menu
        assertNotNull(menu)
        val entries = menu.children.map { it as UIAction }
        assertEquals(listOf("Discard workout", "Delete workout"), entries.map { it.title })
        assertEquals(0uL, entries[0].attributes)
        assertEquals(UIMenuElementAttributesDestructive or UIMenuElementAttributesDisabled, entries[1].attributes)
        entries[0].run()
        assertEquals(listOf("discard"), log)
    }

    @Test
    fun aDimmedMenuAndADisabledSaveAreNotEnabled() {
        val bar = bar(
            spec(action = TopBarAction(AppIcon.Check, "Save workout", {}, enabled = false, main = true), menuEnabled = false),
        )
        assertTrue(bar.item.rightBarButtonItems!!.none { (it as UIBarButtonItem).enabled })
        assertTrue(bar.item.leftBarButtonItem!!.enabled)
    }

    @Test
    fun aNewSpecGoesToTheNewHandlersAndKeepsTheParts() {
        val bar = bar(spec())
        val first = bar.item.leftBarButtonItem
        bar.show(spec(title = "Log workout").let { TopBarSpec(it.title, { log += "back2" }, it.action, it.menu, it.menuEnabled) })
        assertTrue(first!!.isEqual(bar.item.leftBarButtonItem))
        (bar.item.leftBarButtonItem?.primaryAction as UIAction).run()
        assertEquals(listOf("back2"), log)
    }

    @Test
    fun aChangedTitleOrActionRebuildsTheBar() {
        val bar = bar(spec())
        bar.show(spec(title = "Edit workout", action = null))
        assertEquals("Edit workout", bar.item.title)
        assertEquals(listOf("More"), rightNames(bar))
    }

    @Test
    fun backAndSaveShowTheirNameWhenHeldButTheMenuDoesNot() {
        val bar = bar(spec())
        assertEquals(setOf("Back", "Save workout"), bar.holdableNames())
        assertFalse("More" in bar.holdableNames())
    }

    @Test
    fun theBarIsOpaqueInTheThemesColourInEveryState() {
        val bar = bar(spec())
        listOf(
            bar.view.standardAppearance,
            bar.view.scrollEdgeAppearance,
            bar.view.compactAppearance,
            bar.view.compactScrollEdgeAppearance,
        ).forEach {
            assertNotNull(it)
            assertNotNull(it.backgroundColor)
        }
        assertTrue(bar.height() > 0.0)
    }
}
