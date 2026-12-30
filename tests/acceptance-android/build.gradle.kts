// The e2e level on the Android emulator (PLAN-001/TASK-12, Q-TASK-12-1): a com.android.test module that targets :app, so the
// tests run inside the app's process and drive it with a Compose test rule. They don't see the app's code: the module has no
// dependency on :app's classes, so MainActivity, Res and the Compose resources library are not on its classpath. Tests launch
// the app by its launcher intent and read message values from the app's assets (FLC-002, PLAN-001/TASK-16). A test here can't
// end the app's process; :acceptance-android-blackbox does that from its own process (FLC-002).
// This build file is COMP-11's; the test sources belong to the test tasks and stay under the acceptance-test path,
// tests/acceptance/src/e2eAndroid/kotlin (sdlc/scope.yaml `acceptance_tests`).
// The app under test is built with the dev stack's values and the mobile app client id (-Pfitness.* properties, Q-TASK-6-1).
// Codes and the admin calls come only from the acceptance helper on the runner (AcceptanceHelper, reached through 10.0.2.2,
// Q-TASK-12-3). Run on a running emulator: ./gradlew :acceptance-android:connectedDebugAndroidTest -Pfitness.* ...
// Results: build/outputs/androidTest-results/connected/ (JUnit XML); check_cases.py is the gate, so CI tolerates failing tests
// as long as results were written (.github/scripts/run-android-e2e.sh).
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "io.github.tbgardner.fitness.acceptance.android"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    targetProjectPath = ":app"

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // FLC-060: the dev API address of the run (dev-stack-properties.sh), for TST-003 TC-7.2.1. Left out when the property is
        // missing or empty, because an empty value would break the arguments of `am instrument`; the test then says what is missing.
        providers.gradleProperty("acceptance.apiUrl").orNull?.takeIf { it.isNotBlank() }?.let {
            testInstrumentationRunnerArguments["acceptance.apiUrl"] = it
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        named("main") {
            // The test sources live under the acceptance-test path, owned by the test tasks.
            kotlin.setSrcDirs(listOf("../acceptance/src/e2eAndroid/kotlin"))
            java.setSrcDirs(listOf("../acceptance/src/e2eAndroid/kotlin"))
            resources.setSrcDirs(listOf("../acceptance/src/e2eAndroid/resources"))
        }
    }

    // No animations, so Compose tests don't wait on them.
    testOptions {
        animationsDisabled = true
    }
}

dependencies {
    implementation(projects.acceptanceHelperClient)
    implementation(libs.kotlin.test)
    implementation(libs.kotlin.test.junit)
    implementation(libs.kotlinx.coroutines.test)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.espresso.core)
    implementation(libs.compose.ui.test.junit4)
}
