package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setText
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.wordmark
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

// The few controls of the screens, built on Compose foundation. Touch targets are at least 48 dp and every colour, size and
// corner is a token of AppTheme (DES-002 D-2), whose colours meet WCAG 2.1 AA contrast on its dark background (SPEC-002/NFR-1).

private val TextColour get() = AppTheme.text
private val MutedColour get() = AppTheme.textMuted
private val AccentColour get() = AppTheme.accent
private val ErrorColour get() = AppTheme.error
private val MinTouchTarget = AppTheme.touchTargetMin
private val Corner = RoundedCornerShape(AppTheme.cornerSmall)

/** A disabled control is shown at 40% opacity (UXD-002 §5). */
private const val DISABLED_ALPHA = 0.4f

private val ButtonCorner = RoundedCornerShape(AppTheme.cornerMedium)

private val Body @Composable get() = AppTheme.body.toTextStyle()

/**
 * The dark, scrollable page every screen is shown on, clear of the system bars and the keyboard unless the caller already is
 * ([insets] false, as in the signed-in shell, which keeps its navigation outside the scrolling area). [maxWidth] is the
 * width of the column of content.
 */
@Composable
fun ScreenFrame(
    insets: Boolean = true,
    maxWidth: Dp = 400.dp,
    // The wide workout screen stays at the left of the window when the window is wider than its content (UXD-005 §3).
    alignStart: Boolean = false,
    content: @Composable () -> Unit,
) {
    val bottomBar = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    val bottomStrip = remember { mutableStateOf<(@Composable () -> Unit)?>(null) }
    CompositionLocalProvider(LocalBottomBar provides bottomBar, LocalBottomStrip provides bottomStrip) {
        Column(
            modifier = Modifier.fillMaxSize().background(
                AppTheme.background,
            ).then(if (insets) Modifier.safeDrawingAndKeyboardPadding() else Modifier),
        ) {
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // The height the content can use without scrolling, less the frame's own padding (ARCH-005 D-9).
                val viewport = maxHeight - FrameVerticalPadding * 2
                val scroll = rememberScrollState()
                Box(
                    modifier = Modifier.fillMaxSize().verticalScroll(scroll),
                    contentAlignment = if (alignStart) Alignment.TopStart else Alignment.TopCenter,
                ) {
                    Column(
                        // 8 dp at the sides, so that the calendar's seven day cells are each at least 48 dp wide on a 360 dp phone (NFR-7).
                        modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth()
                            .padding(horizontal = AppTheme.workoutScreenMargin, vertical = FrameVerticalPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CompositionLocalProvider(LocalViewportHeight provides viewport, LocalScreenScroll provides scroll) { content() }
                    }
                }
            }
            bottomBar.value?.invoke()
            bottomStrip.value?.invoke()
        }
    }
}

private val FrameVerticalPadding = 24.dp

/** The scroll state of the frame, for a screen that keeps what the user tapped where it is while the content around it changes. */
internal val LocalScreenScroll = compositionLocalOf<ScrollState?> { null }

/** The height of the frame's area, less its padding: what a screen that lays itself out in columns (the wide workout) can fill. */
internal val LocalViewportHeight = compositionLocalOf { 600.dp }

private val LocalBottomBar = compositionLocalOf<MutableState<(@Composable () -> Unit)?>> { mutableStateOf(null) }

private val LocalBottomStrip = compositionLocalOf<MutableState<(@Composable () -> Unit)?>> { mutableStateOf(null) }

/**
 * Something that stands at the very bottom of the screen, under any [BottomBar], outside the scrolling area and without a frame of
 * its own (PLAN-006/TASK-30: "Rest over" at the bottom of the exercise picker). It stays while a screen shown in its place sets a [BottomBar].
 */
@Composable
fun BottomStrip(content: @Composable () -> Unit) {
    val host = LocalBottomStrip.current
    val latest = rememberUpdatedState(content)
    DisposableEffect(host) {
        host.value = { latest.value() }
        onDispose { host.value = null }
    }
}

