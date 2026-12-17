package io.github.tbgardner.fitness.app.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.Wordmark
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle

/** The signed-in screens, by their names in DES-001 §3.2. */
internal enum class HomeScreen(val label: String) {
    Calendar(ScreenLabels.CALENDAR),
    Prs(ScreenLabels.PRS),
    Profile(ScreenLabels.PROFILE),
}

/** Where the navigation is: a bar at the bottom ([Phone]) or a rail on the left ([Wide]) (DES-002 D-4). */
internal enum class LayoutMode { Phone, Wide }

/** The width, in dp, from which the web uses the wide layout (SPEC-002/BR-4). */
internal val WideFrom: Dp = 1024.dp

/** [LayoutMode.Wide] only where [allowWide] is set (the web entry point) and the width is at least [WideFrom]. */
internal fun layoutModeFor(allowWide: Boolean, width: Dp): LayoutMode =
    if (allowWide && width >= WideFrom) LayoutMode.Wide else LayoutMode.Phone

/** The accessibility label of the bar and the rail (DES-002 §3.2). */
internal const val NAVIGATION_BAR_LABEL = "Navigation bar"

private val RailWidth = 240.dp

/** The navigation of the signed-in shell (DES-002 D-4, D-5): the bar at the bottom, or in [LayoutMode.Wide] a rail on the left. */
@Composable
internal fun Navigation(mode: LayoutMode, shown: HomeScreen, onChoose: (HomeScreen) -> Unit) {
    if (mode == LayoutMode.Wide) {
        Column(
            modifier = Modifier
                .width(RailWidth)
                .fillMaxHeight()
                .semantics { contentDescription = NAVIGATION_BAR_LABEL }
                .background(AppTheme.bar)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Wordmark(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 16.dp))
            HomeScreen.entries.forEach { screen ->
                NavigationEntry(screen, selected = screen == shown, wide = true, modifier = Modifier.fillMaxWidth()) { onChoose(screen) }
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = NAVIGATION_BAR_LABEL }
                .background(AppTheme.bar)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            HomeScreen.entries.forEach { screen ->
                NavigationEntry(screen, selected = screen == shown, wide = false, modifier = Modifier.weight(1f)) { onChoose(screen) }
            }
        }
    }
}

/**
 * One entry: an icon and the screen's name, at least 48 dp high, a button that reports the selected state. The current one is
 * the accent colour on a pill on a phone, and filled with the accent in the rail (UXD-002 §4).
 */
@Composable
private fun NavigationEntry(screen: HomeScreen, selected: Boolean, wide: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = if (selected && wide) {
        AppTheme.onAccent
    } else if (selected) {
        AppTheme.accent
    } else {
        AppTheme.textMuted
    }
    val fill: Color? = if (selected && wide) {
        AppTheme.accent
    } else if (selected) {
        AppTheme.surfaceRaised
    } else {
        null // no fill: the bar shows through (no colour value of its own, SPEC-002/BR-3)
    }
    val shape = RoundedCornerShape(if (wide) AppTheme.cornerMedium else AppTheme.cornerPill)
    val text = AppTheme.small.toTextStyle(ink)
    val content: @Composable () -> Unit = {
        Icon(screen, ink)
        BasicText(screen.label, style = text)
    }
    val entry = modifier
        .heightIn(min = AppTheme.touchTargetMin)
        .then(if (fill != null) Modifier.background(fill, shape) else Modifier)
        .clickable(role = Role.Button, onClick = onClick)
        .semantics { this.selected = selected }
    if (wide) {
        Row(
            entry.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    } else {
        Column(
            entry.padding(vertical = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            content()
        }
    }
}

/** A small drawn icon (the entry's name alone names it). */
@Composable
private fun Icon(screen: HomeScreen, colour: Color) {
    Canvas(Modifier.size(24.dp)) {
        val stroke = Stroke(width = 2.dp.toPx())
        val s = size.minDimension
        when (screen) {
            HomeScreen.Calendar -> {
                drawRoundRect(colour, Offset(s * 0.12f, s * 0.2f), Size(s * 0.76f, s * 0.68f), CornerRadius(s * 0.1f), stroke)
                drawLine(colour, Offset(s * 0.12f, s * 0.42f), Offset(s * 0.88f, s * 0.42f), stroke.width)
            }
            HomeScreen.Prs -> {
                drawLine(colour, Offset(s * 0.2f, s * 0.85f), Offset(s * 0.2f, s * 0.5f), stroke.width)
                drawLine(colour, Offset(s * 0.5f, s * 0.85f), Offset(s * 0.5f, s * 0.2f), stroke.width)
                drawLine(colour, Offset(s * 0.8f, s * 0.85f), Offset(s * 0.8f, s * 0.65f), stroke.width)
            }
            HomeScreen.Profile -> {
                drawCircle(colour, s * 0.2f, Offset(s * 0.5f, s * 0.3f), style = stroke)
                drawArc(colour, 180f, 180f, false, Offset(s * 0.2f, s * 0.6f), Size(s * 0.6f, s * 0.6f), style = stroke)
            }
        }
    }
}
