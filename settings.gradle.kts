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
        mavenCentral()
    }
}

// PLAN-001/TASK-1, DES-001 §3: COMP-1 shared, COMP-2/COMP-3 app, COMP-6 backend. COMP-11 infra/ is a separate CDK (TypeScript) project.
include(":shared")
include(":app")
include(":backend")
