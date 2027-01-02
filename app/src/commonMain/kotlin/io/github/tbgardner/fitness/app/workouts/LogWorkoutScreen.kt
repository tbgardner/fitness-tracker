@file:OptIn(ExperimentalTime::class)

package io.github.tbgardner.fitness.app.workouts

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import io.github.tbgardner.fitness.app.LocalClock
import io.github.tbgardner.fitness.app.LocalTimeZone
import io.github.tbgardner.fitness.app.auth.rememberNoticeReport
import io.github.tbgardner.fitness.app.exercises.ExercisePicker
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.auth_error_unexpected
import io.github.tbgardner.fitness.app.resources.workout_error_future_date
import io.github.tbgardner.fitness.app.resources.workout_error_no_exercises
import io.github.tbgardner.fitness.app.resources.workout_error_no_sets
import io.github.tbgardner.fitness.app.resources.workout_error_not_saved
import io.github.tbgardner.fitness.app.resources.workout_error_reps
import io.github.tbgardner.fitness.app.resources.workout_error_too_many_exercises
import io.github.tbgardner.fitness.app.resources.workout_error_too_many_sets
import io.github.tbgardner.fitness.app.resources.workout_error_weight
import io.github.tbgardner.fitness.app.resources.workout_first_time
import io.github.tbgardner.fitness.app.rest.LocalRestKeeper
import io.github.tbgardner.fitness.app.rest.NotificationsExplanation
import io.github.tbgardner.fitness.app.rest.RestBar
import io.github.tbgardner.fitness.app.rest.RestOverBar
import io.github.tbgardner.fitness.app.rest.RestRowSlot
import io.github.tbgardner.fitness.app.rest.RestSight
import io.github.tbgardner.fitness.app.rest.RestTimeChangeRow
import io.github.tbgardner.fitness.app.rest.RestTimeChip
import io.github.tbgardner.fitness.app.rest.RestTimerCard
import io.github.tbgardner.fitness.app.ui.AlertExtra
import io.github.tbgardner.fitness.app.ui.AlertSpec
import io.github.tbgardner.fitness.app.ui.AppAlert
import io.github.tbgardner.fitness.app.ui.AppIcon
import io.github.tbgardner.fitness.app.ui.BackLevel
import io.github.tbgardner.fitness.app.ui.BarMenu
import io.github.tbgardner.fitness.app.ui.BottomBar
import io.github.tbgardner.fitness.app.ui.BottomStrip
import io.github.tbgardner.fitness.app.ui.Card
import io.github.tbgardner.fitness.app.ui.CardTitle
import io.github.tbgardner.fitness.app.ui.ClosesOnBack
import io.github.tbgardner.fitness.app.ui.ColumnHeading
import io.github.tbgardner.fitness.app.ui.IconButton
import io.github.tbgardner.fitness.app.ui.LabelledField
import io.github.tbgardner.fitness.app.ui.LocalBackOrder
import io.github.tbgardner.fitness.app.ui.LocalOpenMenus
import io.github.tbgardner.fitness.app.ui.LocalScreenScroll
import io.github.tbgardner.fitness.app.ui.LocalSwipeRows
import io.github.tbgardner.fitness.app.ui.LocalTopBarControls
import io.github.tbgardner.fitness.app.ui.LocalViewportHeight
import io.github.tbgardner.fitness.app.ui.Message
import io.github.tbgardner.fitness.app.ui.MuscleGroupDot
import io.github.tbgardner.fitness.app.ui.PrimaryButton
import io.github.tbgardner.fitness.app.ui.ScreenLabels
import io.github.tbgardner.fitness.app.ui.SwipeRows
import io.github.tbgardner.fitness.app.ui.TOP_BAR_MENU_NAME
import io.github.tbgardner.fitness.app.ui.TextButton
import io.github.tbgardner.fitness.app.ui.TopBarAction
import io.github.tbgardner.fitness.app.ui.TopBarMenuEntry
import io.github.tbgardner.fitness.app.ui.closesOnEscape
import io.github.tbgardner.fitness.app.ui.swipeToTheLeft
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.api.ApiException
import io.github.tbgardner.fitness.shared.api.ErrorCode
import io.github.tbgardner.fitness.shared.api.ExerciseDto
import io.github.tbgardner.fitness.shared.api.FitnessApiClient
import io.github.tbgardner.fitness.shared.api.PreviousPerformanceDto
import io.github.tbgardner.fitness.shared.api.SetDto
import io.github.tbgardner.fitness.shared.api.WorkoutDto
import io.github.tbgardner.fitness.shared.api.WorkoutInputDto
import io.github.tbgardner.fitness.shared.calculation.setText
import io.github.tbgardner.fitness.shared.hint.Hint
import io.github.tbgardner.fitness.shared.hint.HintScreen
import io.github.tbgardner.fitness.shared.rest.isCurrent
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlin.time.ExperimentalTime

/**
 * The log-workout screen (SPEC-001/US-4): date and time, the exercises with their numbered sets, and "Save workout"
 * (createWorkout). A new workout is dated now, or on [day] when that is a past day (CP-002/US-3.AC-2). [onSaved] is called once
 * the API has stored the workout. With an [existing] workout, opened from the
 * calendar (SPEC-001/US-8.AC-4), it shows that workout and saves it with updateWorkout (US-10), lets exercises be removed,
 * and offers "Delete workout" (US-11), whose confirmation shows the date; [onDeleted] is called once deleteWorkout is done.
 * [onCoversNavigation] is told whether an exercise screen is shown over the workout, which hides the phone's navigation bar
 * (SPEC-002/US-2.AC-8).
 * Saving is blocked when the last exercise is removed, and "Delete workout instead" is offered (US-10.AC-3). A save that
 * fails leaves everything entered on screen (US-4.AC-7).
 */
