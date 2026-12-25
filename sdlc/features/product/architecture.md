# Product — Architecture

## Operations
| Operation | Method and path | Covers |
|---|---|---|
| — | — | — |

## Design

<!-- from: ARCH-001#d-1 -->
### <a id="d-1"></a>D-1: One shared Kotlin module for all business rules
- **Decision:** Implement [CP-001/BR-1](../../archive/fitness-tracker/CP-001.md#br-1) … [CP-001/BR-10](../../archive/fitness-tracker/CP-001.md#br-10) once in [COMP-1](../../archive/fitness-tracker/ARCH-001.md#comp-1) and use it in [COMP-2](../../archive/fitness-tracker/ARCH-001.md#comp-2), [COMP-3](../../archive/fitness-tracker/ARCH-001.md#comp-3) and [COMP-6](../../archive/fitness-tracker/ARCH-001.md#comp-6). Clients validate for fast feedback; the backend re-validates and is authoritative.
- **Alternatives:** rules only in the backend (slow feedback, clients guess); separate implementations per platform (drift, three times the tests).
- **Consequences:** the backend must run on a Kotlin target that can use `commonMain` — satisfied by [D-3](../../archive/fitness-tracker/ARCH-001.md#d-3).

<!-- from: ARCH-001#d-2 -->
### <a id="d-2"></a>D-2: Web UI with Compose Multiplatform for Web (Wasm)
- **Decision:** Build [COMP-3](../../archive/fitness-tracker/ARCH-001.md#comp-3) with Compose Multiplatform for Web so most UI code is shared with [COMP-2](../../archive/fitness-tracker/ARCH-001.md#comp-2).
- **Alternatives:** Kotlin/JS with Compose HTML (DOM-based, stable, but UI written twice); a TypeScript framework (violates the Brief's Kotlin constraint).
- **Consequences:** the web target is in **Beta** — APIs are close to stable but changes are possible. Requires browsers with WasmGC support, which all browsers in [CP-001/NFR-6](../../archive/fitness-tracker/CP-001.md#nfr-6) have. Accessibility ([CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7)) must be verified early because the UI is canvas-rendered. Fallback if this fails: Kotlin/JS + Compose HTML for [COMP-3](../../archive/fitness-tracker/ARCH-001.md#comp-3), keeping [COMP-1](../../archive/fitness-tracker/ARCH-001.md#comp-1) unchanged.

<!-- from: ARCH-001#d-3 -->
### <a id="d-3"></a>D-3: Backend in Kotlin/JVM on Lambda with SnapStart
- **Decision:** [COMP-6](../../archive/fitness-tracker/ARCH-001.md#comp-6) runs on the Java 21 managed runtime with SnapStart enabled. The API function has a 10-second timeout.
- **Alternatives:** Kotlin/Native on a custom runtime (fast starts, immature tooling); TypeScript (fast starts, but rules from [D-1](../../archive/fitness-tracker/ARCH-001.md#d-1) would be duplicated).
- **Consequences:** cold starts are reduced by SnapStart; warm requests meet [CP-001/NFR-1](../../archive/fitness-tracker/CP-001.md#nfr-1). Cold start p95 is measured in the load test.

<!-- from: ARCH-001#d-4 -->
### <a id="d-4"></a>D-4: One Lambda function with an internal router
- **Decision:** All operations run in one function; account deletion runs asynchronously in a second function.
- **Alternatives:** one function per operation (more cold starts, more configuration at this scale).
- **Consequences:** simpler deployment and fewer cold starts; revisit if traffic grows by ×100.

<!-- from: ARCH-001#d-5 -->
### <a id="d-5"></a>D-5: DynamoDB single-table, on-demand
- **Decision:** One table with the key design in §5.
- **Alternatives:** Aurora Serverless v2 or RDS (relational queries are easier, but their minimum monthly cost alone breaks [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)).
- **Consequences:** every query must follow an access pattern in §5.3; new query needs mean a design change.

<!-- from: ARCH-001#d-9 -->
### <a id="d-9"></a>D-9: Infrastructure as code with AWS CDK (TypeScript)
- **Decision:** All AWS resources defined in CDK; dev and prod are separate stacks, plus one small account-level stack for the cost alerts.
- **Alternatives:** Terraform (also good; more setup for AWS-only); AWS SAM (less flexible for Cognito/CloudFront).
- **Consequences:** a small TypeScript code base next to the Kotlin code.

<!-- from: ARCH-001#d-10 -->
### <a id="d-10"></a>D-10: Mobile releases through the app stores, automated
- **Decision:** GitHub Actions builds signed releases and uploads them with fastlane: Android App Bundle to Google Play (internal testing track first, then production); iOS build on a macOS runner to App Store Connect (TestFlight first, then App Store review). Promotion to production is a manual step.
- **Alternatives:** manual uploads from a developer machine (not repeatable, signing keys on a laptop); web app only on phones (rejected by the PM: apps go to the stores).
- **Consequences:** Apple Developer Program ($99/year) and Google Play developer account ($25 once) needed. Signing keys stored as GitHub encrypted secrets; Android uses Play App Signing. Store review needs a privacy-policy URL ([COMP-8](../../archive/fitness-tracker/ARCH-001.md#comp-8)), in-app account deletion ([CP-001/US-3](../../archive/fitness-tracker/CP-001.md#us-3)) and a reviewer test account. A version tag releases to the stores only if, for the tagged commit, the deploy workflow's run passed (acceptance tests and prod deployment) and an iOS end-to-end run on the simulator passed (the nightly run, or the same workflow started by hand on that commit); a release gate job checks this first. "A passed deploy run for the tagged commit" means a run that deployed to prod. For a tagged commit whose own run deployed nothing, the gate accepts the nearest ancestor whose deploy run passed and deployed to prod, when every commit between them changes only records or acceptance tests, and the tests of that last commit passed. The iOS end-to-end check has an override: the release workflow started by hand on the version tag with a written reason (`override_ios_e2e`) goes ahead without a passed iOS end-to-end run; the reason is shown in the run's summary. The deploy-run check has no override. A release made with the override records the reason in its release record as an open issue accepted by the PM, and the iOS build is promoted from TestFlight to the App Store only after a person has checked it on an iPhone with the acceptance demo runbook (Part C), recorded in the same release record.

<!-- from: ARCH-001#d-12 -->
### <a id="d-12"></a>D-12: Public repository; prod deployments approved by the tech lead in GitHub
- **Decision:** The repository is public, on GitHub's free plan. A merge to `main` that changes code deploys to dev automatically and stops there; a merge that changes only records (`sdlc/`, `adapters/`, Markdown files, `.gitignore`) or only acceptance tests (`tests/acceptance*`, `tests/acceptance-helper`) deploys nothing. A merge that changes only the app (`app/`, `iosApp/`), with or without records and acceptance tests, deploys nothing either, unless something else has changed since the newest deployment of `main` to dev, for example because that deployment failed; dev's web app then follows with the next deployment (FLC-072). For the release gate ([D-10](#d-10)) an app change stays code. The post-deployment tests (§10) and the prod deployment run only in a run of the deploy workflow started by hand from `main`, which builds, deploys to dev, runs the tests and, when they pass and its `deploy_prod` input is set, goes on to prod (FLC-054: no wait and no Cognito users for tests on every merge while the product is in development). A manual run and a push that can't be classified count as code. The prod deployment job runs in the GitHub environment `prod`, which accepts deployments from `main` only and waits until the tech lead, its required reviewer, approves the run. The prod deployment job also waits for the post-deployment test job of the same run (integration and end-to-end tests against dev, §10) and runs only if it passed. An emergency deployment despite failing tests is a manual run of the deploy workflow from `main` with a required written reason; it still waits for the tech lead's approval, and the reason is shown in the run's summary. Only jobs in the environments `dev` and `prod` can assume the AWS deploy role (§9). Only jobs in the environment `dev` can assume the test role, which tests need for the dev code catcher and the dev user pool (§9, §10, [Q-10](../../archive/fitness-tracker/ARCH-001.md#q-10)).
- **Alternatives:** a private repository on GitHub Pro (~$4/month) with the prod deployment started by hand instead of an approval step (required reviewers on private repositories need GitHub Enterprise); a private repository on GitHub Enterprise (cost far above the product's budget).
- **Consequences:** no GitHub cost, and standard GitHub-hosted runners, including macOS for iOS builds, are free on public repositories (§11). The code, the `sdlc/` artifacts and the CI logs are readable by anyone: nothing secret or personal may be committed or printed in a log (§9). Pull requests from forks run without secrets or OIDC tokens; their workflows also need the maintainer's approval before they run. Without a licence file, others may read the code but not reuse it.

<!-- from: ARCH-002#d-1 -->
### <a id="d-1"></a>D-1: No change to the API, the data or the business rules
- **Decision:** The visual refresh is client-side only. ARCH-002.openapi.yaml declares no path; ARCH-001.openapi.yaml stays the contract. The wide layout's day panel and the empty-month message use data that listWorkouts and getWorkout already return.
- **Alternatives:** A new operation that returns a day's workouts in one call (one request instead of several, but a contract and data-model change, and the Brief says behaviour and API do not change); a "workout count" for the empty month on the server (the same, and unneeded: an empty list is an empty month).
- **Consequences:** No contract tests, backend or infrastructure tasks for the screens. The day panel makes one getWorkout call per workout of the selected day, at most a few per click ([AP-1](../../archive/visual-refresh/ARCH-002.md#ap-1)).

<!-- from: ARCH-002#d-10 -->
### <a id="d-10"></a>D-10: One check script, four pipeline checks
- **Decision:** `.github/scripts/check-visual-refresh.sh` runs on every pull request, in the existing build job ([COMP-11](../../archive/visual-refresh/ARCH-002.md#comp-11)):
  1. **colours** ([CP-002/NFR-3](../../archive/visual-refresh/CP-002.md#nfr-3), [CP-002/BR-3](../../archive/visual-refresh/CP-002.md#br-3)): fails when `Color(0x…)`, `Color.White`, `Color.Black` or another colour literal appears in `app/src/**` outside `ui/theme/`; today's count is 21 (13 December 2026);
  2. **theme** ([D-2](../../archive/visual-refresh/ARCH-002.md#d-2)): regenerates `Theme.kt` and the Android colour resource from the approved theme file and fails on any difference; checks that the web page background of [D-3](../../archive/visual-refresh/ARCH-002.md#d-3) equals the theme's `background`;
  3. **web size** ([CP-002/NFR-4](../../archive/visual-refresh/CP-002.md#nfr-4)): after `wasmJsBrowserDistribution`, fails when the distribution's total size exceeds 110% of the number in `.github/web-size-baseline.txt`, which the first task of the Plan records from the unchanged app, before any screen changes;
  4. **store ids** ([CP-002/US-9.AC-7](../../archive/visual-refresh/CP-002.md#us-9-ac-7)): fails when the Android `applicationId` or the iOS `PRODUCT_BUNDLE_IDENTIFIER` differs from the values recorded in `.github/store-ids.txt` (both `io.github.tbgardner.fitness` today).
- **Alternatives:** A ktlint rule or detekt (a new tool for one rule); a Gradle task per check (checks 3 and 4 need the build output and the iOS project file, which a shell step reads directly); a manual review only (the Brief wants 0 colour values as a pipeline check, [BRF-003/M-2](../../archive/visual-refresh/BRF-003.md#m-2)).
- **Consequences:** Pipeline changes are proven in the pipeline (conventions: Task execution): the step runs on the pull request that adds it, and the script has a test with a fixture that contains a colour literal, in the style of `.github/scripts/fixtures`.
