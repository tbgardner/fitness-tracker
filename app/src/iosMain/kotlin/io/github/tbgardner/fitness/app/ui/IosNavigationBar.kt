package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.graphics.Color
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCAction
import kotlinx.cinterop.cValue
import kotlinx.cinterop.readValue
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectZero
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSOperatingSystemVersion
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSSelectorFromString
import platform.UIKit.NSForegroundColorAttributeName
import platform.UIKit.UIAction
import platform.UIKit.UIBarButtonItem
import platform.UIKit.UIBarButtonItemStyle
import platform.UIKit.UIColor
import platform.UIKit.UIGestureRecognizerStateBegan
import platform.UIKit.UIGestureRecognizerStateCancelled
import platform.UIKit.UIGestureRecognizerStateEnded
import platform.UIKit.UIImage
import platform.UIKit.UILabel
import platform.UIKit.UILongPressGestureRecognizer
import platform.UIKit.UIMenu
import platform.UIKit.UIMenuElementAttributesDestructive
import platform.UIKit.UIMenuElementAttributesDisabled
import platform.UIKit.UINavigationBar
import platform.UIKit.UINavigationBarAppearance
import platform.UIKit.UINavigationItem
import platform.UIKit.UIScrollView
import platform.UIKit.UITextAlignmentCenter
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIView
import platform.UIKit.accessibilityLabel
import platform.UIKit.backgroundColor
import platform.UIKit.tintColor
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// ARCH-010 D-1: the iPhone's top bar is a UINavigationBar with iOS's own bar buttons, symbols and menu, described by a [TopBarSpec].

/** The SF Symbol that stands for an icon of the app in Apple's bar and menu. */
internal fun AppIcon.symbolName(): String = when (this) {
    AppIcon.Back -> "chevron.backward"
    AppIcon.More -> "ellipsis"
    AppIcon.Check -> "checkmark"
    AppIcon.Plus -> "plus"
    AppIcon.Close -> "xmark"
    AppIcon.ArrowDown -> "chevron.down"
    AppIcon.NextField -> "arrow.right.to.line"
    AppIcon.CloseKeyboard -> "keyboard.chevron.compact.down"
    AppIcon.Bin -> "trash"
    AppIcon.Undo -> "arrow.uturn.backward"
    AppIcon.Link -> "link"
    AppIcon.AddExercise -> "plus"
}

internal fun Color.toUIColor(): UIColor =
    UIColor(red = red.toDouble(), green = green.toDouble(), blue = blue.toDouble(), alpha = alpha.toDouble())

/** What makes two specs build the same bar; the handlers aren't part of it, they always go to the newest spec. */
private fun TopBarSpec.signature(): List<Any?> = listOf(
    title,
    menuEnabled,
    action?.let { listOf(it.icon, it.name, it.enabled, it.main) },
    menu.map { listOf(it.icon, it.text, it.removesForGood, it.enabled) },
)

@OptIn(ExperimentalForeignApi::class)
private val prominentAvailable: Boolean by lazy {
    NSProcessInfo.processInfo.isOperatingSystemAtLeastVersion(
        cValue<NSOperatingSystemVersion> {
            majorVersion = 26
            minorVersion = 0
            patchVersion = 0
        },
    )
}

