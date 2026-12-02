// COMP-6 API service (DES-001 D-3, D-4): Kotlin/JVM 21 on the AWS Lambda Java 21 runtime, one function with a router.
// The handler and router come with PLAN-001/TASK-29. The Lambda packaging (task lambdaZip) comes with PLAN-001/TASK-9, whose
// dev code catcher (package codecatcher, DES-001 §10) is the first function packaged from this module.
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
}

dependencies {
    implementation(projects.shared)
    // PLAN-001/TASK-9: the dev code catcher (DES-001 §10).
    implementation(libs.aws.lambda.java.core)
    implementation(libs.aws.encryption.sdk)
    implementation(platform(libs.awssdk.bom))
    implementation(libs.awssdk.kms)
    implementation(libs.awssdk.dynamodb)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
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
