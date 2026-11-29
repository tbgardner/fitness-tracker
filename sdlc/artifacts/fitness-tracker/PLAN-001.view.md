# PLAN-001 v5 — Fitness tracker — workout logging, history, calendar and PRs

> Generated from `PLAN-001.yaml` — do not edit. Status: **draft**. Parent: DES-001 v6, TST-001 v3.

**49 tasks** — 45 agent, 4 human — in 13 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

## MS-1: Walking skeleton

A user can sign up, log in and see their profile on Android, iOS and web, against the dev backend, deployed by CI.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-39 | Write API and infrastructure acceptance tests for Walking skeleton | agent | S | ai | 4 | TASK-5 | 0 |
| TASK-40 | Write UI and end-to-end acceptance tests for Walking skeleton | agent | M | ai | 5 | TASK-1, TASK-4 | 0 |
| TASK-1 | Create the multiplatform repository skeleton and pull-request pipeline | agent | M | human | 2 | TASK-2 | 0 |
| TASK-2 | Create the GitHub repository and AWS account access | human | S | none | 1 | — | 0 |
| TASK-3 | Define the core AWS infrastructure in CDK | agent | M | human | 3 | TASK-1, TASK-2 | 1 |
| TASK-4 | Configure the Cognito user pool and the dev test harness | agent | M | human | 4 | TASK-3 | 4 |
| TASK-5 | Implement the shared domain model and API client | agent | M | ai | 3 | TASK-1 | 0 |
| TASK-6 | Implement the API service skeleton and getProfile | agent | M | ai | 5 | TASK-3, TASK-4, TASK-5 | 1 |
| TASK-7 | Build the sign-up and email verification screens | agent | M | human | 6 | TASK-4, TASK-38, TASK-40 | 5 |
| TASK-8 | Build login, logout, password reset and the profile screen | agent | M | human | 7 | TASK-6, TASK-7, TASK-38, TASK-40 | 3 |
| TASK-9 | Host the web app on S3 and CloudFront | agent | S | human | 5 | TASK-1, TASK-3, TASK-4 | 0 |
| TASK-10 | Set up continuous deployment for dev and prod | agent | S | human | 6 | TASK-3, TASK-9 | 0 |
| TASK-38 | Implement the shared Cognito client with SRP sign-in and secure token storage | agent | M | human | 5 | TASK-4, TASK-5, TASK-39 | 6 |

## MS-2: Logging workouts

Users log workouts with exercises from the catalogue or their own, and see previous performance while logging.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-41 | Write API and infrastructure acceptance tests for Logging workouts (part 1) | agent | M | ai | 4 | TASK-5 | 0 |
| TASK-42 | Write API and infrastructure acceptance tests for Logging workouts (part 2) | agent | M | ai | 4 | TASK-5 | 0 |
| TASK-43 | Write UI and end-to-end acceptance tests for Logging workouts (part 1) | agent | M | ai | 5 | TASK-1, TASK-4 | 0 |
| TASK-44 | Write UI and end-to-end acceptance tests for Logging workouts (part 2) | agent | S | ai | 5 | TASK-1, TASK-4 | 0 |
| TASK-11 | Implement the validation rules in the shared module | agent | M | human | 4 | TASK-5 | 8 |
| TASK-12 | Implement the calculations in the shared module | agent | S | ai | 4 | TASK-5 | 5 |
| TASK-13 | Implement the exercise endpoints and load the catalogue | agent | M | ai | 6 | TASK-6, TASK-11, TASK-42 | 7 |
| TASK-14 | Implement createWorkout and getWorkout with the performance index | agent | M | ai | 7 | TASK-11, TASK-13, TASK-41 | 10 |
| TASK-15 | Implement getPreviousPerformance | agent | S | ai | 8 | TASK-12, TASK-14, TASK-41, TASK-42 | 4 |
| TASK-16 | Build the exercise picker and custom-exercise screens | agent | M | ai | 8 | TASK-8, TASK-13, TASK-44 | 3 |
| TASK-17 | Build the log-workout screen | agent | M | ai | 9 | TASK-14, TASK-16, TASK-43 | 7 |
| TASK-18 | Show previous performance side by side while logging | agent | S | ai | 10 | TASK-15, TASK-17, TASK-44 | 2 |