/**
 * A `UINavigationBar` with one item that follows a [TopBarSpec] (ARCH-010 D-1): opaque in the theme's bar colour in every state of
 * iOS's appearance, back at the left, the title in the middle, and at the right the menu and, rightmost, the action ("Save workout"
 * prominent, in lime). Taps go to the newest spec given to [show].
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosNavigationBar {
    val view: UINavigationBar = UINavigationBar(frame = CGRectZero.readValue())
    val item: UINavigationItem = UINavigationItem()

    private var spec: TopBarSpec? = null
    private var signature: List<Any?>? = null
    private val holding = HoldingName(this)

    init {
        view.overrideUserInterfaceStyle = UIUserInterfaceStyle.UIUserInterfaceStyleDark
        view.tintColor = AppTheme.workoutScreenTopBarIosTint.toUIColor()
        val appearance = UINavigationBarAppearance()
        // An opaque background in every state, so that nothing of the content shows through (CP-010/US-7.AC-1).
        appearance.configureWithOpaqueBackground()
        appearance.backgroundColor = AppTheme.workoutScreenTopBarIosBackground.toUIColor()
        appearance.shadowColor = AppTheme.workoutScreenTopBarIosBorder.toUIColor()
        appearance.titleTextAttributes = mapOf<Any?, Any?>(
            NSForegroundColorAttributeName to AppTheme.workoutScreenTopBarIosTitle.toUIColor(),
        )
        view.standardAppearance = appearance
        view.scrollEdgeAppearance = appearance
        view.compactAppearance = appearance
        view.compactScrollEdgeAppearance = appearance
        view.setItems(listOf(item), false)
        item.hidesBackButton = true
        val press = UILongPressGestureRecognizer(target = holding, action = NSSelectorFromString("held:"))
        // A long press that is recognised ends the touches of the button under it, so that holding doesn't tap (D-1).
        press.cancelsTouchesInView = true
        view.addGestureRecognizer(press)
    }

    /** The height the bar wants, in points. */
    fun height(): Double = view.sizeThatFits(CGSizeMake(0.0, 0.0)).useContents { height }

    /** Follows [next]: rebuilds the parts only when what they show changed, so that an open menu stays open. */
    fun show(next: TopBarSpec) {
        spec = next
        // Once the bar is in its window: with reduced transparency iOS draws a line at the edge of the clock area (TASK-1 runbook).
        dispatch_async(dispatch_get_main_queue()) { view.window?.let(::hideTopEdgeEffects) }
        val now = next.signature()
        if (now == signature) return
        signature = now
        item.title = next.title
        item.leftBarButtonItem = button(AppIcon.Back, TOP_BAR_BACK_NAME, enabled = true) { spec?.onBack?.invoke() }
        val right = mutableListOf<UIBarButtonItem>()
        next.action?.let { action ->
            right += button(action.icon, action.name, action.enabled, prominent = action.main) { spec?.action?.onClick?.invoke() }
        }
        if (next.menu.isNotEmpty()) right += menuButton(next.menu, next.menuEnabled)
        // The first of the right items is the rightmost: the action is at the edge, the menu next to it (UXD-010 §3).
        item.rightBarButtonItems = right
    }

    /** The names of the items that show their name when held: back and the action, not the menu (D-1). */
    fun holdableNames(): Set<String> = setOfNotNull(TOP_BAR_BACK_NAME, spec?.action?.name)

    private fun button(icon: AppIcon, name: String, enabled: Boolean, prominent: Boolean = false, onClick: () -> Unit): UIBarButtonItem {
        val action = UIAction.actionWithTitle(name, UIImage.systemImageNamed(icon.symbolName()), null) { onClick() }
        val button = UIBarButtonItem(primaryAction = action)
        button.accessibilityLabel = name
        button.enabled = enabled
        if (prominent) {
            button.style =
                if (prominentAvailable) {
                    UIBarButtonItemStyle.UIBarButtonItemStyleProminent
                } else {
                    UIBarButtonItemStyle.UIBarButtonItemStylePlain
                }
            button.tintColor = AppTheme.workoutScreenTopBarIosTint.toUIColor()
        }
        return button
    }

    private fun menuButton(entries: List<TopBarMenuEntry>, enabled: Boolean): UIBarButtonItem {
        val actions = entries.mapIndexed { index, entry ->
            val action = UIAction.actionWithTitle(entry.text, UIImage.systemImageNamed(entry.icon.symbolName()), null) {
                spec?.menu?.getOrNull(index)?.onClick?.invoke()
            }
            var attributes = 0uL
            if (entry.removesForGood) attributes = attributes or UIMenuElementAttributesDestructive
            if (!entry.enabled) attributes = attributes or UIMenuElementAttributesDisabled
            action.attributes = attributes
            action
        }
        val button = UIBarButtonItem(image = UIImage.systemImageNamed(AppIcon.More.symbolName()), menu = UIMenu.menuWithChildren(actions))
        button.accessibilityLabel = TOP_BAR_MENU_NAME
        button.enabled = enabled
        return button
    }

    /** The long press of the bar's one gesture: shows the name of back or of the action below the bar while it is held. */
    internal class HoldingName(private val bar: IosNavigationBar) : NSObject() {
        private var label: UILabel? = null

        @ObjCAction
        fun held(recognizer: UILongPressGestureRecognizer) {
            when (recognizer.state) {
                UIGestureRecognizerStateBegan -> show(recognizer)
                UIGestureRecognizerStateEnded, UIGestureRecognizerStateCancelled -> hide()
            }
        }

        private fun show(recognizer: UILongPressGestureRecognizer) {
            val point = recognizer.locationInView(bar.view)
            val names = bar.holdableNames()
            var touched: UIView? = bar.view.hitTest(point, null)
            var name: String? = null
            while (touched != null && touched !== bar.view) {
                name = touched.accessibilityLabel?.takeIf { it in names }
                if (name != null) break
                touched = touched.superview
            }
            if (touched == null || name == null) return
            val window = bar.view.window ?: return
            val text = UILabel()
            text.text = "  $name  "
            text.font = platform.UIKit.UIFont.systemFontOfSize(13.0)
            text.textColor = UIColor.whiteColor
            text.backgroundColor = UIColor(white = 0.08, alpha = 0.92)
            text.textAlignment = UITextAlignmentCenter
            text.layer.cornerRadius = 8.0
            text.layer.masksToBounds = true
            text.sizeToFit()
            val anchor = touched.convertRect(touched.bounds, toView = window)
            val bounds = window.bounds
            anchor.useContents {
                val width = text.frame.useContents { size.width }
                val height = text.frame.useContents { size.height } + 6.0
                val x = (origin.x + size.width / 2 - width / 2).coerceIn(8.0, bounds.useContents { size.width } - width - 8.0)
                text.setFrame(platform.CoreGraphics.CGRectMake(x, origin.y + size.height + 6.0, width, height))
            }
            hide()
            window.addSubview(text)
            label = text
        }

        private fun hide() {
            label?.removeFromSuperview()
            label = null
        }
    }
}

/** Hides the top edge effect of every scroll view under [view] (iOS 26 and later), the line that reduced transparency draws. */
private fun hideTopEdgeEffects(view: UIView) {
    if (prominentAvailable && view is UIScrollView) view.topEdgeEffect.hidden = true
    view.subviews.forEach { hideTopEdgeEffects(it as UIView) }
}