@Composable
internal fun LogWorkoutScreen(
    apiClient: FitnessApiClient,
    onSaved: () -> Unit,
    day: LocalDate? = null,
    existing: WorkoutDto? = null,
    onDeleted: () -> Unit = onSaved,
    onCoversNavigation: (Boolean) -> Unit = {},
    keeper: WorkoutKeeper? = null,
    onDiscarded: () -> Unit = {},
    // A new workout's save was handed to the keeper (ARCH-005 D-6); told the workout's day, so that the calendar shows it.
    onSaving: (LocalDate) -> Unit = { onSaved() },
    // The wide layout of the web (ARCH-005 D-9): two columns of cards and the exercise list always open at the right.
    wide: Boolean = false,
) {
    val excludeWorkoutId = existing?.id
    val backOrder = LocalBackOrder.current
    val clock = LocalClock.current
    val timeZone = LocalTimeZone.current
    // What the saved workout holds as saved: the changes to it are measured against this (CP-005/US-1.AC-5).
    val original = remember { existing?.let { savedWorkoutDraft(it, clock.now(), timeZone).content() } }
    val draft = remember {
        // A saved workout opens with its unsaved changes when it has some (CP-005/US-1.AC-5).
        existing?.let { keeper?.openEdit(it, clock.now(), timeZone) ?: savedWorkoutDraft(it, clock.now(), timeZone) }
            // The unfinished workout of the keeper opens with its own date and time, whichever day is selected (CP-005/US-1.AC-2).
            ?: keeper?.open({ newWorkoutMoment(day, clock.now(), timeZone) }, timeZone)
            ?: WorkoutDraft(newWorkoutMoment(day, clock.now(), timeZone), timeZone)
    }
    // A new workout is kept on the device from the first entry (CP-005/US-1.AC-1, ARCH-005 D-5).
    val kept = if (existing == null) keeper else null
    // The rest timer exists only in a current new workout (CP-006/BR-1): new, and dated at most 12 hours in the past.
    val restKeeper = if (existing == null) LocalRestKeeper.current else null
    // The settings are read when a new workout is opened (ARCH-006 D-5).
    if (restKeeper != null) LaunchedEffect(restKeeper) { restKeeper.opened() }
    // While the date is not a date and time, as when it is being typed, the card stays as it was.
    var restOffered by remember { mutableStateOf(true) }
    draft.performedAt()?.let { restOffered = isCurrent(it.instant, clock.now()) }
    // The workout is no longer current: the rest ends without a flash, its alert with it (ARCH-006 D-1, CP-006/US-1.AC-6).
    if (restKeeper != null) LaunchedEffect(restKeeper, restOffered) { if (!restOffered) restKeeper.dateMovedOut() }
    // A saved workout opened while its own changes are being saved can be read, not changed (ARCH-005 Q-1): it keeps nothing.
    val viewOnly = remember {
        existing != null &&
            keeper?.unsavedEdit?.let { it.id == existing.id && it.state == UnsavedState.Saving } == true
    }
    val gone = remember { Gone().also { it.value = viewOnly } }

    // A set of a new workout is finished once (ARCH-006 D-2); with the timer on, that starts the rest (CP-006/US-2). A saved workout
    // has no rest timer (CP-006/BR-1). [set] is the set of [entry] whose field was left.
    fun finishSetAndStartRest(entry: ExerciseDraft, set: SetDraft) {
        if (existing != null) return
        val now = clock.now()
        val timerOn = restKeeper?.timerOn == true
        if (draft.finishSet(set, now) && timerOn && restKeeper != null) {
            restKeeper.start(draft.id, entry.exercise.id, entry.exercise.name, entry.sets.indexOf(set) + 1, now)
        }
    }

    // The screen is left or the app goes to the background: the field that still has the cursor is left too (ARCH-006 D-2).
    fun finishAllSets() {
        draft.exercises.forEach { entry -> entry.sets.toList().forEach { finishSetAndStartRest(entry, it) } }
    }
    if (kept != null) {
        LaunchedEffect(draft) { snapshotFlow { draft.toStored() }.collect { kept.track(draft) } }
        // The screen is left: what was entered is written at once, unless the workout was saved or discarded.
        DisposableEffect(draft) {
            onDispose {
                if (!gone.value) {
                    finishAllSets()
                    kept.track(draft)
                    kept.flush()
                }
            }
        }
        OnAppBackground {
            if (!gone.value) {
                finishAllSets()
                kept.track(draft)
                kept.flush()
            }
        }
    }
    // The changes to a saved workout are kept on the device too, next to the unfinished new workout (CP-005/BR-1).
    val edit = if (existing != null && original != null) keeper else null
    // The first change in this workout while the changes to another one are kept is held back, and the question is asked.
    var held by remember { mutableStateOf(false) }
    var otherFailed by remember { mutableStateOf(false) }
    if (edit != null && existing != null && original != null) {
        LaunchedEffect(draft) {
            snapshotFlow { draft.content() }.collect {
                if (!edit.trackEdit(existing.id, original, draft)) held = true
            }
        }
        DisposableEffect(draft) {
            onDispose {
                if (!gone.value) {
                    edit.trackEdit(existing.id, original, draft)
                    edit.flush()
                }
            }
        }
        OnAppBackground {
            if (!gone.value) {
                edit.trackEdit(existing.id, original, draft)
                edit.flush()
            }
        }
    }
    var confirmingDiscard by remember { mutableStateOf(false) }
    var confirmingDiscardChanges by remember { mutableStateOf(false) }
    // While a save runs an opened saved workout can be read, not changed (ARCH-005 Q-1).
    val locked = viewOnly || (existing != null && keeper?.saving == true)
    val ownChanges = existing != null && edit?.unsavedEdit?.id == existing.id
    var picking by remember { mutableStateOf(false) }
    // The exercise screens cover the phone's navigation bar (SPEC-002/US-2.AC-8); the bar returns when the screen is left.
    DisposableEffect(picking) {
        onCoversNavigation(picking)
        onDispose { onCoversNavigation(false) }
    }
    // A workout that was "Not saved" and is opened again says so, until it is changed (CP-005/US-3.AC-3, AC-7).
    val reopened = remember {
        if (existing == null) {
            keeper?.unsaved?.takeIf { it.state == UnsavedState.NotSaved }
        } else {
            keeper?.unsavedEdit?.takeIf { it.id == existing.id && it.state == UnsavedState.NotSaved }
        }
    }
    var notSavedLine by remember { mutableStateOf(reopened != null) }
    var saving by remember { mutableStateOf(false) }
    var problems by remember { mutableStateOf(emptyList<WorkoutProblem>()) }
    var failure by remember { mutableStateOf<SaveFailure?>(null) }
    var full by remember { mutableStateOf<Full?>(null) }
    var confirmingDelete by remember { mutableStateOf(false) }
    // The alert of a failed save: every reason that isn't a set's field, with today's words (CP-010/US-3.AC-4, ARCH-010 D-9).
    var alerting by remember { mutableStateOf(false) }
    // The set the screen moves to; a new value each time, so that the same set can be asked for again.
    var toSet by remember { mutableStateOf<ScrollToSet?>(null) }
    // The entry to scroll to; a new value each time, so that the same entry can be asked for again.
    var opened by remember { mutableStateOf<Opened?>(null) }
    // Where the cursor is, for the keyboard bar (ARCH-010 D-3); the set that the bar's "Add set" made, whose reps get the cursor.
    val watch = remember { CursorWatch() }
    var focusIn by remember { mutableStateOf<FocusSet?>(null) }
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    // On the web a text is fetched when first read. Read here, when the screen opens, the first-time line is loaded before
    // the first exercise is added, so that it doesn't grow after the first frame of an entry (FLC-042).
    val firstTime = stringResource(Res.string.workout_first_time)

    // What the screen said about the workout no longer holds once it is changed.
    fun changed() {
        notSavedLine = false
        problems = emptyList()
        failure = null
        full = null
        alerting = false
    }

    // The last removal, in memory only (ARCH-010 D-5): it ends after 10 seconds, with the next removal, when "Undo" is used or becomes
    // impossible, and with this screen.
    var lastRemoval by remember { mutableStateOf<LastRemoval?>(null) }
    fun canUndo(last: LastRemoval): Boolean = last.exercise?.let(draft::canRestoreExercise) ?: draft.canRestoreSet(last.entry)
    val undoPossible = lastRemoval?.let(::canUndo) == true
    val (undoSource, undoHeld) = rememberUndoHeld()
    UndoTimer(lastRemoval, undoPossible, undoHeld) { lastRemoval = null }

    fun undo() {
        val last = lastRemoval ?: return
        lastRemoval = null
        // A workout that is being saved can only be read (UXD-010 §5).
        if (saving || locked) return
        if (!canUndo(last)) return
        changed()
        if (last.exercise != null) {
            draft.restoreExercise(last.exercise)
            return
        }
        last.removed?.let(last.entry::restoreSet)
        // The same rest, if it still runs, has its row under the set it stood under (ARCH-010 D-5).
        if (last.restStartedAt != null && last.restNumber != null) {
            restKeeper?.setRestored(draft.id, last.entry.exercise.id, last.restStartedAt, last.restNumber)
        }
    }

    // "Add set" of the keyboard bar: a set at the end of the exercise with the cursor, and the screen moves to it; with 50 sets today's
    // message (ARCH-010 D-3). The cursor moves to the new set, so the set it leaves is no longer the last and adds none of its own.
    fun addSetFromKeyboard(field: SetField) {
        if (saving || locked) return
        changed()
        if (draft.addSet(field.entry)) {
            val added = field.entry.sets.last()
            toSet = ScrollToSet(added)
            focusIn = FocusSet(added)
        } else {
            full = Full.Exercise(field.entry)
        }
    }
    val undoLine: @Composable () -> Unit = {
        lastRemoval?.takeIf { undoPossible }?.let { UndoLine(it.text, undoSource, ::undo) }
    }

    fun chooseExercise(exercise: ExerciseDto) {
        // The wide layout's list is always open: a workout that can't be changed takes nothing from it (ARCH-005 Q-1, D-6).
        if (saving || locked) return
        changed()
        val entry = draft.addExercise(exercise)
        if (entry == null) full = Full.Workout
        opened = entry?.let(::Opened)
        picking = false
    }

    val noticeRequired = rememberNoticeReport()

    fun send(input: WorkoutInputDto) {
        saving = true
        scope.launch {
            try {
                if (existing == null) apiClient.createWorkout(input) else apiClient.updateWorkout(existing.id, input)
                // Saved: nothing is left to continue.
                if (kept != null) {
                    gone.value = true
                    kept.discard()
                }
                restKeeper?.workoutEnded()
                onSaved()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                noticeRequired(e)
                // The server's clock decides too (DES-001 D-8); any other refusal is unexpected.
                if (e.error?.code == ErrorCode.FUTURE_DATE) {
                    problems = listOf(WorkoutProblem.FutureDate)
                    alerting = true
                } else {
                    failure = SaveFailure.Unexpected
                }
            } catch (e: Throwable) {
                // Not only exceptions: the web's engine reports a failed request as an Error.
                failure = SaveFailure.NoConnection
            }
            saving = false
        }
    }

    fun save() {
        // The line goes when the workout is saved (ARCH-010 D-5); a save that fails doesn't bring it back.
        lastRemoval = null
        changed()
        draft.exercises.forEach { entry -> entry.sets.forEach { it.saveTried = true } }
        problems = draft.problems(clock.now())
        // With a wrong set the screen moves to it; every other reason is in one alert, over the set (D-9).
        alerting = problems.any { it != WorkoutProblem.InvalidSet }
        if (WorkoutProblem.InvalidSet in problems) {
            // The exercise with the first wrong set opens, and the screen moves to the set (CP-010/US-8.AC-5, Q-TASK-16-2).
            draft.exercises.firstOrNull { entry -> entry.sets.any { it.repsError || it.weightError } }?.let { entry ->
                draft.openEntry = entry
                toSet = ScrollToSet(entry.sets.first { it.repsError || it.weightError })
            }
        }
        if (problems.isEmpty()) {
            val moment = draft.performedAt()
            // Saving leaves the field that still has the cursor: its set gets its set time too, but no rest starts (FLC-169).
            if (existing == null) clock.now().let { now -> draft.exercises.forEach { e -> e.sets.forEach { draft.finishSet(it, now) } } }
            if (kept != null && moment != null && kept.save(draft)) {
                // The calendar comes first; the request runs in the keeper, which leaving this screen can't cancel (D-6).
                // The workout is saved: its rest ends now, not when the keeper's request ends (CP-006/US-2.AC-8).
                restKeeper?.workoutEnded()
                gone.value = true
                onSaving(moment.localDate)
            } else if (edit != null && existing != null && original != null) {
                if (moment != null && edit.saveEdit(draft, original)) {
                    gone.value = true
                    onSaving(moment.localDate)
                } else if (edit.otherEditDay(existing.id) != null) {
                    // The changes to another saved workout are saved or discarded first (CP-005/US-1.AC-10).
                    held = true
                }
            } else if (kept == null) {
                draft.toInput()?.let(::send)
            }
        }
    }

    // Both workouts stay as they are: this one goes back to what was saved.
    fun cancelOtherChanges() {
        if (existing == null) return
        val saved = savedWorkoutDraft(existing, clock.now(), timeZone)
        draft.dateTime = saved.dateTime
        draft.exercises.clear()
        draft.exercises.addAll(saved.exercises)
        draft.openOnlyExercise()
        otherFailed = false
        held = false
    }

    // The phone's top bar holds "Save workout" and the menu; the wide layout keeps its buttons (UXD-010 §3, PLAN-010/TASK-15).
    val barControls = if (wide) null else LocalTopBarControls.current
    // The entries of the menu: the top bar's on phones, the one at the bottom right in the wide layout (UXD-010 §3).
    val discardWorkoutText = ScreenLabels.DISCARD_WORKOUT
    val discardChangesText = ScreenLabels.DISCARD_CHANGES
    val deleteText = ScreenLabels.DELETE_WORKOUT
    val menuEntries: List<TopBarMenuEntry> = buildList {
        if (kept != null) {
            add(
                TopBarMenuEntry(AppIcon.Close, discardWorkoutText, {
                    kept.track(draft)
                    kept.flush()
                    confirmingDiscard = true
                }, removesForGood = true),
            )
        }
        if (ownChanges && edit != null && !locked) {
            add(
                TopBarMenuEntry(AppIcon.Undo, discardChangesText, {
                    edit.trackEdit(existing.id, original!!, draft)
                    edit.flush()
                    confirmingDiscardChanges = true
                }, removesForGood = true),
            )
        }
        if (existing != null) add(TopBarMenuEntry(AppIcon.Bin, deleteText, { confirmingDelete = true }, removesForGood = true))
    }

    if (barControls != null) {
        val saveName = ScreenLabels.SAVE_WORKOUT
        SideEffect {
            barControls.action = TopBarAction(AppIcon.Check, saveName, ::save, enabled = !saving && !locked, main = true)
            barControls.menuEnabled = !saving && !locked
            barControls.menu = menuEntries
        }
        DisposableEffect(barControls) {
            onDispose {
                barControls.action = null
                barControls.menu = emptyList()
            }
        }
    }

    // Going back closes what is open here, in the order of ARCH-010 D-8; each question is left as its "Cancel" leaves it.
    val deleteAsked = confirmingDelete && existing != null
    val discardChangesAsked = confirmingDiscardChanges && edit != null
    val otherChangesAsked = held && edit != null && existing != null && original != null
    val discardAsked = confirmingDiscard && kept != null
    ClosesOnBack(BackLevel.Question, deleteAsked) { confirmingDelete = false }
    ClosesOnBack(BackLevel.Question, discardChangesAsked) { confirmingDiscardChanges = false }
    ClosesOnBack(BackLevel.Question, otherChangesAsked) { cancelOtherChanges() }
    ClosesOnBack(BackLevel.Question, discardAsked) { confirmingDiscard = false }
    ClosesOnBack(BackLevel.Picker, picking && !wide) { picking = false }

    if (confirmingDelete && existing != null) {
        DeleteWorkoutConfirmation(
            apiClient,
            existing,
            onDeleted = {
                // The workout and its unsaved changes are gone: leaving the screen keeps nothing (CP-005/BR-1).
                gone.value = true
                onDeleted()
            },
            onCancel = { confirmingDelete = false },
        )
        return
    }

    if (confirmingDiscardChanges && edit != null) {
        DiscardChangesConfirmation(
            draft,
            onDiscard = {
                gone.value = true
                edit.discardEdit()
                onDiscarded()
            },
            onCancel = { confirmingDiscardChanges = false },
        )
        return
    }

    // The question is above the workout, which stays as it is on screen (CP-005/US-1.AC-10).
    if (held && edit != null && existing != null && original != null) {
        OtherChangesQuestion(
            edit.otherEditDay(existing.id),
            otherFailed,
            onSave = {
                scope.launch {
                    if (edit.saveOtherEdit(timeZone)) {
                        otherFailed = false
                        held = false
                        edit.trackEdit(existing.id, original, draft)
                    } else {
                        otherFailed = true
                    }
                }
            },
            onDiscard = {
                edit.discardEdit()
                otherFailed = false
                held = false
                edit.trackEdit(existing.id, original, draft)
            },
            onCancel = ::cancelOtherChanges,
        )
    }

    if (confirmingDiscard && kept != null) {
        DiscardWorkoutConfirmation(
            draft,
            onDiscard = {
                gone.value = true
                kept.discard()
                restKeeper?.workoutEnded()
                onDiscarded()
            },
            onCancel = { confirmingDiscard = false },
        )
        return
    }

    // The alert stands over the workout and over the set the screen moved to (D-9). A saved workout without exercises also offers
    // "Delete workout instead", which leads to the question of today (CP-001/US-10.AC-3).
    if (alerting) {
        val messages = problems.filter { it != WorkoutProblem.InvalidSet }.map { problemText(it) }
        val deleteInstead = existing != null && WorkoutProblem.NoExercises in problems
        AppAlert(
            AlertSpec(
                messages,
                onOk = {
                    alerting = false
                    problems = emptyList()
                },
                extra = if (deleteInstead) {
                    AlertExtra(ScreenLabels.DELETE_WORKOUT_INSTEAD) {
                        alerting = false
                        problems = emptyList()
                        confirmingDelete = true
                    }
                } else {
                    null
                },
            ),
        )
    }

    val restShown = restKeeper != null && restOffered && restKeeper.timerOn
    // The explanation and then the phone's question, when the timer is on in a current workout and nobody was asked (CP-006/US-5.AC-3).
    if (restKeeper != null) {
        LaunchedEffect(restKeeper, restShown, restKeeper.alertState) { if (restShown) restKeeper.askIfNeeded() }
        if (restKeeper.explaining) {
            NotificationsExplanation(onContinue = { restKeeper.continueExplanation() })
            return
        }
    }
    if (picking && !wide) {
        // The bar of an over rest stands at the bottom of the picker; choosing it returns to the workout (UXD-006 §3, §4).
        ExercisePicker(apiClient, onChoose = { chosen -> chooseExercise(chosen) }, onClose = { picking = false })
        if (restKeeper != null && restShown) BottomStrip { RestOverBar(restKeeper, onOpen = { picking = false }) }
        return
    }

    // Whether the rest row is in sight; when it is not, the bar at the bottom stands in for it (UXD-006 §3).
    val restSight = remember { RestSight() }

    // The row stands under a set of an exercise of this workout; without one (its exercise was removed) the bar stands in for it.
    fun rowExists(): Boolean {
        val rest = restKeeper?.rest ?: return false
        // The row of a closed exercise is out of sight: the bar stands in for it (ARCH-010 D-4).
        return rest.workoutId == draft.id &&
            draft.exercises.any {
                it.exercise.id == rest.exerciseId && it.sets.isNotEmpty() && (wide || draft.openEntry === it)
            }
    }
    val restBar: @Composable (Modifier) -> Unit = { modifier ->
        if (restKeeper != null && restShown) RestBar(restKeeper, restSight, rowExists(), modifier)
    }
    val restCard: @Composable (Modifier) -> Unit = { modifier ->
        if (restKeeper != null && restOffered) {
            RestTimerCard(
                restKeeper.timerOn,
                { restKeeper.setTimer(!restKeeper.timerOn) },
                modifier,
                restKeeper.alertState,
                restKeeper::openSettings,
            )
        }
    }
    val topMessages: @Composable () -> Unit = {
        if (notSavedLine) {
            // For a date only the server refused, the existing message about the date instead (ARCH-005 §3.2).
            if (reopened?.errorCode == ErrorCode.FUTURE_DATE.name) {
                ProblemMessage(WorkoutProblem.FutureDate)
            } else {
                Message(Res.string.workout_error_not_saved, isError = true)
            }
        }
        if (ownChanges) Message(ScreenLabels.THIS_WORKOUT_HAS_UNSAVED_CHANGES, isError = false)
        val dateField: @Composable (Modifier) -> Unit = { modifier ->
            LabelledField(
                ScreenLabels.DATE_AND_TIME,
                draft.dateTime,
                {
                    draft.dateTime = it
                    changed()
                },
                KeyboardType.Text,
                modifier = modifier.onFocusChanged { watch.dateEntered(it.isFocused) },
                enabled = !locked,
                readable = true,
            )
        }
        if (wide && restKeeper != null && restOffered) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
                dateField(Modifier.weight(1f))
                restCard(Modifier.width(WideRestCardWidth))
            }
        } else {
            dateField(Modifier)
        }
        // On phones under "Date and time"; in the wide layout it stands next to the date, above (UXD-006 §3).
        if (!wide) restCard(Modifier)
    }
    // The times between sets stand in a saved workout only, worked out here from the set times (ARCH-006 D-7, CP-006/US-7).
    val timesShown = if (existing != null) draft.timesBetweenSetsShown() else null

    // A field of [set] was left, by a tap, the keyboard or "Next field".
    fun leaveSet(entry: ExerciseDraft, set: SetDraft) {
        // A set of a new workout is finished once, here (ARCH-006 D-2); a saved workout has no rest timer (CP-006/BR-1).
        // Not while a question stands in the place of the screen (discard, delete): the field loses its focus as the screen goes.
        val questionAsked = confirmingDiscard || confirmingDiscardChanges || confirmingDelete
        if (!questionAsked) finishSetAndStartRest(entry, set)
        // Not while the workout is being left by going back: the field loses its focus as the screen goes.
        // Not when the exercise was closed with the cursor in it: the user didn't leave the field to go on in this exercise.
        val shown = wide || draft.openEntry === entry
        if (backOrder?.leaving != true && !questionAsked && shown && draft.addNextSet(entry, set)) changed()
        // A field was left: what was entered is written at once (ARCH-005 D-5).
        kept?.let {
            it.track(draft)
            it.flush()
        }
    }

    // "Next field" of the keyboard bar (ARCH-010 D-3): the field is left as a tap leaves it, so that the set is finished and the next empty
    // set is there to go to; then the cursor goes to the next field, in the next exercise with an empty field if need be, which opens.
    fun goNext(field: SetField) {
        if (saving || locked) return
        if (!field.reps) leaveSet(field.entry, field.set)
        val next = nextField(draft, field) ?: return
        val target = next.set ?: return
        draft.openEntry = next.entry
        toSet = ScrollToSet(target)
        focusIn = FocusSet(target, next.reps)
    }

    // The hints (ARCH-010 D-7): the first link icon is the one of set 2 of the first open exercise with two sets or more.
    val hintPlace = remember { HintPlace() }
    val openMenus = LocalOpenMenus.current
    val firstLink = firstLinkSet(draft, wide)
    HintEffects(
        hintPlace,
        HintScreen(
            linkIconShown = firstLink != null,
            blocked = (lastRemoval != null && undoPossible) ||
                alerting ||
                held ||
                openMenus.count > 0 ||
                confirmingDelete ||
                confirmingDiscard ||
                confirmingDiscardChanges,
        ),
        firstLink,
        watch.inSet,
        watch.anywhere,
        // Swiping is for the phone layout (CP-010/US-6.AC-6): the wide layout has a bin in every row.
        firstSet = if (wide) null else draft.exercises.firstOrNull()?.sets?.firstOrNull(),
        keyboardExpected = !wide,
    )

    val entryView: @Composable (ExerciseDraft) -> Unit = { entry ->
        CompositionLocalProvider(LocalHintPlace provides hintPlace) {
            ExerciseEntry(
                entry,
                timesBetween = timesShown?.getOrNull(draft.exercises.indexOf(entry)).orEmpty(),
                previous = previous(apiClient, draft, entry, excludeWorkoutId),
                firstTime = firstTime,
                closed = !wide && draft.openEntry !== entry,
                wideLayout = wide,
                onOpen = { draft.openEntry = entry },
                opened = opened?.takeIf { it.entry === entry },
                toSet = toSet?.takeIf { request -> entry.sets.any { it === request.set } },
                focusIn = focusIn?.takeIf { request -> entry.sets.any { it === request.set } },
                watch = watch,
                full = (full as? Full.Exercise)?.entry === entry,
                // The rest time stands next to the exercise only in a current workout with the rest timer on (CP-006/US-6.AC-9).
                restTime = if (restKeeper != null && restOffered && restKeeper.timerOn) restKeeper.restTimeOf(entry.exercise.id) else null,
                onRestTime = { seconds -> restKeeper?.setRestTime(entry.exercise.id, seconds) },
                restSlot = if (restKeeper != null && restOffered && restKeeper.timerOn) {
                    { number -> RestRowSlot(restKeeper, restSight, draft.id, entry.exercise.id, number, entry.sets.size) }
                } else {
                    null
                },
                onChange = ::changed,
                // A set marked as a drop while it is empty: the rest ends (ARCH-006 D-1, CP-006/US-2.AC-7).
                onDropMarked = { number -> restKeeper?.dropMarked(draft.id, entry.exercise.id, number) },
                enabled = !saving && !locked,
                onRemoveSet = { set ->
                    changed()
                    val number = entry.sets.indexOf(set) + 1
                    val line = removedLineOf(set)
                    val rest = restKeeper?.rest?.takeIf { it.workoutId == draft.id && it.exerciseId == entry.exercise.id }
                    val removed = entry.removeSet(set)
                    // The row of a rest after a set below stays under its set (UXD-006 §5); the rest itself goes on.
                    restKeeper?.setRemoved(draft.id, entry.exercise.id, number)
                    // The last removal is kept for "Undo" (ARCH-010 D-5); the one before it is final. An empty set gets no line.
                    lastRemoval = if (removed != null && line != null) {
                        LastRemoval(entry, removed, line, rest?.startedAt, rest?.setNumber, clock.now())
                    } else {
                        null
                    }
                },
                onRemove = {
                    changed()
                    // The exercise is kept for "Undo" (ARCH-010 D-5); the removal before it is final.
                    val removed = draft.removeExercise(entry)
                    lastRemoval = removed?.let {
                        LastRemoval(entry, null, removedExerciseLine(entry), null, null, clock.now(), it)
                    }
                },
                // Leaving a field of the last set may add the next one; the focus and the scroll position stay (CP-005/US-2).
                onLeaveSet = { set -> leaveSet(entry, set) },
                onAddSet = {
                    changed()
                    if (draft.addSet(entry)) opened = Opened(entry) else full = Full.Exercise(entry)
                },
            )
        }
    }
    val discardWorkout: @Composable () -> Unit = {
        if (kept != null && barControls == null && !wide) {
            DiscardButton(ScreenLabels.DISCARD_WORKOUT) {
                kept.track(draft)
                kept.flush()
                confirmingDiscard = true
            }
        }
    }
    val messages: @Composable () -> Unit = {
        when (failure) {
            SaveFailure.NoConnection -> Message(Res.string.workout_error_not_saved, isError = true)
            SaveFailure.Unexpected -> Message(Res.string.auth_error_unexpected, isError = true)
            null -> Unit
        }
    }
    val savedWorkoutButtons: @Composable () -> Unit = {
        if (ownChanges && edit != null && !locked && barControls == null && !wide) {
            DiscardButton(ScreenLabels.DISCARD_CHANGES) {
                edit.trackEdit(existing!!.id, original!!, draft)
                edit.flush()
                confirmingDiscardChanges = true
            }
        }
        if (existing != null) {
            if (barControls == null && !wide) {
                TextButton(ScreenLabels.DELETE_WORKOUT, enabled = !saving && !locked) { confirmingDelete = true }
            }
        }
    }
    val saveButton: @Composable () -> Unit = { PrimaryButton(ScreenLabels.SAVE_WORKOUT, enabled = !saving && !locked, onClick = ::save) }

    if (wide) {
        // The wide layout (ARCH-005 D-9): the exercise cards in two columns, left to right, then down, and the exercise list as a
        // column of 304 dp at the right, always open, with its own scrolling. The draft is the same one as the phone's.
        Row(Modifier.fillMaxWidth().height(LocalViewportHeight.current), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    topMessages()
                    if (full == Full.Workout) Message(Res.string.workout_error_too_many_exercises, isError = true)
                    draft.exercises.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { entry -> Box(Modifier.weight(1f)) { key(entry) { entryView(entry) } } }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                    messages()
                    savedWorkoutButtons()
                }
                // The line with "Undo" stands at the bottom right too, above the rest's bar (UXD-010 §3).
                if (lastRemoval != null && undoPossible) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        Box(Modifier.widthIn(max = WideRestBarWidth)) { undoLine() }
                    }
                }
                // The bar of the rest, 440 dp wide at the bottom right, above the buttons (UXD-006 §3).
                if (restShown && restKeeper.rest != null && restSight.outOfSight(rowExists())) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        restBar(Modifier.widthIn(max = WideRestBarWidth))
                    }
                }
                // The buttons at the bottom right of the workout, outside the scrolling (UXD-005 §3).
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The menu and the check mark are icons (UXD-010 §3): the menu only with entries, the check mark filled.
                    if (menuEntries.isNotEmpty()) WideMenu(menuEntries, enabled = !saving && !locked)
                    Box(Modifier.width(AppTheme.workoutScreenWideSaveWidth)) {
                        IconButton(
                            AppIcon.Check,
                            ScreenLabels.SAVE_WORKOUT,
                            ::save,
                            enabled = !saving && !locked,
                            tint = AppTheme.workoutScreenIconPrimary,
                            filled = true,
                            wide = true,
                            height = AppTheme.workoutScreenWideHeight,
                        )
                    }
                }
            }
            Column(Modifier.width(WideListWidth).fillMaxHeight().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
                ExercisePicker(
                    apiClient,
                    onChoose = { chosen -> chooseExercise(chosen) },
                    onClose = null,
                    compact = true,
                    listTitle = ScreenLabels.ADD_EXERCISE,
                    enabled = !saving && !locked,
                )
            }
        }
        return
    }

    topMessages()
    draft.exercises.forEach { entry -> key(entry) { entryView(entry) } }
    AddExercise(full = full == Full.Workout, empty = draft.exercises.isEmpty(), enabled = !saving && !locked) { picking = true }
    discardWorkout()
    messages()
    // "Save workout" stays in a bar at the bottom while the screen scrolls (UXD-002 §3).
    // On phones "Save workout" is the check mark of the top bar; only the bar of the rest stands at the bottom.
    // The line with "Undo" stands above the rest's bar, or at the bottom (UXD-010 §3, §5).
    val bottomAbove: @Composable () -> Unit = {
        Column {
            undoLine()
            restBar(Modifier)
            // On the keyboard, under what stands above it (ARCH-010 D-3, UXD-010 §3).
            KeyboardBar(
                watch,
                onAddSet = ::addSetFromKeyboard,
                onClose = { focusManager.clearFocus() },
                onNext = ::goNext,
                nextEnabled = { nextField(draft, it) != null },
                hints = hintPlace,
            )
        }
    }
    if (barControls != null) BottomStrip(bottomAbove) else BottomBar(above = bottomAbove, content = saveButton)
    savedWorkoutButtons()
}