## MS-3: History and PRs

Calendar, PR dashboard, editing and deleting workouts.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-45 | Write API and infrastructure acceptance tests for History and PRs | agent | M | ai | 4 | TASK-5 | 0 |
| TASK-46 | Write UI and end-to-end acceptance tests for History and PRs | agent | M | ai | 5 | TASK-1, TASK-4 | 0 |
| TASK-19 | Implement listWorkouts for the calendar | agent | S | human | 8 | TASK-14, TASK-45 | 1 |
| TASK-20 | Build the calendar screen | agent | M | ai | 9 | TASK-8, TASK-12, TASK-19, TASK-46 | 3 |
| TASK-21 | Implement listPersonalRecords | agent | S | ai | 8 | TASK-12, TASK-14, TASK-45 | 2 |
| TASK-22 | Build the PR dashboard screen | agent | S | ai | 9 | TASK-8, TASK-21, TASK-46 | 1 |
| TASK-23 | Implement updateWorkout and deleteWorkout | agent | M | ai | 8 | TASK-14, TASK-45 | 7 |
| TASK-24 | Build editing and deleting of past workouts | agent | M | ai | 10 | TASK-17, TASK-20, TASK-23, TASK-46 | 4 |

## MS-4: Account and privacy

Account deletion, privacy notice and data retention complete (GDPR).

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-47 | Write API and infrastructure acceptance tests for Account and privacy | agent | S | ai | 4 | TASK-5 | 0 |
| TASK-48 | Write UI and end-to-end acceptance tests for Account and privacy | agent | S | ai | 5 | TASK-1, TASK-4 | 0 |
| TASK-25 | Implement account deletion | agent | M | human | 6 | TASK-6 | 2 |
| TASK-26 | Build the delete-account screen | agent | S | human | 8 | TASK-8, TASK-25, TASK-48 | 2 |
| TASK-27 | Publish the privacy notice and record its acceptance | agent | S | ai | 7 | TASK-7, TASK-9 | 0 |
| TASK-28 | Verify data retention end to end | agent | S | ai | 7 | TASK-3, TASK-25, TASK-47 | 1 |

## MS-5: Hardening

Every NFR measured and met.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-49 | Write API and infrastructure acceptance tests for Hardening | agent | S | ai | 4 | TASK-5 | 0 |
| TASK-29 | Verify cross-user isolation for every operation | agent | M | human | 9 | TASK-13, TASK-15, TASK-19, TASK-21, TASK-23, TASK-25, TASK-49 | 2 |
| TASK-30 | Load test the API and project the monthly cost | agent | M | ai | 9 | TASK-23, TASK-21, TASK-19, TASK-15 | 0 |
| TASK-31 | Add alarms and the availability dashboard | agent | S | human | 6 | TASK-3, TASK-6 | 0 |
| TASK-32 | Run automated accessibility checks and fix findings | agent | M | ai | 11 | TASK-24, TASK-22, TASK-26 | 0 |
| TASK-33 | Review the apps with screen readers | human | S | none | 12 | TASK-32 | 0 |
| TASK-34 | Test on the supported devices, browsers and time zones | agent | S | ai | 11 | TASK-24, TASK-22, TASK-26 | 0 |

## MS-6: Store release

The apps are live on Google Play and the App Store; the web app is live.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-35 | Create the store accounts and signing credentials | human | S | none | 7 | TASK-10 | 0 |
| TASK-36 | Automate store releases with fastlane | agent | M | human | 8 | TASK-35 | 0 |
| TASK-37 | Submit the apps to the stores and launch | human | S | none | 13 | TASK-27, TASK-29, TASK-30, TASK-31, TASK-33, TASK-34, TASK-36 | 0 |

## Open questions

