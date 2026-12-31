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

<!-- from: ARCH-004#d-9 -->
### <a id="d-9"></a>D-9: Secrets, names and the checks that keep them out of the repository
- **Decision:** Two secrets are made by hand in AWS Secrets Manager (eu-central-1), named exactly: `fiare/identity/google` (JSON `clientId`, `clientSecret`) and `fiare/identity/apple` (JSON `servicesId`, `teamId`, `keyId`, `privateKey`). The CDK refers to them by name only. A new pipeline check (`.github/scripts/check-secrets.sh`, in the pull-request pipeline, with a fixture test, [ARCH-002/D-10](../../archive/visual-refresh/ARCH-002.md#d-10)'s style) fails when a tracked file contains a PEM private-key header, a Google client secret (`GOCSPX-…`), an Apple key id next to a private key, or a JWT. Logs follow [CON/P-6](../../constitution.md): the trigger and the functions of this change log no token, code, secret or email.
- **Alternatives:** GitHub environment secrets passed to the deploy (secrets in CI variables and in the synthesized template); SSM SecureString (CloudFormation can't resolve it into a Cognito provider); the keys in the pool by hand (not reproducible, and a CDK deploy would remove them).
- **Consequences:** $0.80 a month for the two secrets ($0.40 each). The deploy role's CloudFormation execution role must be allowed to read both; the bootstrap's default role already is. A key that leaks is replaced in the secret and redeployed (the renewal note is in the runbook).

<!-- from: ARCH-004 §10 -->
| Environment | Purpose | Deploys |
|---|---|---|
| dev (`fitness-dev`) | Automated tests and the manual checks with real accounts | Pool, sign-in address `auth.dev.fiare.app` (certificate in `fitness-dev-edge`), real and test providers, the stand-in, secrets read at deploy; apps built with `testProviders` for tests |
| prod (`fitness-prod`) | Users | Pool, sign-in address `auth.fiare.app` (certificate in `fitness-prod-edge`), the real providers only; no stand-in, no test provider |

Deployment follows [ARCH-001/D-12](../../archive/fitness-tracker/ARCH-001.md#d-12): merges deploy dev; prod needs the tech lead's approval of the run.

### 10.1 Setup by a human before the first agent task
Everything below exists before any code does; the names are fixed here and used by the CDK, the apps and the tests. The runbook of the Plan's setup task lists these steps and read-only commands that fail while an output is missing.

| Step | Where | Exact name or value | Output the code reads |
|---|---|---|---|
| 1 | Apple Developer (Certificates, Identifiers & Profiles) | A **Services ID** with identifier `app.fiare.signin` and description "Fiare sign in" (dev and prod share it, [D-6](../../artifacts/social-sign-in/ARCH-004.md#d-6)); the description of the App ID `io.github.tbgardner.fitness` is `Fiare`: users see it as the app's name when they sign in with Apple (checked on 2026-12-25), and the icon comes from the published App Store app; with "Sign in with Apple" on, primary App ID `io.github.tbgardner.fitness`, domains `auth.dev.fiare.app` and `auth.fiare.app`, return URLs `https://auth.dev.fiare.app/oauth2/idpresponse` and `https://auth.fiare.app/oauth2/idpresponse`, and no `amazoncognito.com` address | Services ID `app.fiare.signin` |
| 2 | Apple Developer (Keys) | A key named `Fiare Cognito` with "Sign in with Apple" on and the App ID above; its `.p8` file, Key ID and the Team ID | secret `fiare/identity/apple` (step 5) |
| 3 | Apple Developer (Services, Sign in with Apple for Email Communication) | `fiare.app` registered, with `no-reply@fiare.app` as an email source, status verified (the records `fiare.app` already has from ARCH-003 [D-7](../../artifacts/social-sign-in/ARCH-004.md#d-7) are what Apple checks; if it asks for more, add them in Route 53) | none; nothing in code depends on it |
| 4 | Google Cloud | A project named `Fiare`; an OAuth consent screen: external, app name `Fiare`, user support email = the Google account that manages the project (Google accepts only that account or a Google Group it manages), developer contact `contact@fiare.app`, home page `https://fiare.app/about` ([CP-007/US-6.AC-3](../../artifacts/public-home-page/CP-007.md#us-6-ac-3)), privacy policy `https://fiare.app/privacy`, authorised domain `fiare.app` and no other, scopes `openid` and `email`, **published to production**; an OAuth client of type Web application named `fiare-cognito` with authorised redirect URIs `https://auth.dev.fiare.app/oauth2/idpresponse` and `https://auth.fiare.app/oauth2/idpresponse`, and no `amazoncognito.com` address (it would block the brand verification of §10.2) | secret `fiare/identity/google` (step 5) |
| 5 | AWS Secrets Manager, eu-central-1, the product's account | `fiare/identity/google` = `{"clientId":"…","clientSecret":"…"}` and `fiare/identity/apple` = `{"servicesId":"app.fiare.signin","teamId":"…","keyId":"…","privateKey":"<the .p8 text>"}` | the two secret names of [D-9](../../artifacts/social-sign-in/ARCH-004.md#d-9) |
| 6 | AWS | Nothing to create: the code makes the certificates, the domains and their DNS records. The sign-in addresses are not in use by another pool (`aws cognito-idp describe-user-pool-domain --domain auth.fiare.app` and `--domain auth.dev.fiare.app` answer an empty description) | the two addresses of [D-2](../../artifacts/social-sign-in/ARCH-004.md#d-2) |
| 7 | GitHub (repository) | Nothing new: no new secret or variable. The deploy workflows read the stack outputs `AuthDomain` and `TestProviderUrl` as they read `ApiUrl` | none |

The renewal note: the Apple key and the Google client don't expire; a leaked key is revoked in its console, the secret is replaced and the stacks are redeployed.

### 10.2 Checks that need a person, prod or real accounts
Not automated, all after the last agent task, with the demo on dev first (hands-off: `when: final`):
- Real Apple and Google sign-in on Android, iOS and the web (dev), including a new account, a returning one, cancel and failure ([CP-004/US-1.AC-1](../../artifacts/social-sign-in/CP-004.md#us-1-ac-1), [CP-004/US-1.AC-2](../../artifacts/social-sign-in/CP-004.md#us-1-ac-2), [CP-004/US-2.AC-1](../../artifacts/social-sign-in/CP-004.md#us-2-ac-1), [CP-004/US-2.AC-2](../../artifacts/social-sign-in/CP-004.md#us-2-ac-2), [CP-004/US-4.AC-3](../../artifacts/social-sign-in/CP-004.md#us-4-ac-3)); hiding the email with Apple ([CP-004/US-7.AC-1](../../artifacts/social-sign-in/CP-004.md#us-7-ac-1)); a join with a real Google and Apple account ([CP-004/US-3](../../artifacts/social-sign-in/CP-004.md#us-3)).
- The timed run of [CP-004/NFR-6](../../artifacts/social-sign-in/CP-004.md#nfr-6) and [BRF-004/M-2](../../artifacts/social-sign-in/BRF-004.md#m-2), once per provider.
- Deleting an Apple account, then looking in the Apple account's settings for Fiare ([CP-004/US-6.AC-3](../../artifacts/social-sign-in/CP-004.md#us-6-ac-3), [D-6](../../artifacts/social-sign-in/ARCH-004.md#d-6)), including that the token item is gone; Google deletion and sign-in again ([CP-004/US-6.AC-4](../../artifacts/social-sign-in/CP-004.md#us-6-ac-4)).
- The buttons against Apple's and Google's design rules, a screen-reader pass on the notice step, and the count of accounts with an accepted version in the prod pool ([BRF-004/M-6](../../artifacts/social-sign-in/BRF-004.md#m-6)), after the prod deployment the PM starts with `sdlc/run.yaml → prod_deploy`.
- Google's brand verification, after the prod deployment, when the published privacy notice names Google ([D-10](../../artifacts/social-sign-in/ARCH-004.md#d-10)): prove ownership of `fiare.app` in Google Search Console with the Google account that manages the project (a CNAME record added by hand in Route 53; the TXT record at `fiare.app` belongs to the CDK and stays as it is), then "Verify branding" on the Branding page. Sign-in works without it; only the name on Google's page waits for it (§13).

<!-- from: ARCH-004 §11 -->
### 11.1 Running cost
Prices as known when drafting, not read from AWS today ([Q-8](../../artifacts/social-sign-in/ARCH-004.md#q-8)); without VAT, as [ARCH-003 §11](../../artifacts/custom-domain/ARCH-003.md) does.

| Service | Assumption | Estimate / month |
|---|---|---|
| Cognito, Lite plan, Apple and Google users | At most 100 users, far below the 10,000 free | $0 |
| Secrets Manager | `fiare/identity/google`, `fiare/identity/apple`, and `fiare/dev/test-provider` (dev), $0.40 each | $1.20 |
| Lambda (trigger, API function, stand-in), function URL | A few thousand invocations, within the free allowance | ≈ $0 |
| DynamoDB (gate reads, counter), CloudWatch logs and one alarm | Gate: one GetItem per request; one alarm | ≈ $0.12 |
| Cognito custom domains, their two ACM certificates and alias records | Public certificates and alias queries to CloudFront are free; Cognito bills users, not domains | $0 |
| **Added** | | **≈ $1.30** |
| **Product total** | ARCH-003 §11 ≈ $5.40–6.35 plus this | **≈ $6.70–7.65**, within $10 ([CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4)); the CP-004 cost NFR adds nothing else |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), OpenID Connect users of the stand-in | Integration, UI and end-to-end runs that sign in through `TestApple` or `TestGoogle` (not the unit and contract levels) | Monthly active user of a general OpenID Connect provider (a user counts once a month from its first sign-up, sign-in or attribute change, and a linked password user counts too): 50 free per AWS account and month, then $0.015 each; a deleted and re-created user counts again | **Users a month = 10 fixed ids + 6 ids of the cases that need a new or re-created user + 6 per `dev-destructive` run × 4 planned runs = 10 + 6 + 24 = 40** (cap 45; a reserve fifth run starts only when at least 6 units are left), all inside the 50 free, so $0. A deploy (10 a day) runs only the 10 fixed ids and adds none; one `dev-destructive` run adds 6 | The stand-in refuses the sign-in that would take the month's count of billed users past 45 (a first sign-in of an id counts one, each deletion of a test user one more); the alarm of [COMP-10](../../artifacts/social-sign-in/ARCH-004.md#comp-10) fires ([D-8](../../artifacts/social-sign-in/ARCH-004.md#d-8)); fixed accounts never deleted, notice-step cases reset instead of delete; the new-user cases run only in `dev-destructive`, at most 4 planned times a month (a reserve fifth only with at least 6 units left); the access code; the tests never use real accounts |
| Cognito (dev), password and real-provider users | The existing runs, as before | Monthly active user, 10,000 free | $0 | Fixed accounts and the sign-up cap of FLC-046, FLC-047 |
| Secrets Manager | Deploys of dev and prod | $0.40 per secret per month | $1.20 per month (in §11.1) | Three named secrets; none created by a run |
| Apple, Google | Nothing automated: real accounts only in the manual checks | Free (the Apple developer membership is paid already) | $0 | By hand, never from a test or a pipeline job |
| Cognito (prod) | Manual acceptance | Monthly active user, 10,000 free | $0 (≤ 10 users) | By hand, never automated |

<!-- from: ARCH-005 §8 -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-005/NFR-1](../../artifacts/logging-and-calendar/CP-005.md#nfr-1) | The next set appears by itself; the calendar comes back at once | Timed by hand on a phone, before the first task and at acceptance |
| [CP-005/NFR-2](../../artifacts/logging-and-calendar/CP-005.md#nfr-2) | The calendar is shown before the request starts ([D-6](../../artifacts/logging-and-calendar/ARCH-005.md#d-6)) | A ui test whose API never answers |
| [CP-005/NFR-3](../../artifacts/logging-and-calendar/CP-005.md#nfr-3) | No migration; missing attributes have a fixed meaning (§5.2) | An integration test that writes items in the old form, taken from today's code, and reads them through the API |
| [CP-005/NFR-4](../../artifacts/logging-and-calendar/CP-005.md#nfr-4) | Drafts only in app-private storage, cleared by "Log out" and account deletion ([D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5)) | ui tests that count requests before "Save workout" and read the store after both; a test with two users on one store |
| [CP-005/NFR-5](../../artifacts/logging-and-calendar/CP-005.md#nfr-5) | Words or a shape next to every colour (§3.2); controls of at least 48 dp as in UXD-005 §7 | The accessibility scan in every ui run; a screen-reader pass before release. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-005/NFR-7` |
| [CP-005/NFR-6](../../artifacts/logging-and-calendar/CP-005.md#nfr-6) | No new AWS resource; the tests use the fixed accounts that exist (§11.2) | §11; the monthly cost review |

<!-- from: ARCH-005 §9 -->
- **Who can see what.** createWorkout with an id touches only keys under the caller's user id ([D-1](../../artifacts/logging-and-calendar/ARCH-005.md#d-1)). The isolation tests get one more case: user B creates a workout with the id of user A's, and A's is unchanged.
- **On the device.** A draft holds training data, a user id and no email or token. It is app-private on phones and left out of backups; the limit on the web is in [D-5](../../artifacts/logging-and-calendar/ARCH-005.md#d-5).
- **Logs.** Neither the apps nor the backend log a draft's content (CON/P-6).
- **Input.** The backend checks everything again: weights by the catalogue's kind, drop marks, the id's form.

<!-- from: ARCH-005 §10 -->
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and end-to-end tests | The API function first, then the web app, in the existing deploy run |
| prod | Users | The same run after the tech lead's approval, started by the PM |

The backend works with the apps of before and after, except as §13 says. No setup by a human, no secret, no console step. Coding starts after BRF-004's agent tasks, on a main branch that has ARCH-004's contract in `contracts/`.

<!-- from: ARCH-005 §11 -->
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| Lambda, API Gateway | One getWorkout per workout of a selected day also on phones: about 100 users × 60 selections | ≈ $0.01 |
| DynamoDB | The same reads, and one more read for a repeated save | ≈ $0.01 |
| **Added** | | **≈ $0.02**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Integration and end-to-end runs, with the fixed accounts that exist | Monthly active user, 10,000 free on Lite | $0 | No case needs a new sign-up. The case that deletes an account proves the device's part with a faked API at ui level |
| Lambda, API Gateway, DynamoDB (dev) | The same runs | Requests, mostly inside the free allowance | < $0.01 | None needed |

<!-- from: ARCH-007#d-1 -->
### <a id="d-1"></a>D-1: The app in a folder of the same address
- **Decision:** One bucket and one CloudFront distribution as today. The web app's build goes to the folder `app/`; the pages of `web/` stay at the top. All of it is still one upload (`BucketDeployment`), assembled by the CDK, so a deployment replaces the site as a whole and removes the app's old files from the top. The distribution's default file becomes `about.html`. The CloudFront function gets two rules: `/app` answers 301 to `/app/`, and `/app/` serves `app/index.html`.
- **Alternatives:** Serving the app at `/app` without the redirect: the page's files and Compose's resources are addressed relative to the page's path (`getResourceUrl` in Compose 1.10.3 joins them with the path as it is), so they would be looked for at the top. Another host, `app.fiare.app`: the home page could not see the login, and it needs a certificate, a DNS name and another allowed origin. A second distribution: more to run for nothing gained.
- **Consequences:** The address bar shows `fiare.app/app/`, which [CP-007/US-3.AC-4](../../artifacts/public-home-page/CP-007.md#us-3-ac-4) allows. The build itself doesn't know its folder, so local runs and ui tests stay as they are. An address inside the app other than `/app/` is still not found.

<!-- from: ARCH-007#d-7 -->
### <a id="d-7"></a>D-7: The app's address as a setting of its own, before the move
- **Decision:** The first task adds the app's address (§3.1) with the value of today, the root, and changes every browser test that opens the app to use it. A later task gives it the value `/app/` together with the move. Tests of the privacy notice and of `/about` keep `WebAppUrl`. The local stand-in serves the same addresses as CloudFront: the home page at the top and the app in `/app/`.
- **Alternatives:** Changing the meaning of `WebAppUrl`: it also builds the privacy link and the API's allowed origin, which must not get a path.
- **Consequences:** BRF-006's tests keep working on the shared dev before and after the move, as long as they use the setting.

<!-- from: ARCH-007#d-8 -->
### <a id="d-8"></a>D-8: Security headers for everything at the web address
- **Decision:** CloudFront sends one set of headers with every file: a content security policy, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and `Strict-Transport-Security`. The policy allows scripts only from the own address, WebAssembly, and the two inline scripts of the home page and the start page by their hashes, which the CDK computes from the files. Connections go only to the own address, the API, Cognito in eu-central-1 and the sign-in address; pictures and fonts only from the own address or from memory; no frames, no plugins, no forms to other places. Inline styles stay allowed, because the pages and Compose use them.
- **Alternatives:** No policy, as today: acceptable for a login that ends with the tab, less so for one of 30 days. A policy per path: two behaviours to keep in step.
- **Consequences:** A script smuggled in can't run or send anything out. A policy that is too strict would stop the app, so it goes to dev in a task of its own and the browser tests run against it there before prod.

<!-- from: ARCH-007 §7 "[CP-007/BR-1](CP-007.md#br-1)" -->
| Rule | Implemented in | Enforced at |
|---|---|---|
| [CP-007/BR-1](../../artifacts/public-home-page/CP-007.md#br-1) | [COMP-8](../../artifacts/public-home-page/ARCH-007.md#comp-8) | The home page's script ([D-2](../../artifacts/public-home-page/ARCH-007.md#d-2)) |

<!-- from: ARCH-007 §8 -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-007/NFR-1](../../artifacts/public-home-page/CP-007.md#nfr-1) | One HTML file, one font and three WebP pictures ([D-2](../../artifacts/public-home-page/ARCH-007.md#d-2)) | Browser test that adds up the downloads and looks for files under `/app/` |
| [CP-007/NFR-2](../../artifacts/public-home-page/CP-007.md#nfr-2) | Colours and type of the theme file; headings, text alternatives, visible focus | Accessibility scan of the page in the browser tests; the theme check; a screen-reader pass before release |
| [CP-007/NFR-3](../../artifacts/public-home-page/CP-007.md#nfr-3) | No cookie, no other host; the policy of [D-8](../../artifacts/public-home-page/ARCH-007.md#d-8) forbids one | Browser test that records cookies and requests |
| [CP-007/NFR-4](../../artifacts/public-home-page/CP-007.md#nfr-4) | The token is sent only to Cognito, in the body of an HTTPS request; log-out revokes it; no log line holds it (as ARCH-001) | Browser tests of the page addresses and of a log-out followed by a refresh with the old token; log review; two review agents |
| [CP-007/NFR-5](../../artifacts/public-home-page/CP-007.md#nfr-5) | Only features that all four browsers have had for years (`localStorage`, storage event, WebP); the redirect of [D-1](../../artifacts/public-home-page/ARCH-007.md#d-1) | The browser matrix in Chromium, Firefox, WebKit and Edge; Safari and the previous versions by hand at release |
| [CP-007/NFR-6](../../artifacts/public-home-page/CP-007.md#nfr-6) | No new service (§11.1); tests use the fixed accounts (§11.2) | §11; the monthly cost review |
| [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7) (accessibility) and [CP-001/NFR-8](../../archive/fitness-tracker/CP-001.md#nfr-8) (no secrets in logs), which CP-007 cites and `check_architecture.py` reads as `CP-007/NFR-7` and `CP-007/NFR-8` | As [CP-007/NFR-2](../../artifacts/public-home-page/CP-007.md#nfr-2) and [CP-007/NFR-4](../../artifacts/public-home-page/CP-007.md#nfr-4) | As there |

<!-- from: ARCH-007 §10 -->
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and browser tests, shared with BRF-006 | The existing run: the stack first, then the web build |
| prod | Users | The same run after the tech lead's approval, started by the PM |

Order of the work: (1) the app's address as a setting ([D-7](../../artifacts/public-home-page/ARCH-007.md#d-7)); (2) the remembered login, the tabs and the notice step, which work at the root too; (3) the security headers; (4) the home page's content and the privacy notice; (5) the move with the return address, last.

**During the move** the stack is updated some minutes before the web files are uploaded. In between, `/app/` is not found and the root shows the earlier `/about` page. This happens once on dev and once on prod. No setup by a human, no secret, no console step at Google or Apple. After prod, the PM looks at Google's branding page once ([CP-007/US-6.AC-3](../../artifacts/public-home-page/CP-007.md#us-6-ac-3)).

BRF-006 also needs a new privacy notice version: whichever Brief reaches production second adds its text to the first one's, with a new date.

<!-- from: ARCH-007 §11 -->
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| CloudFront, S3 | 1,000 visits to the home page × 1 MB, inside the free 1 TB; the function runs on every request already; response headers are free | $0 |
| Cognito | A remembered login refreshes tokens; billed per active user, not per refresh | $0 |
| **Added** | | **$0**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11 and ARCH-005 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev) | Browser tests of the remembered login and of the provider sign-in | Monthly active user, 10,000 free on Lite | $0 | The fixed accounts and the stand-in's fixed Apple and Google accounts; no new sign-up. Day 30 and the deleted account are proven with a set clock and a faked Cognito |
| CloudFront (dev) | The same runs | Requests and data, inside the free allowance | $0 | None needed |

<!-- from: ARCH-006#d-8 -->
### <a id="d-8"></a>D-8: From this build on, the apps skip properties they don't know
- **Decision:** The API client reads answers with "ignore unknown properties". The shared `ApiJson` and the contract tests stay strict. The backend's request readers keep their current tolerance of unknown properties (DES-001).
- **Alternatives:** Keep refusing (every new optional property breaks the installed apps, which after the store launch can't all be updated at once); an API version per app version (two contracts to keep for one reader).
- **Consequences:** Builds from before this change can't open a workout with set times (§13). Later additions don't have this problem.

<!-- from: ARCH-006 §8 "[CP-006/NFR-3](CP-006.md#nfr-3)" -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-3](../../artifacts/rest-timer/CP-006.md#nfr-3) | Words next to every colour, names for the icon buttons (§3.2), 2 flashes a second, sizes of UXD-006-theme.yaml. This also keeps [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7), which `check_architecture.py` reads as `CP-006/NFR-7` | The accessibility scan in every ui run; a ui test that counts the flash's changes on a set clock; a screen-reader pass before release |

<!-- from: ARCH-006 §8 "[CP-006/NFR-6](CP-006.md#nfr-6)" -->
| Requirement | How it is met | Verification |
|---|---|---|
| [CP-006/NFR-6](../../artifacts/rest-timer/CP-006.md#nfr-6) | No new AWS resource, no message from a server (§11). This also keeps [CP-001/NFR-4](../../archive/fitness-tracker/CP-001.md#nfr-4) | §11 and the monthly cost review; a ui test that counts requests from the start of a rest to its alert: 0 for the alert |

<!-- from: ARCH-006 §9 -->
- **Who can see what:** the three operations take the user from the token only; an exercise id that is neither in the catalogue nor the caller's own answers 404, so nobody learns another user's ids.
- **On the device:** the timer store holds rest settings, an exercise's name and moments; no email and no token. "Log out" and account deletion clear it, cancel the alert and remove a shown one; what is left is the flag that Android was asked.
- **On the lock screen:** the alert shows the exercise's name, as [CP-006/US-5.AC-1](../../artifacts/rest-timer/CP-006.md#us-5-ac-1) asks. The phone's own setting for sensitive notifications can hide it.
- **Android's receiver** is not open to other apps. The tap's intent carries no data, only "open the workout"; it goes past the provider sign-in's callback check, which accepts its own address only.
- **Logs:** neither side logs set times or rest settings (CON/P-6).

<!-- from: ARCH-006 §10 -->
| Environment | Purpose | Deploys |
|---|---|---|
| dev | Integration and end-to-end tests, shared with BRF-007 | The API function first, then the web app, in the existing deploy run |
| prod | Users | The same run after the tech lead's approval, started by the PM |

Order of the work: (1) the contract copies, the catalogue, the backend's operations and `finishedAt`; (2) the shared rules and the timer store; (3) the keeper and the screens, with an alert that does nothing; (4) the alerts of Android and iOS; (5) the privacy notice. No secret and no console step. New builds for Android and iOS are needed for the phones.

**Together with BRF-007:**
- Both change the privacy notice and its version: whichever reaches production second keeps the other's text and takes a later date.
- Both change `App.kt`; this Brief adds the rest keeper next to the workout keeper only.
- New browser tests open the web app at the address in `DevStack`: once PLAN-007/TASK-1 is there, at `DevStack.APP_URL`. Whichever Brief lands second changes its own tests (PLAN-007/Q-1).

<!-- from: ARCH-006 §11 -->
### 11.1 Running cost
| Service | Assumption | Estimate / month |
|---|---|---|
| Lambda, API Gateway | 100 users × 13 workouts × 3 reads of the settings, and 5 changes per user: about 4,400 requests | < $0.01 |
| DynamoDB | The same, one read each; a transaction per change; about 40 bytes more per set | < $0.01 |
| Notifications | Made by the phone itself | $0 |
| **Added** | | **< $0.02**; the product stays at the ≈ $6.70–7.65 of ARCH-004 §11 and ARCH-005 §11, within $10 |

### 11.2 Paid services in development and tests
| Service | Used by | Billed unit, free allowance | Estimate per run / month | Guard |
|---|---|---|---|---|
| Cognito (dev), password users | Integration and end-to-end runs, with the fixed accounts that exist | Monthly active user, 10,000 free on Lite | $0 | No case needs a new sign-up. The deletion of rest items is proven against the local database and in the existing weekly deletion run |
| Lambda, API Gateway, DynamoDB (dev) | The same runs | Requests, mostly inside the free allowance | < $0.01 | None needed |
