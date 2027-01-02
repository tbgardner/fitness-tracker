@file:OptIn(ExperimentalTestApi::class, ExperimentalTime::class, ExperimentalComposeUiApi::class, InternalComposeUiApi::class)

package io.github.tbgardner.fitness.acceptance.ui.support

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.LocalSystemTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.SystemTheme
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.LifecycleOwner
import io.github.tbgardner.fitness.app.App
import io.github.tbgardner.fitness.app.auth.ProviderSignInLauncher
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.allStringResources
import io.github.tbgardner.fitness.app.rest.RestAlert
import io.github.tbgardner.fitness.app.rest.UnavailableRestAlert
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.auth.CognitoClient
import io.github.tbgardner.fitness.shared.draft.DraftStore
import io.github.tbgardner.fitness.shared.draft.InMemoryDraftStore
import io.github.tbgardner.fitness.shared.rest.InMemoryTimerStore
import io.github.tbgardner.fitness.shared.rest.TimerStore
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import org.jetbrains.compose.resources.getString
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/*
 * The ui harness of PLAN-002/TASK-2 (TST-002 strategy ui): the test window width, the fixed clock and time zone, the device's
 * light setting, the automated accessibility scan, and the helpers that find the navigation bar, the groups "Empty month" and
 * "Day panel" and a day cell (DES-002 §3.2). Every screen of the ui tests is started through [setAppContent].
 */

/** The window widths of TST-002's ui cases, in dp (D-4: 1024 and more is wide on the web). */
object WindowWidth {
    const val NARROW = 360
    const val PHONE = 400
    const val JUST_BELOW_WIDE = 1023
    const val WIDE = 1024
    const val WIDER = 1280
}

/** The height of the wide cases' window (TST-005 strategy ui: 1280 x 800 dp), with [WindowWidth.WIDER]. */
object WindowHeight {
    const val WIDE = 800
}

/** The fixed time of TST-002 (test_data): today is 2026-12-15, in a time zone that is given with it (D-6). */
object FixedTime {
    val TODAY: LocalDate = LocalDate(2026, 12, 15)
    val UTC_PLUS_2: TimeZone = TimeZone.of("UTC+2")

    /** The clock of a case: always [now]. */
    /** The clock of TST-005's ui cases: 2026-12-25 18:05, in the zone of this harness's other fixed clocks, UTC+2. */
    val DRAFT_NOW: Instant = LocalDateTime(2026, 12, 25, 18, 5).toInstant(UTC_PLUS_2)
    val DRAFT_TODAY: LocalDate = LocalDate(2026, 12, 25)

    fun clock(now: Instant): Clock = object : Clock {
        override fun now(): Instant = now
    }

    /** Noon of [date] in [zone]: a moment whose date in that zone is [date]. */
    fun noonOf(date: LocalDate = TODAY, zone: TimeZone = TimeZone.UTC): Instant =
        Instant.fromEpochSeconds(date.atStartOfDayIn(zone).epochSeconds + 12 * 3600)
}

/** The device's light or dark setting (D-3), which the app must never follow ([SPEC-002/BR-2]). */
enum class DeviceAppearance { Dark, Light }

/**
 * Reads the app's string resources first: on the web they load asynchronously, on the one thread the test and the app share
 * and the helpers never yield, so a button could be scanned while its label is still empty (as startLoggedInApp notes).
 */
suspend fun loadAppMessages() {
    Res.allStringResources.values.forEach { getString(it) }
}

const val TEST_WINDOW_TAG = "Test window"

/**
 * Shows the app root as [ComposeUiTest.setContent] does, with what TST-002's ui cases set in the test:
 * - [widthDp]: the width the app is given (the window of the test is as wide as given, D-4); null leaves the test window as is;
 * - [heightDp]: the height the app is given, for a case that needs a short window (a screen that must scroll); null leaves it as is;
 * - [allowWide]: the web entry point's flag (D-4), passed to the app root by [AppUnderTest];
 * - [clock] and [timeZone]: LocalClock and LocalTimeZone (D-6); null leaves the app's own;
 * - [appearance]: the device's light setting (D-3);
 * - [uriHandler]: what opens a link (the sign-up screen's "Read the notice"); null leaves the platform's own;
 * - [draftStore]: the store of workout drafts (PLAN-005/TASK-5); null gives the app a new in-memory one for this composition;
 * - [timerStore] and [restAlert] (PLAN-006/TASK-6): the timer store, in memory when null, and the rest alert, one that is not available
 *   (the web) when null;
 * - [phone] (PLAN-010/TASK-6): the keyboard's height, the text size, the screen reader, the way back and the hint store; null gives
 *   the app a phone of this composition with every hint shown and no keyboard.
 */
