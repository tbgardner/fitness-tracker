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

    // PLAN-001/TASK-27: the secure token storage is an expect class (D-11).
    compilerOptions { freeCompilerArgs.add("-Xexpect-actual-classes") }

    // Backend (COMP-6, D-3) runs on the JVM.
    // PLAN-001/TASK-27: devPoolPins is its own compilation, so that no unit-test task ever reaches the dev pool.
    // Its sources are in src/jvmDevPoolPins/kotlin: a jvm compilation's default source set is named jvm<Compilation>.
    jvm {
        compilations.create("devPoolPins") {
            associateWith(this@jvm.compilations.getByName("main"))
            defaultSourceSet {
                dependencies {
                    implementation(libs.kotlin.test)
                    implementation(libs.kotlin.test.junit)
                    implementation(project.dependencies.platform(libs.awssdk.bom))
                    implementation(libs.awssdk.dynamodb)
                    implementation(libs.awssdk.cognitoidentityprovider)
                }
            }
        }
    }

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
            // PLAN-001/TASK-27: SHA-256 and HMAC-SHA256 for SRP sign-in (D-11).
            implementation(libs.kotlincrypto.sha2)
            implementation(libs.kotlincrypto.hmac.sha2)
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

// The contract tests read the OpenAPI document from contracts/ (the product's copy of the approved contract, read-only).
val openApiDocument = rootProject.layout.projectDirectory.file("contracts/openapi.yaml")
// PLAN-004/TASK-15: the delta of ARCH-004 §6; the merged-document loader in the test support merges it over openapi.yaml.
val openApiDelta004 = rootProject.layout.projectDirectory.file("contracts/ARCH-004.openapi.yaml")
// PLAN-005/TASK-2: the delta of ARCH-005 §6, merged last.
val openApiDelta005 = rootProject.layout.projectDirectory.file("contracts/ARCH-005.openapi.yaml")
// PLAN-006/TASK-1: the delta of ARCH-006 §6, merged last, after ARCH-005.
val openApiDelta006 = rootProject.layout.projectDirectory.file("contracts/ARCH-006.openapi.yaml")

tasks.named<Test>("jvmTest") {
    inputs.file(openApiDocument).withPropertyName("openApiDocument").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(openApiDelta004).withPropertyName("openApiDelta004").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(openApiDelta005).withPropertyName("openApiDelta005").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.file(openApiDelta006).withPropertyName("openApiDelta006").withPathSensitivity(PathSensitivity.RELATIVE)
    // Relative to the test working directory (this module), so the build cache key does not depend on the checkout path.
    systemProperty("fitness.openapi", openApiDocument.asFile.relativeTo(projectDir).invariantSeparatorsPath)
    systemProperty("fitness.openapi.arch004", openApiDelta004.asFile.relativeTo(projectDir).invariantSeparatorsPath)
    systemProperty("fitness.openapi.arch005", openApiDelta005.asFile.relativeTo(projectDir).invariantSeparatorsPath)
    systemProperty("fitness.openapi.arch006", openApiDelta006.asFile.relativeTo(projectDir).invariantSeparatorsPath)
}

// PLAN-001/TASK-11: the validators (SPEC-001/BR-4, BR-6, BR-7, BR-8, BR-10, BR-11) and PLAN-001/TASK-8: the calculations
// (SPEC-001/BR-1, BR-2, BR-3, BR-5) must keep 100% line and branch coverage (DES-001 §10). Measured on the JVM tests; the
// pipeline runs :shared:jvmTest, which is followed by the check.
// FLC-008 adds the password rule (CP-001/US-1.AC-4) to the validators.
kover {
    reports {
        filters {
            includes {
                classes(
                    "io.github.tbgardner.fitness.shared.validation.ValidatorsKt",
                    "io.github.tbgardner.fitness.shared.validation.PasswordRuleKt",
                    "io.github.tbgardner.fitness.shared.validation.ConfirmationWordKt",
                    "io.github.tbgardner.fitness.shared.auth.DefaultProviderSignIn",
                    "io.github.tbgardner.fitness.shared.auth.DefaultProviderSignInKt",
                    "io.github.tbgardner.fitness.shared.auth.ProviderSignInKt",
                    "io.github.tbgardner.fitness.shared.auth.InMemoryPendingProviderSignInStorage",
                    "io.github.tbgardner.fitness.shared.auth.PendingProviderSignIn",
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
    // The dev pool pins are compiled with the unit tests, and run only by hand.
    dependsOn("compileDevPoolPinsKotlinJvm")
}

// PLAN-001/TASK-27 (DES-001 §13): Cognito's real answers, against the dev user pool. Run by hand, with AWS credentials that may
// query the dev code table and delete dev users: ./gradlew :shared:devPoolPins -Pfitness.userPoolId=… -Pfitness.appClientId=…
val devPoolPinsCompilation = kotlin.jvm().compilations.getByName("devPoolPins")
// A Test task with nothing to run is skipped or passes, and would look like pinned answers: this fails instead.
val devPoolPinsResults = layout.buildDirectory.dir("test-results/devPoolPins")
val requireDevPoolPins by tasks.registering {
    val results = devPoolPinsResults
    doLast {
        val ran = results.get().asFile.walk().any { it.extension == "xml" && "<testcase " in it.readText() }
        if (!ran) throw GradleException("devPoolPins found no tests")
    }
}

// An older run's results must not pass that check: a skipped Test task leaves them in place.
val cleanDevPoolPinsResults by tasks.registering(Delete::class) { delete(devPoolPinsResults) }

tasks.register<Test>("devPoolPins") {
    dependsOn(cleanDevPoolPinsResults)
    finalizedBy(requireDevPoolPins)
    group = "verification"
    description = "Pins Cognito's answers against the dev user pool (DES-001 §13)."
    testClassesDirs = devPoolPinsCompilation.output.classesDirs
    classpath = files(devPoolPinsCompilation.output.allOutputs, devPoolPinsCompilation.runtimeDependencyFiles)
    useJUnit()
    listOf("fitness.userPoolId", "fitness.appClientId").forEach {
        systemProperty(it, providers.gradleProperty(it).getOrElse(""))
    }
    systemProperty("fitness.reportDir", layout.buildDirectory.dir("reports/dev-pool-pins").get().asFile.absolutePath)
    outputs.upToDateWhen { false }
}
