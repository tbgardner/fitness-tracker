package io.github.tbgardner.fitness.shared.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Muscle group (DES-001 §5.1, schema `MuscleGroup`).
 * The declaration order is the fixed calendar dot order of SPEC-001/BR-5: use [entries] or [ordinal] to sort.
 */
@Serializable
enum class MuscleGroup {
    @SerialName("chest")
    CHEST,

    @SerialName("back")
    BACK,

    @SerialName("legs")
    LEGS,

    @SerialName("shoulders")
    SHOULDERS,

    @SerialName("arms")
    ARMS,

    @SerialName("core")
    CORE,
}

/** Where an exercise comes from (DES-001 §5.1, `Exercise.source`). */
@Serializable
enum class ExerciseSource {
    /** From DES-001-catalogue.yaml; the id is a slug. */
    @SerialName("catalogue")
    CATALOGUE,

    /** Created by the user; the id is a UUID. */
    @SerialName("custom")
    CUSTOM,
}
