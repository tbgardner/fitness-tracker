@file:OptIn(ExperimentalTestApi::class)

package io.github.tbgardner.fitness.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.theme.ProvideAppTheme
import kotlin.test.Test
import kotlin.test.assertEquals

/** A web page gets no on/off state from Compose, so there an icon with a state says it at the end of its name (FLC-230). */
class IconButtonWebNameTest {
    private fun ComposeUiTest.nameParts(): List<String> =
        onNode(hasClickAction()).fetchSemanticsNode().config[SemanticsProperties.ContentDescription]

    @Test
    fun onTheWebTheNameOfAnIconWithAStateEndsWithOnOrOff() = runComposeUiTest {
        var on by mutableStateOf(false)
        setContent { ProvideAppTheme { IconButton(AppIcon.Link, "Set 2 is a drop", onClick = { on = !on }, state = on) } }
        assertEquals(listOf("Set 2 is a drop", "off"), nameParts())
        onNode(hasClickAction()).performClick()
        waitForIdle()
        assertEquals(listOf("Set 2 is a drop", "on"), nameParts())
    }

    @Test
    fun anIconWithoutAStateHasOnlyItsName() = runComposeUiTest {
        setContent { ProvideAppTheme { IconButton(AppIcon.Plus, "Add set", onClick = {}) } }
        assertEquals(listOf("Add set"), nameParts())
    }
}