/**
 * A bar at the bottom of the screen, outside the scrolling area (UXD-002 §3, "Save" of Create exercise): [content] is shown
 * in the frame's bar slot while this is part of the screen.
 */
@Composable
fun BottomBar(above: (@Composable () -> Unit)? = null, content: @Composable () -> Unit) {
    val host = LocalBottomBar.current
    val latest = rememberUpdatedState(content)
    val latestAbove = rememberUpdatedState(above)
    DisposableEffect(host) {
        host.value = {
            Column {
                // What stands over the bar, across its full width and without its padding, so that it takes no more room than its own.
                latestAbove.value?.invoke()
                Box(
                    modifier = Modifier.fillMaxWidth().background(
                        AppTheme.bar,
                    ).border(1.dp, AppTheme.border).padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(Modifier.widthIn(max = 400.dp)) { latest.value() }
                }
            }
        }
        onDispose { host.value = null }
    }
}

/** A card of the theme: the surface colour, a 1 dp border and the large corner. */
@Composable
fun Card(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.fillMaxWidth().background(
            AppTheme.surface,
            CardCorner,
        ).border(1.dp, AppTheme.border, CardCorner).padding(padding),
        verticalArrangement = Arrangement.spacedBy(AppTheme.workoutScreenCardGap),
    ) { content() }
}

private val CardCorner = RoundedCornerShape(AppTheme.cornerLarge)

/**
 * A muscle-group dot, 8 dp as in lists (UXD-002-theme.yaml `dot`). Decorative: the row's own text names the group, so the
 * dot adds no accessibility label (DES-002 §3.2 "Unchanged").
 */
@Composable
fun MuscleGroupDot(group: MuscleGroup) {
    Box(Modifier.size(8.dp).background(AppTheme.muscleGroups[group.ordinal], CircleShape).clearAndSetSemantics {})
}

/**
 * A text of an upper case style of the theme (UXD-002-theme.yaml `case: upper`): drawn in upper case, while the
 * accessibility tree keeps the words as given, so that tests and screen readers find "Log in", not "LOG IN" (DES-002 §3.2).
 */
@Composable
private fun UpperCaseText(text: String, style: TextStyle, isHeading: Boolean = false) {
    BasicText(
        text.uppercase(),
        modifier = Modifier.clearAndSetSemantics {
            this.text = AnnotatedString(text)
            if (isHeading) heading()
        },
        style = style,
    )
}

/** The accessibility label of the wordmark (SPEC-002/US-8.AC-2, DES-002 §3.2). */
const val WORDMARK_LABEL = "Fiare"

/**
 * The Fiare wordmark (UXD-002 §3, wordmark 1): one vector drawable of the resources (DES-002 D-11), an image whose text
 * alternative is [WORDMARK_LABEL].
 */
@Composable
fun Wordmark(modifier: Modifier = Modifier) {
    // The image is loaded after the first frame; its own size keeps the place of what is below until then (FLC-042).
    Image(
        painterResource(Res.drawable.wordmark),
        contentDescription = WORDMARK_LABEL,
        modifier = modifier.size(WORDMARK_WIDTH, WORDMARK_HEIGHT),
    )
}

/** The size of composeResources/drawable/wordmark.xml. */
private val WORDMARK_WIDTH = 102.34.dp
private val WORDMARK_HEIGHT = 32.dp

@Composable
fun Title(text: String) {
    UpperCaseText(text, AppTheme.headline.toTextStyle(), isHeading = true)
}

/** The name on a card, such as an exercise's (the `title` style, upper case; the accessibility tree keeps the words as given). */
@Composable
fun CardTitle(text: String) {
    UpperCaseText(text, AppTheme.title.toTextStyle())
}

/**
 * A column heading above a table of cells (the `label` style): visible, and hidden from the accessibility tree, because
 * every cell has its full label (DES-002 §3.2 "Column headings").
 */
@Composable
fun ColumnHeading(text: String, modifier: Modifier = Modifier) {
    BasicText(text.uppercase(), modifier = modifier.clearAndSetSemantics {}, style = AppTheme.label.toTextStyle(MutedColour))
}

