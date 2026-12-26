package io.github.tbgardner.fitness.backend.exercise

import io.github.tbgardner.fitness.shared.model.Exercise
import io.github.tbgardner.fitness.shared.model.ExerciseSource
import org.snakeyaml.engine.v2.api.Load
import org.snakeyaml.engine.v2.api.LoadSettings

/** The approved catalogue, copied into the module's resources by the build (backend/build.gradle.kts). */
private const val CATALOGUE_RESOURCE = "/catalogue.yaml"

private val ENTRY_KEYS = setOf("id", "name", "main", "secondary", "bodyweight")

/** The predefined exercises of ARCH-005-catalogue.yaml (ARCH-005 D-3), the same for every user; their ids are slugs. */
class Catalogue(val exercises: List<Exercise>) {
    val names: List<String> = exercises.map { it.name }

    /** The ids of the bodyweight exercises (CP-005/BR-2). The kind is read from here, never from a request; a custom exercise is never one. */
    val bodyweightIds: Set<String> = exercises.filter { it.bodyweight }.map { it.id }.toSet()

    companion object {
        fun bundled(): Catalogue {
            val resource = checkNotNull(Catalogue::class.java.getResourceAsStream(CATALOGUE_RESOURCE)) { "the catalogue is not bundled" }
            return parse(resource.use { it.readBytes().decodeToString() })
        }

        /** An entry with a key this does not know (such as `retired`) fails, so that it is never silently ignored. */
        fun parse(yaml: String): Catalogue {
            val document = Load(LoadSettings.builder().build()).loadFromString(yaml) as Map<*, *>
            return Catalogue((document["exercises"] as List<*>).map { exerciseOf(it as Map<*, *>) })
        }

        private fun exerciseOf(entry: Map<*, *>): Exercise {
            require(ENTRY_KEYS.containsAll(entry.keys)) { "unknown key in catalogue entry ${entry["id"]}" }
            return Exercise(
                id = entry["id"] as String,
                name = entry["name"] as String,
                mainMuscleGroup = muscleGroupOf(entry["main"] as String),
                secondaryMuscleGroup = (entry["secondary"] as String?)?.let(::muscleGroupOf),
                source = ExerciseSource.CATALOGUE,
                bodyweight = entry["bodyweight"] as Boolean? ?: false,
            )
        }
    }
}
