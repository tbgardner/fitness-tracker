package io.github.tbgardner.fitness.acceptance.ui.support

import io.github.tbgardner.fitness.shared.model.MuscleGroup

/** One exercise of DES-001-catalogue.yaml. */
data class CatalogueRow(val id: String, val name: String, val main: MuscleGroup, val secondary: MuscleGroup?)

/**
 * The approved catalogue (DES-001-catalogue.yaml, SPEC-001/US-6.AC-4), copied here because the ui level runs in a browser, which
 * cannot read the repository's files (TST-001 test_data: "The catalogue comes from DES-001-catalogue.yaml"). The Kotlin file is
 * generated from the YAML file's rows; a change of the catalogue needs the same change here.
 */
val CATALOGUE: List<CatalogueRow> = listOf(
    CatalogueRow("barbell-bench-press", "Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
    CatalogueRow("incline-barbell-bench-press", "Incline Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    CatalogueRow("decline-barbell-bench-press", "Decline Barbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
    CatalogueRow("dumbbell-bench-press", "Dumbbell Bench Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
    CatalogueRow("incline-dumbbell-press", "Incline Dumbbell Press", MuscleGroup.CHEST, MuscleGroup.SHOULDERS),
    CatalogueRow("dumbbell-fly", "Dumbbell Fly", MuscleGroup.CHEST, null),
    CatalogueRow("cable-crossover", "Cable Crossover", MuscleGroup.CHEST, null),
    CatalogueRow("machine-chest-press", "Machine Chest Press", MuscleGroup.CHEST, MuscleGroup.ARMS),
    CatalogueRow("pec-deck", "Pec Deck", MuscleGroup.CHEST, null),
    CatalogueRow("weighted-dip", "Weighted Dip", MuscleGroup.CHEST, MuscleGroup.ARMS),
    CatalogueRow("deadlift", "Deadlift", MuscleGroup.BACK, MuscleGroup.LEGS),
    CatalogueRow("rack-pull", "Rack Pull", MuscleGroup.BACK, MuscleGroup.LEGS),
    CatalogueRow("barbell-row", "Barbell Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("pendlay-row", "Pendlay Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("dumbbell-row", "Dumbbell Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("t-bar-row", "T-Bar Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("seated-cable-row", "Seated Cable Row", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("lat-pulldown", "Lat Pulldown", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("weighted-pull-up", "Weighted Pull-Up", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("weighted-chin-up", "Weighted Chin-Up", MuscleGroup.BACK, MuscleGroup.ARMS),
    CatalogueRow("barbell-shrug", "Barbell Shrug", MuscleGroup.BACK, null),
    CatalogueRow("back-squat", "Back Squat", MuscleGroup.LEGS, MuscleGroup.CORE),
    CatalogueRow("front-squat", "Front Squat", MuscleGroup.LEGS, MuscleGroup.CORE),
    CatalogueRow("hack-squat", "Hack Squat", MuscleGroup.LEGS, null),
    CatalogueRow("goblet-squat", "Goblet Squat", MuscleGroup.LEGS, MuscleGroup.CORE),
    CatalogueRow("leg-press", "Leg Press", MuscleGroup.LEGS, null),
    CatalogueRow("romanian-deadlift", "Romanian Deadlift", MuscleGroup.LEGS, MuscleGroup.BACK),
    CatalogueRow("bulgarian-split-squat", "Bulgarian Split Squat", MuscleGroup.LEGS, null),
    CatalogueRow("walking-lunge", "Walking Lunge", MuscleGroup.LEGS, null),
    CatalogueRow("hip-thrust", "Hip Thrust", MuscleGroup.LEGS, null),
    CatalogueRow("leg-extension", "Leg Extension", MuscleGroup.LEGS, null),
    CatalogueRow("lying-leg-curl", "Lying Leg Curl", MuscleGroup.LEGS, null),
    CatalogueRow("standing-calf-raise", "Standing Calf Raise", MuscleGroup.LEGS, null),
    CatalogueRow("overhead-press", "Overhead Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS),
    CatalogueRow("seated-dumbbell-press", "Seated Dumbbell Shoulder Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS),
    CatalogueRow("arnold-press", "Arnold Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS),
    CatalogueRow("machine-shoulder-press", "Machine Shoulder Press", MuscleGroup.SHOULDERS, MuscleGroup.ARMS),
    CatalogueRow("lateral-raise", "Dumbbell Lateral Raise", MuscleGroup.SHOULDERS, null),
    CatalogueRow("cable-lateral-raise", "Cable Lateral Raise", MuscleGroup.SHOULDERS, null),
    CatalogueRow("front-raise", "Dumbbell Front Raise", MuscleGroup.SHOULDERS, null),
    CatalogueRow("rear-delt-fly", "Rear Delt Fly", MuscleGroup.SHOULDERS, MuscleGroup.BACK),
    CatalogueRow("face-pull", "Face Pull", MuscleGroup.SHOULDERS, MuscleGroup.BACK),
    CatalogueRow("barbell-curl", "Barbell Curl", MuscleGroup.ARMS, null),
    CatalogueRow("dumbbell-curl", "Dumbbell Curl", MuscleGroup.ARMS, null),
    CatalogueRow("hammer-curl", "Hammer Curl", MuscleGroup.ARMS, null),
    CatalogueRow("preacher-curl", "Preacher Curl", MuscleGroup.ARMS, null),
    CatalogueRow("cable-curl", "Cable Curl", MuscleGroup.ARMS, null),
    CatalogueRow("close-grip-bench-press", "Close-Grip Bench Press", MuscleGroup.ARMS, MuscleGroup.CHEST),
    CatalogueRow("skull-crusher", "Skull Crusher", MuscleGroup.ARMS, null),
    CatalogueRow("triceps-pushdown", "Triceps Pushdown", MuscleGroup.ARMS, null),
    CatalogueRow("overhead-triceps-extension", "Overhead Triceps Extension", MuscleGroup.ARMS, null),
    CatalogueRow("wrist-curl", "Wrist Curl", MuscleGroup.ARMS, null),
    CatalogueRow("cable-crunch", "Cable Crunch", MuscleGroup.CORE, null),
    CatalogueRow("machine-crunch", "Machine Crunch", MuscleGroup.CORE, null),
    CatalogueRow("weighted-decline-sit-up", "Weighted Decline Sit-Up", MuscleGroup.CORE, null),
    CatalogueRow("weighted-russian-twist", "Weighted Russian Twist", MuscleGroup.CORE, null),
    CatalogueRow("pallof-press", "Pallof Press", MuscleGroup.CORE, MuscleGroup.SHOULDERS),
    CatalogueRow("cable-woodchopper", "Cable Woodchopper", MuscleGroup.CORE, MuscleGroup.SHOULDERS),
    CatalogueRow("landmine-rotation", "Landmine Rotation", MuscleGroup.CORE, MuscleGroup.SHOULDERS),
)
