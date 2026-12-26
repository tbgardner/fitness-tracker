package io.github.tbgardner.fitness.app.exercises

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.model.MuscleGroup

/** The two sides of the body the picture shows, side by side (ARCH-005 D-8). */
internal enum class BodySide { Front, Back }

/** The size of one side's drawing board: 100 wide, 200 high. Shapes are given in these units and scaled to the picture's height. */
private const val BOARD_WIDTH = 100f
private const val BOARD_HEIGHT = 200f

/** A simple shape of the body: an oval or a rounded rectangle, belonging to a muscle group or to none (`null`). */
internal sealed interface BodyShape {
    val side: BodySide
    val group: MuscleGroup?

    data class Oval(
        override val side: BodySide,
        override val group: MuscleGroup?,
        val centreX: Float,
        val centreY: Float,
        val radiusX: Float,
        val radiusY: Float,
    ) : BodyShape

    data class Plate(
        override val side: BodySide,
        override val group: MuscleGroup?,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val radius: Float,
    ) : BodyShape
}

private fun oval(side: BodySide, group: MuscleGroup?, x: Float, y: Float, rx: Float, ry: Float): BodyShape =
    BodyShape.Oval(side, group, x, y, rx, ry)

private fun plate(side: BodySide, group: MuscleGroup?, l: Float, t: Float, r: Float, b: Float, radius: Float = 6f): BodyShape =
    BodyShape.Plate(side, group, l, t, r, b, radius)

/** A shape and its mirror image across the middle of the board (x = 50), for the left and the right of the body. */
private fun pair(side: BodySide, group: MuscleGroup?, x: Float, y: Float, rx: Float, ry: Float): List<BodyShape> =
    listOf(oval(side, group, x, y, rx, ry), oval(side, group, BOARD_WIDTH - x, y, rx, ry))

/**
 * The fixed set of shapes of the picture (ARCH-005 D-8): chest is drawn on the front only, back on the back only and every other group on both sides, and the
 * parts that belong to no group (head, neck, hands, feet, hips) are drawn in the neutral colour. The shapes do not overlap, so
 * that the secondary group's lighter colour is the same everywhere it is drawn.
 */
internal val BodyShapes: List<BodyShape> = buildList {
    val front = BodySide.Front
    val back = BodySide.Back
    // Front: head, neck, shoulders, chest, arms, core, hips, legs.
    add(oval(front, null, 50f, 14f, 11f, 13f))
    add(plate(front, null, 44f, 28f, 56f, 36f, 3f))
    addAll(pair(front, MuscleGroup.SHOULDERS, 27f, 44f, 10f, 9f))
    addAll(pair(front, MuscleGroup.CHEST, 40f, 56f, 12f, 10f))
    addAll(pair(front, MuscleGroup.ARMS, 16f, 70f, 6f, 15f))
    addAll(pair(front, MuscleGroup.ARMS, 12f, 105f, 5f, 15f))
    addAll(pair(front, null, 10f, 127f, 4f, 6f))
    add(plate(front, MuscleGroup.CORE, 38f, 70f, 62f, 108f))
    add(plate(front, null, 36f, 110f, 64f, 120f, 5f))
    addAll(pair(front, MuscleGroup.LEGS, 41f, 142f, 9f, 20f))
    addAll(pair(front, MuscleGroup.LEGS, 41f, 181f, 6f, 15f))
    // Back: head, neck, rear shoulders, upper back, arms, lower back, hips, legs.
    add(oval(back, null, 50f, 14f, 11f, 13f))
    add(plate(back, null, 44f, 28f, 56f, 36f, 3f))
    addAll(pair(back, MuscleGroup.SHOULDERS, 27f, 44f, 10f, 9f))
    add(plate(back, MuscleGroup.BACK, 38f, 38f, 62f, 76f, 8f))
    addAll(pair(back, MuscleGroup.ARMS, 16f, 70f, 6f, 15f))
    addAll(pair(back, MuscleGroup.ARMS, 12f, 105f, 5f, 15f))
    addAll(pair(back, null, 10f, 127f, 4f, 6f))
    add(plate(back, MuscleGroup.CORE, 40f, 79f, 60f, 108f))
    add(plate(back, null, 36f, 110f, 64f, 120f, 5f))
    addAll(pair(back, MuscleGroup.LEGS, 41f, 142f, 9f, 20f))
    addAll(pair(back, MuscleGroup.LEGS, 41f, 181f, 6f, 15f))
}

/**
 * The colour of a shape of [group] for an exercise with the main group [main] and the secondary group [secondary]: the group's
 * colour at full strength for the main group, at the theme's secondary opacity for the secondary one, the neutral grey for the rest.
 */
internal fun shapeColour(group: MuscleGroup?, main: MuscleGroup, secondary: MuscleGroup?): Color = when {
    group == null -> AppTheme.musclePictureNeutral
    group == main -> AppTheme.muscleGroups[group.ordinal]
    group == secondary -> AppTheme.muscleGroups[group.ordinal].copy(alpha = AppTheme.musclePictureSecondaryOpacity)
    else -> AppTheme.musclePictureNeutral
}

private fun DrawScope.draw(shape: BodyShape, colour: Color, scale: Float, originX: Float) {
    when (shape) {
        is BodyShape.Oval -> drawOval(
            colour,
            topLeft = Offset(originX + (shape.centreX - shape.radiusX) * scale, (shape.centreY - shape.radiusY) * scale),
            size = Size(shape.radiusX * 2 * scale, shape.radiusY * 2 * scale),
        )
        is BodyShape.Plate -> drawRoundRect(
            colour,
            topLeft = Offset(originX + shape.left * scale, shape.top * scale),
            size = Size((shape.right - shape.left) * scale, (shape.bottom - shape.top) * scale),
            cornerRadius = CornerRadius(shape.radius * scale),
        )
    }
}

/**
 * The muscle picture of an exercise card (ARCH-005 D-8, UXD-005 §3): the front and the back of the body, drawn from [BodyShapes]
 * in the theme's colours. It is hidden from the accessibility tree: the card's text names the groups.
 */
@Composable
internal fun MusclePicture(main: MuscleGroup, secondary: MuscleGroup?, height: Dp = AppTheme.musclePictureHeight) {
    val sideWidth = height * (BOARD_WIDTH / BOARD_HEIGHT)
    val gap = 8.dp
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(gap)) {
        BodySide.entries.forEach { side ->
            Canvas(Modifier.width(sideWidth).height(height)) {
                val scale = size.height / BOARD_HEIGHT
                BodyShapes.filter { it.side == side }.forEach { draw(it, shapeColour(it.group, main, secondary), scale, 0f) }
            }
        }
    }
}