/** A line of plain text, such as a value the user's data holds. */
@Composable
fun Line(text: String, modifier: Modifier = Modifier, centered: Boolean = false) {
    BasicText(
        text,
        modifier = if (centered) modifier.fillMaxWidth() else modifier,
        style = if (centered) Body.copy(textAlign = TextAlign.Center) else Body,
    )
}

/** A short explanation next to a control. */
@Composable
fun Hint(message: StringResource) {
    BasicText(stringResource(message), style = AppTheme.small.toTextStyle(MutedColour))
}

/**
 * A message shown to the user: the resource's value is the text and the accessibility label (DES-001 §3.1 "Message
 * resources"). Screen readers announce it when it appears.
 */
@Composable
fun Message(message: StringResource, isError: Boolean, modifier: Modifier = Modifier, centered: Boolean = false) {
    Message(stringResource(message), isError, modifier, centered)
}

/** [Message] for a resource's value that has been filled in, such as one that names an exercise. */
@Composable
fun Message(value: String, isError: Boolean, modifier: Modifier = Modifier, centered: Boolean = false) {
    BasicText(
        value,
        modifier = (if (centered) modifier.fillMaxWidth() else modifier).semantics {
            contentDescription = value
            liveRegion = LiveRegionMode.Polite
        },
        style = Body.copy(
            color = if (isError) ErrorColour else TextColour,
            textAlign = if (centered) TextAlign.Center else TextAlign.Unspecified,
        ),
    )
}

/**
 * An error as UXD-002 §5 shows it: the existing message on a card with a 1 dp border and an icon, both in the error colour,
 * announced to screen readers like [Message].
 */
@Composable
fun ErrorCard(message: StringResource) {
    val value = stringResource(message)
    Row(
        modifier = Modifier.fillMaxWidth().background(AppTheme.surface, CardCorner).border(1.dp, ErrorColour, CardCorner).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The icon is drawn, not text: the message alone is read.
        Box(Modifier.size(24.dp).border(2.dp, ErrorColour, CircleShape).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
            BasicText("!", style = AppTheme.small.toTextStyle(ErrorColour))
        }
        // The text node carries the words and the alert, as in [Message], so tests find it by its text.
        BasicText(
            value,
            modifier = Modifier.weight(1f).semantics {
                contentDescription = value
                liveRegion = LiveRegionMode.Assertive
            },
            style = Body.copy(color = ErrorColour),
        )
    }
}

/**
 * A grey shape where content will be (UXD-002 §5 "Loading"): `surface_raised`, no text, no spinner, hidden from the
 * accessibility tree.
 */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, height: Dp = 48.dp) {
    Box(modifier.fillMaxWidth().heightIn(min = height).background(AppTheme.surfaceRaised, ButtonCorner).clearAndSetSemantics {})
}

/** A text button in the error colour, for a destructive action (UXD-002 §3 Profile, "Delete account"). */
@Composable
fun DestructiveTextButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = MinTouchTarget).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = AppTheme.bodyStrong.toTextStyle(ErrorColour))
    }
}

/**
 * A one-line text field with its [label] inside, which names the field for tests and screen readers. With an [errorMessage]
 * it is highlighted and in the error state of the accessibility tree.
 */
