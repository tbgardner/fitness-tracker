import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The acceptance helper's client (PLAN-001/TASK-12, Q-TASK-12-3): what e2e tests on the Android emulator, the iOS simulator and
// in the browser (and, if they like, integration tests) call to read the newest stored code of a test user and to make the
// Cognito admin calls, through the helper that runs on the CI runner with the test role (tests/acceptance-helper/server).
// Harness code: test tasks call it and don't change it. It talks to the helper over a plain TCP socket, one JSON line each
// way, so neither Android's cleartext-HTTP policy nor iOS App Transport Security applies.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())

    // The helper itself, the integration level and the browser e2e level (Playwright) run on the JVM.
    jvm()

    // The e2e level on the Android emulator (tests/acceptance-android).
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    // The e2e level on the iOS simulator (tests/acceptance).
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.network)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

android {
    namespace = "io.github.tbgardner.fitness.acceptance.helper"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
