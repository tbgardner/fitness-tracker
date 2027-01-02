import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.plugin.KotlinPlatformType
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeSimulatorTest
import org.jetbrains.kotlin.konan.target.HostManager
import java.util.Locale

// The acceptance-test harness (PLAN-001/TASK-12, TST-001 strategy). The test sources under src/ belong to the test tasks
// (sdlc/scope.yaml `acceptance_tests`); this build file is COMP-11's (PLAN-001 Q-9). One source set per level, each compiled
// for the platform its level runs on:
//
//   level        sources                   Gradle task                                     where it runs
//   integration  src/integration/kotlin    :acceptance:integrationTest (JVM)               post-deployment test job, against dev
//   ui           src/ui/kotlin             :acceptance:uiTest (headless Chrome)            pull-request pipeline, fakes only
//   e2e          src/e2eBrowser/kotlin     :acceptance:e2eBrowserTest (JVM, Playwright)    post-deployment test job, the web app in dev
//   e2e          src/e2eAndroid/kotlin     :acceptance-android:connectedDebugAndroidTest   post-deployment test job, emulator
//   e2e          src/e2e/kotlin            :acceptance:e2eIosTest (simulator)              nightly iOS run, against dev
//   e2e-prod     src/e2eProd/kotlin        :acceptance:e2eProdTest (JVM, Playwright)       local stand-in on pull requests; prod after a prod deployment
//   infra        src/infra (TypeScript)    infra: npm run test:acceptance                  pull-request pipeline
//
// e2e in a browser drives the web app deployed to dev at its CloudFront address (DevStack.WEB_APP_URL) with Playwright
// (Q-TASK-12-2); on the Android emulator, tests/acceptance-android targets :app (Q-TASK-12-1). e2e tests get codes and make the
// admin calls only through the acceptance helper (io.github.tbgardner.fitness.acceptance.helper.AcceptanceHelper), which the jobs
// start on the runner with the test role (tests/acceptance-helper, Q-TASK-12-3). The apps under test are built with the dev
// stack's values (fitness.* properties, Q-TASK-6-1).
// Test tasks never fail the build on failing tests: check_cases.py gates the JUnit results (build/test-results/), where a failing
// test of a case whose implementing task is not merged is PENDING, not an error. Compile errors do fail the build.
// Browser e2e tests save screenshots and recordings in the folder of the system property acceptance.artifactsDir
// (build/e2e-artifacts/), which the post-deployment job uploads.
// The release matrix (.github/workflows/release-matrix.yml, FLC-013, Q-TASK-55-1) runs the ui and browser e2e levels in each
// browser and time zone, and the iOS e2e level on chosen simulators, through the Gradle properties acceptance.browser,
// acceptance.timeZone and acceptance.iosDevice (below). Without them every task runs as described above.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

// Compose only for the ui and e2e levels; the integration level (JVM) has no UI.
composeCompiler {
    targetKotlinPlatforms.set(setOf(KotlinPlatformType.wasm, KotlinPlatformType.native))
}

// The dev stack's configuration for the tests against dev, from the deploy job's stack outputs (Gradle properties
// acceptance.<name>). Not secrets: the apps ship the same values. Empty where the tests don't run against dev (pull requests).
val devStackProperties =
    listOf(
        "USER_POOL_ID" to "acceptance.userPoolId",
        "MOBILE_APP_CLIENT_ID" to "acceptance.mobileAppClientId",
        "WEB_APP_CLIENT_ID" to "acceptance.webAppClientId",
        "API_URL" to "acceptance.apiUrl",
        "WEB_APP_URL" to "acceptance.webAppUrl",
        "APP_URL" to "acceptance.appUrl",
        "AUTH_DOMAIN" to "acceptance.authDomain",
    )
val devStackValues = devStackProperties.map { (constant, property) -> constant to providers.gradleProperty(property).orElse("") }

// FLC-046 (TST-001 test_data): the run slot of the fixed test accounts, so runs that may overlap (a release-matrix leg, the iOS
// run) never share one. Optional; empty means the level's own name (integration, web, android, ios).
val accountSlot = providers.gradleProperty("acceptance.accountSlot").orElse("")

// FLC-047 (TST-001 test_data: Monthly cap): no new test users once the month's sign-ups in dev reach this. Default 9000.
val signUpCap = providers.gradleProperty("acceptance.signUpCap").orElse("9000")

// FLC-013 (Q-TASK-55-1): what the release matrix chooses. All optional; unset, every task runs as before.
//   acceptance.browser   chromium | firefox | webkit | msedge: the Playwright browser of the ui and browser e2e levels
//   acceptance.timeZone  a time zone id (Etc/GMT-2 is UTC+2): the browser's zone at those levels
//   acceptance.iosDevice a simulator name or UDID: the simulator of the iOS e2e level
val acceptanceBrowsers = listOf("chromium", "firefox", "webkit", "msedge")
val acceptanceBrowser: String? =
    providers.gradleProperty("acceptance.browser").orNull?.also {
        require(it in acceptanceBrowsers) { "acceptance.browser must be one of $acceptanceBrowsers" }
    }
// acceptance.headed    true: Firefox opens a window instead of running headless (the release matrix, on a virtual screen; FLC-165)
val acceptanceHeaded: Provider<String> = providers.gradleProperty("acceptance.headed").orElse("false")
val acceptanceTimeZone: String? =
    providers.gradleProperty("acceptance.timeZone").orNull?.also {
        require(it.matches(Regex("[A-Za-z0-9_+\\-/]+"))) { "acceptance.timeZone has unexpected characters" }
    }
