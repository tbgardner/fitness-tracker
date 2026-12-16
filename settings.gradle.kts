rootProject.name = "fitness-tracker"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        // L-047: Google's mirror of Maven Central first; Maven Central answered CI runners with HTTP 429. Gradle falls back to
        // mavenCentral() for anything the mirror doesn't have yet.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        // L-047: Google's mirror of Maven Central first; Maven Central answered CI runners with HTTP 429. Gradle falls back to
        // mavenCentral() for anything the mirror doesn't have yet.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

// PLAN-001/TASK-1, DES-001 §3: COMP-1 shared, COMP-2/COMP-3 app, COMP-6 backend. COMP-11 infra/ is a separate CDK (TypeScript) project.
include(":shared")
include(":app")
include(":backend")

// PLAN-001/TASK-12: the acceptance-test harness (TST-001 strategy). Its build file is COMP-11's, its test sources the test tasks'.
include(":acceptance")
project(":acceptance").projectDir = file("tests/acceptance")
// PLAN-001/TASK-12 (Q-TASK-12-1): e2e on the Android emulator, a com.android.test module targeting :app; sources in tests/acceptance/src.
include(":acceptance-android")
project(":acceptance-android").projectDir = file("tests/acceptance-android")
// FLC-002 (Q-TASK-16-3): e2e on the Android emulator from its own process (self-instrumenting, UiAutomator), so a test can end
// the app's process and open it again; sources in tests/acceptance/src/e2eAndroidBlackbox.
include(":acceptance-android-blackbox")
project(":acceptance-android-blackbox").projectDir = file("tests/acceptance-android-blackbox")
// PLAN-001/TASK-12 (Q-TASK-12-3): the helper that gives device and browser e2e tests codes and the admin calls, and its client.
include(":acceptance-helper-client")
project(":acceptance-helper-client").projectDir = file("tests/acceptance-helper/client")
include(":acceptance-helper-server")
project(":acceptance-helper-server").projectDir = file("tests/acceptance-helper/server")
