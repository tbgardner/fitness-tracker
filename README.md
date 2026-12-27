# fitness-tracker
Fitness tracking app, on the web at https://fiare.app

Built with the spec-driven framework in [`sdlc/`](sdlc/README.md). Approved artifacts of the Briefs in progress: [`sdlc/artifacts/`](sdlc/artifacts/); a released Brief's artifacts move to `sdlc/archive/` (`sdlc/run archive`). The contract, catalogue and theme the code builds from: [`contracts/`](contracts/README.md). The framework itself comes from [tbgardner/sdlc-framework](https://github.com/tbgardner/sdlc-framework), pinned in [`sdlc/framework.lock.yaml`](sdlc/framework.lock.yaml): change it there and bring a release in with `sdlc/framework upgrade <tag>`. Features planned for later, in priority order: [`ROADMAP.md`](ROADMAP.md).

## Layout
| Path | Component (DES-001 §3) | What |
|---|---|---|
| `shared/` | COMP-1 | Kotlin Multiplatform module: domain model and business rules (JVM, Android, iOS, wasmJs) |
| `app/` | COMP-2, COMP-3 | Compose Multiplatform app for Android, iOS and web (Wasm) |
| `iosApp/` | COMP-2 | Xcode project of the iOS host app, which shows the shared app |
| `backend/` | COMP-6 | API service, Kotlin/JVM 21 on AWS Lambda |
| `infra/` | COMP-11 and the AWS components | AWS CDK (TypeScript); `infra/bootstrap/` holds the one-time GitHub OIDC template |
| `web/privacy/` | COMP-8 | The privacy notice, served at `/privacy` on the web app's address; uploaded with the web app |
| `web/about/` | COMP-8 | The public page about Fiare, served at `/about`: the home page Google's brand verification reads; uploaded with the web app |
| `tests/acceptance/` | COMP-11 (build file); test tasks (`src/`) | Acceptance tests, one source set per level: `src/integration`, `src/ui`, `src/e2e` (iOS), `src/e2eBrowser`, `src/e2eAndroid`, `src/infra` |
| `tests/acceptance-android/` | COMP-11 | Build file of the Android e2e module (`com.android.test`, targets `:app`; sources in `tests/acceptance/src/e2eAndroid`) |
| `tests/acceptance-helper/` | COMP-11 | The acceptance helper: gives e2e tests codes and the Cognito admin calls through the test role, on loopback only |
| `.github/workflows/pr-pipeline.yml` | COMP-11 | Pull-request pipeline |
| `.github/workflows/deploy.yml`, `nightly-ios-e2e.yml` | COMP-11 | Deployments, the post-deployment acceptance tests against dev and the nightly iOS e2e run |

## Build
```bash
./gradlew :shared:allTests :backend:test     # unit tests (iOS tests need macOS)
./gradlew :app:assembleDebug                  # Android app
./gradlew :app:wasmJsBrowserDevelopmentRun    # web app in the browser
cd infra && npm ci && npm test && npx cdk synth
```

iOS app (macOS with Xcode): open `iosApp/iosApp.xcodeproj` and run the `iosApp` scheme on a simulator; the build compiles the
Kotlin framework with Gradle. To use a deployed stack, set `fitness.userPoolId`, `fitness.appClientId` (the mobile app client)
and `fitness.apiUrl` first, for example in `~/.gradle/gradle.properties`; the Android and web builds take the same properties.

## Acceptance tests
Failing acceptance tests never fail these commands: `check_cases.py` gates the results (`tests/acceptance/build/test-results/`).
```bash
./gradlew :acceptance:compileAcceptanceTests  # compile every level (e2e for iOS only on macOS)
./gradlew :acceptance:uiTest                  # ui level in headless Chrome (set CHROME_BIN if Chrome is elsewhere)
cd infra && npm run test:acceptance           # infra level
.github/scripts/acceptance-gate.sh tests/acceptance/build/test-results ui infra   # the gate
```
The integration and e2e levels run against dev only in CI, in the GitHub environment `dev` with the test role (DES-001 §9, §10):
the post-deployment job in `deploy.yml`, which runs only when that workflow is started by hand from main (FLC-054) (integration; e2e with Playwright against the web app in dev and on the Android emulator)
and `nightly-ios-e2e.yml` (e2e on the iOS simulator). e2e tests get codes and make the admin calls only through the acceptance
helper (`AcceptanceHelper`), which these jobs start on the runner (`.github/scripts/start-acceptance-helper.sh`).

## Load test and cost projection

`./gradlew :backend:loadTest` (PLAN-001/TASK-52) plays the workouts of one day at 10× the usage target (SPEC-001/NFR-1, NFR-4) against the deployed dev API and prints p95 latency per operation (cold-start window shown separately) and the projected monthly AWS cost. It exits non-zero if p95 ≥ 500 ms (overall, per operation or in the cold window), any request fails or is throttled, or the projection is above $10. Settings, all environment variables: `LOAD_TEST_API_URL` (the dev stack's `ApiUrl`), `LOAD_TEST_TOKENS_FILE` (a file with one access token of a dev test user per line; never commit or print it), optional `LOAD_TEST_CONCURRENCY` (default 8 users) and `LOAD_TEST_RATE` (requests a second over all users, default 10, at most 15, so the API's 20 requests/second throttle is not the test's own limit; the report names it) and `LOAD_TEST_REPORT` (file for the text report). Run it right after an idle period so the first burst starts new SnapStart environments. It removes the workouts it logged.
