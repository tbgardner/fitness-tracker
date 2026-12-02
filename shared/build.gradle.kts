import kotlinx.kover.gradle.plugin.dsl.CoverageUnit
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// COMP-1 (DES-001 §3, D-1): domain model and business rules for every client and the backend.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kover)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())

    // Backend (COMP-6, D-3) runs on the JVM.
    jvm()

    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    iosArm64()
    iosSimulatorArm64()

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        // Unit tests run in Node: business rules have no browser dependency.
        nodejs()
        browser()
    }

    sourceSets {
        // PLAN-001/TASK-5: domain model, kotlinx.serialization models of DES-001.openapi.yaml and the Ktor API client.
        commonMain.dependencies {
            api(libs.kotlinx.datetime)
            api(libs.kotlinx.serialization.json)
            api(libs.ktor.client.core)
            // PLAN-001/TASK-6: the Cognito client's session state is a StateFlow (DES-001 §3.1).
            api(libs.kotlinx.coroutines.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
        }
        // One HTTP engine per target, so the API client works without the caller choosing one.
        jvmMain.dependencies {
            implementation(libs.ktor.client.java)
        }
        androidMain.dependencies {
            // Android engine (HttpURLConnection): no OkHttp, whose 5.x Android artifact needs compileSdk 37 (AGP 8.13 supports 36).
            implementation(libs.ktor.client.android)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        // Contract tests (NFR-9): validate the serialised models against the OpenAPI document.
        jvmTest.dependencies {
            implementation(libs.json.schema.validator)
        }
    }
}

android {
    namespace = "io.github.tbgardner.fitness.shared"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    defaultConfig {
        minSdk = libs.versions.android.minSdk.get().toInt()
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The contract tests read the approved OpenAPI document straight from the artifacts folder (read-only).
val openApiDocument = rootProject.layout.projectDirectory.file("sdlc/artifacts/fitness-tracker/DES-001.openapi.yaml")

tasks.named<Test>("jvmTest") {
    inputs.file(openApiDocument).withPropertyName("openApiDocument").withPathSensitivity(PathSensitivity.RELATIVE)
    // Relative to the test working directory (this module), so the build cache key does not depend on the checkout path.
    systemProperty("fitness.openapi", openApiDocument.asFile.relativeTo(projectDir).invariantSeparatorsPath)
}

// PLAN-001/TASK-11: the validators (SPEC-001/BR-4, BR-6, BR-7, BR-8, BR-10, BR-11) and PLAN-001/TASK-8: the calculations
// (SPEC-001/BR-1, BR-2, BR-3, BR-5) must keep 100% line and branch coverage (DES-001 §10). Measured on the JVM tests; the
// pipeline runs :shared:jvmTest, which is followed by the check.
kover {
    reports {
        filters {
            includes {
                classes(
                    "io.github.tbgardner.fitness.shared.validation.ValidatorsKt",
                    "io.github.tbgardner.fitness.shared.calculation.CalculationsKt",
                    "io.github.tbgardner.fitness.shared.calculation.PersonalRecord",
                )
            }
        }
        variant("jvm") {
            verify {
                rule("Validators and calculations are fully covered") {
                    minBound(100, CoverageUnit.LINE)
                    minBound(100, CoverageUnit.BRANCH)
                }
            }
        }
    }
}

tasks.named("jvmTest") {
    finalizedBy("koverVerifyJvm")
}