val acceptanceIosDevice: String? =
    providers.gradleProperty("acceptance.iosDevice").orNull?.also {
        require(it.matches(Regex("[A-Za-z0-9 ._()\\-]+"))) { "acceptance.iosDevice has unexpected characters" }
    }

// deploy.yml runs the dev tests in three jobs at once; only one of them may use the stand-in's fixed provider accounts (TST-004
// test_data). acceptance.tests picks the classes of the integration and browser e2e levels: provider = those of provider-tests.txt,
// others = all but those. Unset, a task runs all of its classes.
val acceptanceTests: String? =
    providers.gradleProperty("acceptance.tests").orNull?.also {
        require(it in listOf("provider", "others")) { "acceptance.tests must be provider or others" }
    }
val providerTestClasses: List<String> =
    providers.fileContents(layout.projectDirectory.file("provider-tests.txt")).asText.get()
        .lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

fun Test.pickAcceptanceTests() {
    when (acceptanceTests) {
        "provider" -> filter { providerTestClasses.forEach { includeTestsMatching("*.$it") } }
        "others" -> filter { providerTestClasses.forEach { excludeTestsMatching("*.$it") } }
    }
}

// The pull-request pipeline runs the ui level in several jobs at once (FLC-168), because one job took 11 minutes of a 13-minute
// pipeline. acceptance.uiPart=2/4 runs the second of four parts: whole test classes, shared out by how long they take. A part
// leaves out the classes of the other parts, so a class that isn't recognised here runs in every part, never in none.
// Unset, all ui tests run.
val uiPart: Pair<Int, Int>? =
    providers.gradleProperty("acceptance.uiPart").orNull?.let { value ->
        val (part, parts) =
            requireNotNull(Regex("([1-9])/([1-9])").matchEntire(value)) { "acceptance.uiPart must look like 2/4" }
                .destructured.let { (k, n) -> k.toInt() to n.toInt() }
        require(part <= parts) { "acceptance.uiPart: there is no part $part of $parts" }
        part to parts
    }

/** The ui test classes that another part than `uiPart` runs. */
fun uiClassesOfOtherParts(): List<String> {
    val (part, parts) = uiPart ?: return emptyList()
    val packageName = Regex("""(?m)^package ([\w.]+)""")
    val className = Regex("""(?m)^(?:internal )?class (\w+)""")
    val testAnnotation = Regex("""(?m)^\s*@Test\b""")
    val tests =
        fileTree("src/ui/kotlin") { include("**/*.kt") }.files.mapNotNull { file ->
            val text = file.readText()
            val classes = className.findAll(text).map { it.groupValues[1] }.toList()
            val count = testAnnotation.findAll(text).count()
            // The tests of a rest move the test clock through it, every frame drawn: about 10 s each, the others under 1 s.
            val load = if (file.parentFile.name in setOf("rest", "settimes")) count * 10 else count
            // Exactly one class in the file: then all of its tests are that class's.
            if (count == 0 || classes.size != 1) null else "${packageName.find(text)!!.groupValues[1]}.${classes.single()}" to load
        }
    val loads = IntArray(parts)
    return tests
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
        .filter { (_, load) ->
            val lightest = loads.indices.minBy { loads[it] }
            loads[lightest] += load
            lightest != part - 1
        }.map { it.first }
}

val generateDevStack by tasks.registering {
    description = "Writes the dev stack's configuration (DevStack.kt) for the acceptance tests."
    val outputDir = layout.buildDirectory.dir("generated/devStack/kotlin")
    val values = devStackValues
    values.forEach { (constant, value) -> inputs.property(constant, value) }
    val slot = accountSlot
    inputs.property("ACCOUNT_SLOT", slot)
    val cap = signUpCap
    inputs.property("SIGN_UP_CAP", cap)
    outputs.dir(outputDir)
    doLast {
        require(slot.get().matches(Regex("[a-z0-9-]{0,24}"))) { "acceptance.accountSlot: lower-case letters, digits and -, at most 24" }
        require(cap.get().matches(Regex("[0-9]{1,6}"))) { "acceptance.signUpCap: a whole number" }
        val constants =
            values.joinToString("\n") { (constant, value) ->
                val v = value.get()
                require(v.matches(Regex("[A-Za-z0-9_:/.\\-]*"))) { "acceptance property for $constant has unexpected characters" }
                "    const val $constant = \"$v\""
            }
        val file = outputDir.get().file("io/github/tbgardner/fitness/acceptance/DevStack.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package io.github.tbgardner.fitness.acceptance
            |
            |/** The dev stack the acceptance tests run against (DES-001 §10). Generated by tests/acceptance/build.gradle.kts. */
            |object DevStack {
            |    const val REGION = "eu-central-1"
            |    const val CODE_TABLE_NAME = "fitness-test-codes-dev"
            |    const val DATA_TABLE_NAME = "fitness-dev"
            |    const val ACCOUNT_SLOT = "${slot.get()}"
            |    const val SIGN_UP_CAP = ${cap.get()}
            |$constants
            |}
            |
            """.trimMargin(),
        )
    }
}

// FLC-027: which fitness.* properties the app under the iOS e2e tests was built with, for the diagnostics: "set" or "missing", and
// a URL as its host only (DES-001 §9). The app's own BuildConfigurationValues is internal to :app.
val generateIosAppConfiguration by tasks.registering {
    description = "Writes which fitness.* properties the iOS app under test is built with (IosAppConfiguration.kt, FLC-027)."
    val outputDir = layout.buildDirectory.dir("generated/iosAppConfiguration/kotlin")
    val names = listOf("region", "userPoolId", "appClientId", "apiUrl", "webUrl")
    val values = names.associateWith { providers.gradleProperty("fitness.$it").orElse("") }
    values.forEach { (name, value) -> inputs.property(name, value) }
    outputs.dir(outputDir)
    doLast {
        fun describe(name: String, value: String) = when {
            value.isEmpty() -> if (name == "region") "missing, the app uses eu-central-1" else "missing"
            name.endsWith("Url") -> "set, host " + value.substringAfter("://").substringBefore('/').substringBefore(':')
            name == "region" -> "set, $value"
            else -> "set"
        }
        val entries = values.entries.joinToString(",\n") { (name, value) -> "        \"$name\" to \"${describe(name, value.get())}\"" }
        val file = outputDir.get().file("io/github/tbgardner/fitness/acceptance/IosAppConfiguration.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package io.github.tbgardner.fitness.acceptance
            |
            |/** Generated by tests/acceptance/build.gradle.kts (FLC-027): which fitness.* properties the iOS app was built with. */
            |object IosAppConfiguration {
            |    val values: List<Pair<String, String>> =
            |        listOf(
            |$entries,
            |        )
            |}
            |
            """.trimMargin(),
        )
    }
}

