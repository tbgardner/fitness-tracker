package io.github.tbgardner.fitness.app.ui

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertControllerStyleAlert
import platform.UIKit.UIViewController
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The iPhone's own alert (PLAN-010/TASK-36, ARCH-010 D-9): text, buttons and what they call; a second alert never opens over the first. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class IosAlertTest {
    private val log = mutableListOf<String>()

    private fun spec(messages: List<String> = listOf("Add at least one exercise."), instead: Boolean = false) = AlertSpec(
        messages,
        onOk = { log += "ok" },
        extra = if (instead) AlertExtra("Delete workout instead") { log += "instead" } else null,
    )

    @Test
    fun theAlertHasTheMessageAndOk() {
        val controller = iosAlertController { spec() }
        assertEquals(UIAlertControllerStyleAlert, controller.preferredStyle)
        assertNull(controller.title)
        assertEquals("Add at least one exercise.", controller.message)
        assertEquals(listOf("OK"), controller.actions.map { (it as UIAlertAction).title })
        assertEquals("OK", controller.preferredAction?.title)
    }

    @Test
    fun severalMessagesStandBelowEachOther() {
        val controller = iosAlertController { spec(listOf("Add at least one exercise.", "Choose a date that is not in the future.")) }
        assertEquals("Add at least one exercise.\nChoose a date that is not in the future.", controller.message)
    }

    @Test
    fun aSavedWorkoutWithoutExercisesAlsoOffersDeleteInstead() {
        val controller = iosAlertController { spec(instead = true) }
        assertEquals(listOf("Delete workout instead", "OK"), controller.actions.map { (it as UIAlertAction).title })
        assertEquals("OK", controller.preferredAction?.title)
    }

    @Test
    fun theButtonsCallTheirCallbacks() {
        val buttons = iosAlertButtons { spec(instead = true) }
        assertEquals(listOf("Delete workout instead", "OK"), buttons.map { it.title })
        buttons[0].press()
        buttons[1].press()
        assertEquals(listOf("instead", "ok"), log)
    }

    @Test
    fun aSecondAlertNeverOpensOverTheFirst() {
        val host = UIViewController()
        val slot = IosAlertSlot { host.presentedViewController ?: host }
        assertTrue(slot.show { spec() })
        assertTrue(slot.isShowing)
        assertFalse(slot.show { spec(listOf("Other.")) })
        slot.dismiss()
        assertFalse(slot.isShowing)
        assertTrue(slot.show { spec() })
        assertNotNull(host)
    }

    @Test
    fun withoutAHostingControllerNothingIsShown() {
        val slot = IosAlertSlot { null }
        assertFalse(slot.show { spec() })
        assertFalse(slot.isShowing)
    }
}
