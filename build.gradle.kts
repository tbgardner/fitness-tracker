plugins {
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.ktlint) apply false
}

subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
}

// PLAN-004/TASK-4: the stand-in provider (COMP-13, ARCH-004 D-8) reads and writes its secret. Declared here because
// backend/build.gradle.kts belongs to COMP-6, outside the task's paths (Q-TASK-4-1 proposes moving this line there).
project(":backend") {
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        dependencies.add("implementation", libs.awssdk.secretsmanager)
    }
}
