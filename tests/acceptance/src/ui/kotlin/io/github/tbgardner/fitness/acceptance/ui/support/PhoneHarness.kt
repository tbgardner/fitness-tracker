@file:OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.backhandler.LocalCompatNavigationEventDispatcherOwner
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.AccessibilityManager
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import io.github.tbgardner.fitness.app.ui.LocalKeyboardHeight
import io.github.tbgardner.fitness.shared.hint.HintStore
import io.github.tbgardner.fitness.shared.hint.InMemoryHintStore
import kotlin.test.assertTrue

/*
 * The ui harness of PLAN-010/TASK-6 (TST-010 strategy ui). What the test sets about the phone, and what it does to the screen:
 *
 *  - the size of the screen ([PhoneScreen], with the window width and height of [setAppContent]) and the text size ([Phone.fontScale]);
 *  - the height of the on-screen keyboard ([Phone.showKeyboard]), the one value the app reads for room (ARCH-010 §3.1);
 *  - the phone's own way back ([pressPhoneBack]), sent through the back dispatcher the app listens to;
 *  - the hint store: all hints shown by default, an empty one on request ([Phone.withoutHints]), kept by the device;
 *  - a swipe on a set ([swipeSet]), holding an icon ([holdIcon]), the mouse over an icon ([moveMouseOver]);
 *  - a screen reader's longer time for messages ([Phone.screenReaderOn]);
 *  - where something is drawn ([drawnBounds], [windowSize]).
 *
 * None of it reads a feature of CP-010: a control is found by the names of ARCH-010 §3.2, and a helper that needs a control which
 * the app of today does not have does nothing with it.
 */

/** The screens of TST-010's ui cases, in dp: an iPhone of 440 x 956 points and a small Android phone of 360 x 800 dp. */
object PhoneScreen {
    const val LARGE_WIDTH = 440
    const val LARGE_HEIGHT = 956
    const val SMALL_WIDTH = 360
    const val SMALL_HEIGHT = 800
}

/** The distances of a swipe on a set (ARCH-010 D-6): from 40 dp the row stays open, from 180 dp the set is removed. */
object SwipeDistance {
    val SHORT = 60.dp
    val LONG = 200.dp

    /** A swipe that starts less than this far from the right edge is left to the phone (D-6). */
    val EDGE = 24.dp
}

/**
 * What the test sets about the phone that the app runs on. It belongs to a [Device]: it outlives every composition, so a hint
 * that was shown stays shown when the app is closed and opened again.
 *
 * @param hints the hint store the app is given: every hint shown, as the ui cases that aren't about hints need (TST-010 strategy);
 *   [withoutHints] is an empty one, for the cases of US-6
 * @param fontScale the size of the text: 1 is the phone's normal one, 2 is "200%" of the accessibility scan
 * @param screenReaderOn whether a screen reader runs, which the platform reports as a longer time for messages
 */
class Phone(val hints: HintStore = InMemoryHintStore.allShown(), fontScale: Float = 1f, screenReaderOn: Boolean = false) {
    /** The height of the on-screen keyboard over the app's content, 0 when there is none (ARCH-010 §3.1). */
    var keyboardHeight: Dp by mutableStateOf(0.dp)
        private set

    var fontScale: Float by mutableStateOf(fontScale)

    var screenReaderOn: Boolean by mutableStateOf(screenReaderOn)

    /** The one value of ARCH-010 §3.1 as a function: what the app is given and what [LocalKeyboardHeight] holds. */
    val keyboard: () -> Dp = { keyboardHeight }

    /** The keyboard comes up, [height] high. The test waits for the screen to settle. */
    fun showKeyboard(height: Dp = KEYBOARD_PHONE) {
        keyboardHeight = height
    }

    fun hideKeyboard() {
        keyboardHeight = 0.dp
    }