fun ComposeUiTest.setAppContent(
    cognito: CognitoClient,
    api: FitnessApiClient,
    widthDp: Int? = null,
    allowWide: Boolean = false,
    clock: Clock? = null,
    timeZone: TimeZone? = null,
    appearance: DeviceAppearance = DeviceAppearance.Dark,
    heightDp: Int? = null,
    uriHandler: UriHandler? = null,
    draftStore: DraftStore? = null,
    timerStore: TimerStore? = null,
    restAlert: RestAlert? = null,
    lifecycleOwner: LifecycleOwner? = null,
    phone: Phone? = null,
) {
    setContent {
        AppWindow(
            cognito, api, widthDp, allowWide, clock, timeZone, appearance, heightDp, uriHandler, draftStore, timerStore, restAlert,
            lifecycleOwner, phone,
        )
    }
}

/** What [setAppContent] shows, so that [RestartableApp] can show it again in a new composition. */
@Suppress("DEPRECATION")
@Composable
internal fun AppWindow(
    cognito: CognitoClient,
    api: FitnessApiClient,
    widthDp: Int? = null,
    allowWide: Boolean = false,
    clock: Clock? = null,
    timeZone: TimeZone? = null,
    appearance: DeviceAppearance = DeviceAppearance.Dark,
    heightDp: Int? = null,
    uriHandler: UriHandler? = null,
    draftStore: DraftStore? = null,
    timerStore: TimerStore? = null,
    restAlert: RestAlert? = null,
    lifecycleOwner: LifecycleOwner? = null,
    phone: Phone? = null,
) {
    val system = if (appearance == DeviceAppearance.Light) SystemTheme.Light else SystemTheme.Dark
    val handler = uriHandler ?: LocalUriHandler.current
    // The lifecycle a case moves (DeviceLifecycle), when it gives one; else the platform's own.
    val owner = lifecycleOwner ?: LocalLifecycleOwner.current
    val device = phone ?: remember { Phone() }
    CompositionLocalProvider(LocalSystemTheme provides system, LocalUriHandler provides handler, LocalLifecycleOwner provides owner) {
        WithPhone(device) {
            if (widthDp == null) {
                AppUnderTest(cognito, api, allowWide, clock, timeZone, draftStore, timerStore, restAlert, device)
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    // Starts at the left edge of the test root: a window wider than the root (1280 dp in a 1024 dp root) is placed
                    // there, not centred, so that its left part (the rail) can be reached by a click.
                    // A window higher than the root (an iPhone's 956 dp in a 768 dp root) is moved up by half of the overflow, at most
                    // 20 dp: the top bar can then be reached by a click, and the bottom bar of a window a little too high still can.
                    val cut = minOf(((heightDp?.dp ?: 0.dp) - maxHeight).coerceAtLeast(0.dp) / 2, 20.dp)
                    val height =
                        heightDp?.let { Modifier.wrapContentHeight(Alignment.Top, unbounded = true).requiredHeight(it.dp) } ?: Modifier
                    Box(
                        Modifier.offset(y = -cut).wrapContentWidth(Alignment.Start, unbounded = true).requiredWidth(widthDp.dp).then(height)
                            .testTag(TEST_WINDOW_TAG),
                    ) {
                        AppUnderTest(cognito, api, allowWide, clock, timeZone, draftStore, timerStore, restAlert, device)
                    }
                }
            }
        }
    }
}

/**
 * The one place that calls the app root; it passes `allowWide` (D-4), when a test gives one the draft store (ARCH-005 D-5), and for a
 * [FakeCognitoClient] its provider call (PLAN-004/TASK-20, SA-6: before, every press on a provider button failed, whatever outcome
 * the test set).
 */
@Composable
private fun AppUnderTest(
    cognito: CognitoClient,
    api: FitnessApiClient,
    allowWide: Boolean,
    clock: Clock?,
    timeZone: TimeZone?,
    draftStore: DraftStore?,
    timerStore: TimerStore?,
    restAlert: RestAlert?,
    phone: Phone,
) {
    val store = draftStore ?: remember { InMemoryDraftStore() }
    val timers = timerStore ?: remember { InMemoryTimerStore() }
    App(
        cognitoClient = cognito,
        apiClient = api,
        clock = clock ?: Clock.System,
        timeZone = timeZone ?: TimeZone.currentSystemDefault(),
        allowWide = allowWide,
        draftStore = store,
        timerStore = timers,
        restAlert = restAlert ?: UnavailableRestAlert,
        hintStore = phone.hints,
        keyboardHeight = phone.keyboard,
        openWorkoutRequest = phone.openWorkout,
        providerSignIn = (cognito as? FakeCognitoClient)?.providerSignIn ?: ProviderSignInLauncher.Unavailable,
    )
}

/** The width of the window the app was given by [setAppContent] with a [WindowWidth], in dp. */
fun ComposeUiTest.windowWidth(): Dp = onNodeWithTag(TEST_WINDOW_TAG).getBoundsInRoot().let { it.right - it.left }

/**
 * The automated accessibility scan (SPEC-002/NFR-2), over the merged semantics tree, run by the helpers that act on the app
 * ([click], [press], [openScreen], ...), so every ui run includes it. It fails the test when:
 * - a control that can be clicked or typed into has no accessible name (no text, no label);
 * - a control reports a click action but is disabled-less and has no size (zero width or height: it can't be touched).
 * Compose for Web has no scanner of its own (DES-002 §13), so these are the rules a tree can show. The 48 dp size of the
 * navigation entries is asserted by TC-2.1.1, not here.
 */