// How long each ui test took (FLC-162). Kotlin's JUnit XML can't tell: it is written after the run, with 0 s for every test. The
// Karma reporter below writes a line per test: seconds, passed | failed, class, name. On a developer's machine a test over
// uiTestSecondsLimit fails :acceptance:uiTest: the pipeline's machines are slower, so such a test comes close to Mocha's limit there
// and then fails without any mistake in the app (PLAN-006/TASK-22 and TASK-35). In CI the task only prints the slowest tests.
// 20 s, measured on 2026-12-30: the slowest test takes 16-17 s on the Mac and 18 s in the pipeline, where it once took over 30 s.
// Mocha's limit there is 90 s, so a test under 20 s here has more than four times that before it runs out of time.
val uiTestTimes = layout.buildDirectory.file("ui-test-times/times.tsv")
val uiTestSecondsLimit = 20

// Karma serves only the test bundle; the Compose resources (the app's message resources, DES-001 §3.1) must be served too, at the
// address the app reads them from. Written into build/, because the module's folder belongs to the test tasks.
val karmaConfigDir = layout.buildDirectory.dir("generated/karma.config.d")
val generateKarmaConfig by tasks.registering {
    description = "Writes the Karma configuration that serves the Compose resources to the ui tests."
    val outputDir = karmaConfigDir
    val browser = acceptanceBrowser
    val timeZone = acceptanceTimeZone
    inputs.property("browser", browser ?: "")
    inputs.property("timeZone", timeZone ?: "")
    val timesFile = uiTestTimes.get().asFile.absolutePath
    inputs.property("timesFile", timesFile)
    outputs.dir(outputDir)
    doLast {
        outputDir.get().file("test-times.js").asFile.writeText(
            """
            |// Generated by tests/acceptance/build.gradle.kts (FLC-162): the time of each ui test.
            |(function () {
            |  const fs = require('fs');
            |  const path = require('path');
            |  const file = ${groovy.json.JsonOutput.toJson(timesFile)};
            |  function TestTimes() {
            |    fs.mkdirSync(path.dirname(file), { recursive: true });
            |    fs.writeFileSync(file, '');
            |    this.adapters = [];
            |    this.onSpecComplete = function (browser, result) {
            |      if (result.skipped) return;
            |      const line = [(result.time || 0) / 1000, result.success ? 'passed' : 'failed', result.suite.join('.'), result.description];
            |      fs.appendFileSync(file, line.map(function (x) { return String(x).replace(/\s+/g, ' '); }).join('\t') + '\n');
            |    };
            |  }
            |  config.plugins = (config.plugins && config.plugins.length ? config.plugins : ['karma-*'])
            |    .concat([{ 'reporter:test-times': ['type', TestTimes] }]);
            |  config.reporters = (config.reporters || []).concat(['test-times']);
            |})();
            |
            """.trimMargin(),
        )
        // FLC-013: with acceptance.browser, the ui tests run in that Playwright browser (playwright-core, the npm dependency
        // below), in acceptance.timeZone when it is set. Karma has no WebKit launcher, so one launcher serves all four.
        val playwrightLauncher = outputDir.get().file("playwright-browser.js").asFile
        if (browser == null) {
            playwrightLauncher.delete()
        } else {
            val engine = if (browser == "msedge") "chromium" else browser
            val channel = if (browser == "msedge") "'msedge'" else "undefined"
            val zone = timeZone?.let { "'$it'" } ?: "undefined"
            playwrightLauncher.writeText(
                """
                |// Generated by tests/acceptance/build.gradle.kts (FLC-013): the ui tests run in Playwright's $browser.
                |(function () {
                |  function PlaywrightBrowser(baseBrowserDecorator, logger) {
                |    baseBrowserDecorator(this);
                |    const log = logger.create('launcher.playwright');
                |    const self = this;
                |    let browser = null;
                |    this.name = 'Playwright $browser';
                |    this._start = function (url) {
                |      require('playwright-core').$engine.launch({ headless: true, channel: $channel })
                |        .then(function (b) { browser = b; return b.newContext({ timezoneId: $zone }); })
                |        .then(function (context) { return context.newPage(); })
                |        .then(function (page) { return page.goto(url); })
                |        .catch(function (e) { log.error('cannot start ' + self.name + ': ' + e.message); self._done('failure'); });
                |    };
                |    this.on('kill', function (done) {
                |      const b = browser;
                |      browser = null;
                |      (b ? b.close() : Promise.resolve()).catch(function () {}).then(function () { done(); });
                |    });
                |  }
                |  PlaywrightBrowser.${'$'}inject = ['baseBrowserDecorator', 'logger'];
                |  config.plugins = (config.plugins && config.plugins.length ? config.plugins : ['karma-*'])
                |    .concat([{ 'launcher:PlaywrightBrowser': ['type', PlaywrightBrowser] }]);
                |  config.browsers = ['PlaywrightBrowser'];
                |})();
                |
                """.trimMargin(),
            )
        }
        outputDir.get().file("compose-resources.js").asFile.writeText(
            """
            |// Generated by tests/acceptance/build.gradle.kts: serve the Compose resources at /composeResources/.
            |config.files.push({ pattern: 'kotlin/composeResources/**/*', included: false, served: true, watched: false, nocache: true });
            |config.proxies['/composeResources/'] = '/base/kotlin/composeResources/';
            |// Karma captures the browser console: the Kotlin Karma reporter needs it to report a failing case (FLC-001).
            |// It never reaches the terminal, so the browser's console output stays out of the public CI log (DES-001 §9).
            |config.client = config.client || {};
            |config.client.captureConsole = true;
            |// Each ui test gets 90 s instead of Mocha's 2 s default: TC-4.10.1's Given adds 40 exercises through the screen (FLC-010),
            |// TC-2.6.1 (230 s of test clock) and TC-2.8.3 (50 sets) of TST-006 take 6 to 9 s on a fast machine (FLC-102), and TC-7.1.1 of
            |// TST-006 moves the test clock by 6 min 50 s, and the clock draws every frame (FLC-121).
            |config.client.mocha = Object.assign(config.client.mocha || {}, { timeout: 90000 });
            |// Karma drops a browser that doesn't answer its ping. The tests that enter 40 to 50 sets keep the page busy for about 5 s
            |// on the pipeline's machines, which is Karma's default limit, so the browser gets 60 s to answer.
            |config.pingTimeout = 60000;
            |// Karma also drops a browser that reports nothing for 30 s, its default. A ui test reports only when it ends, and TC-7.1.1 of
            |// TST-006 keeps the page busy for about 17 s on a fast machine, longer on the pipeline's, so the limit is 120 s (FLC-101).
            |config.browserNoActivityTimeout = 120000;
            |config.browserConsoleLogOptions = { terminal: false };
            |
            """.trimMargin(),
        )
    }
}

