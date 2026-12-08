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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The few controls of the screens, built on Compose foundation. Touch targets are at least 48 dp and the colours meet
// WCAG 2.1 AA contrast on white (SPEC-001/NFR-7).

private val TextColour = Color(0xFF1C1B1F)
private val MutedColour = Color(0xFF49454F)
private val AccentColour = Color(0xFF1B5E9E)
private val ErrorColour = Color(0xFFB3261E)
private val MinTouchTarget = 48.dp
private val Corner = RoundedCornerShape(8.dp)

private val Body = TextStyle(color = TextColour, fontSize = 16.sp)

/** The white, scrollable page every screen is shown on, clear of the system bars and the keyboard. */
@Composable
fun ScreenFrame(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier.fillMaxSize().background(Color.White).safeDrawingPadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            content()
        }
    }
}

@Composable
fun Title(text: String) {
    BasicText(text, modifier = Modifier.semantics { heading() }, style = Body.copy(fontSize = 24.sp, fontWeight = FontWeight.Bold))
}

/** A line of plain text, such as a value the user's data holds. */
@Composable
fun Line(text: String) {
    BasicText(text, style = Body)
}

/** A short explanation next to a control. */
@Composable
fun Hint(message: StringResource) {
    BasicText(stringResource(message), style = Body.copy(color = MutedColour, fontSize = 14.sp))
}

/**
 * A message shown to the user: the resource's value is the text and the accessibility label (DES-001 §3.1 "Message
 * resources"). Screen readers announce it when it appears.
 */
@Composable
fun Message(message: StringResource, isError: Boolean) {
    val value = stringResource(message)
    BasicText(
        value,
        modifier = Modifier.semantics {
            contentDescription = value
            liveRegion = LiveRegionMode.Polite
        },
        style = Body.copy(color = if (isError) ErrorColour else TextColour),
    )
}

/** A one-line text field with its [label] inside, which names the field for tests and screen readers. */
@Composable
fun LabelledField(label: String, value: String, onValueChange: (String) -> Unit, keyboardType: KeyboardType) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().fieldName(label),
        singleLine = true,
        textStyle = Body,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, autoCorrectEnabled = false),
        visualTransformation =
        if (keyboardType == KeyboardType.Password) PasswordVisualTransformation() else VisualTransformation.None,
        decorationBox = { input ->
            Column(
                modifier = Modifier.heightIn(min = MinTouchTarget).border(1.dp, MutedColour, Corner).padding(12.dp, 8.dp),
            ) {
                BasicText(label, style = Body.copy(color = MutedColour, fontSize = 12.sp))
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
            modifier = Modifier.size(20.dp).border(2.dp, colour).background(if (checked) AccentColour else Color.White),
            contentAlignment = Alignment.Center,
        ) {
            // Drawn, not text, so the label alone names the checkbox.
            if (checked) Box(Modifier.size(8.dp).background(Color.White))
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
            .background(if (enabled) AccentColour else MutedColour, Corner)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Body.copy(color = Color.White, fontWeight = FontWeight.Bold))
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
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { if (accessibilityLabel != null) contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Body.copy(color = if (enabled) AccentColour else MutedColour))
    }
}

/**
 * The name of a signed-in screen in the navigation shell: a button, so that tests and screen readers find it as one, with
 * the shown screen's one selected.
 */
@Composable
fun ScreenTab(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .heightIn(min = MinTouchTarget)
            .background(if (selected) AccentColour else Color.White, Corner)
            .border(1.dp, AccentColour, Corner)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text, style = Body.copy(color = if (selected) Color.White else AccentColour))
    }
}