/** The set whose link icon is the first on the screen: set 2 of the first open exercise with two sets or more (ARCH-010 D-7). */
private fun firstLinkSet(draft: WorkoutDraft, wide: Boolean): SetDraft? =
    draft.exercises.firstOrNull { (wide || draft.openEntry === it) && it.sets.size >= 2 }?.sets?.get(1)

/** The width of the "Rest timer" card next to the date in the wide workout screen (UXD-006 §3). */
private val WideRestCardWidth = 240.dp

/** The width of the bar of the rest at the bottom right of the wide workout screen (UXD-006-theme `rest_timer.row.wide_bar_width`). */
private val WideRestBarWidth = AppTheme.restTimerRowWideBarWidth

/** The width of the exercise list in the wide workout screen (ARCH-005 D-9). */
private val WideListWidth = 304.dp

/** The menu icon at the bottom right of the wide workout screen: its entries open above it, as the icon is at the bottom. */
@Composable
private fun WideMenu(entries: List<TopBarMenuEntry>, enabled: Boolean) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.width(AppTheme.workoutScreenWideMenuWidth).closesOnEscape(open) { open = false }) {
        IconButton(
            AppIcon.More,
            TOP_BAR_MENU_NAME,
            { open = true },
            enabled = enabled,
            takesCursor = false,
            keyboardReachable = true,
            wide = true,
            height = AppTheme.workoutScreenWideHeight,
        )
        ClosesOnBack(BackLevel.Menu, open) { open = false }
        if (open && enabled) BarMenu(entries, above = true) { open = false }
    }
}

