// The e2e level on the Android emulator, driven from outside the app (FLC-002, PLAN-001/TASK-16 Q-TASK-16-3): a self-instrumenting
// com.android.test module that targets :app. Its tests run in their own process, and the app under test runs as a normal app, so a
// test can end the app's process (Home, then `am kill`) and open it again, as in TC-1.6.2's row "the OS ends the app in the
// background and the user opens it again". Tests in :acceptance-android run inside the app's process and can't do that.
// The tests see the app only through UiAutomator and the accessibility tree: no Compose test rule, no app classes or resources.
// This build file is COMP-11's; the test sources belong to the test tasks and stay under the acceptance-test path,
// tests/acceptance/src/e2eAndroidBlackbox/kotlin (sdlc/scope.yaml `acceptance_tests`).
// The app under test is built with the dev stack's values and the mobile app client id (-Pfitness.* properties, Q-TASK-6-1).
// Codes and the admin calls come only from the acceptance helper on the runner (AcceptanceHelper, reached through 10.0.2.2,
// Q-TASK-12-3). Run on a running emulator: ./gradlew :acceptance-android-blackbox:connectedDebugAndroidTest -Pfitness.* ...
// Results: build/outputs/androidTest-results/connected/ (JUnit XML); check_cases.py is the gate, so CI tolerates failing tests
// as long as results were written (.github/scripts/run-android-e2e.sh).
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.kotlin.android)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "io.github.tbgardner.fitness.acceptance.android.blackbox"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    targetProjectPath = ":app"
    // The instrumentation targets this test APK, not :app: the tests live in their own process, and the app keeps its own.
    experimentalProperties["android.experimental.self-instrumenting"] = true

    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    sourceSets {
        named("main") {
            // The test app asks for the network: the tests reach the acceptance helper through 10.0.2.2 (FLC-021).
            manifest.srcFile("../acceptance/src/e2eAndroidBlackbox/AndroidManifest.xml")
            // The test sources live under the acceptance-test path, owned by the test tasks.
            kotlin.setSrcDirs(listOf("../acceptance/src/e2eAndroidBlackbox/kotlin"))
            java.setSrcDirs(listOf("../acceptance/src/e2eAndroidBlackbox/kotlin"))
            resources.setSrcDirs(listOf("../acceptance/src/e2eAndroidBlackbox/resources"))
        }
    }

    testOptions {
        animationsDisabled = true
    }
}

dependencies {
    implementation(projects.acceptanceHelperClient)
    implementation(libs.kotlin.test)
    implementation(libs.kotlin.test.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.test.uiautomator)
}

// PLAN-007/TASK-19 (ARCH-007 D-6): installs the earlier app (built from the commit in .github/earlier-app-commit.txt with the dev
// settings by .github/scripts/earlier-app.sh, cached by the workflow) on the running emulator, after uninstalling the current app. The tests
// of TC-5.3.1 and TC-5.3.2 run it first. Run: ./gradlew :acceptance-android-blackbox:installEarlierApp
// -PearlierApp=<path> overrides the default build/earlier-app/earlier-app-debug.apk.
val earlierApp = providers.gradleProperty("earlierApp")
    .orElse(layout.buildDirectory.file("earlier-app/earlier-app-debug.apk").map { it.asFile.absolutePath })
val adbExecutable = androidComponents.sdkComponents.adb
tasks.register<Exec>("installEarlierApp") {
    description = "Installs the earlier Android app (PLAN-007/TASK-19) on the running emulator."
    group = "verification"
    // Set at execution time: the SDK is looked up only when the task runs.
    doFirst {
        val apk = file(earlierApp.get())
        check(apk.isFile) { "No earlier app at $apk: run .github/scripts/earlier-app.sh build first." }
        // A cached app may be signed with another runner's debug key, so the app is uninstalled first (the first call may fail: no
        // app yet); -t allows a debug build, -d the older version number of an earlier build (REV-TASK-19-r1 F-3).
        val adb = adbExecutable.get().asFile.absolutePath
        commandLine(
            "sh",
            "-c",
            "\"\$0\" uninstall io.github.tbgardner.fitness > /dev/null 2>&1; exec \"\$0\" install -t -d \"\$1\"",
            adb,
            apk.absolutePath,
        )
    }
}
