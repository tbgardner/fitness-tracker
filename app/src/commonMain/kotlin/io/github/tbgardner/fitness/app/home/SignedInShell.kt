package io.github.tbgardner.fitness.app.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.calendar.CalendarScreen
import io.github.tbgardner.fitness.app.calendar.DayWorkoutCache
import io.github.tbgardner.fitness.app.calendar.OpenedWorkout
import io.github.tbgardner.fitness.app.calendar.SaveView
import io.github.tbgardner.fitness.app.prs.PrDashboardScreen
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.delete_account_warning
import io.github.tbgardner.fitness.app.rest.LocalOpenWorkoutRequest
import io.github.tbgardner.fitness.app.rest.LocalRestKeeper
import io.github.tbgardner.fitness.app.rest.RestOverBar
import io.github.tbgardner.fitness.app.ui.BackOrder
import io.github.tbgardner.fitness.app.ui.LocalBackOrder
import io.github.tbgardner.fitness.app.ui.LocalSwipeRows
import io.github.tbgardner.fitness.app.ui.LocalTopBarControls
import io.github.tbgardner.fitness.app.ui.ScreenFrame
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.ScreenWithTopBar
import io.github.tbgardner.fitness.app.ui.SlideIn
import io.github.tbgardner.fitness.app.ui.StartButton
import io.github.tbgardner.fitness.app.ui.SwipeRows
import io.github.tbgardner.fitness.app.ui.TopBarControls
import io.github.tbgardner.fitness.app.ui.TopBarSpec
import io.github.tbgardner.fitness.app.ui.closesSwipedRows
import io.github.tbgardner.fitness.app.ui.safeDrawingAndKeyboardPadding
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.workouts.LogOutConfirmation
import io.github.tbgardner.fitness.app.workouts.LogWorkoutScreen
import io.github.tbgardner.fitness.app.workouts.WorkoutKeeper
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/**
 * The app's navigation shell, shown only while the session is signed in (DES-001 §3.1 "Session"): the names of the screens,
 * the navigation (the bar at the bottom, or in the wide layout of the web the rail on the left, DES-002 D-4) and the chosen
 * screen, the calendar first. "Log out" is on Profile only (DES-002 D-5). It keeps no back stack, so nothing of a session
 * can be navigated back to once it has ended. The calendar offers "Log workout" and opens a workout of its days; the PR
 * dashboard lists the user's PRs. Saving a workout returns to the calendar; choosing a screen's
 * name leaves the workout being logged.
 * The confirmation of account deletion, started on the profile, is shown alone until it is cancelled or accepted.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun SignedInShell(
    apiClient: FitnessApiClient,
    allowWide: Boolean,
    onSignOut: () -> Unit,
    keeper: WorkoutKeeper,
    onAccountDeleted: (appleAccessRemoved: Boolean) -> Unit = { onSignOut() },
) {
    val restKeeper = LocalRestKeeper.current
    var shown by remember { mutableStateOf(HomeScreen.Calendar) }
    var loggingWorkout by remember { mutableStateOf(false) }
    // The day selected on the calendar, which a new workout is logged on (CP-002/US-3.AC-2); every "Log workout" button uses it.
    var calendarDay by remember { mutableStateOf<LocalDate?>(null) }
    // The day of the workout that was just saved: the calendar opens on its month with it selected (CP-005/US-3.AC-9).
    var returnedTo by remember { mutableStateOf<LocalDate?>(null) }
    // The day of a workout the keeper found saved at the start, once the device's drafts are read.
    var recoveredUsed by remember { mutableStateOf(false) }
    var openedWorkout by remember { mutableStateOf<String?>(null) }
    // The screen the workout was opened from, which going back returns to (ARCH-010 D-8): Calendar, but PRs after "Rest over" there.
    var cameFrom by remember { mutableStateOf(HomeScreen.Calendar) }
    // The sets of the workouts the calendar has shown, kept until a save or a deletion changes them (ARCH-005 D-7).
    val dayWorkouts = remember { DayWorkoutCache() }
    // An exercise screen (picker, details, create) is shown over Log workout: the phone's bar is left out (SPEC-002/US-2.AC-8).
    var coversNavigation by remember { mutableStateOf(false) }
    var emailToDelete by remember { mutableStateOf<String?>(null) }
    var confirmingLogOut by remember { mutableStateOf(false) }
    // Read while the user is on the other screens, so that the text is loaded when the confirmation is first drawn (FLC-042).
    val deleteWarning = stringResource(Res.string.delete_account_warning)
    // What the device kept is read first: until then the calendar can't tell "Log workout" from "Continue workout".
    LaunchedEffect(keeper) { keeper.load() }
    if (!keeper.ready) {
        Box(Modifier.fillMaxSize().background(AppTheme.background))
        return
    }
    // While a save runs the button is disabled and says what it says (CP-005/US-3.AC-7); after a failed save it continues that workout.
    val startText = if (keeper.hasUnfinished && !keeper.saving) ScreenLabels.CONTINUE_WORKOUT else ScreenLabels.LOG_WORKOUT
    val timeZone = LocalTimeZone.current
    val saves = SaveView(
        keeper.unsaved,
        keeper.lastSaved,
        keeper.savedCount,
        onTryAgain = { keeper.retry(timeZone) },
        onOpen = {
            returnedTo = null
            recoveredUsed = true
            loggingWorkout = true
        },
        edit = keeper.unsavedEdit,
        onTryAgainEdit = { keeper.retryEdit(timeZone) },
        onOpenEdit = {
            returnedTo = null
            recoveredUsed = true
            openedWorkout = it
        },
    )
    emailToDelete?.let { email ->
        ScreenFrame {
            DeleteAccountConfirmation(
                apiClient,
                email,
                deleteWarning,
                // Once the server has accepted the deletion, the account's drafts are removed from the device, then the session
                // ends (CP-005/US-1.AC-8). A failed deletion keeps them.
                onDeleted = { appleAccessRemoved ->
                    keeper.clearAll()
                    restKeeper?.clearAll()
                    onAccountDeleted(appleAccessRemoved)
                },
                onCancel = { emailToDelete = null },
            )
        }
        return
    }
    if (confirmingLogOut) {
        ScreenFrame {
            LogOutConfirmation(
                onLogOut = {
                    keeper.clearAll()
                    restKeeper?.clearAll()
                    onSignOut()
                },
                onCancel = { confirmingLogOut = false },
            )
        }
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(AppTheme.background).safeDrawingAndKeyboardPadding()) {
        val mode = layoutModeFor(allowWide, maxWidth)
        val navigation: @Composable () -> Unit = {
            Navigation(mode, shown) { screen ->
                shown = screen
                returnedTo = null
                recoveredUsed = true
                loggingWorkout = false
                openedWorkout = null
                coversNavigation = false
            }
        }
        // "Rest over" opens the workout as "Continue workout" does (UXD-006 §4).
        val openWorkout = { from: HomeScreen ->
            cameFrom = from
            shown = HomeScreen.Calendar
            returnedTo = null
            recoveredUsed = true
            openedWorkout = null
            coversNavigation = false
            loggingWorkout = true
        }
        val workoutShown = loggingWorkout || openedWorkout != null
        // A new one for each workout that is opened.
        val backOrder = remember(workoutShown) { BackOrder() }
        // What the workout screen puts in its bar: "Save workout" and the menu (PLAN-010/TASK-15).
        val barControls = remember(workoutShown) { TopBarControls() }
        // The workout is left, nothing else: what it holds is written when the screen goes (the same as choosing "Calendar").
        val leaveWorkout = {
            shown = cameFrom
            returnedTo = null
            recoveredUsed = true
            loggingWorkout = false
            openedWorkout = null
            coversNavigation = false
        }
        LaunchedEffect(workoutShown) { if (!workoutShown) cameFrom = HomeScreen.Calendar }
        // On phones the workout has its own top bar and no navigation bar; the wide layout keeps its rail (CP-010/US-1.AC-1).
        val phoneWorkout = workoutShown && mode != LayoutMode.Wide
        BackHandler(enabled = phoneWorkout) { backOrder.goBack(leaveWorkout) }
        // The tap on a rest alert opens the unfinished workout; with none left (it was saved or discarded) it opens nothing.
        val request = LocalOpenWorkoutRequest.current
        LaunchedEffect(request?.pending) {
            if (request?.pending == true) {
                request.consume()
                if (keeper.hasUnfinished) openWorkout(HomeScreen.Calendar)
            }
        }
        val screen: @Composable (Modifier) -> Unit = { modifier ->
            Box(modifier) {
                val onCalendar = shown == HomeScreen.Calendar && !loggingWorkout && openedWorkout == null
                // The wide calendar lays out the month and the day panel itself, each scrolling on its own (UXD-002 §3).
                val wideCalendar = onCalendar && mode == LayoutMode.Wide
                val content: @Composable () -> Unit = {
                    when (shown) {
                        HomeScreen.Calendar ->
                            if (loggingWorkout) {
                                LogWorkoutScreen(
                                    apiClient,
                                    onSaved = { loggingWorkout = false },
                                    day = calendarDay,
                                    onCoversNavigation = { coversNavigation = it },
                                    keeper = keeper,
                                    onDiscarded = {
                                        returnedTo = null
                                        recoveredUsed = true
                                        loggingWorkout = false
                                    },
                                    // The save runs in the keeper: the calendar is shown on the workout's day at once (D-6).
                                    onSaving = {
                                        returnedTo = it
                                        loggingWorkout = false
                                    },
                                    wide = mode == LayoutMode.Wide,
                                )
                            } else if (openedWorkout != null) {
                                OpenedWorkout(
                                    apiClient,
                                    openedWorkout!!,
                                    // A save or a deletion changes the workout: the calendar loads its sets again (ARCH-005 D-7).
                                    onSaved = {
                                        dayWorkouts.clear()
                                        openedWorkout = null
                                    },
                                    // A deleted workout takes its unsaved changes with it (CP-005/BR-1).
                                    onDeleted = {
                                        keeper.deleted(openedWorkout!!)
                                        dayWorkouts.clear()
                                        openedWorkout = null
                                    },
                                    onCoversNavigation = { coversNavigation = it },
                                    cache = dayWorkouts,
                                    keeper = keeper,
                                    onDiscarded = {
                                        returnedTo = null
                                        recoveredUsed = true
                                        openedWorkout = null
                                    },
                                    // The save runs in the keeper: the calendar is shown on the workout's day at once (D-6).
                                    onSaving = {
                                        returnedTo = it
                                        openedWorkout = null
                                    },
                                    wide = mode == LayoutMode.Wide,
                                )
                            } else {
                                CalendarScreen(
                                    apiClient,
                                    onOpenWorkout = {
                                        returnedTo = null
                                        recoveredUsed = true
                                        openedWorkout = it
                                    },
                                    onLogWorkout = {
                                        returnedTo = null
                                        recoveredUsed = true
                                        loggingWorkout = true
                                    },
                                    onDay = { calendarDay = it },
                                    wide = wideCalendar,
                                    cache = dayWorkouts,
                                    startText = startText,
                                    startEnabled = !keeper.saving,
                                    initialDay = returnedTo,
                                    recoveredDay = keeper.recoveredDay.takeIf { !recoveredUsed },
                                    saves = saves,
                                )
                            }
                        HomeScreen.Prs -> PrDashboardScreen(apiClient)
                        HomeScreen.Profile ->
                            ProfileScreen(
                                apiClient,
                                // With an unfinished workout or unsaved changes the user is asked first (CP-005/US-1.AC-6).
                                // Without drafts nothing else is cleared, but the rest settings, pending changes and rest go (CP-006/US-8.AC-3).
                                onLogOut = {
                                    if (keeper.hasDrafts) {
                                        confirmingLogOut = true
                                    } else {
                                        restKeeper?.clearAll()
                                        onSignOut()
                                    }
                                },
                                onDeleteAccount = { emailToDelete = it },
                                onAccountGone = {
                                    restKeeper?.clearAll()
                                    onSignOut()
                                },
                            )
                    }
                }
                if (wideCalendar) {
                    content()
                } else {
                    // The workout screen uses up to 1200 dp of the window, at the left of it (ARCH-005 D-9).
                    val workoutScreen = shown == HomeScreen.Calendar && (loggingWorkout || openedWorkout != null)
                    val wideWorkout = mode == LayoutMode.Wide && workoutScreen
                    val frame: @Composable () -> Unit = {
                        ScreenFrame(
                            insets = false,
                            maxWidth = when {
                                wideWorkout -> WideWorkoutColumn
                                // The workout uses the width of the phone, with the frame's 8 dp at each side (ARCH-010 D-10).
                                workoutScreen -> PhoneWorkoutColumn
                                mode == LayoutMode.Wide -> WideColumn
                                else -> PhoneColumn
                            },
                            alignStart = wideWorkout,
                        ) { content() }
                    }
                    if (phoneWorkout) {
                        // An exercise screen over the workout puts its own title and icon in the bar (PLAN-010/TASK-17).
                        val title = if (loggingWorkout) ScreenLabels.LOG_WORKOUT else ScreenLabels.EDIT_WORKOUT
                        // The row of a set that is open on its bin closes when anything else is touched (ARCH-010 D-6).
                        val swipedRows = remember { SwipeRows() }
                        CompositionLocalProvider(
                            LocalBackOrder provides backOrder,
                            LocalTopBarControls provides barControls,
                            LocalSwipeRows provides swipedRows,
                        ) {
                            Box(Modifier.closesSwipedRows(swipedRows)) {
                                SlideIn {
                                    val cover = barControls.cover
                                    ScreenWithTopBar(
                                        TopBarSpec(
                                            cover?.title ?: title,
                                            onBack = { backOrder.goBack(leaveWorkout) },
                                            action = if (cover != null) cover.action else barControls.action,
                                            menu = if (cover != null) emptyList() else barControls.menu,
                                            menuEnabled = barControls.menuEnabled,
                                        ),
                                    ) {
                                        frame()
                                    }
                                }
                            }
                        }
                    } else {
                        frame()
                    }
                }
                // Only on Calendar, PRs and Profile: not in the workout, nor in a saved workout opened from the calendar (UXD-006 §3).
                val restOverShown = restKeeper != null && !loggingWorkout && openedWorkout == null
                // "Rest over" of the current workout, at the bottom right of a wide window, above "Continue workout" on the calendar
                // (UXD-006 §3). Phones show it above the navigation bar, below.
                if (mode == LayoutMode.Wide && restKeeper != null && restOverShown) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                        RestOverBar(
                            restKeeper,
                            Modifier.padding(
                                end = 16.dp,
                                bottom = if (onCalendar) AboveStartButton else 16.dp,
                            ).width(AppTheme.restTimerRowWideBarWidth),
                            onOpen = { openWorkout(shown) },
                        )
                    }
                }
                // "Log workout" floats bottom right, outside the scrolling area, above the navigation bar (UXD-002 §3).
                if (onCalendar && !wideCalendar) {
                    // The button sits at the bottom right of the content column, not of the whole window.
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        Box(Modifier.widthIn(max = if (mode == LayoutMode.Wide) WideColumn else PhoneColumn).fillMaxSize()) {
                            StartButton(
                                startText,
                                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
                                enabled = !keeper.saving,
                            ) {
                                returnedTo = null
                                recoveredUsed = true
                                loggingWorkout = true
                            }
                        }
                    }
                }
            }
        }
        if (mode == LayoutMode.Wide) {
            Row(Modifier.fillMaxSize()) {
                navigation()
                screen(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                screen(Modifier.weight(1f).fillMaxWidth())
                if (restKeeper != null && !loggingWorkout && openedWorkout == null && !coversNavigation) {
                    RestOverBar(restKeeper, onOpen = { openWorkout(shown) })
                }
                if (!coversNavigation && !phoneWorkout) navigation()
            }
        }
    }
}

/** The space under a bar that stands above "Continue workout": the 24 dp of the screen frame and its 16 dp margin under the button, its 48 dp height and 12 dp between the two. */
private val AboveStartButton = 100.dp

private val PhoneColumn = 400.dp

/** The widest the workout and exercise screens get below the wide layout: a browser window (ARCH-010 D-10). */
private val PhoneWorkoutColumn = 600.dp
private val WideColumn = 560.dp

/** The content of the wide workout screen is at most this wide (ARCH-005 D-9). */
private val WideWorkoutColumn = 1200.dp