/**
 * The previous performance of [entry]'s exercise for the workout's date (SPEC-001/BR-3, getPreviousPerformance), fetched when
 * the exercise is added and again when the date changes. [excludeWorkoutId] is the workout being edited (US-5.AC-4).
 */
@Composable
private fun previous(apiClient: FitnessApiClient, draft: WorkoutDraft, entry: ExerciseDraft, excludeWorkoutId: String?): PreviousState {
    var state by remember(entry) { mutableStateOf<PreviousState>(PreviousState.Loading) }
    val before = draft.performedAt()?.toString()
    LaunchedEffect(entry, before) {
        // What was shown was for another date.
        state = PreviousState.Loading
        val performedAt = draft.performedAt() ?: return@LaunchedEffect
        try {
            val result = apiClient.getPreviousPerformance(entry.exercise.id, performedAt, excludeWorkoutId)
            state = result.previous?.let(PreviousState::Found) ?: PreviousState.FirstTime
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // SA-2: DES-001 maps no message to this failure, so its catch-all.
            state = PreviousState.Failed
        }
    }
    return state
}

private sealed interface PreviousState {
    data object Loading : PreviousState

    data object FirstTime : PreviousState

    data object Failed : PreviousState

    class Found(val performance: PreviousPerformanceDto) : PreviousState
}

