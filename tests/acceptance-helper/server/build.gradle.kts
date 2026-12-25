// The acceptance helper (PLAN-001/TASK-12, Q-TASK-12-3): a JVM program that the post-deployment test job and the nightly iOS run
// start on the CI runner with the test role (DES-001 §9, Q-10). It gives e2e tests on the Android emulator, the iOS simulator and
// in the browser the newest stored code of a test user (dynamodb:Query on fitness-test-codes-dev) and the Cognito admin calls
// (AdminGetUser, AdminDeleteUser on the dev user pool), and logs workouts through the API as a test user (logWorkout, FLC-004).
// It listens on the runner's loopback address only, accepts only test
// users (@example.com, DES-001 §10) and prints no codes, tokens or email addresses. Harness code: test tasks don't change it.
// Run: ./gradlew :acceptance-helper-server:installDist, then build/install/acceptance-helper-server/bin/acceptance-helper-server
// with ACCEPTANCE_USER_POOL_ID set (and AWS credentials for the test role, AWS_REGION).
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())
}

application {
    mainClass.set("io.github.tbgardner.fitness.acceptance.helper.server.MainKt")
}

dependencies {
    implementation(projects.acceptanceHelperClient)
    // FLC-004: logWorkout signs in with the COMP-1 Cognito client and calls createWorkout with the COMP-1 API client.
    implementation(projects.shared)
    // PLAN-001/TASK-61: the local stand-in runs the API service's router (COMP-6) in-process, against in-memory stores.
    implementation(projects.backend)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.awssdk.bom))
    implementation(libs.awssdk.dynamodb)
    implementation(libs.awssdk.cognitoidentityprovider)
    // ARCH-004 D-8: the helper reads the stand-in provider's access code from its secret (testProviderAccessCode).
    implementation(libs.awssdk.secretsmanager)
    testImplementation(libs.kotlin.test)
}

// PLAN-001/TASK-61: the local stand-in for the browser e2e level (see README.md): bin/<name> -> `standin`.
val standInScripts by tasks.registering(CreateStartScripts::class) {
    applicationName = "acceptance-standin"
    mainClass.set("io.github.tbgardner.fitness.acceptance.helper.server.standin.StandInMainKt")
    outputDir = layout.buildDirectory.dir("standin-scripts").get().asFile
    classpath = tasks.named<CreateStartScripts>("startScripts").get().classpath
}
distributions.main.get().contents.from(standInScripts) { into("bin") }

tasks.test {
    useJUnitPlatform()
}
