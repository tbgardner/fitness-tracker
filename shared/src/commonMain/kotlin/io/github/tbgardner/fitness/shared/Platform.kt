package io.github.tbgardner.fitness.shared

/** The Kotlin target this code runs on. Skeleton check that every target compiles and runs commonMain (PLAN-001/TASK-1). */
expect val platform: Platform

enum class Platform {
    JVM,
    ANDROID,
    IOS,
    WASM_JS,
}