/** The text of a set, as on the calendar (ARCH-005 D-4): "5 × 105", "8 reps". */
private fun previousCellText(set: SetDto): String = setText(set.reps, set.weightKg)

internal val MONTH_NAMES =
    listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

/** "<day> <month>", for example "8 March" (DES-001 §3.2). */
private fun previousDate(date: LocalDate) = "${date.day} ${MONTH_NAMES[date.month.ordinal]}"

/** Set once the workout was saved or discarded: leaving the screen then keeps nothing. Not state: nothing is drawn from it. */
private class Gone {
    var value = false
}

private enum class SaveFailure { NoConnection, Unexpected }

/** What is full: the workout (40 exercises) or one of its entries (50 sets). */
private sealed interface Full {
    data object Workout : Full

    class Exercise(val entry: ExerciseDraft) : Full
}

/** Not a data class: each request to move to a set is a new one. */
private class ScrollToSet(val set: SetDraft)

/** Not a data class: each request to put the cursor in a set's reps is a new one. */
private class FocusSet(val set: SetDraft, val reps: Boolean = true)

/** Not a data class: each request to show an entry is a new one. */
private class Opened(val entry: ExerciseDraft)

/**
 * "Add exercise": a dumbbell with a plus in a dashed outline, so that it isn't taken for "Add set" (UXD-010 §3). With no exercise in
 * the workout the text of an empty workout stands over it. The message of a refused one is scrolled into view: the user comes back
 * from the picker.
 */
@Composable
private fun AddExercise(full: Boolean, empty: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(full) {
        if (full) {
            withFrameNanos {}
            requester.bringIntoView()
        }
    }
    val dash = AppTheme.workoutScreenAddExerciseDash
    val shape = RoundedCornerShape(AppTheme.workoutScreenAddExerciseRadius)
    Column(modifier = Modifier.fillMaxWidth().bringIntoViewRequester(requester), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (full) Message(Res.string.workout_error_too_many_exercises, isError = true)
        if (empty) BasicText(ScreenLabels.NO_EXERCISES_YET, style = AppTheme.body.toTextStyle(AppTheme.textSecondary))
        IconButton(
            AppIcon.AddExercise,
            ScreenLabels.ADD_EXERCISE,
            onClick,
            Modifier.clip(shape).drawBehind {
                val width = AppTheme.workoutScreenAddExerciseBorder.toPx()
                drawRoundRect(
                    dash,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(AppTheme.workoutScreenAddExerciseRadius.toPx()),
                    style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))),
                )
            },
            enabled = enabled,
            tint = AppTheme.workoutScreenAddExerciseIcon,
            iconSize = AppTheme.workoutScreenIconAddExercise,
            wide = true,
            height = AppTheme.workoutScreenAddExerciseHeight,
        )
    }
}

/** An exercise's name, its sets and "Add set to <name>", which is scrolled into view when the entry is [opened]. */
@Composable
private fun ExerciseEntry(
    entry: ExerciseDraft,
    timesBetween: List<String?>,
    previous: PreviousState,
    firstTime: String,
    closed: Boolean,
    wideLayout: Boolean,
    onOpen: () -> Unit,
    opened: Opened?,
    toSet: ScrollToSet?,
    focusIn: FocusSet?,
    watch: CursorWatch,
    full: Boolean,
    restTime: Int?,
    onRestTime: (Int) -> Unit,
    restSlot: (@Composable (Int) -> Unit)?,
    onChange: () -> Unit,
    onDropMarked: (Int) -> Unit,
    onRemove: (() -> Unit)?,
    enabled: Boolean,
    onRemoveSet: ((SetDraft) -> Unit)?,
    onLeaveSet: (SetDraft) -> Unit,
    onAddSet: () -> Unit,
) {
    val name = entry.exercise.name
    val addSet = remember { BringIntoViewRequester() }
    val cursors = remember { SetCursors() }
    // The cursor has moved before the set went (ARCH-010 D-6); should the row that went have taken the focus with it, it is put back.
    LaunchedEffect(cursors.pending) {
        if (cursors.pending != null) {
            withFrameNanos {}
            cursors.placeCursor()
        }
    }
    // "Add set" of the keyboard bar: after the new row has been laid out, the cursor goes to its reps.
    LaunchedEffect(focusIn) {
        if (focusIn != null) {
            // Twice: an exercise that was closed is drawn open first.
            withFrameNanos {}
            withFrameNanos {}
            cursors.of(focusIn.set).let { if (focusIn.reps) it.reps else it.weight }.requestFocus()
        }
    }
    LaunchedEffect(opened) {
        if (opened != null) {
            // After the new row has been laid out.
            withFrameNanos {}
            addSet.bringIntoView()
        }
    }
    // The card's top in the window, and where it was when the user tapped it: after the exercises change, the screen scrolls by what
    // the card moved, so that the name that was tapped stays where it is (CP-010/US-8.AC-2). Scrolling is instant: nothing slides.
    val scroll = LocalScreenScroll.current
    var top by remember { mutableFloatStateOf(0f) }
    var anchor by remember { mutableStateOf<Float?>(null) }
    val card = remember { BringIntoViewRequester() }
    LaunchedEffect(closed) {
        val was = anchor
        if (!closed && was != null) {
            anchor = null
            withFrameNanos {}
            scroll?.scrollBy(top - was)
            // Then no further than the open exercise needs to be in sight; the name stays in sight with it.
            card.bringIntoView()
        }
    }
    val place = Modifier.onGloballyPositioned { top = it.positionInRoot().y }.bringIntoViewRequester(card)
    // "Remove sets": every set shows its bin until the check mark (CP-010/US-4.AC-7); going back closes it (ARCH-010 D-8).
    var removingSets by remember { mutableStateOf(false) }
    LaunchedEffect(closed) { if (closed) removingSets = false }
    ClosesOnBack(BackLevel.Bins, removingSets && !closed) { removingSets = false }
    if (closed) {
        ClosedExercise(entry, place) {
            anchor = top
            onOpen()
        }
        return
    }
    // Closed again when the rest time goes away, as when the rest timer is turned off.
    var changingRest by remember(restTime == null) { mutableStateOf(false) }
    val fontScale = LocalDensity.current.fontScale
    // The card's own width decides between the wide and the narrow values of the theme (UXD-010-theme `workout_screen.narrow_below`).
    BoxWithConstraints(Modifier.fillMaxWidth().then(place)) {
        val narrow = maxWidth < AppTheme.workoutScreenNarrowBelow
        // The wide layout draws a bin in every row; so does "Remove sets" (ARCH-010 D-6).
        val look = SetLook(narrow, twoLines = fontScale >= TWO_LINES_FROM_FONT_SCALE, binColumn = wideLayout || removingSets)
        Card(
            // An open exercise says so in the phone layout, where the others can be closed (ARCH-010 §3.2).
            modifier = if (wideLayout) Modifier else Modifier.semantics { stateDescription = EXPANDED },
            padding = if (narrow) AppTheme.workoutScreenCardNarrowPadding else AppTheme.workoutScreenCardPadding,
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { CardTitle(name) }
                if (restTime != null) RestTimeChip(name, restTime) { changingRest = !changingRest }
                ExerciseMenu(
                    name,
                    enabled = enabled,
                    removingSets = removingSets,
                    // The wide layout draws its bins all the time: it offers "Remove exercise" only.
                    onRemoveSets = if (wideLayout) null else onRemoveSet?.let { { removingSets = true } },
                    onRemoveExercise = onRemove,
                    onDone = { removingSets = false },
                )
            }
            if (restTime != null && changingRest) RestTimeChangeRow(name, restTime, onRestTime)
            if (!look.twoLines) SetColumnHeadings(entry.exercise.bodyweight, look)
            // One line high in every state, so that the sets don't move when the answer arrives (FLC-042); a date doesn't reserve
            // the room of the longer first-time line (CP-010/US-1.AC-5). What only keeps the place is not in the accessibility tree.
            // The line stays in the previous-performance column, and wraps there (DES-002 §3.2, D-8).
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(look.columnGap)) {
                Box(Modifier.weight(if (look.twoLines) 1f else look.previous)) {
                    PreviousText(PLACE_OF_A_DATE, look, Modifier.alpha(0f).clearAndSetSemantics {})
                    when (previous) {
                        PreviousState.Loading -> Unit

                        PreviousState.Failed -> Message(Res.string.auth_error_unexpected, isError = true)

                        PreviousState.FirstTime -> Message(firstTime, isError = false, Modifier.fillMaxWidth())

                        is PreviousState.Found -> PreviousText(
                            previousDate(previous.performance.performedAt.dateTime.date),
                            look,
                            Modifier.fillMaxWidth(),
                        )
                    }
                }
                if (!look.twoLines) {
                    Spacer(Modifier.weight(look.reps))
                    Spacer(Modifier.weight(look.weight))
                    Spacer(Modifier.width(AppTheme.workoutScreenSetRowDrop))
                    if (look.binColumn) Spacer(Modifier.width(AppTheme.workoutScreenRemoveColumnWidth))
                }
            }
            // A row per set number up to the longer of the two: a previous set with no set entered yet shows alone (US-5.AC-1).
            val previousSets = (previous as? PreviousState.Found)?.performance?.sets.orEmpty()
            repeat(maxOf(entry.sets.size, previousSets.size)) { index ->
                val set = entry.sets.getOrNull(index)
                if (set != null) {
                    // Keyed by the set, so that a row keeps its fields, and the cursor in them, when the set before it goes.
                    key(set) {
                        SetRow(
                            name,
                            index + 1,
                            set,
                            previousSets.getOrNull(index),
                            look,
                            // The time since the set before stands above the set; for a first set, under the date (UXD-006 §3).
                            timesBetween.getOrNull(index),
                            onChange,
                            onDropMarked,
                            // A set that is gone is not left: nothing finishes or follows it (ARCH-010 D-6).
                            { if (!cursors.gone(set, entry)) onLeaveSet(set) },
                            enabled,
                            onRemoveSet?.takeIf { enabled }?.let { remove -> { cursors.remove(set, entry, remove) } },
                            binInRow = look.binColumn,
                            cursor = cursors.of(set),
                            nextIsDrop = entry.sets.getOrNull(index + 1)?.drop == true,
                            toSet = toSet?.takeIf { it.set === set },
                            entry = entry,
                            watch = watch,
                        )
                    }
                    // The row stands under the set that started the rest (UXD-006 §5); its own scope reads the rest.
                    restSlot?.invoke(index + 1)
                } else {
                    // A previous set with no set entered yet: its cell alone, in the first column.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(look.columnGap),
                    ) {
                        if (look.twoLines) {
                            PreviousCell(index + 1, previousSets[index], look, Modifier.weight(1f))
                        } else {
                            PreviousCell(index + 1, previousSets[index], look, Modifier.weight(look.previous))
                            Spacer(Modifier.weight(look.reps))
                            Spacer(Modifier.weight(look.weight))
                            Spacer(Modifier.width(AppTheme.workoutScreenSetRowDrop))
                            if (look.binColumn) Spacer(Modifier.width(AppTheme.workoutScreenRemoveColumnWidth))
                        }
                    }
                }
            }
            if (full) Message(Res.string.workout_error_too_many_sets, isError = true)
            // The hint about adding a set stands here when no keyboard bar is shown (ARCH-010 D-7).
            val hints = LocalHintPlace.current
            val plusHint = hints != null && hints.plusEntry === entry && !hints.addOnBar
            if (plusHint) HintAnchorLifetime(hints, Hint.AddSet, entry)
            Column(
                modifier = Modifier.bringIntoViewRequester(addSet)
                    .then(if (plusHint) Modifier.hintAnchor(hints, Hint.AddSet) else Modifier),
            ) {
                if (plusHint && hints != null) HintBubble(hints, Hint.AddSet)
                val shape = RoundedCornerShape(AppTheme.workoutScreenAddSetRadius)
                val label = ScreenLabels.addSet(name)
                IconButton(
                    AppIcon.Plus,
                    label,
                    onAddSet,
                    Modifier.clip(shape).background(AppTheme.workoutScreenAddSetFill, shape).border(1.dp, AppTheme.border, shape),
                    tint = AppTheme.workoutScreenAddSetIcon,
                    iconSize = AppTheme.workoutScreenIconBar,
                    wide = true,
                    height = AppTheme.workoutScreenAddSetHeight,
                )
            }
        }
    }
}