kotlin {
    jvmToolchain(libs.versions.jvm.backend.get().toInt())

    // integration: drives the COMP-1 Cognito client and the HTTP API against dev, with the test role (TST-001 levels).
    jvm()

    // ui: Compose UI tests of the shared screens with faked clients, in headless Chrome (as :app's ui test, PLAN-001/TASK-6).
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        browser {
            testTask {
                useKarma {
                    useChromeHeadless()
                    useConfigDirectory(karmaConfigDir.get().asFile)
                }
                inputs.files(generateKarmaConfig).withPropertyName("karmaConfig")
            }
        }
    }

    // e2e: the full app against dev on the iOS simulator, nightly (DES-001 §10).
    // FLC-050: the test binary's entitlements go in its __TEXT,__entitlements and __TEXT,__ents_der sections, as Xcode does for
    // a simulator build, not in its signature (see signIosTestBinary).
    iosSimulatorArm64 {
        binaries.all {
            if (this is org.jetbrains.kotlin.gradle.plugin.mpp.TestExecutable) {
                linkerOpts(
                    "-sectcreate",
                    "__TEXT",
                    "__entitlements",
                    layout.projectDirectory.file("src/e2e/ios/TestBinary.entitlements").asFile.absolutePath,
                    "-sectcreate",
                    "__TEXT",
                    "__ents_der",
                    layout.buildDirectory.file("ios-entitlements/TestBinary.entitlements.der").get().asFile.absolutePath,
                )
            }
        }
    }

    // e2e in a browser: Playwright (JVM) drives the web app deployed to dev (Q-TASK-12-2). Its own JVM compilation, next to the
    // integration level's, so each level keeps its own sources and test task.
    jvm {
        compilations.create("e2eBrowser") {
            defaultSourceSet {
                kotlin.setSrcDirs(listOf("src/e2eBrowser/kotlin", generateDevStack))
                resources.setSrcDirs(listOf("src/e2eBrowser/resources"))
                dependencies {
                    implementation(projects.acceptanceHelperClient)
                    implementation(libs.kotlin.test)
                    implementation(libs.kotlin.test.junit)
                    implementation(libs.kotlinx.coroutines.test)
                    implementation(libs.playwright)
                }
            }
        }
    }

    // e2e-prod (PLAN-003/TASK-5, TST-003): read-only requests and a headless browser against the prod addresses, with no account,
    // no secret and no data (ARCH-003 §11.2). Its own compilation: it needs neither the helper nor the dev stack.
    jvm {
        compilations.create("e2eProd") {
            defaultSourceSet {
                kotlin.setSrcDirs(listOf("src/e2eProd/kotlin"))
                resources.setSrcDirs(listOf("src/e2eProd/resources"))
                dependencies {
                    implementation(libs.kotlin.test)
                    implementation(libs.kotlin.test.junit)
                    implementation(libs.playwright)
                }
            }
        }
    }

    sourceSets {
        // No shared test code across levels: each level is its own source set.
        commonTest { kotlin.setSrcDirs(emptyList<Any>()) }

        jvmTest {
            kotlin.setSrcDirs(listOf("src/integration/kotlin", generateDevStack))
            resources.setSrcDirs(listOf("src/integration/resources"))
            dependencies {
                implementation(projects.shared)
                // FLC-085 (Q-TASK-29-3): the inbound federation trigger runs in the test JVM (TST-004 strategy, TC-1.5.2 and TC-6.3.2).
                implementation(projects.backend)
                // The trigger's handleRequest takes the Lambda Context; the backend does not pass this library on to its users.
                implementation(libs.aws.lambda.java.core)
                implementation(projects.acceptanceHelperClient)
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                // The dev code catcher's table and the Cognito admin calls, through the test role (TST-001 test_data).
                implementation(project.dependencies.platform(libs.awssdk.bom))
                implementation(libs.awssdk.dynamodb)
                implementation(libs.awssdk.cognitoidentityprovider)
                // The stand-in's access code, through the test role (ARCH-004 D-8).
                implementation(libs.awssdk.secretsmanager)
            }
        }

        // The module has no main code. The Compose plugin unpacks the Skiko wasm runtime, and Kotlin copies a dependency's
        // resources (the app's message resources, DES-001 §3.1) into the browser test bundle, only for main dependencies.
        wasmJsMain.dependencies {
            implementation(projects.app)
            implementation(libs.compose.ui)
        }

        wasmJsTest {
            kotlin.setSrcDirs(listOf("src/ui/kotlin"))
            resources.setSrcDirs(listOf("src/ui/resources"))
            dependencies {
                implementation(projects.app)
                implementation(projects.shared)
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.compose.runtime)
                implementation(libs.compose.ui)
                // PLAN-010/TASK-6: the phone's own way back is sent to the back dispatcher the app listens to.
                implementation(libs.compose.ui.backhandler)
                // The back dispatcher's own library, the version Compose 1.10.3 resolves (not in the version catalog, which is outside
                // this task's paths; the next change to the catalog may name it).
                implementation("androidx.navigationevent:navigationevent:1.0.2")
                implementation(libs.compose.foundation)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui.test)
                implementation(libs.ktor.client.mock)
                // FLC-013: the Karma launcher for acceptance.browser, at the Java Playwright's version, so both use the
                // browsers installPlaywrightBrowsers installs. Only then: the pull-request pipeline doesn't download it.
                if (acceptanceBrowser != null) implementation(devNpm("playwright-core", libs.versions.playwright.get()))
            }
        }

        iosSimulatorArm64Test {
            kotlin.setSrcDirs(listOf("src/e2e/kotlin", generateDevStack, generateIosAppConfiguration))
            resources.setSrcDirs(listOf("src/e2e/resources"))
            dependencies {
                // FLC-027: the diagnostics make a plain request with the engine the app uses on iOS.
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.darwin)
                implementation(projects.app)
                implementation(projects.shared)
                implementation(projects.acceptanceHelperClient)
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.test)
                implementation(libs.compose.runtime)
                implementation(libs.compose.ui)
                implementation(libs.compose.foundation)
                implementation(libs.compose.components.resources)
                implementation(libs.compose.ui.test)
            }
        }
    }
}

