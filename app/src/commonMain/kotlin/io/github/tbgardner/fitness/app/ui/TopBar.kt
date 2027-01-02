package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle

// The top bar of ARCH-010 §3.1 and D-1: a screen describes its bar, the app draws it, and the iPhone app hands in Apple's own.

/** What a screen's top bar holds (ARCH-010 §3.1). */
class TopBarSpec(
    /** The text in the middle (iPhone) or at the left (Android, web). */
    val title: String,
    /** What happens on "Back". */
    val onBack: () -> Unit,
    /** At most one icon with a name; `null` for none. */
    val action: TopBarAction? = null,
    /** The entries of the menu, none for no menu icon. */
    val menu: List<TopBarMenuEntry> = emptyList(),
    /** False while the menu can't be used (a save runs); its icon is dimmed. */
    val menuEnabled: Boolean = true,
)

/**
 * What a screen under a bar adds to it: the screen knows when it can be saved and what its menu holds, the shell owns the bar
 * (ARCH-010 §3.1). A screen sets these while it is shown; the shell builds the bar's [TopBarSpec] from them.
 */
class TopBarControls {
    var action by mutableStateOf<TopBarAction?>(null)
    var menu by mutableStateOf<List<TopBarMenuEntry>>(emptyList())
    var menuEnabled by mutableStateOf(true)

    /** What an exercise screen (picker, details, create) shows in the bar in place of the workout's own; `null` for none. */
    var cover by mutableStateOf<TopBarCover?>(null)
}

/** The bar of an exercise screen shown over the workout: its [title] and at most one icon, and no menu (PLAN-010/TASK-17). */
class TopBarCover(val title: String, val action: TopBarAction? = null, internal val owner: Any = Any())

/**
 * Puts the bar of an exercise screen in the top bar while this is composed: [title] and [action] replace the workout's. Back is the
 * order's (D-8). Where there is no bar of the shell (the wide layout, a screen shown alone) it does nothing and returns false.
 */
@Composable
fun CoversTopBar(title: String, action: TopBarAction? = null): Boolean {
    val controls = LocalTopBarControls.current ?: return false
    val owner = remember { Any() }
    SideEffect { controls.cover = TopBarCover(title, action, owner) }
    DisposableEffect(controls) { onDispose { if (controls.cover?.owner === owner) controls.cover = null } }
    return true
}

/** The controls of the bar above the screen; `null` where the screen has no bar of its own (the wide layout). */
val LocalTopBarControls = compositionLocalOf<TopBarControls?> { null }

/** The one icon at the right of the bar: "Save workout", "Save", or "Create exercise" (which isn't the [main] action). */
class TopBarAction(val icon: AppIcon, val name: String, val onClick: () -> Unit, val enabled: Boolean = true, val main: Boolean = false)

/** An entry of the bar's menu: an icon and words. [removesForGood] draws it in the error colour. */
class TopBarMenuEntry(
    val icon: AppIcon,
    val text: String,
    val onClick: () -> Unit,
    val removesForGood: Boolean = false,
    val enabled: Boolean = true,
)

/** The name of the menu icon, "More" (ARCH-010 §3.2). */
const val TOP_BAR_MENU_NAME = "More"

/** The name of the back icon, "Back" (ARCH-010 §3.2). */
const val TOP_BAR_BACK_NAME = "Back"

/**
 * A top bar. [Draw] places the bar at the top of its parent and tells through [onHeight] how tall it is, so that the content below
 * starts under it (D-1, "Height"). The shared code never asks which platform it runs on: it uses the bar it was given.
 */
interface TopBar {
    /** The height until [Draw] has told it: what the content below starts at on the first frame. */
    val initialHeight: Dp get() = 0.dp

    @Composable
    fun Draw(spec: TopBarSpec, onHeight: (Dp) -> Unit)
}

/** The bar the app draws itself: Android's and the browser's below 1024 px (UXD-010 theme `workout_screen.top_bar.android`). */
object DrawnTopBar : TopBar {
    override val initialHeight: Dp get() = AppTheme.workoutScreenTopBarAndroidHeight

