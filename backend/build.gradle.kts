// COMP-6 API service (DES-001 D-3, D-4): Kotlin/JVM 21 on the AWS Lambda Java 21 runtime, one function with a router.
// The handler and router (packages api and profile) come with PLAN-001/TASK-28. The Lambda packaging (task lambdaZip) comes with PLAN-001/TASK-9, whose
// dev code catcher (package codecatcher, DES-001 §10) is the first function packaged from this module.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
}

// PLAN-001/TASK-52: the load test (DES-001 §8 NFR-1, §11) is its own source set, so it never reaches the Lambda package.
val loadTestSources: SourceSet = sourceSets.create("loadTest")

dependencies {
    implementation(projects.shared)
    // PLAN-001/TASK-9: the dev code catcher (DES-001 §10).
    implementation(libs.aws.lambda.java.core)
    implementation(libs.aws.encryption.sdk)
    implementation(platform(libs.awssdk.bom))
    implementation(libs.awssdk.kms)
    implementation(libs.awssdk.dynamodb)
    implementation(libs.kotlinx.serialization.json)
    // PLAN-001/TASK-28: getProfile reads the account's email, privacy-notice version and sign-up time from the user pool.
    implementation(libs.awssdk.cognitoidentityprovider)
    // PLAN-001/TASK-31: reads the bundled exercise catalogue.
    implementation(libs.snakeyaml.engine)
    // PLAN-001/TASK-32: starts the account-deletion function (DES-001 AP-8).
    implementation(libs.awssdk.lambda)
    // PLAN-003/TASK-21: the mail forwarder (ARCH-003 D-6): stored message (AP-1), forwarding address (AP-2), send through SES.
    implementation(libs.awssdk.s3)
    implementation(libs.awssdk.ssm)
    implementation(libs.awssdk.sesv2)
    // PLAN-004/TASK-30: the revoker reads the Apple key (ARCH-004 D-6); the stand-in already uses it.
    implementation(libs.awssdk.secretsmanager)
    testImplementation(libs.kotlin.test)
    // PLAN-001/TASK-52: the load test's measurement and cost code is unit-tested; the runner needs only the JDK and the JSON library.
    "loadTestImplementation"(libs.kotlinx.serialization.json)
    testImplementation(loadTestSources.output)
    // PLAN-001/TASK-28: contract tests validate the API's answers against the OpenAPI document.
    testImplementation(libs.json.schema.validator)
}

// PLAN-001/TASK-31: the approved exercise catalogue is bundled with the backend, copied from contracts/ (the product's copy of
// ARCH-005-catalogue.yaml; .github/scripts/check-contracts.py keeps it equal to the approved file).
tasks.processResources {
    from(rootProject.layout.projectDirectory.file("contracts/catalogue.yaml"))
}

// The contract tests read the OpenAPI document from contracts/ (the product's copy of the approved contract, read-only).
val openApiDocument = rootProject.layout.projectDirectory.file("contracts/openapi.yaml")
// PLAN-004/TASK-15: the delta of ARCH-004 §6; the merged-document loader in the test support merges it over openapi.yaml.
val openApiDelta004 = rootProject.layout.projectDirectory.file("contracts/ARCH-004.openapi.yaml")
// PLAN-005/TASK-2: the delta of ARCH-005 §6, merged last.
val openApiDelta005 = rootProject.layout.projectDirectory.file("contracts/ARCH-005.openapi.yaml")
// PLAN-006/TASK-1: the delta of ARCH-006 §6, merged last, after ARCH-005.
val openApiDelta006 = rootProject.layout.projectDirectory.file("contracts/ARCH-006.openapi.yaml")

tasks.test {
    useJUnitPlatform()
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

// The module's Lambda packaging (PLAN-001/TASK-9): the AWS Lambda Java deployment package, a zip with the compiled classes and
// resources at the root and every runtime dependency in lib/. Written to build/libs/, which the deploy workflow passes from its
// build job to the deploy jobs; the CDK app deploys it from there (infra/lib/identity/email/backend-code.ts).
val lambdaZip by tasks.registering(Zip::class) {
    group = "build"
    description = "Packages the backend as an AWS Lambda Java deployment package."
    archiveFileName.set("backend-lambda.zip")
    destinationDirectory.set(layout.buildDirectory.dir("libs"))
    from(sourceSets.main.map { it.output })
    into("lib") {
        from(configurations.runtimeClasspath)
    }
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.assemble {
    dependsOn(lambdaZip)
}

// PLAN-001/TASK-52: `./gradlew :backend:loadTest` runs 10x the usage target against the deployed dev API (settings: see LoadTest.kt).
// It needs the dev stack's ApiUrl and test users' tokens, so it runs after a dev deployment, never in the normal build.
val loadTest by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Load-tests the dev API at 10x the usage target and projects the monthly cost (DES-001 §8, §11)."
    classpath = loadTestSources.runtimeClasspath
    mainClass.set("io.github.tbgardner.fitness.backend.loadtest.LoadTestKt")
}