// Where e2e tests save screenshots and recordings per case (TASK-14); the jobs upload it.
val e2eArtifactsDir = layout.buildDirectory.dir("e2e-artifacts")

val e2eBrowserCompilation = kotlin.jvm().compilations.getByName("e2eBrowser")
val e2eBrowserTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Runs the browser e2e level with Playwright against the web app in dev (needs acceptance.webAppUrl and the helper)."
    testClassesDirs = e2eBrowserCompilation.output.classesDirs
    classpath = files(e2eBrowserCompilation.output.allOutputs, e2eBrowserCompilation.runtimeDependencyFiles)
    useJUnit()
    systemProperty("acceptance.artifactsDir", e2eArtifactsDir.get().asFile.absolutePath)
    // FLC-013: the release matrix's browser and time zone; the e2e support code reads them.
    acceptanceBrowser?.let { systemProperty("acceptance.browser", it) }
    systemProperty("acceptance.headed", acceptanceHeaded.get())
    acceptanceTimeZone?.let { systemProperty("acceptance.timeZone", it) }
    // A failing run must not be served from the cache: dev changes between runs.
    outputs.upToDateWhen { false }
    // PLAN-002/TASK-29: the store screenshots cases read the pipeline output of the Android and iOS runs, not the web app: they run in
    // their own task (storeScreenshotsTest), after both sets exist.
    filter { excludeTestsMatching("*StoreScreenshotsE2eTest") }
    // The local run (run-browser-e2e-local.sh) never touches dev: the custom-domain cases open dev's own addresses.
    if (providers.gradleProperty("acceptance.standIn").orNull == "true") {
        filter { excludeTestsMatching("*CustomDomainE2eTest") }
    }
    pickAcceptanceTests()
}

