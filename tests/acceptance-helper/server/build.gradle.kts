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
    implementation(platform(libs.awssdk.bom))
    implementation(libs.awssdk.dynamodb)
    implementation(libs.awssdk.cognitoidentityprovider)
    testImplementation(libs.kotlin.test)
}

tasks.test {
    useJUnitPlatform()
}