    /** What the platform says about the time a message stays: longer while a screen reader runs. */
    internal val accessibility = object : AccessibilityManager {
        override fun calculateRecommendedTimeoutMillis(
            originalTimeoutMillis: Long,
            containsIcons: Boolean,
            containsText: Boolean,
            containsControls: Boolean,
        ): Long = if (this@Phone.screenReaderOn) originalTimeoutMillis * LONGER_TIME_FACTOR else originalTimeoutMillis
    }

    /** The phone's own way back: the button or gesture of Android, the swipe from the edge of an iPhone. */
    internal val back = DirectNavigationEventInput()

    /** The platform's tap on a rest alert, which the app is given: it asks the app to open the workout (PLAN-010/TASK-10). */
    val openWorkout = io.github.tbgardner.fitness.app.rest.OpenWorkoutRequest()

    companion object {
        /** A keyboard of a phone: about a third of a 800 dp screen. */
        val KEYBOARD_PHONE = 290.dp

        /** What the recommended time is multiplied by while a screen reader runs. */
        const val LONGER_TIME_FACTOR = 4L

        /** A phone with a hint store that has no hint shown, as a new user's. */
        fun withoutHints(): Phone = Phone(hints = InMemoryHintStore())
    }
}

/**
 * Gives the app what [phone] sets: the text size, the screen reader's message time, and the dispatcher that the phone's way back
 * goes to. The dispatcher is the one of the scene when it has one, else one of the harness; the app's back handlers add themselves
 * to it either way.
 */
@Composable
internal fun WithPhone(phone: Phone, content: @Composable () -> Unit) {
    val inherited = LocalCompatNavigationEventDispatcherOwner.current
    val owner = inherited ?: remember {
        object : NavigationEventDispatcherOwner {
            override val navigationEventDispatcher = NavigationEventDispatcher()
        }
    }
    DisposableEffect(owner, phone) {
        val dispatcher = owner.navigationEventDispatcher
        dispatcher.addInput(phone.back)
        onDispose { dispatcher.removeInput(phone.back) }
    }
    val density = LocalDensity.current
    CompositionLocalProvider(
        LocalCompatNavigationEventDispatcherOwner provides owner,
        LocalKeyboardHeight provides phone.keyboard,
        LocalDensity provides Density(density.density, phone.fontScale),
        LocalAccessibilityManager provides phone.accessibility,
        content = content,
    )
}

/** Sends the phone's own way back, once, to what the app has open; waits for the screen to settle. */
fun ComposeUiTest.pressPhoneBack(phone: Phone) {
    phone.back.backCompleted()
    waitForIdle()
}

/** The keyboard comes up, [height] high, and the screen settles. */
fun ComposeUiTest.showKeyboard(phone: Phone, height: Dp = Phone.KEYBOARD_PHONE) {
    phone.showKeyboard(height)
    waitForIdle()
}

fun ComposeUiTest.hideKeyboard(phone: Phone) {
    phone.hideKeyboard()
    waitForIdle()
}

// ---- Where something is drawn ----------------------------------------------------------------------------------------------

/** A place on the screen in dp, measured from the top left of the window. */
data class DrawnBox(val left: Dp, val top: Dp, val right: Dp, val bottom: Dp) {
    val width: Dp get() = right - left
    val height: Dp get() = bottom - top
}

/** The size of the window the app is drawn in: the window of [setAppContent] when it was given a width, else the test's root. */
fun ComposeUiTest.windowSize(): DrawnBox {
    val node = if (onAllNodes(
            SemanticsMatcher("is the test window") {
                it.config.getOrNull(SemanticsProperties.TestTag) == TEST_WINDOW_TAG
            },
        )
            .fetchSemanticsNodes().isNotEmpty()
    ) {
        onNodeWithTag(TEST_WINDOW_TAG)
    } else {
        onRoot()
    }
    return node.drawn()
}

internal fun SemanticsNodeInteraction.drawn(): DrawnBox = getBoundsInRoot().let { DrawnBox(it.left, it.top, it.right, it.bottom) }