// PLAN-003/TASK-5 (TST-003 e2e-prod): the prod addresses' checks. acceptance.prodTarget chooses where the prod host names lead:
// standin (default) is the local stand-in started by the tests themselves, live the real addresses (only the deploy workflow's prod
// job sets it). The level has no account and no secret: it passes no dev stack property and no credential.
val e2eProdCompilation = kotlin.jvm().compilations.getByName("e2eProd")
val prodTarget = providers.gradleProperty("acceptance.prodTarget").orElse("standin")
val e2eProdTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Runs the e2e-prod level: HTTP(S) requests and a headless browser against the prod addresses (acceptance.prodTarget)."
    testClassesDirs = e2eProdCompilation.output.classesDirs
    classpath = files(e2eProdCompilation.output.allOutputs, e2eProdCompilation.runtimeDependencyFiles)
    useJUnit()
    systemProperty("acceptance.prodTarget", prodTarget.get())
    systemProperty("acceptance.repoRoot", rootProject.projectDir.absolutePath)
    systemProperty("acceptance.evidenceDir", layout.buildDirectory.dir("evidence").get().asFile.absolutePath)
    // The release matrix's browser (FLC-013), as for the browser e2e level.
    acceptanceBrowser?.let { systemProperty("acceptance.browser", it) }
    systemProperty("acceptance.headed", acceptanceHeaded.get())
    // The layout of the shared stand-in (PLAN-007/TASK-5): home-page (default) or root-app. Checked by the stand-in.
    // PLAN-007/TASK-23: home-page is the default now.
    systemProperty("acceptance.standinLayout", providers.gradleProperty("acceptance.standinLayout").getOrElse("home-page"))
    // The answers of prod change between runs: never from the cache.
    outputs.upToDateWhen { false }
}

// PLAN-002/TASK-29 (DES-002 D-11, TC-10.1.1, TC-10.3.1, TC-10.3.2): the store screenshots cases. They read the folder in the
// environment variable STORE_SCREENSHOTS_DIR, which holds the android/ and ios/ sets; they open no browser and need no dev stack.
val storeScreenshotsTest by tasks.registering(Test::class) {
    group = "verification"
    description = "Runs the store screenshots cases on the folder in STORE_SCREENSHOTS_DIR (android/ and ios/ sets of the e2e runs)."
    testClassesDirs = e2eBrowserCompilation.output.classesDirs
    classpath = files(e2eBrowserCompilation.output.allOutputs, e2eBrowserCompilation.runtimeDependencyFiles)
    useJUnit()
    filter { includeTestsMatching("*StoreScreenshotsE2eTest") }
    inputs.property("storeScreenshotsDir", providers.environmentVariable("STORE_SCREENSHOTS_DIR").orElse(""))
    outputs.upToDateWhen { false }
}

// Playwright's browser (acceptance.browser, default Chromium) and the system libraries it needs (CI: before e2eBrowserTest, and
// before uiTest in the release matrix). Edge is already on the runner image, and Playwright installs it over that only with
// --force, which brings it to the current stable version (FLC-013).
val installPlaywrightBrowsers by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Installs Playwright's browser, acceptance.browser or Chromium (with its system dependencies on Linux)."
    classpath = files(e2eBrowserCompilation.runtimeDependencyFiles)
    mainClass.set("com.microsoft.playwright.CLI")
    val browser = acceptanceBrowser ?: "chromium"
    args =
        when {
            browser == "msedge" -> listOf("install", "--force", "msedge")
            HostManager.hostIsLinux -> listOf("install", "--with-deps", browser)
            else -> listOf("install", browser)
        }
}
// The release matrix names the install and a test task in one command, and Gradle ran them at the same time: WebKit's tests started
// before the browser and its libraries were there (run 52553316030, FLC-163). An order only: a test task still runs without the install.
tasks.matching { it.name in setOf("wasmJsBrowserTest", "e2eBrowserTest", "e2eProdTest") }
    .configureEach { mustRunAfter(installPlaywrightBrowsers) }

// check_cases.py is the gate, not the test task (PLAN-001/TASK-12). CI logs are public (DES-001 D-12, §9): the console shows only
// the names of failed tests, never their output or failure messages, which could hold a test user's email or a code. The full
// results are in build/test-results/ (JUnit XML), which the pipelines upload.
tasks.withType<AbstractTestTask>().configureEach {
    ignoreFailures = true
    testLogging {
        events(TestLogEvent.FAILED)
        showStandardStreams = false
        showExceptions = false
        showCauses = false
        showStackTraces = false
    }
    addTestListener(TimeLimitListener())
}

/**
 * Says in the log when a test failed because it ran out of time (FLC-163), which was not to be seen there before: four pipelines in a
 * row failed on PLAN-006/TASK-22 and the log only named the tests. It prints the limit's own words and nothing else of the message,
 * because the log is public: "Timeout of 90000ms exceeded" (Mocha), "Timeout 30000ms exceeded" (Playwright), "Timed out waiting for
 * 600000 ms" (coroutines), "still not satisfied after 10000 ms" (Compose).
 */
