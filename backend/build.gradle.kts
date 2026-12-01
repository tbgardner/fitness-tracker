// COMP-6 API service (DES-001 D-3, D-4): Kotlin/JVM 21 on the AWS Lambda Java 21 runtime, one function with a router.
// The handler and router come with PLAN-001/TASK-29, the Lambda packaging with PLAN-001/TASK-9 (PLAN-001 v5 numbers).
plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
}

dependencies {
    implementation(projects.shared)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
