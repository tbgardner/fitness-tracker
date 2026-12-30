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

<!-- from: ARCH-003 §3.1 -->
**Addresses.** `infra/lib/config.ts` is the only place in the infrastructure with host names:

| Setting | dev | prod |
|---|---|---|
| Domain | `fiare.app` | `fiare.app` |
| Web host | `dev.fiare.app` | `fiare.app` (and `www.fiare.app`, redirect only) |
| API host | `api.dev.fiare.app` | `api.fiare.app` |
| Contact address | — | `contact@fiare.app` |
| Sender | — | `Fiare <no-reply@fiare.app>` |

It also holds the hosted zone id of `fiare.app`, which is not a secret.

**Stack outputs.** `ApiUrl` and `WebAppUrl` keep their names; their values become `https://<API host>` and `https://<web host>`. The deploy, release and nightly workflows and the test configuration read these outputs today, so they need no change.

**Forwarding address.** The PM's mailbox address is in the SSM parameter `/fiare/prod/contact-forward-to` (standard tier), written by hand. It is never in the repository, a template or a log.

<!-- from: ARCH-003#d-1 -->
### <a id="d-1"></a>D-1: One hosted zone, each stack writes its own records
- **Decision:** Registering `fiare.app` in Route 53 creates its public hosted zone. The CDK app refers to it by id and name (`config.ts`) and never creates or deletes it. `fitness-dev` and its edge stack write only the records under `dev.fiare.app` and `api.dev.fiare.app`. `fitness-prod` and its edge stack write the records of `fiare.app`, `www.fiare.app`, `api.fiare.app` and every mail record. Nothing about the domain goes into `fitness-account`, because that stack deploys on every merge without the prod approval.
- **Alternatives:** A CDK-created zone (a second zone, and the registrar's name servers changed by hand); a delegated zone for `dev.fiare.app` (stronger separation, $0.50 / month more); a zone lookup at synth time (the pull-request synth then needs AWS access and a context file).
- **Consequences:** The domain must be registered, and the zone id committed, before the first task that touches DNS merges. The dev deploy role can technically write prod records in the shared zone; only reviewed code from `main` uses it.

<!-- from: ARCH-003#d-2 -->
### <a id="d-2"></a>D-2: CloudFront certificates in us-east-1 edge stacks
- exception_to: CON/P-8
- **Decision:** ACM certificates for CloudFront must be in us-east-1. Two new stacks, `fitness-dev-edge` and `fitness-prod-edge`, in us-east-1, hold one DNS-validated certificate each (prod: `fiare.app` with `www.fiare.app`; dev: `dev.fiare.app`). The environment stacks use them through CDK cross-region references. The API certificates are regional, in eu-central-1, in the environment stacks. The account gets `cdk bootstrap` in us-east-1 once, by hand. The exception: CON/P-8 says 100% of resources are in eu-central-1; the edge stacks, their cross-region reference helpers and the bootstrap resources are in us-east-1 and hold no user data.
- **Alternatives:** Certificates requested by hand in the us-east-1 console with their ARNs in `config.ts` (no bootstrap, but the ARN carries the account id, which the public repository must not print); the deprecated `DnsValidatedCertificate` construct (deprecated, and it too runs a helper function); no CloudFront, so no us-east-1 (replaces web hosting).
- **Consequences:** `infra/test/app.test.ts` changes: four stacks, and only the edge stacks outside eu-central-1, each with no data store of user data. The deploy and check roles already cover the us-east-1 bootstrap roles. `cdk deploy fitness-<env>` deploys the edge stack first, as its dependency. The tech lead approved the exception and the bootstrap ([Q-1](../../artifacts/custom-domain/ARCH-003.md#q-1)).

<!-- from: ARCH-003#d-3 -->
### <a id="d-3"></a>D-3: One distribution serves the web address and redirects www
- **Decision:** Each distribution gets its web host as an alternate domain name with A and AAAA alias records. The prod distribution also gets `www.fiare.app`. The existing viewer-request function first checks the host: for `www.fiare.app` it answers 301 to `https://fiare.app` with the same path and query string, and otherwise does the `/privacy` rewrite as today. CloudFront's redirect-to-HTTPS stays, so `http://www.fiare.app/…` is redirected twice and keeps path and query. The `*.cloudfront.net` name keeps answering but is given to nobody, and its pages can't call the API (CORS).
- **Alternatives:** A second distribution with an S3 redirect bucket (keeps any query string byte for byte, but is one more bucket and distribution to run); serving the app on `www` too ([CP-003/US-1.AC-4](../../artifacts/custom-domain/CP-003.md#us-1-ac-4) asks for a redirect).
- **Consequences:** The function rebuilds the query string from CloudFront's parsed form, without decoding or encoding it. A parameter without a value is written without `=`, and parameters with number-like names may come first. Unit tests run the function as the `/privacy` tests do.

<!-- from: ARCH-003#d-4 -->
### <a id="d-4"></a>D-4: API custom domains, and the execute-api endpoint off
- **Decision:** Each environment's HTTP API gets a custom domain name (`api.fiare.app`, `api.dev.fiare.app`) with a regional certificate (TLS 1.2), an API mapping of the `$default` stage and alias records, and `disableExecuteApiEndpoint`. CORS allows only the web address of the same environment. `ApiUrl` and `WebAppUrl` carry the new addresses (§3.1), so app code doesn't change to use them. HTTP APIs have no plain-HTTP listener.
- **Alternatives:** Keep `execute-api` answering (old internal-testing builds keep working, which [CP-003/Q-5](../../artifacts/custom-domain/CP-003.md#q-5) doesn't require, and a build or test could still use it unnoticed); put the API under the web distribution as `fiare.app/api` (no second name, but changes paths, caching and CORS, and [BRF-002/Q-3](../../artifacts/custom-domain/BRF-002.md#q-3) asks for an address on the domain).
- **Consequences:** Installed builds from before the move stop working. During the first deploy, the old web app calls the old address until the second upload of the same job (minutes, no users). Acceptance support code that looks for `execute-api` in request addresses must change in the Plan.

<!-- from: ARCH-003 §9 -->
- The forwarder's role may only read and delete `inbound/*` of its bucket, read the one parameter, send through the `fiare.app` identity, and write its logs. It logs no address, subject or content (CI and function logs: ARCH-001 §9).
- The receipt rule accepts one recipient; SES can write to the bucket only for this account and rule. Attachments are never opened.
- Forwarded mail is shown as coming from the contact address, so the display name carries the original sender; header values copied from a message are encoded and stripped of line breaks, so a sender can't add headers.
- CORS allows one origin per environment. No new OIDC role or permission for GitHub.
- The domain is registered with registrar privacy protection, transfer lock and auto-renew on. The account that holds it is the product's AWS account.
- [COMP-4](../../artifacts/custom-domain/ARCH-003.md#comp-4) and [COMP-9](../../artifacts/custom-domain/ARCH-003.md#comp-9) changes are reviewed by a human (CON/P-13).

<!-- from: ARCH-003 §10 -->
| Environment | Purpose | Deploys |
|---|---|---|
| dev | `dev.fiare.app`, `api.dev.fiare.app`; end-to-end tests run there; no mail resources | As ARCH-001 §10: `fitness-dev-edge`, then `fitness-dev` |
| prod | `fiare.app`, `www.fiare.app`, `api.fiare.app`, mail | As ARCH-001 §10: `fitness-prod-edge`, then `fitness-prod`, after the tech lead's approval |

No workflow logic changes (§3.1). The pull-request pipeline synthesises and diffs the edge stacks too. Rolling back is reverting the change and deploying; the domain, its zone and the SES identity's verification stay.

`infra/README.md` gets a "Domain" section, the runbook of [CP-003/US-5.AC-4](../../artifacts/custom-domain/CP-003.md#us-5-ac-4): the renewal date and yearly fee (written after registration), that the monthly and daily cost alerts and the anomaly alert are expected to fire when the fee is billed, the forwarding parameter, and how to re-run a failed forward.