class TimeLimitListener : TestListener {
    override fun beforeSuite(suite: TestDescriptor) = Unit

    override fun afterSuite(suite: TestDescriptor, result: TestResult) = Unit

    override fun beforeTest(testDescriptor: TestDescriptor) = Unit

    override fun afterTest(testDescriptor: TestDescriptor, result: TestResult) {
        val limit = result.exceptions.firstNotNullOfOrNull { e -> TIME_LIMIT.find(e.message.orEmpty())?.value } ?: return
        println("${testDescriptor.className} > ${testDescriptor.name}: $limit")
    }

    private companion object {
        val TIME_LIMIT = Regex("""Timeout (of )?[0-9]+ ?ms exceeded|Timed out waiting for [0-9]+ ms|still not satisfied after [0-9]+ ms""")
    }
}

// One task per level (see the table above).
val integrationTest by tasks.registering {
    group = "verification"
    description = "Runs the integration level against dev (needs the test role's credentials and the acceptance.* properties)."
    dependsOn("jvmTest")
}
// The ui tests' captured browser console (FLC-001) stays out of every uploaded artifact too (DES-001 §9): not in the
// JUnit XML that the pipelines upload, and no HTML report, which would show it under each test's standard output.
tasks.named<AbstractTestTask>("wasmJsBrowserTest") {
    reports.junitXml.includeSystemOutLog.set(false)
    reports.junitXml.includeSystemErrLog.set(false)
    reports.html.required.set(false)
    uiClassesOfOtherParts().forEach { filter.excludeTestsMatching("$it.*") }
    // On a Mac without Google Chrome the ui tests run in Playwright's Chromium (installPlaywrightBrowsers), when it is there and
    // CHROME_BIN is not set. Karma reads CHROME_BIN; the pipeline's runners have Chrome and are not changed.
    if (System.getenv("CHROME_BIN") == null && !file("/Applications/Google Chrome.app").exists()) {
        File(System.getProperty("user.home"), "Library/Caches/ms-playwright").listFiles { f -> f.name.startsWith("chromium-") }
            ?.sortedByDescending { it.name }
            ?.flatMap { dir -> dir.walkTopDown().maxDepth(5).filter { it.isFile && it.name == "Google Chrome for Testing" }.toList() }
            ?.firstOrNull()
            ?.let { (this as? org.jetbrains.kotlin.gradle.targets.js.testing.KotlinJsTest)?.environment("CHROME_BIN", it.absolutePath) }
    }
    val times = uiTestTimes
    val limit = uiTestSecondsLimit
    val inCi = providers.environmentVariable("CI").map { it == "true" }.orElse(false)
    outputs.file(times).withPropertyName("uiTestTimes")
    inputs.property("uiTestSecondsLimit", limit)
    inputs.property("inCi", inCi)
    doLast {
        // Class and test names only, as for failed tests: the pipeline's log is public.
        val lines = times.get().asFile.takeIf { it.exists() }?.readLines().orEmpty()
        val tests =
            lines
                .map { it.split('\t') }
                .filter { it.size == 4 }
                .map { (seconds, _, suite, name) -> seconds.toDouble() to "$suite > $name" }
                .sortedByDescending { it.first }

        fun List<Pair<Double, String>>.text() = joinToString("\n") { (seconds, test) -> "  %.1f s  %s".format(Locale.ROOT, seconds, test) }
        if (tests.isNotEmpty()) logger.lifecycle("The slowest ui tests:\n${tests.take(10).text()}")
        val slow = tests.filter { it.first > limit }
        if (slow.isNotEmpty() && !inCi.get()) {
            throw GradleException(
                "${slow.size} ui test(s) took over $limit s here. The pipeline is slower, so they may run out of time there:\n" +
                    "${slow.text()}\nMake them shorter or split them; don't raise the limit (FLC-162).",
            )
        }
    }
}
val uiTest by tasks.registering {
    group = "verification"
    description = "Runs the ui level in headless Chrome."
    dependsOn("wasmJsBrowserTest")
}
tasks.named<Test>("jvmTest") {
    // Tests against dev: never from the cache.
    outputs.upToDateWhen { false }
    pickAcceptanceTests()
}
tasks.matching { it.name == "iosSimulatorArm64Test" }.configureEach {
    outputs.upToDateWhen { false }
}
// FLC-025: the failure evidence of an iOS case (screen, semantics tree) goes to build/e2e-artifacts/ios, which the workflows upload.
// simctl hands the variables with the prefix SIMCTL_CHILD_ to the process it starts in the simulator.
tasks.withType<KotlinNativeSimulatorTest>().configureEach {
    val evidenceDir = layout.buildDirectory.dir("e2e-artifacts/ios").get().asFile.absolutePath
    environment("ACCEPTANCE_EVIDENCE_DIR", evidenceDir)
    environment("SIMCTL_CHILD_ACCEPTANCE_EVIDENCE_DIR", evidenceDir)
    // FLC-029 (KT-38317): `simctl spawn --standalone`, the default, starts the test binary without the simulator's trust store, so
    // no HTTPS server can be trusted (NSURLErrorDomain -1202). Without it the task needs a booted simulator: the workflows boot
    // the device that acceptance.iosDevice names.
    standalone.set(false)
}
// FLC-013: the release matrix's simulator (iOS 16 and the latest iOS), created by the workflow.
if (acceptanceIosDevice != null) {
    tasks.withType<KotlinNativeSimulatorTest>().configureEach { device.set(acceptanceIosDevice) }
}
// FLC-011: the iOS test binary reads the app's Compose resources (values/strings.commonMain.cvr) from
// bin/iosSimulatorArm64/debugTest/compose-resources/composeResources/<package>/, and nothing put them there, so every iOS e2e
// test failed on its first screen with MissingResourceException (nightly run 48266100186). :app is an application module:
// its resources reach no other module's test binary. Copied from :app's prepared commonMain resources, under the package
// that app/build.gradle.kts sets (compose.resources.packageOfResClass), after the test binary is linked.
val appComposeResourcesPackage = "io.github.tbgardner.fitness.app.resources"
val copyAppComposeResourcesForIosTest by tasks.registering(Copy::class) {
    description = "Copies the app's prepared Compose resources next to the iOS test binary (FLC-011)."
    dependsOn(":app:prepareComposeResourcesTaskForCommonMain")
    from(project(":app").layout.buildDirectory.dir("generated/compose/resourceGenerator/preparedResources/commonMain/composeResources"))
    into(layout.buildDirectory.dir("bin/iosSimulatorArm64/debugTest/compose-resources/composeResources/$appComposeResourcesPackage"))
}
tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }.configureEach { finalizedBy(copyAppComposeResourcesForIosTest) }
tasks.matching { it.name == "iosSimulatorArm64Test" }.configureEach { dependsOn(copyAppComposeResourcesForIosTest) }
copyAppComposeResourcesForIosTest.configure { mustRunAfter(tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }) }
// FLC-033: the iOS e2e cases run as a Kotlin/Native test binary, not as a signed app. It has no entitlements, so the iOS Keychain
// refuses it (typically errSecMissingEntitlement, -34018) and sign-in cannot store its tokens (D-11). The binary gets an
// application identifier and a Keychain access group (test-only, src/e2e/ios/TestBinary.entitlements). The apps keep the
// Keychain; only the test binary is changed.
// FLC-050: FLC-033 put the entitlements in an ad hoc signature (`codesign --entitlements`), and the simulator refused to start
// the binary ("Process spawn via launchd failed … Codesigning issue", code 162): the host checks restricted entitlements in a
// signature, and an ad hoc one can't carry them. A simulator build reads its entitlements from the binary's __TEXT,__entitlements
// (XML) and __TEXT,__ents_der (DER) sections instead, linked in above, and is signed ad hoc without --entitlements, as Xcode does.
val iosTestEntitlementsDer by tasks.registering {
    description = "Converts the iOS e2e test binary's entitlements to DER for its __ents_der section (FLC-050)."
    val entitlements = layout.projectDirectory.file("src/e2e/ios/TestBinary.entitlements").asFile
    val der = layout.buildDirectory.file("ios-entitlements/TestBinary.entitlements.der").get().asFile
    inputs.file(entitlements)
    outputs.file(der)
    doLast {
        der.parentFile.mkdirs()
        val process =
            ProcessBuilder(listOf("derq", "query", "-f", "xml", "-i", entitlements.absolutePath, "-o", der.absolutePath, "--raw"))
                .redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().readText()
        check(process.waitFor() == 0 && der.length() > 0) { "FLC-050: derq could not convert the entitlements: $output" }
    }
}
tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }.configureEach { dependsOn(iosTestEntitlementsDer) }
val signIosTestBinary by tasks.registering {
    description = "Signs the linked iOS e2e test binary ad hoc; its entitlements are in its sections (FLC-033, FLC-050)."
    val binaryDir = layout.buildDirectory.dir("bin/iosSimulatorArm64/debugTest").get().asFile
    doLast {
        val binaries = binaryDir.listFiles { f -> f.isFile && f.extension == "kexe" }.orEmpty()
        check(binaries.isNotEmpty()) { "FLC-033: no iOS test binary (*.kexe) in $binaryDir to sign" }
        binaries.forEach { binary ->
            val process =
                ProcessBuilder(listOf("codesign", "--force", "--sign", "-", binary.absolutePath)).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            check(process.waitFor() == 0) { "FLC-033: codesign of ${binary.name} failed: $output" }
        }
    }
}
tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }.configureEach { finalizedBy(signIosTestBinary) }
tasks.matching { it.name == "iosSimulatorArm64Test" }.configureEach { dependsOn(signIosTestBinary) }
signIosTestBinary.configure { mustRunAfter(tasks.matching { it.name == "linkDebugTestIosSimulatorArm64" }) }
val e2eIosTest by tasks.registering {
    group = "verification"
    description = "Runs the e2e level on the iOS simulator against dev (needs the test role's credentials and acceptance.*)."
    dependsOn("iosSimulatorArm64Test")
}
val compileAcceptanceTests by tasks.registering {
    group = "build"
    description = "Compiles every Kotlin acceptance level this host can build (iOS only on macOS)."
    dependsOn("compileTestKotlinJvm", "compileTestKotlinWasmJs", "compileE2eBrowserKotlinJvm", "compileE2eProdKotlinJvm")
    if (HostManager.hostIsMac) dependsOn("compileTestKotlinIosSimulatorArm64")
}

// The generated DevStack.kt is not test code; ktlint checks only the sources.
ktlint {
    filter {
        exclude { it.file.invariantSeparatorsPath.contains("/build/generated/") }
    }
}