- **Q-2** (TASK-3, TASK-4): DES-001 v7 needed (answer to Q-TASK-3-6). DES-001 §9 has only the burst limit. Proposed wording for the §9 bullet: "Throttling on the HTTP API: 50 requests/second burst and 20 requests/second steady rate per stage." (The usage target, ~100,000 requests/month, is far below either limit.)
- **Q-3** (TASK-3, TASK-25): DES-001 v7 needed. DES-001 sets no Lambda timeout, so ApiFunction would get the 3-second default. Options: (1) keep 3 seconds and write it down; (2) 10 seconds, which leaves room for a SnapStart restore plus a DynamoDB transaction and is still below the HTTP API's 30-second integration limit. Proposal (2), as a new sentence in D-3's Decision: "The API function has a 10-second timeout." The account-deletion function (D-4, TASK-25) has no timeout either; it can be set in the same version or when TASK-25 is planned in detail.
- **Q-4** (TASK-3): DES-001 v7 needed. DES-001 sets no removal policy for the table, so CDK's default RETAIN applies in both stacks: deleting a stack leaves the table, with personal data, outside any stack. Options: (1) RETAIN in dev and prod; (2) RETAIN in prod, DESTROY in dev (dev holds only test data). Proposal (2), as a new bullet in DES-001 §5.2: "Removal policy: RETAIN in prod, so deleting the stack never deletes users' data; DESTROY in dev, which holds only test data."
- **Q-5** (TASK-9): DES-001 v7 needed (gap: CORS owner). DES-001 §9 says "CORS allows only the web app's origin" but not which origin per environment, nor how preflight requests avoid the JWT authorizer. TASK-9 owns the CORS setup (it creates the CloudFront origin and now depends on TASK-4, which adds the HTTP API to the stacks). Proposed wording for the §9 bullet: "HTTPS only (API Gateway, CloudFront). CORS on the HTTP API allows only the web app's origin in the same environment (the CloudFront address of that stack's distribution), the methods used by DES-001.openapi.yaml and the headers Authorization and Content-Type. API Gateway answers preflight (OPTIONS) requests from its CORS configuration, so they never reach the JWT authorizer; there is no OPTIONS route."
- **Q-6** (TASK-3, TASK-10): DES-001 v7 needed (answer to Q-TASK-3-4). D-9 says "dev and prod are separate stacks" and §8 NFR-4 says only "AWS Budgets alert at $8 (80%)". Proposed wording: in D-9's Decision, "All AWS resources defined in CDK; dev and prod are separate stacks, plus one small account-level stack for the budget."; in the §8 NFR-4 row, "AWS Budgets: one budget for the account, in the account-level stack, alerting on ACTUAL cost at $8 (80% of $10) to an SNS topic; the tech lead subscribes their email by hand, so no email address is in the repository or the CI logs (§9)". The plan has the dev deployment job deploy the account-level stack (TASK-10); say so in §10 if you want it in the Design.
- **Q-7** (TASK-4, TASK-6, TASK-9, TASK-10): Plan order after Q-TASK-3-5. Deployment runs only from main through CI (DES-001 §9, D-12), and with "Dev stack deploys from CI" moved to TASK-10, no deployment exists before TASK-10. But TASK-4 ("Pool deployed to dev"), TASK-6 ("Deployed to dev and callable with a real Cognito token") and TASK-9 ("Web app reachable at the dev CloudFront address") come before TASK-10 (TASK-10 depends on TASK-9). Options: (1) TASK-10 depends on TASK-1, TASK-2 and TASK-3 only and deploys the infrastructure and backend; TASK-4, TASK-6 and TASK-9 depend on TASK-10; TASK-9 keeps the web app upload; (2) keep the order and change those three DoD items to "synthesises in the dev and prod stacks", with the deployed checks moved to TASK-10's DoD. Proposal (1). Not applied in this draft.
- **Q-8** (TASK-3, TASK-4, TASK-6, TASK-9): The new per-task may_change field (Q-TASK-3-1) is not read by the tools yet: build_context.py and check_change.py take a task's paths only from its components in sdlc/scope.yaml, so check_change.py would reject a change to infra/lib/fitness-stack.ts or infra/bin/fitness.ts by TASK-3, TASK-4, TASK-6 or TASK-9 (both paths belong to COMP-11). Options: (1) a framework change (outside this plan) so both tools add a task's may_change paths to its allowed paths; (2) add COMP-11 to those tasks' components instead, which also allows every other COMP-11 path (.github/**, infra/bin/**, infra/lib/*, ...). Proposal (1). Also note: TASK-3 needs infra/bin/fitness.ts as well, to add the account-level budget stack to the CDK app (Q-TASK-3-4), and TASK-9 needs infra/lib/fitness-stack.ts to add its bucket and distribution to the stacks.
