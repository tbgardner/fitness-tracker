package io.github.tbgardner.fitness.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.app.ui.theme.toTextStyle
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import org.jetbrains.compose.resources.StringResource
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
private val CardCorner = RoundedCornerShape(AppTheme.cornerLarge)
private val ChipCorner = RoundedCornerShape(AppTheme.cornerPill)

/** A chip is 40 dp tall inside its 48 dp touch target (UXD-002 §7). */
private val ChipHeight = 40.dp

/** A muscle-group dot in lists (UXD-002-theme.yaml `dot`: "8 in the legend and lists"). */
private val ListDot = 8.dp

private val Body @Composable get() = AppTheme.body.toTextStyle()

/**
 * The dark, scrollable page every screen is shown on, clear of the system bars and the keyboard unless the caller already is
 * ([insets] false, as in the signed-in shell, which keeps its navigation outside the scrolling area). [maxWidth] is the
 * width of the column of content.
 */
@Composable
fun ScreenFrame(insets: Boolean = true, maxWidth: Dp = 400.dp, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(AppTheme.background).then(if (insets) Modifier.safeDrawingPadding() else Modifier)
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            // 8 dp at the sides, so that the calendar's seven day cells are each at least 48 dp wide on a 360 dp phone (NFR-7).
            modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(horizontal = 8.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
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

@Composable
fun Title(text: String) {
    UpperCaseText(text, AppTheme.headline.toTextStyle(), isHeading = true)
}

/** A line of plain text, such as a value the user's data holds. */
@Composable
fun Line(text: String, modifier: Modifier = Modifier) {
    BasicText(text, modifier = modifier, style = Body)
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
fun Message(message: StringResource, isError: Boolean) {
    Message(stringResource(message), isError)
}

/** [Message] for a resource's value that has been filled in, such as one that names an exercise. */
@Composable
fun Message(value: String, isError: Boolean) {
    BasicText(
        value,
        modifier = Modifier.semantics {
            contentDescription = value
            liveRegion = LiveRegionMode.Polite
        },
        style = Body.copy(color = if (isError) ErrorColour else TextColour),
    )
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
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().fieldName(label).semantics { if (errorMessage != null) error(errorMessage) },
        singleLine = true,
        textStyle = AppTheme.bodyStrong.toTextStyle(),
        cursorBrush = SolidColor(AccentColour),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
        visualTransformation =
        if (keyboardType == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { input ->
            Column(
                modifier = Modifier
                    .heightIn(min = MinTouchTarget)
                    .background(AppTheme.surfaceRaised, Corner)
                    .border(if (errorMessage != null) 2.dp else 1.dp, if (errorMessage != null) ErrorColour else AppTheme.border, Corner)
                    .padding(12.dp, 8.dp),
            ) {
                BasicText(label, style = AppTheme.caption.toTextStyle(MutedColour))
                input()
            }
        },
    )
}

/** A checkbox with its label. With an [errorMessage] it is highlighted and in the error state of the accessibility tree. */
@Composable
fun LabelledCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, errorMessage: String?) {
    val colour = if (errorMessage != null) ErrorColour else TextColour
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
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

/** A secondary action shown as a button (UXD-002-theme.yaml `surface_raised`: "secondary buttons"). */
@Composable
fun SecondaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = MinTouchTarget)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .background(AppTheme.surfaceRaised, ButtonCorner)
            .border(1.dp, AppTheme.border, ButtonCorner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        UpperCaseText(text, AppTheme.action.toTextStyle(AccentColour))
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

/**
 * A filter that is on or off, with [label] as its accessibility label and [text] shown (DES-001 §3.2 "<Muscle group>
 * filter"): a 40 dp chip inside a 48 dp touch target (UXD-002 §7), filled with the accent when on. Chips are laid out so
 * that they wrap (UXD-002 §3).
 */
@Composable
fun FilterChip(text: String, label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = label
                this.selected = selected
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = ChipHeight)
                .background(if (selected) AccentColour else AppTheme.surfaceRaised, ChipCorner)
                .border(1.dp, if (selected) AccentColour else AppTheme.border, ChipCorner)
                .padding(horizontal = AppTheme.spacing[3]),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(text, style = AppTheme.small.toTextStyle(if (selected) AppTheme.onAccent else TextColour))
        }
    }
}

/** A muscle group's dot (UXD-002-theme.yaml `dot`: 8 dp in lists); its colour is never the only sign of the group. */
@Composable
fun Dot(colour: Color, size: Dp = ListDot) {
    Box(Modifier.size(size).background(colour, CircleShape))
}

/** The colour of a muscle group's dot: the theme's category colour of the group (UXD-002-theme.yaml, DES-002 D-7). */
fun muscleGroupColour(group: MuscleGroup): Color = when (group) {
    MuscleGroup.CHEST -> AppTheme.chest
    MuscleGroup.BACK -> AppTheme.back
    MuscleGroup.LEGS -> AppTheme.legs
    MuscleGroup.SHOULDERS -> AppTheme.shoulders
    MuscleGroup.ARMS -> AppTheme.arms
    MuscleGroup.CORE -> AppTheme.core
}

/** A card: content on `surface`, with the theme's large corner (UXD-002 §6). */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(AppTheme.surface, CardCorner)
            .border(1.dp, AppTheme.border, CardCorner)
            .padding(AppTheme.spacing[3]),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing[1]),
    ) {
        content()
    }
}

/**
 * A row of a list, on `surface`: an optional [dot] (UXD-002 §3), pressing the [title] chooses it, the [detail] stands beside
 * it, and the button [actionText], named [actionLabel], does the row's other action. The detail is outside the title's
 * button, so that the button is named by the title alone: on the web a button's texts are read as one, and tests find a row
 * by its exact title.
 */
@Composable
fun ListRow(
    title: String,
    detail: String,
    onClick: () -> Unit,
    actionText: String,
    actionLabel: String,
    onAction: () -> Unit,
    dot: Color? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth().background(AppTheme.surface, ButtonCorner).padding(start = AppTheme.spacing[2]),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing[1]),
    ) {
        if (dot != null) Dot(dot)
        Box(
            modifier = Modifier.weight(1f).heightIn(min = MinTouchTarget).clickable(role = Role.Button, onClick = onClick),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicText(title, style = AppTheme.bodyStrong.toTextStyle())
        }
        BasicText(detail, style = AppTheme.small.toTextStyle(MutedColour))
        Box(
            modifier = Modifier
                .heightIn(min = MinTouchTarget)
                .widthIn(min = MinTouchTarget)
                .clickable(role = Role.Button, onClick = onAction)
                .semantics { contentDescription = actionLabel }
                .padding(horizontal = AppTheme.spacing[2]),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(actionText, style = AppTheme.small.toTextStyle(AccentColour))
        }
    }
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
            BasicText(shown, style = AppTheme.bodyStrong.toTextStyle())
        }
        if (open) {
            Column(
                Modifier.fillMaxWidth().padding(
                    top = AppTheme.spacing[0],
                ).background(AppTheme.surface, Corner).border(1.dp, AppTheme.border, Corner),
            ) {
                options.forEach { option ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = MinTouchTarget)
                            .clickable(role = Role.Button) {
                                onSelect(option)
                                open = false
                            }
                            .semantics { selected = option == value }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        BasicText(optionText(option), style = Body.copy(color = if (option == value) AccentColour else TextColour))
                    }
                }
            }
        }
    }
}