/**
 * A closed exercise (UXD-010 §3): its name, the muscle group's dot, the number of its sets and the sets as text, and an arrow down.
 * The whole card is the button. Opening it changes nothing in the workout (ARCH-010 D-4). The text is one line, cut with "…"; a screen
 * reader reads all of it. With large text the sets stand on two lines (UXD-010 §5).
 */
@Composable
private fun ClosedExercise(entry: ExerciseDraft, modifier: Modifier, onOpen: () -> Unit) {
    val name = entry.exercise.name
    val line = closedExerciseLine(entry)
    val twoLines = LocalDensity.current.fontScale >= TWO_LINES_FROM_FONT_SCALE
    val shape = RoundedCornerShape(AppTheme.cornerLarge)
    val latest by rememberUpdatedState(onOpen)
    Row(
        modifier.fillMaxWidth()
            .background(AppTheme.surface, shape)
            .border(1.dp, AppTheme.border, shape)
            .clip(shape)
            .heightIn(min = AppTheme.touchTargetMin)
            // As [DiscardButton]: a press must not take the focus from the field being edited, or leaving that field would add the
            // next set under it and move the card away from the press (CP-005/US-2). The keyboard still reaches it through the focus.
            .onKeyEvent { event ->
                val presses = event.key == Key.Enter || event.key == Key.Spacebar
                if (presses && event.type == KeyEventType.KeyUp) latest()
                presses
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { latest() } }
            .padding(AppTheme.workoutScreenClosedExercisePadding)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                stateDescription = COLLAPSED
                onClick {
                    latest()
                    true
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.workoutScreenClosedExerciseGap),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MuscleGroupDot(entry.exercise.mainMuscleGroup)
                CardTitle(name)
            }
            BasicText(
                line,
                maxLines = if (twoLines) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                style = AppTheme.small.toTextStyle(AppTheme.textSecondary).copy(fontSize = AppTheme.workoutScreenClosedExerciseSetsSize),
            )
        }
        Image(
            AppIcon.ArrowDown.image,
            contentDescription = null,
            modifier = Modifier.size(AppTheme.workoutScreenIconBar),
            colorFilter = ColorFilter.tint(AppTheme.workoutScreenClosedExerciseIcon),
        )
    }
}

/** "2 sets · 10 × 82.5, 8 × 92.5", "1 set · 8 reps" or "No sets yet" (ARCH-010 §3.2): only the sets that are filled in and valid. */
internal fun closedExerciseLine(entry: ExerciseDraft): String {
    val sets = entry.setsToSave().mapNotNull { it.toSet() }
    if (sets.isEmpty()) return "No sets yet"
    return "${sets.size} ${if (sets.size == 1) "set" else "sets"} · " + sets.joinToString(", ") { setText(it.reps, it.weightKg) }
}

/** The state of a closed exercise's card (ARCH-010 §3.2). */
private const val COLLAPSED = "Collapsed"

/** The state of an open exercise (ARCH-010 §3.2). */
private const val EXPANDED = "Expanded"

/** The headings "Previous", "Reps" and "kg" over the three columns, hidden from the accessibility tree (ARCH-005 §3.2 stays). */
@Composable
private fun SetColumnHeadings(bodyweight: Boolean, look: SetLook) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(look.columnGap)) {
        ColumnHeading("Previous", Modifier.weight(look.previous))
        ColumnHeading("Reps", Modifier.weight(look.reps))
        ColumnHeading(if (bodyweight) "+ kg" else "kg", Modifier.weight(look.weight))
        Spacer(Modifier.width(AppTheme.workoutScreenSetRowDrop))
        if (look.binColumn) Spacer(Modifier.width(AppTheme.workoutScreenRemoveColumnWidth))
    }
}

/** The text size of a date, which keeps the place of the previous performance's line while it is loaded. */
private const val PLACE_OF_A_DATE = "24 December"

/** From this text scale on a row breaks into two lines (UXD-010 §5, "Large text"). */
private const val TWO_LINES_FROM_FONT_SCALE = 1.3f

/**
 * The sizes of a set row, from the theme's `workout_screen` block: the narrow values for a card below 400 dp (a 360 dp phone), and
 * two lines for large text: the previous performance, then the fields and the link icon.
 */
private class SetLook(narrow: Boolean, val twoLines: Boolean, val binColumn: Boolean = false) {
    // With a bin in the row (the wide layout, "Remove sets") a narrow card gives the fields less (`workout_screen.remove_column.narrow`).
    private val squeezed = narrow && binColumn
    val columnGap = if (narrow) AppTheme.workoutScreenSetRowNarrowColumnGap else AppTheme.workoutScreenSetRowColumnGap
    val previous = when {
        squeezed -> AppTheme.workoutScreenRemoveColumnNarrowPrevious
        narrow -> AppTheme.workoutScreenSetRowNarrowPrevious
        else -> AppTheme.workoutScreenSetRowPrevious
    }
    val reps = if (squeezed) AppTheme.workoutScreenRemoveColumnNarrowReps else AppTheme.workoutScreenSetRowReps
    val weight = if (squeezed) AppTheme.workoutScreenRemoveColumnNarrowWeight else AppTheme.workoutScreenSetRowWeight
    val fieldPadding = if (narrow) AppTheme.workoutScreenSetRowNarrowFieldPadding else AppTheme.workoutScreenSetRowFieldPadding
    val previousSize = when {
        squeezed -> AppTheme.workoutScreenRemoveColumnNarrowPreviousSize
        narrow -> AppTheme.workoutScreenSetRowNarrowPreviousSize
        else -> AppTheme.workoutScreenSetRowPreviousSize
    }
    val indent = if (narrow) AppTheme.workoutScreenDropNarrowIndent else AppTheme.workoutScreenDropIndent
}

/** A previous-performance text, in the secondary text colour; it wraps to a second line instead of being clipped (D-8). */
@Composable
private fun PreviousText(text: String, look: SetLook, modifier: Modifier = Modifier) {
    BasicText(text, modifier = modifier, style = AppTheme.body.toTextStyle(AppTheme.textSecondary).copy(fontSize = look.previousSize))
}