@Composable
fun LabelledField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    drawCaption: Boolean = true,
    enabled: Boolean = true,
    // A field that can't be changed stays a field in the accessibility tree, with its text, that refuses every change: the workout
    // whose changes are being saved can be read (ARCH-005 Q-1, TST-010 TC-3.1.3).
    readable: Boolean = false,
    // Closing the keyboard, with its "Done" key or in another way, takes the cursor out of the field, which leaves it (ARCH-006 D-2).
    leaveOnDone: Boolean = false,
    // The space at each side of the text; a set's fields use less on a narrow card (UXD-010-theme `workout_screen.set_row.field_padding`).
    horizontalPadding: Dp = 12.dp,
) {
    val focusManager = LocalFocusManager.current
    var hasCursor by remember { mutableStateOf(false) }
    if (leaveOnDone && hasCursor) WhenKeyboardCloses { focusManager.clearFocus() }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        modifier = modifier.fillMaxWidth().alpha(if (enabled) 1f else DISABLED_ALPHA)
            .then(if (!enabled && readable) Modifier.semantics { setText { false } } else Modifier)
            .onFocusChanged { hasCursor = it.isFocused }
            // Without a drawn caption (a set's fields, under column headings) the label is the field's accessibility name.
            .then(if (drawCaption) Modifier.fieldName(label) else Modifier.semantics { contentDescription = label })
            .semantics { if (errorMessage != null) error(errorMessage) },
        singleLine = true,
        textStyle = AppTheme.bodyStrong.toTextStyle(),
        cursorBrush = SolidColor(AccentColour),
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            autoCorrectEnabled = false,
            imeAction = if (leaveOnDone) ImeAction.Done else ImeAction.Default,
        ),
        keyboardActions = if (leaveOnDone) KeyboardActions(onDone = { focusManager.clearFocus() }) else KeyboardActions.Default,
        visualTransformation =
        if (keyboardType == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { input ->
            Column(
                modifier = Modifier
                    .heightIn(min = MinTouchTarget)
                    .background(AppTheme.surfaceRaised, Corner)
                    .border(if (errorMessage != null) 2.dp else 1.dp, if (errorMessage != null) ErrorColour else AppTheme.border, Corner)
                    .padding(horizontalPadding, 8.dp),
                // Without a caption the text stands in the middle of the field's height (CP-010/US-1.AC-4).
                verticalArrangement = if (drawCaption) Arrangement.Top else Arrangement.Center,
            ) {
                if (drawCaption) BasicText(label, style = AppTheme.caption.toTextStyle(MutedColour))
                input()
            }
        },
    )
}

/** A checkbox with its label. With an [errorMessage] it is highlighted and in the error state of the accessibility tree. */
@Composable
fun LabelledCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, errorMessage: String?, enabled: Boolean = true) {
    val colour = if (errorMessage != null) ErrorColour else TextColour
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange)
            .semantics { if (errorMessage != null) error(errorMessage) }
            .then(if (errorMessage != null) Modifier.border(2.dp, ErrorColour, Corner) else Modifier)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(20.dp).border(2.dp, colour, Corner)
                .background(if (checked) AccentColour else AppTheme.surface, Corner),
            contentAlignment = Alignment.Center,
        ) {
            // Drawn, not text, so the label alone names the checkbox.
            if (checked) Box(Modifier.size(8.dp).background(AppTheme.onAccent))
        }
        BasicText(label, style = Body.copy(color = colour))
    }
}

/** The screen's main action. */
@Composable
fun PrimaryButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(AccentColour, ButtonCorner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        UpperCaseText(text, AppTheme.action.toTextStyle(AppTheme.onAccent))
    }
}

/**
 * "Continue with Apple" or "Continue with Google" (UXD-004 §3, §6): a white button with the values of the theme's
 * `provider_buttons`, the provider's [logo] and its [titleColour]; Google's has a 1 dp [stroke]. The logo is decorative: the
 * button is read by its [text] alone. Disabled at 40% opacity while a sign-in is busy (UXD-004 §5).
 */
@Composable
fun ProviderButton(text: String, logo: DrawableResource, titleColour: Color, stroke: Color?, enabled: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(AppTheme.providerButtonHeight)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(AppTheme.providerButtonFill, ButtonCorner)
            .then(if (stroke != null) Modifier.border(1.dp, stroke, ButtonCorner) else Modifier)
            .clip(ButtonCorner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.providerLogoGap),
    ) {
        Image(painterResource(logo), contentDescription = null, modifier = Modifier.size(AppTheme.providerLogoBox))
        BasicText(text, style = AppTheme.providerTitle.toTextStyle(titleColour))
    }
}

/** "or" between two thin lines, between the provider buttons and the form (UXD-004 §3). Decorative to screen readers. */
@Composable
fun OrDivider(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.weight(1f).height(1.dp).background(AppTheme.border))
        BasicText(text, style = AppTheme.small.toTextStyle(MutedColour))
        Box(Modifier.weight(1f).height(1.dp).background(AppTheme.border))
    }
}

