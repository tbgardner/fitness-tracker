package io.github.tbgardner.fitness.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import io.github.tbgardner.fitness.app.resources.Res
import io.github.tbgardner.fitness.app.resources.barlow_condensed_bold
import io.github.tbgardner.fitness.app.resources.barlow_condensed_semibold
import io.github.tbgardner.fitness.app.resources.google_sans_medium
import io.github.tbgardner.fitness.app.resources.inter_medium
import io.github.tbgardner.fitness.app.resources.inter_regular
import io.github.tbgardner.fitness.app.resources.inter_semibold
import org.jetbrains.compose.resources.Font

/** The bundled font families (DES-002 D-11), bound to the two [FontRole]s of the theme file. */
class AppFonts(val display: FontFamily, val body: FontFamily, val providerTitle: FontFamily = FontFamily.Default) {
    fun family(role: FontRole): FontFamily = when (role) {
        FontRole.Display -> display
        FontRole.Body -> body
        FontRole.ProviderTitle -> providerTitle
    }
}

/** The fonts the app is showing; the system fonts until [ProvideAppTheme] has loaded the bundled ones. */
val LocalAppFonts = staticCompositionLocalOf { AppFonts(FontFamily.Default, FontFamily.Default) }

/**
 * Provides [AppTheme] and the bundled fonts to the whole app (DES-002 D-2, D-3). There is one set of tokens: the device's light
 * or dark setting is never read (SPEC-002/BR-2).
 */
@Composable
fun ProvideAppTheme(content: @Composable () -> Unit) {
    val display =
        FontFamily(
            Font(Res.font.barlow_condensed_semibold, FontWeight.SemiBold),
            Font(Res.font.barlow_condensed_bold, FontWeight.Bold),
        )
    val body =
        FontFamily(
            Font(Res.font.inter_regular, FontWeight.Normal),
            Font(Res.font.inter_medium, FontWeight.Medium),
            Font(Res.font.inter_semibold, FontWeight.SemiBold),
        )
    // PLAN-004/TASK-19: the title of the two provider buttons (UXD-004 §6), the letters of those two titles only.
    val providerTitle = FontFamily(Font(Res.font.google_sans_medium, FontWeight.Medium))
    CompositionLocalProvider(
        LocalAppTheme provides AppTheme,
        LocalAppFonts provides AppFonts(display, body, providerTitle),
        content = content,
    )
}

/**
 * The Compose text style of a type style of the theme file, in [colour]. Figures are fixed-width ([AppTheme.numbers]). Upper
 * case styles are not converted here: a text of such a style is given in upper case by the screen that shows it.
 */
@Composable
fun AppTextStyle.toTextStyle(colour: Color = AppTheme.text): TextStyle = TextStyle(
    color = colour,
    fontFamily = LocalAppFonts.current.family(role),
    fontSize = size,
    fontWeight = weight,
    lineHeight = lineHeight,
    letterSpacing = tracking,
    fontFeatureSettings = "tnum",
)