/** The cell of set [number]'s previous performance; empty when there is none. */
@Composable
private fun PreviousCell(number: Int, previous: SetDto?, look: SetLook, modifier: Modifier) {
    PreviousText(
        previous?.let(::previousCellText).orEmpty(),
        look,
        modifier.semantics { contentDescription = ScreenLabels.previousOfSet(number) },
    )
}

/** A modifier that calls [onLeave] when the field it is on loses the focus it had. */
@Composable
private fun leaveWhenFocusLost(onLeave: () -> Unit): Modifier {
    var hadFocus by remember { mutableStateOf(false) }
    val latest by rememberUpdatedState(onLeave)
    return Modifier.onFocusChanged {
        if (hadFocus && !it.hasFocus) latest()
        hadFocus = it.hasFocus
    }
}

/**
 * A set: its previous performance, the reps and the weight and, from the second set on, the link icon; without a number
 * (CP-010/US-9.AC-1). A drop's previous performance stands further in, with a line to the set above; its fields stay in line
 * (US-9.AC-2, UXD-010 §3).
 */
@Composable
private fun SetRow(
    exerciseName: String,
    number: Int,
    set: SetDraft,
    previous: SetDto?,
    look: SetLook,
    timeBetween: String?,
    onChange: () -> Unit,
    onDropMarked: (Int) -> Unit,
    onLeave: () -> Unit,
    enabled: Boolean,
    onRemove: (() -> Unit)?,
    binInRow: Boolean,
    cursor: SetCursor,
    nextIsDrop: Boolean,
    toSet: ScrollToSet?,
    entry: ExerciseDraft,
    watch: CursorWatch,
) {
    val leave = leaveWhenFocusLost(onLeave)
    // The keyboard bar follows the cursor; a row that goes takes its cursor with it.
    val repsAt = SetField(entry, set, reps = true)
    val weightAt = SetField(entry, set, reps = false)
    DisposableEffect(set) {
        onDispose {
            watch.left(repsAt)
            watch.left(weightAt)
        }
    }
    // A save was refused for this set: the screen moves to it and to its message (CP-010/US-3.AC-2, ARCH-010 D-9).
    val inSight = remember { BringIntoViewRequester() }
    LaunchedEffect(toSet) {
        if (toSet != null) {
            // After the message has been laid out.
            withFrameNanos {}
            inSight.bringIntoView()
        }
    }
    val lineColour = AppTheme.workoutScreenDropLineColor
    // Where the row proper stands in this column: under the time since the set before, and as high as its first line. What follows
    // the row (the remove button, the field messages) lies between this set and the next one, and the line crosses it.
    var timeHeight by remember { mutableStateOf(0) }
    var rowHeight by remember { mutableStateOf(0) }
    // The swipe (ARCH-010 D-6): the row follows a finger to the left and uncovers its bin, which lies behind the row at all times, in
    // the accessibility tree too. A bin drawn in the row ("Remove sets", the wide layout) takes its place; then there is no swipe.
    val swipeable = !binInRow
    val rows = LocalSwipeRows.current ?: remember { SwipeRows() }
    val density = LocalDensity.current
    val revealPx = with(density) { AppTheme.workoutScreenSwipeReveal.toPx() }
    var dragged by remember { mutableStateOf<Float?>(null) }
    var whole by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val offset = if (swipeable) dragged ?: if (rows.open === set) revealPx else 0f else 0f
    val binName = ScreenLabels.removeSet(exerciseName, number)
    val hints = LocalHintPlace.current
    DisposableEffect(hints, set) { onDispose { hints?.rows?.remove(set) } }
    // The hint about swiping stands at the first set of the workout (ARCH-010 D-7).
    val swipeHint = swipeable && hints != null && hints.swipeSet === set
    if (swipeHint) HintAnchorLifetime(hints, Hint.Swipe, set)
    Box(
        Modifier.fillMaxWidth().onGloballyPositioned {
            whole = it
            hints?.rowAt(set, IntRect(it.positionInWindow().round(), it.size))
            if (swipeHint) hints?.anchorAt(Hint.Swipe, IntRect(it.positionInWindow().round(), it.size))
        }
            // The row that slides out of its place is cut at the card's padding; a row at rest draws its drop line beyond its bounds.
            .then(if (offset > 0f) Modifier.clipToBounds() else Modifier)
            // On the box that stays in its place: what the finger does is measured from it, and the row moves.
            .swipeToTheLeft(
                enabled = swipeable && onRemove != null,
                mayStart = { at ->
                    // A swipe that starts less than 24 dp from the right edge of the screen is left to the phone.
                    val edge = rows.rightEdge
                    val start = whole?.takeIf { it.isAttached }?.localToRoot(at)
                    edge == null || start == null || edge - start.x >= with(density) { AppTheme.workoutScreenSwipeEdge.toPx() }
                },
                onDrag = {
                    dragged = it
                    // The first swipe closes the hint about swiping (ARCH-010 D-7).
                    if (swipeHint && hints?.active == Hint.Swipe) hints.close()
                },
                onRelease = { far ->
                    dragged = null
                    when {
                        far >= with(density) { AppTheme.workoutScreenSwipeRemoveFrom.toPx() } -> {
                            rows.closeIf(set)
                            onRemove?.invoke()
                        }
                        // Let go from 40 dp on: the row stays open on the bin.
                        far >= with(density) { SWIPE_OPENS_FROM.toPx() } -> {
                            rows.binArea = {
                                whole?.takeIf {
                                    it.isAttached
                                }?.boundsInRoot()?.let { Rect(it.right - revealPx, it.top, it.right, it.bottom) }
                            }
                            rows.open = set
                        }
                        else -> rows.closeIf(set)
                    }
                },
            ),
    ) {
        if (swipeHint && hints != null) HintBubble(hints, Hint.Swipe)
        if (swipeable) {
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(with(density) { offset.toDp() })
                        .background(AppTheme.workoutScreenSwipeFill),
                )
                Box(
                    Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(AppTheme.workoutScreenSwipeReveal),
                    contentAlignment = Alignment.Center,
                ) {
                    IconButton(
                        AppIcon.Bin,
                        binName,
                        {
                            rows.closeIf(set)
                            onRemove?.invoke()
                        },
                        enabled = onRemove != null,
                        tint = AppTheme.workoutScreenSwipeIcon,
                        iconSize = AppTheme.workoutScreenIconRow,
                        // A press on the bin doesn't take the cursor; the keyboard reaches it only while it is drawn (ARCH-010 D-6).
                        takesCursor = false,
                        keyboardReachable = offset > 0f,
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(inSight)
                .offset { IntOffset(-offset.roundToInt(), 0) }
                // Opaque, so that the bin behind the row is not seen until the row moves.
                .then(if (swipeable) Modifier.background(AppTheme.surface) else Modifier)
                // A row that isn't swiped takes the touches on its whole area (and does nothing with them): a touch on an empty spot of
                // it must not reach the bin behind it, which only the screen reader may use until the row is open (ARCH-010 D-6).
                .then(if (swipeable) Modifier.pointerInput(Unit) {} else Modifier)
                .drawBehind {
                    // A drop is joined to the set above by a line in the accent colour (UXD-010 §3): from the set above, down the left edge
                    // of the previous-performance column, round a corner to this set's previous performance.
                    val width = AppTheme.workoutScreenDropLine.toPx()
                    val x = width / 2
                    val centre = (if (timeBetween == null) 0 else timeHeight) + rowHeight / 2f
                    val radius = AppTheme.workoutScreenDropLineRadius.toPx()
                    val gap = AppTheme.workoutScreenCardGap.toPx()
                    val stroke = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    if (set.drop) {
                        val corner = Path().apply {
                            moveTo(x, -gap)
                            lineTo(x, centre - radius)
                            quadraticTo(x, centre, x + radius, centre)
                            lineTo(look.indent.toPx() - LINE_TO_TEXT.toPx(), centre)
                        }
                        drawPath(corner, lineColour, style = stroke)
                    }
                    // Down to the next drop; a set that isn't a drop leaves the line clear of its own text.
                    if (nextIsDrop) {
                        val from = if (set.drop) centre else centre + LINE_CLEARANCE.toPx()
                        drawLine(lineColour, Offset(x, from), Offset(x, size.height + gap), width)
                    }
                },
        ) {
            if (timeBetween != null) {
                BasicText(
                    timeBetween,
                    modifier = Modifier.onSizeChanged { timeHeight = it.height }.padding(bottom = AppTheme.workoutScreenCardGap),
                    style = AppTheme.small.toTextStyle(AppTheme.textSecondary),
                )
            }
            val previousCell: @Composable (Modifier) -> Unit = { modifier ->
                Row(modifier) {
                    if (set.drop) Spacer(Modifier.width(look.indent))
                    PreviousCell(number, previous, look, Modifier.weight(1f))
                }
            }
            val repsField: @Composable (Modifier) -> Unit = { modifier ->
                LabelledField(
                    ScreenLabels.reps(exerciseName, number),
                    set.reps,
                    {
                        set.reps = it
                        onChange()
                    },
                    KeyboardType.Number,
                    modifier = modifier.then(leave).focusRequester(cursor.reps).onFocusChanged {
                        cursor.inReps = it.isFocused
                        if (it.isFocused) watch.entered(repsAt) else watch.left(repsAt)
                    },
                    errorMessage = if (set.repsError) stringResource(Res.string.workout_error_reps) else null,
                    drawCaption = false,
                    enabled = enabled,
                    readable = true,
                    leaveOnDone = true,
                    horizontalPadding = look.fieldPadding,
                )
            }
            val weightField: @Composable (Modifier) -> Unit = { modifier ->
                LabelledField(
                    if (set.bodyweight) ScreenLabels.addedWeight(exerciseName, number) else ScreenLabels.weight(exerciseName, number),
                    set.weight,
                    {
                        set.weight = it
                        onChange()
                    },
                    KeyboardType.Decimal,
                    modifier = modifier.then(leave).focusRequester(cursor.weight).onFocusChanged {
                        cursor.inWeight = it.isFocused
                        if (it.isFocused) watch.entered(weightAt) else watch.left(weightAt)
                    },
                    errorMessage = if (set.weightError) stringResource(Res.string.workout_error_weight) else null,
                    drawCaption = false,
                    enabled = enabled,
                    readable = true,
                    leaveOnDone = true,
                    horizontalPadding = look.fieldPadding,
                )
            }
            // From set 2 on (CP-005/BR-5, US-5.AC-4); set 1 keeps the slot empty.
            val dropIcon: @Composable () -> Unit = {
                if (number >= 2) {
                    // The hint about drop sets stands at the first link icon (ARCH-010 D-7).
                    val isAnchor = hints != null && hints.anchorSet === set
                    if (isAnchor) HintAnchorLifetime(hints, Hint.Drop, set)
                    Box(if (isAnchor) Modifier.hintAnchor(hints, Hint.Drop) else Modifier) {
                        IconButton(
                            AppIcon.Link,
                            ScreenLabels.dropOf(exerciseName, number),
                            {
                                set.drop = !set.drop
                                // Only the mark on an empty set ends the rest; a finished set's mark changes no rest (CP-006/US-2.AC-7).
                                if (set.drop && set.isEmpty) onDropMarked(number)
                                onChange()
                            },
                            enabled = enabled,
                            state = set.drop,
                            tint = if (set.drop) AppTheme.workoutScreenIconPrimary else AppTheme.workoutScreenIconFill,
                            iconSize = AppTheme.workoutScreenIconDrop,
                            // The keyboard reaches it and a press must not take the cursor from the field being edited (CP-005/US-2, NFR-2).
                            takesCursor = false,
                            keyboardReachable = true,
                            frame = if (set.drop) AppTheme.workoutScreenIconPrimary else null,
                            shownName = ScreenLabels.DROP_SET,
                        )
                        if (isAnchor && hints != null) HintBubble(hints, Hint.Drop)
                    }
                } else {
                    Spacer(Modifier.width(AppTheme.workoutScreenSetRowDrop))
                }
            }
            // The bin drawn in the row: the wide layout and "Remove sets" (ARCH-010 D-6, UXD-010 §3); its name is the one of the swipe's bin.
            val binButton: @Composable () -> Unit = {
                IconButton(
                    AppIcon.Bin,
                    binName,
                    { onRemove?.invoke() },
                    enabled = onRemove != null,
                    tint = AppTheme.workoutScreenIconDanger,
                    iconSize = AppTheme.workoutScreenIconRow,
                    takesCursor = false,
                    keyboardReachable = true,
                )
            }
            if (look.twoLines) {
                Column(verticalArrangement = Arrangement.spacedBy(look.columnGap)) {
                    previousCell(Modifier.fillMaxWidth().onSizeChanged { rowHeight = it.height })
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(look.columnGap),
                    ) {
                        repsField(Modifier.weight(look.reps))
                        weightField(Modifier.weight(look.weight))
                        dropIcon()
                        if (binInRow) binButton()
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth().onSizeChanged { rowHeight = it.height },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(look.columnGap),
                ) {
                    previousCell(Modifier.weight(look.previous))
                    repsField(Modifier.weight(look.reps))
                    weightField(Modifier.weight(look.weight))
                    dropIcon()
                    if (binInRow) binButton()
                }
            }
            if (set.repsError) Message(Res.string.workout_error_reps, isError = true)
            if (set.weightError) Message(Res.string.workout_error_weight, isError = true)
        }
    }
}

/** A swipe that is let go from this far stays open on the bin; before it, the row goes back (ARCH-010 D-6). */
private val SWIPE_OPENS_FROM = 40.dp

/** Where the cursor is in the fields of one set, and how to put it there. */
internal class SetCursor {
    val reps = FocusRequester()
    val weight = FocusRequester()
    var inReps = false
    var inWeight = false
}

/**
 * The cursors of the sets of one exercise. Removing the set that has the cursor moves the cursor first, to the same field of the set
 * that takes its place, or of the one before it when none does, so that the keyboard stays open (ARCH-010 D-6, CP-010/US-4.AC-1).
 */
private class SetCursors {
    private val of = HashMap<SetDraft, SetCursor>()

    /** The field to put the cursor in if the removal took it away again: the set's cursor, and whether it is the reps field. */
    var pending by mutableStateOf<Pair<SetCursor, Boolean>?>(null)
        private set

    /** The set whose removal is under way: leaving its field, which the move of the cursor does, finishes nothing. */
    private var going: SetDraft? = null

    fun of(set: SetDraft): SetCursor = of.getOrPut(set) { SetCursor() }

    /** The set is going or no longer in [entry]: leaving its field finishes nothing and adds nothing. */
    fun gone(set: SetDraft, entry: ExerciseDraft): Boolean = set === going || set !in entry.sets

    /** Moves the cursor first, to the same field of the set that takes its place, then removes [set] (ARCH-010 D-6). */
    fun remove(set: SetDraft, entry: ExerciseDraft, removeIt: (SetDraft) -> Unit) {
        val mine = of(set)
        val at = entry.sets.indexOf(set)
        // The set that takes its place, or the one before it when none does.
        val heir = entry.sets.getOrNull(at + 1) ?: entry.sets.getOrNull(at - 1)
        val hadCursor = mine.inReps || mine.inWeight
        val inReps = mine.inReps
        if (hadCursor && heir != null) {
            going = set
            of(heir).let { if (inReps) it.reps else it.weight }.requestFocus()
        }
        removeIt(set)
        going = null
        of.remove(set)
        // The row that went may take the focus with it; the next frame looks, and puts the cursor back if it is gone.
        if (hadCursor && heir != null) pending = of(heir) to inReps
    }

    /** Puts the cursor in the field it should be in, when the removal took it away. */
    fun placeCursor() {
        val (cursor, inReps) = pending ?: return
        pending = null
        if (!(if (inReps) cursor.inReps else cursor.inWeight)) (if (inReps) cursor.reps else cursor.weight).requestFocus()
    }
}

/**
 * The menu next to an open exercise's name (UXD-010 §3): "Remove sets" and "Remove exercise". While the bins of "Remove sets" are
 * drawn, the check mark "Done" stands in its place. The wide layout draws its bins all the time and offers "Remove exercise" only.
 */
@Composable
private fun ExerciseMenu(
    name: String,
    enabled: Boolean,
    removingSets: Boolean,
    onRemoveSets: (() -> Unit)?,
    onRemoveExercise: (() -> Unit)?,
    onDone: () -> Unit,
) {
    if (removingSets) {
        // Like the menu icon: pressing it doesn't take the cursor from the field being edited.
        IconButton(AppIcon.Check, ScreenLabels.DONE, onDone, tint = AppTheme.workoutScreenIconPrimary, takesCursor = false)
        return
    }
    val entries = buildList {
        if (onRemoveSets != null) add(TopBarMenuEntry(AppIcon.Bin, ScreenLabels.REMOVE_SETS, onRemoveSets))
        if (onRemoveExercise !=
            null
        ) {
            add(TopBarMenuEntry(AppIcon.Bin, ScreenLabels.REMOVE_EXERCISE, onRemoveExercise, removesForGood = true))
        }
    }
    if (entries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box(Modifier.closesOnEscape(open) { open = false }) {
        IconButton(AppIcon.More, ScreenLabels.moreFor(name), {
            open = true
        }, enabled = enabled, takesCursor = false, keyboardReachable = true)
        // Back closes an open menu first (ARCH-010 D-8).
        ClosesOnBack(BackLevel.Menu, open) { open = false }
        if (open && enabled) BarMenu(entries) { open = false }
    }
}

/** The line to a drop stops this far short of its previous performance. */
private val LINE_TO_TEXT = 3.dp

/** Half the height of a line of text, plus a little air: the line down to a drop stays this far below the middle of the set above. */
private val LINE_CLEARANCE = 12.dp

/**
 * "Discard workout" in the error colour (UXD-005 §3). Pressing it must not take the focus from the field being edited, or leaving
 * that field would add the next set under it and move the button away from the press (CP-005/US-2), as with [DropButton]. The
 * keyboard still reaches it through the focus.
 */
@Composable
private fun DiscardButton(text: String, onClick: () -> Unit) {
    val latest by rememberUpdatedState(onClick)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = AppTheme.touchTargetMin)
            .onKeyEvent { event ->
                val presses = event.key == Key.Enter || event.key == Key.Spacebar
                if (presses && event.type == KeyEventType.KeyUp) latest()
                presses
            }
            .focusable()
            .pointerInput(Unit) { detectTapGestures { latest() } }
            .semantics(mergeDescendants = true) {
                role = Role.Button
                onClick {
                    latest()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = AppTheme.bodyStrong.toTextStyle(AppTheme.error))
    }
}

@Composable
private fun ProblemMessage(problem: WorkoutProblem) {
    // Said at the set's fields.
    if (problem != WorkoutProblem.InvalidSet) Message(problemText(problem), isError = true)
}

/** Today's words for a reason not to save (the alert and the line of a workout that was not saved); a set's own error has none here. */
@Composable
private fun problemText(problem: WorkoutProblem): String = when (problem) {
    // DES-001 maps no message to a text that is not a date and time: its catch-all (standing answer SA-2).
    WorkoutProblem.InvalidDateTime -> stringResource(Res.string.auth_error_unexpected)

    WorkoutProblem.FutureDate -> stringResource(Res.string.workout_error_future_date)

    WorkoutProblem.NoExercises -> stringResource(Res.string.workout_error_no_exercises)

    is WorkoutProblem.NoSets -> stringResource(Res.string.workout_error_no_sets, problem.exerciseName)

    WorkoutProblem.InvalidSet -> ""
}