/**
 * The start button of a screen (UXD-002 §3, "Log workout" on Calendar): a pill in the accent colour that is as wide as its text,
 * placed by the caller outside the scrolling area.
 */
@Composable
fun StartButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(AccentColour, PillCorner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        UpperCaseText(text, AppTheme.action.toTextStyle(AppTheme.onAccent))
    }
}

/**
 * Any other action or offer, shown as a text button. An offer that is a message resource also gives its value as the
 * [accessibilityLabel] (DES-001 §3.1 "Message resources").
 */
@Composable
fun TextButton(text: String, enabled: Boolean = true, accessibilityLabel: String? = null, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (accessibilityLabel != null) contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = AppTheme.bodyStrong.toTextStyle(AccentColour))
    }
}

/** The semantics of a button that only has [label] for its words; a disabled one says so. */
private fun SemanticsPropertyReceiver.named(label: String, enabled: Boolean) {
    text = AnnotatedString(label)
    if (!enabled) disabled()
}

/**
 * A secondary action drawn as a button with a plus icon (UXD-005 §3: "Add set", "Add exercise"): a filled, outlined box with the
 * icon before [text]. [accessibilityLabel], when given, names it for screen readers.
 */
@Composable
fun PlusButton(text: String, enabled: Boolean = true, accessibilityLabel: String? = null, onClick: () -> Unit) {
    val colour = AccentColour
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(AppTheme.surfaceRaised, ButtonCorner)
            .border(1.dp, AppTheme.border, ButtonCorner)
            .clip(ButtonCorner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            // The label replaces the drawn words in the accessibility tree, as the drawn text of a button does elsewhere.
            .then(accessibilityLabel?.let { label -> Modifier.clearAndSetSemantics { named(label, enabled) } } ?: Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Canvas(Modifier.size(16.dp)) {
                val stroke = 2.dp.toPx()
                drawLine(colour, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), stroke)
                drawLine(colour, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), stroke)
            }
            BasicText(text, style = AppTheme.bodyStrong.toTextStyle(AccentColour))
        }
    }
}

/**
 * A filter that is on or off, with [label] as its accessibility label and [text] shown (DES-001 §3.2 "<Muscle group>
 * filter").
 */
@Composable
fun FilterChip(text: String, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .clip(PillCorner)
            .background(if (selected) AccentColour else AppTheme.surfaceRaised, PillCorner)
            .border(1.dp, if (selected) AccentColour else AppTheme.border, PillCorner)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text,
            modifier = Modifier.padding(horizontal = 16.dp),
            style = AppTheme.bodyStrong.toTextStyle(if (selected) AppTheme.onAccent else TextColour),
        )
    }
}

private val PillCorner = RoundedCornerShape(AppTheme.cornerPill)

/** The filter chips, wrapping onto as many lines as the width needs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

/**
 * A field whose value is picked from a list: pressing it shows or hides the [options] under it, and picking one hides
 * them. [label] names the field, as in [LabelledField].
 */
@Composable
fun <T> SelectField(label: String, value: T, options: List<T>, optionText: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val shown = value?.let(optionText).orEmpty()
    Column(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .background(AppTheme.surfaceRaised, Corner)
                .border(1.dp, AppTheme.border, Corner)
                .clickable(role = Role.Button) { open = !open }
                // Where the name replaces the drawn texts (the web), it says the value too.
                .fieldName(if (shown.isEmpty()) label else "$label: $shown")
                .padding(12.dp, 8.dp),
        ) {
            BasicText(label, style = AppTheme.caption.toTextStyle(MutedColour))
            BasicText(shown, style = AppTheme.bodyStrong.toTextStyle(TextColour))
        }
        if (open) {
            options.forEach { option ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = MinTouchTarget)
                        .clickable(role = Role.Button) {
                            onSelect(option)
                            open = false
                        }
                        .background(if (option == value) AppTheme.surfaceRaised else AppTheme.surface)
                        .semantics { selected = option == value }
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicText(optionText(option), style = Body)
                }
            }
        }
    }
}
