package io.github.tbgardner.fitness.app

import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.home.LayoutMode
import io.github.tbgardner.fitness.app.home.layoutModeFor
import kotlin.test.Test
import kotlin.test.assertEquals

/** The layout mode of DES-002 D-4: wide only where the web entry point allows it and from 1024 dp. */
class LayoutModeTest {
    @Test
    fun wideFrom1024DpWhenAllowed() {
        assertEquals(LayoutMode.Phone, layoutModeFor(allowWide = true, width = 400.dp))
        assertEquals(LayoutMode.Phone, layoutModeFor(allowWide = true, width = 1023.dp))
        assertEquals(LayoutMode.Wide, layoutModeFor(allowWide = true, width = 1024.dp))
        assertEquals(LayoutMode.Wide, layoutModeFor(allowWide = true, width = 1280.dp))
    }

    @Test
    fun neverWideWhenNotAllowed() {
        assertEquals(LayoutMode.Phone, layoutModeFor(allowWide = false, width = 1280.dp))
    }
}