/** Where the one node that matches [matcher] is drawn. */
fun ComposeUiTest.drawnBounds(matcher: SemanticsMatcher): DrawnBox = onNode(matcher).drawn()

/** Where the control or text named [label] is drawn. */
fun ComposeUiTest.drawnBounds(label: String): DrawnBox = drawnBounds(hasText(label) or hasContentDescription(label))

/**
 * Whether [box] lies inside the window and above the keyboard that [phone] shows: the room the keyboard leaves (ARCH-010 D-2).
 */
fun ComposeUiTest.isAboveKeyboard(phone: Phone, box: DrawnBox): Boolean {
    val window = windowSize()
    return box.top >= window.top && box.bottom <= window.bottom - phone.keyboardHeight
}

/** How many dp of the node [label] are drawn above the keyboard; the sets that "fit" are counted with it. */
fun ComposeUiTest.assertAboveKeyboard(phone: Phone, label: String) {
    val box = drawnBounds(label)
    assertTrue(isAboveKeyboard(phone, box), "\"$label\" at $box is above the keyboard of ${phone.keyboardHeight} in ${windowSize()}")
}

// ---- Touch and mouse -------------------------------------------------------------------------------------------------------

private fun iconNode(name: String): SemanticsMatcher = hasContentDescription(name) and hasClickAction()

/** Holds the icon [name] until the long press fires, and lets go (a press that showed the name does nothing else). */
fun ComposeUiTest.holdIcon(name: String) {
    onNode(iconNode(name)).performTouchInput { longClick() }
    waitForIdle()
}

/** Puts the finger on the icon [name] and keeps it there: its name is shown while it is held. [letGoOfIcon] ends it. */
fun ComposeUiTest.pressAndKeepHoldingIcon(name: String) {
    onNode(iconNode(name)).performTouchInput { down(center) }
    // The long press is timed by the test's clock, not by the time of the events.
    mainClock.advanceTimeBy(LONG_PRESS_MILLIS)
    waitForIdle()
}

fun ComposeUiTest.letGoOfIcon(name: String) {
    onNode(iconNode(name)).performTouchInput { up() }
    waitForIdle()
}

private const val LONG_PRESS_MILLIS = 700L

/** Moves the mouse onto the icon [name] and leaves it there: its name is shown while the mouse rests on it. */
fun ComposeUiTest.moveMouseOver(name: String) {
    onNode(iconNode(name)).performMouseInput { moveTo(center) }
    waitForIdle()
}

/** Moves the mouse away from the icon [name]. */
fun ComposeUiTest.moveMouseAwayFrom(name: String) {
    onNode(iconNode(name)).performMouseInput { moveTo(Offset(-1f, -1f)) }
    waitForIdle()
}

/**
 * Swipes the set [set] of [exercise] to the left, [distance] far: [SwipeDistance.SHORT] leaves the bin open, [SwipeDistance.LONG]
 * removes the set (ARCH-010 D-6). The swipe starts [SwipeDistance.EDGE] plus a little from the window's right edge, at the height of
 * the set's reps field, on the root, so that it is a finger on the row and not a movement of one field.
 */
fun ComposeUiTest.swipeSet(exercise: String, set: Int, distance: Dp = SwipeDistance.SHORT) {
    val window = windowSize()
    val row = drawnBounds(
        hasSetTextAction() and (hasText(WorkoutTexts.reps(exercise, set)) or hasContentDescription(WorkoutTexts.reps(exercise, set))),
    )
    // The first root is the app's; a hint or the name of an icon that is shown is a popup with a root of its own.
    onAllNodes(isRoot())[0].performTouchInput {
        val y = (row.top + row.bottom).toPx() / 2
        val startX = (window.right - SwipeDistance.EDGE - 8.dp).toPx()
        swipe(start = Offset(startX, y), end = Offset(startX - distance.toPx(), y))
    }
    waitForIdle()
}
