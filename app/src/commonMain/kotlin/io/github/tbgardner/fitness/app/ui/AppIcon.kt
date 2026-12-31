package io.github.tbgardner.fitness.app.ui

import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme

/**
 * The icons of the app, drawn for UXD-010 as vector images on a 24 x 24 grid with a 2 unit round stroke (ARCH-010 D-10): no icon
 * library. The drawing is tinted by [IconButton], so the colour in the path is not shown. An icon has no name here; the name belongs to the button
 * that shows it, which can't be made without one.
 */
enum class AppIcon(internal val image: ImageVector) {
    Back(
        stroked("Back") {
            moveTo(15f, 5f)
            lineTo(8f, 12f)
            lineTo(15f, 19f)
        },
    ),
    More(dots("More")),
    Check(
        stroked("Check") {
            moveTo(5f, 12.5f)
            lineTo(10f, 17.5f)
            lineTo(19f, 7f)
        },
    ),
    Plus(
        stroked("Plus") {
            moveTo(12f, 5f)
            lineTo(12f, 19f)
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        },
    ),
    Close(
        stroked("Close") {
            moveTo(6f, 6f)
            lineTo(18f, 18f)
            moveTo(18f, 6f)
            lineTo(6f, 18f)
        },
    ),
    ArrowDown(
        stroked("ArrowDown") {
            moveTo(6f, 9f)
            lineTo(12f, 15f)
            lineTo(18f, 9f)
        },
    ),
    NextField(
        stroked("NextField") {
            moveTo(5f, 12f)
            lineTo(19f, 12f)
            moveTo(13f, 6f)
            lineTo(19f, 12f)
            lineTo(13f, 18f)
        },
    ),
    CloseKeyboard(
        stroked("CloseKeyboard") {
            moveTo(3f, 5f)
            lineTo(21f, 5f)
            lineTo(21f, 13f)
            lineTo(3f, 13f)
            close()
            moveTo(8f, 17f)
            lineTo(12f, 21f)
            lineTo(16f, 17f)
        },
    ),
    Bin(
        stroked("Bin") {
            moveTo(4f, 7f)
            lineTo(20f, 7f)
            moveTo(9f, 7f)
            lineTo(9f, 4f)
            lineTo(15f, 4f)
            lineTo(15f, 7f)
            moveTo(6f, 7f)
            lineTo(7f, 20f)
            lineTo(17f, 20f)
            lineTo(18f, 7f)
            moveTo(10f, 11f)
            lineTo(10f, 16f)
            moveTo(14f, 11f)
            lineTo(14f, 16f)
        },
    ),
    Undo(
        stroked("Undo") {
            moveTo(9f, 6f)
            lineTo(4f, 11f)
            lineTo(9f, 16f)
            moveTo(4f, 11f)
            lineTo(14f, 11f)
            curveTo(17.5f, 11f, 20f, 13.5f, 20f, 17f)
        },
    ),
    Link(
        stroked("Link") {
            moveTo(10f, 14f)
            lineTo(14f, 10f)
            moveTo(9f, 7f)
            lineTo(11f, 5f)
            curveTo(12.5f, 3.5f, 15f, 3.5f, 16.5f, 5f)
            curveTo(18f, 6.5f, 18f, 9f, 16.5f, 10.5f)
            moveTo(15f, 17f)
            lineTo(13f, 19f)
            curveTo(11.5f, 20.5f, 9f, 20.5f, 7.5f, 19f)
            curveTo(6f, 17.5f, 6f, 15f, 7.5f, 13.5f)
        },
    ),
    AddExercise(
        stroked("AddExercise") {
            moveTo(2f, 9f)
            lineTo(2f, 15f)
            moveTo(5f, 7f)
            lineTo(5f, 17f)
            moveTo(5f, 12f)
            lineTo(12f, 12f)
            moveTo(19f, 12f)
            lineTo(22f, 12f)
            moveTo(16f, 9f)
            lineTo(16f, 15f)
            moveTo(19f, 3f)
            lineTo(19f, 9f)
            moveTo(16f, 6f)
            lineTo(22f, 6f)
        },
    ),
}

private fun stroked(name: String, draw: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(
            stroke = SolidColor(AppTheme.text),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = draw,
        )
    }.build()

/** Three dots one above the other, filled. */
private fun dots(name: String): ImageVector =
    ImageVector.Builder(name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        path(fill = SolidColor(AppTheme.text)) {
            for (y in listOf(5f, 12f, 19f)) {
                moveTo(10.5f, y)
                arcToRelative(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3f, 0f)
                arcToRelative(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, -3f, 0f)
                close()
            }
        }
    }.build()