    @Composable
    override fun Draw(spec: TopBarSpec, onHeight: (Dp) -> Unit) {
        val height = AppTheme.workoutScreenTopBarAndroidHeight
        LaunchedEffect(height) { onHeight(height) }
        val border = AppTheme.workoutScreenTopBarAndroidBorder
        var menuOpen by remember { mutableStateOf(false) }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                // The bar is one group for a screen reader, and one node in the semantics tree that holds its icons.
                .semantics { isTraversalGroup = true }
                .background(AppTheme.workoutScreenTopBarAndroidFill)
                .drawBehind {
                    // The divider at the bottom of the bar only.
                    drawLine(border, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                }
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            // Back doesn't take the cursor: the field being edited isn't left by the press, so that going back adds no next set (D-8).
            IconButton(AppIcon.Back, TOP_BAR_BACK_NAME, spec.onBack, tint = AppTheme.workoutScreenTopBarAndroidIcon, takesCursor = false)
            BasicText(
                spec.title,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { heading() },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTheme.title.toTextStyle(AppTheme.workoutScreenTopBarAndroidIcon).copy(
                    fontSize = AppTheme.workoutScreenTopBarAndroidTitleSize,
                ),
            )
            spec.action?.let {
                IconButton(
                    it.icon,
                    it.name,
                    it.onClick,
                    enabled = it.enabled,
                    tint = if (it.main) AppTheme.workoutScreenTopBarAndroidSave else AppTheme.workoutScreenTopBarAndroidIcon,
                    filled = it.main,
                )
            }
            if (spec.menu.isNotEmpty()) {
                Box(Modifier.closesOnEscape(menuOpen) { menuOpen = false }) {
                    IconButton(
                        AppIcon.More,
                        TOP_BAR_MENU_NAME,
                        { menuOpen = true },
                        enabled = spec.menuEnabled,
                        tint = AppTheme.workoutScreenTopBarAndroidIcon,
                        // Like "Back": opening the menu doesn't leave the field being edited, so that no next set is added.
                        takesCursor = false,
                        keyboardReachable = true,
                    )
                    // Back closes an open menu first (ARCH-010 D-8).
                    ClosesOnBack(BackLevel.Menu, menuOpen) { menuOpen = false }
                    if (menuOpen && spec.menuEnabled) BarMenu(spec.menu) { menuOpen = false }
                }
            }
        }
    }
}

/** Escape closes the open menu, when the key reaches this or something inside it (the icon that opened the menu has the focus). */
fun Modifier.closesOnEscape(open: Boolean, onClose: () -> Unit): Modifier = onPreviewKeyEvent { event ->
    val escape = open && event.key == Key.Escape
    if (escape && event.type == KeyEventType.KeyUp) onClose()
    escape
}

/** How many menus are open; while one is, no hint is shown (ARCH-010 D-7). */
class OpenMenus {
    var count by mutableIntStateOf(0)
}

val LocalOpenMenus = compositionLocalOf { OpenMenus() }

/** The menu that the app draws itself (theme `workout_screen.menu`): entries with an icon and words, under the icon that opened it. */
@Composable
internal fun BarMenu(entries: List<TopBarMenuEntry>, above: Boolean = false, onClose: () -> Unit) {
    val shape = RoundedCornerShape(AppTheme.workoutScreenMenuRadius)
    val below = with(LocalDensity.current) { AppTheme.touchTargetMin.roundToPx() }
    val open = LocalOpenMenus.current
    DisposableEffect(open) {
        open.count++
        onDispose { open.count-- }
    }
    AppPopup(if (above) AboveAnchor else AlignedToAnchor(Alignment.TopEnd, IntOffset(0, below)), onDismissRequest = onClose) {
        Box(
            Modifier.width(AppTheme.workoutScreenMenuWidth)
                .background(AppTheme.workoutScreenMenuFill, shape)
                .border(1.dp, AppTheme.workoutScreenMenuBorder, shape),
        ) {
            Column {
                for (entry in entries) {
                    val colour = if (entry.removesForGood) AppTheme.workoutScreenIconDanger else AppTheme.text
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = AppTheme.workoutScreenMenuEntryHeight)
                            // Choosing an entry doesn't take the cursor from the field being edited: leaving it would add a next set.
                            .focusProperties { canFocus = false }
                            .clickable(enabled = entry.enabled, role = Role.Button) {
                                onClose()
                                entry.onClick()
                            }
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Image(
                            entry.icon.image,
                            contentDescription = null,
                            modifier = Modifier.height(AppTheme.workoutScreenIconBar).width(AppTheme.workoutScreenIconBar),
                            colorFilter = ColorFilter.tint(colour),
                        )
                        BasicText(entry.text, style = AppTheme.body.toTextStyle(colour))
                    }
                }
            }
        }
    }
}

/** The bar of the app: [DrawnTopBar] unless the platform handed in its own (D-1). */
val LocalTopBar = compositionLocalOf<TopBar> { DrawnTopBar }

/**
 * A screen with a top bar described by [spec]: the bar at the top and [content] below it, starting at the bar's height. A bar that
 * the platform places over the content (the iPhone's) tells its height the same way. With [shown] false the bar is off and the content
 * fills the screen.
 */
@Composable
fun ScreenWithTopBar(spec: TopBarSpec, shown: Boolean = true, content: @Composable () -> Unit) {
    val bar = LocalTopBar.current
    var height by remember(bar) { mutableStateOf(bar.initialHeight) }
    Box(Modifier.fillMaxSize()) {
        // The content stays in the same place of the tree when the bar is off, so that what it holds is kept.
        Box(Modifier.padding(top = if (shown) height else 0.dp)) { content() }
        if (shown) bar.Draw(spec) { height = it }
    }
}

/** Over the anchor, at its right edge: the menu of an icon at the bottom of the screen; kept inside the window. */
private object AboveAnchor : androidx.compose.ui.window.PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: androidx.compose.ui.unit.IntRect,
        windowSize: androidx.compose.ui.unit.IntSize,
        layoutDirection: androidx.compose.ui.unit.LayoutDirection,
        popupContentSize: androidx.compose.ui.unit.IntSize,
    ): IntOffset = IntOffset(
        (anchorBounds.right - popupContentSize.width).coerceAtLeast(0),
        (anchorBounds.top - popupContentSize.height).coerceAtLeast(0),
    )
}
