# fitness-tracker
Fitness tracking app

Built with the spec-driven framework in [`sdlc/`](sdlc/README.md). Approved artifacts: [`sdlc/artifacts/fitness-tracker/`](sdlc/artifacts/fitness-tracker/) (plan view: [PLAN-001](sdlc/artifacts/fitness-tracker/PLAN-001.view.md)).

## Layout
| Path | Component (DES-001 §3) | What |
|---|---|---|
| `shared/` | COMP-1 | Kotlin Multiplatform module: domain model and business rules (JVM, Android, iOS, wasmJs) |
| `app/` | COMP-2, COMP-3 | Compose Multiplatform app for Android, iOS and web (Wasm) |
| `backend/` | COMP-6 | API service, Kotlin/JVM 21 on AWS Lambda |
| `infra/` | COMP-11 and the AWS components | AWS CDK (TypeScript); `infra/bootstrap/` holds the one-time GitHub OIDC template |
| `.github/workflows/pr-pipeline.yml` | COMP-11 | Pull-request pipeline |

## Build
```bash
./gradlew :shared:allTests :backend:test     # unit tests (iOS tests need macOS)
./gradlew :app:assembleDebug                  # Android app
./gradlew :app:wasmJsBrowserDevelopmentRun    # web app in the browser
cd infra && npm ci && npm test && npx cdk synth
```