fun ComposeUiTest.scanAccessibility() {
    val violations = onAllNodes(
        SemanticsMatcher("an interactive node") { node ->
            node.config.contains(SemanticsActions.OnClick) || node.config.contains(SemanticsActions.SetText)
        },
    ).fetchSemanticsNodes().mapNotNull { node ->
        val named = node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.isNotBlank() } ||
            node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.isNotBlank() } ||
            node.config.getOrNull(SemanticsProperties.EditableText)?.text?.isNotBlank() == true
        val size = node.size
        when {
            !named -> "control ${node.id} has no accessible name (${node.config})"
            size.width <= 0 || size.height <= 0 -> "control ${node.id} has no size"
            else -> null
        }
    }
    assertTrue(violations.isEmpty(), "accessibility scan: ${violations.joinToString("; ")}")
}

// ---- Navigation helpers (DES-002 §3.2, D-5) ------------------------------------------------------------------------

object NavigationTexts {
    const val BAR = "Navigation bar"
    const val CALENDAR = "Calendar"
    const val PRS = "PRs"
    const val PROFILE = "Profile"
    val ENTRIES = listOf(CALENDAR, PRS, PROFILE)
    const val EMPTY_MONTH = "Empty month"
    const val DAY_PANEL = "Day panel"
    const val LOG_WORKOUT = "Log workout"
}

private fun labelled(label: String) = hasContentDescription(label) or hasText(label)

/** The navigation bar: the node labelled "Navigation bar". The unchanged app has none (its entries stand alone). */
fun ComposeUiTest.navigationBar(): SemanticsNodeInteraction = onNode(hasContentDescription(NavigationTexts.BAR), useUnmergedTree = true)

fun ComposeUiTest.navigationBarShown(): Boolean =
    onAllNodes(hasContentDescription(NavigationTexts.BAR), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

/** The navigation entry [name] ("Calendar", "PRs" or "Profile"): the clickable node with that text or label. */
fun ComposeUiTest.navigationEntry(name: String): SemanticsNodeInteraction = onNode(labelled(name) and hasClickAction())

/** Whether the navigation entry [name] reports the selected state in the accessibility tree. */
fun ComposeUiTest.navigationEntrySelected(name: String): Boolean = onAllNodes(labelled(name) and hasClickAction()).fetchSemanticsNodes()
    .any { it.config.getOrNull(SemanticsProperties.Selected) == true }

/** The signed-in check of D-5: a navigation entry is shown ("Profile" is enough). */
fun ComposeUiTest.isSignedInShown(): Boolean =
    onAllNodes(labelled(NavigationTexts.PROFILE) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

fun ComposeUiTest.assertSignedIn() = assertTrue(isSignedInShown(), "the user is logged in: a navigation entry is shown")

/** "Not logged in" of D-5: "Log in" is shown and no entry of the navigation bar is. */
fun ComposeUiTest.assertNotSignedIn() {
    assertTrue(
        onAllNodes(labelled(AuthTexts.LOG_IN) and hasClickAction()).fetchSemanticsNodes().isNotEmpty(),
        "\"${AuthTexts.LOG_IN}\" is shown",
    )
    assertTrue(!isSignedInShown(), "no navigation entry is shown")
}

/** Signs out: first chooses "Profile", where "Log out" is (D-5); then presses "Log out". */
fun ComposeUiTest.signOut() {
    navigationEntry(NavigationTexts.PROFILE).performClick()
    waitForIdle()
    onNode(hasText(AuthTexts.LOG_OUT) and hasClickAction()).performClick()
    waitForIdle()
    scanAccessibility()
}

/** The group "Empty month" (DES-002 §3.2), whose "Log workout" button is not the calendar's own. */
fun ComposeUiTest.emptyMonth(): SemanticsNodeInteraction =
    onNode(hasContentDescription(NavigationTexts.EMPTY_MONTH), useUnmergedTree = true)

/** The group "Day panel" of the wide layout (DES-002 §3.2). */
fun ComposeUiTest.dayPanel(): SemanticsNodeInteraction = onNode(hasContentDescription(NavigationTexts.DAY_PANEL), useUnmergedTree = true)

/**
 * A matcher for the day cell of [isoDate]: its label is "Calendar day <date>", followed by nothing or by a comma and more (the
 * dots and ", Today", DES-002 D-6).
 */
fun dayCellMatcher(isoDate: String): SemanticsMatcher {
    val prefix = HistoryTexts.dayCell(isoDate)
    return SemanticsMatcher("is the day cell of $isoDate") { node ->
        node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it == prefix || it.startsWith("$prefix,") }
    }
}

/** The day cell of [isoDate]. */
fun ComposeUiTest.dayCell(isoDate: String): SemanticsNodeInteraction = onNode(dayCellMatcher(isoDate) and hasClickAction())
