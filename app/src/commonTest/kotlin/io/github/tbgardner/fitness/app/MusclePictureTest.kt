package io.github.tbgardner.fitness.app

import androidx.compose.ui.graphics.Color
import io.github.tbgardner.fitness.app.exercises.BodyShapes
import io.github.tbgardner.fitness.app.exercises.BodySide
import io.github.tbgardner.fitness.app.exercises.shapeColour
import io.github.tbgardner.fitness.app.ui.theme.AppTheme
import io.github.tbgardner.fitness.shared.model.MuscleGroup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The shapes and colours of the muscle picture (ARCH-005 D-8, CP-005/US-6.AC-1, US-6.AC-2). */
class MusclePictureTest {
    @Test
    fun everyGroupHasShapesAndBothSidesAreDrawn() {
        for (group in MuscleGroup.entries) {
            assertTrue(BodyShapes.any { it.group == group }, "$group has a shape")
        }
        for (side in BodySide.entries) assertTrue(BodyShapes.any { it.side == side }, "the $side has shapes")
    }

    @Test
    fun everyGroupAsMainGroupIsFullAndTheOthersAreNeutralOnBothSides() {
        for (main in MuscleGroup.entries) {
            for (side in BodySide.entries) {
                for (shape in BodyShapes.filter { it.side == side }) {
                    val expected = if (shape.group == main) AppTheme.muscleGroups[main.ordinal] else AppTheme.musclePictureNeutral
                    assertEquals(expected, shapeColour(shape.group, main, null), "$main main, $side, shape of ${shape.group}")
                }
            }
        }
    }

    @Test
    fun everyGroupAsSecondaryGroupIsLighterOnBothSides() {
        for (secondary in MuscleGroup.entries) {
            val main = MuscleGroup.entries.first { it != secondary }
            val lighter: Color = AppTheme.muscleGroups[secondary.ordinal].copy(alpha = AppTheme.musclePictureSecondaryOpacity)
            for (side in BodySide.entries) {
                BodyShapes.filter {
                    it.side == side && it.group == secondary
                }.forEach { assertEquals(lighter, shapeColour(it.group, main, secondary), "$secondary secondary, $side") }
            }
        }
    }

    @Test
    fun partsOfNoGroupStayNeutral() {
        assertTrue(BodyShapes.any { it.group == null })
        for (main in MuscleGroup.entries) {
            assertEquals(AppTheme.musclePictureNeutral, shapeColour(null, main, MuscleGroup.entries.first { it != main }))
        }
    }
}
