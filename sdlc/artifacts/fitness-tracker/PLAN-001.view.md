# PLAN-001 v5 — Fitness tracker — workout logging, history, calendar and PRs

> Generated from `PLAN-001.yaml` — do not edit. Status: **draft**. Parent: DES-001 v7, TST-001 v4.

**55 tasks** — 51 agent, 4 human — in 17 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

## MS-1: Walking skeleton

A user can sign up, log in and see their profile on Android, iOS and web, against the dev backend, deployed by CI.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-39 | Write Cognito client acceptance tests for sign-up and verification | agent | M | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-40 | Write UI and end-to-end acceptance tests for Walking skeleton | agent | M | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-53 | Write Cognito client acceptance tests for login and password reset | agent | S | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-54 | Write UI and end-to-end acceptance tests for "Verify your email" and new codes | agent | M | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-1 | Create the multiplatform repository skeleton and pull-request pipeline | agent | M | human | 2 | TASK-2 | 0 |
| TASK-2 | Create the GitHub repository and AWS account access | human | S | none | 1 | — | 0 |
| TASK-3 | Define the core AWS infrastructure in CDK | agent | M | human | 3 | TASK-1, TASK-2 | 1 |
| TASK-4 | Configure the Cognito user pool and the dev code catcher | agent | M | human | 5 | TASK-3, TASK-10 | 4 |
| TASK-5 | Implement the shared domain model and API client | agent | M | ai | 3 | TASK-1 | 0 |
| TASK-6 | Implement the API service skeleton and getProfile | agent | M | ai | 9 | TASK-3, TASK-4, TASK-5, TASK-10, TASK-38 | 1 |
| TASK-7 | Build the sign-up and email verification screens | agent | M | human | 9 | TASK-4, TASK-38, TASK-40, TASK-54 | 8 |
| TASK-8 | Build login, logout, password reset and the profile screen | agent | M | human | 10 | TASK-6, TASK-7, TASK-38, TASK-40 | 6 |
| TASK-9 | Host the web app on S3 and CloudFront | agent | S | human | 6 | TASK-1, TASK-3, TASK-4, TASK-10 | 0 |
| TASK-10 | Set up continuous deployment for dev and prod | agent | S | human | 4 | TASK-1, TASK-2, TASK-3 | 0 |
| TASK-50 | Define the Cognito client interface, message resources and app root the acceptance tests compile against | agent | M | human | 4 | TASK-5 | 0 |
| TASK-51 | Create the acceptance-test harness and the post-deployment test job | agent | M | human | 6 | TASK-1, TASK-4, TASK-10 | 0 |
| TASK-38 | Implement the shared Cognito client with SRP sign-in and secure token storage | agent | M | human | 8 | TASK-4, TASK-5, TASK-39, TASK-50, TASK-53 | 15 |
| TASK-55 | Build the "Verify your email" form | agent | M | human | 11 | TASK-7, TASK-8, TASK-38, TASK-54 | 6 |

## MS-2: Logging workouts

Users log workouts with exercises from the catalogue or their own, and see previous performance while logging.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-41 | Write API and infrastructure acceptance tests for Logging workouts (part 1) | agent | M | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-42 | Write API and infrastructure acceptance tests for Logging workouts (part 2) | agent | M | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-43 | Write UI and end-to-end acceptance tests for Logging workouts (part 1) | agent | M | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-44 | Write UI and end-to-end acceptance tests for Logging workouts (part 2) | agent | S | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-11 | Implement the validation rules in the shared module | agent | M | human | 4 | TASK-5 | 8 |
| TASK-52 | Trim exercise names of Unicode whitespace in the shared module | agent | S | ai | 5 | TASK-11 | 2 |
| TASK-12 | Implement the calculations in the shared module | agent | S | ai | 4 | TASK-5 | 5 |
| TASK-13 | Implement the exercise endpoints and load the catalogue | agent | M | ai | 10 | TASK-6, TASK-11, TASK-42, TASK-52 | 11 |
| TASK-14 | Implement createWorkout and getWorkout with the performance index | agent | M | ai | 11 | TASK-11, TASK-13, TASK-41 | 10 |
| TASK-15 | Implement getPreviousPerformance | agent | S | ai | 12 | TASK-12, TASK-14, TASK-41, TASK-42 | 4 |
| TASK-16 | Build the exercise picker and custom-exercise screens | agent | M | ai | 11 | TASK-8, TASK-13, TASK-44 | 3 |
| TASK-17 | Build the log-workout screen | agent | M | ai | 12 | TASK-14, TASK-16, TASK-43 | 7 |
| TASK-18 | Show previous performance side by side while logging | agent | S | ai | 13 | TASK-15, TASK-17, TASK-44 | 2 |

## MS-3: History and PRs

Calendar, PR dashboard, editing and deleting workouts.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-45 | Write API and infrastructure acceptance tests for History and PRs | agent | M | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-46 | Write UI and end-to-end acceptance tests for History and PRs | agent | M | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-19 | Implement listWorkouts for the calendar | agent | S | human | 12 | TASK-14, TASK-45 | 1 |
| TASK-20 | Build the calendar screen | agent | M | ai | 13 | TASK-8, TASK-12, TASK-19, TASK-46 | 3 |
| TASK-21 | Implement listPersonalRecords | agent | S | ai | 12 | TASK-12, TASK-14, TASK-45 | 2 |
| TASK-22 | Build the PR dashboard screen | agent | S | ai | 13 | TASK-8, TASK-21, TASK-46 | 1 |
| TASK-23 | Implement updateWorkout and deleteWorkout | agent | M | ai | 12 | TASK-14, TASK-45 | 7 |
| TASK-24 | Build editing and deleting of past workouts | agent | M | ai | 14 | TASK-17, TASK-20, TASK-23, TASK-46 | 4 |

## MS-4: Account and privacy

Account deletion, privacy notice and data retention complete (GDPR).

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-47 | Write infrastructure acceptance tests for Account and privacy | agent | S | ai | 7 | TASK-51 | 0 |
| TASK-48 | Write UI and end-to-end acceptance tests for Account and privacy | agent | S | ai | 7 | TASK-1, TASK-4, TASK-50, TASK-51 | 0 |
| TASK-25 | Implement account deletion | agent | M | human | 10 | TASK-6 | 2 |
| TASK-26 | Build the delete-account screen | agent | S | human | 11 | TASK-8, TASK-25, TASK-48 | 2 |
| TASK-27 | Publish the privacy notice and record its acceptance | agent | S | ai | 10 | TASK-7, TASK-9 | 0 |
| TASK-28 | Verify data retention end to end | agent | S | ai | 11 | TASK-3, TASK-25, TASK-47 | 1 |

## MS-5: Hardening

Every NFR measured and met.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-49 | Write API and infrastructure acceptance tests for Hardening | agent | S | ai | 7 | TASK-4, TASK-50, TASK-51 | 0 |
| TASK-29 | Verify cross-user isolation for every operation | agent | M | human | 13 | TASK-13, TASK-15, TASK-19, TASK-21, TASK-23, TASK-25, TASK-49 | 2 |
| TASK-30 | Load test the API and project the monthly cost | agent | M | ai | 13 | TASK-23, TASK-21, TASK-19, TASK-15 | 0 |
| TASK-31 | Add alarms and the availability dashboard | agent | S | human | 10 | TASK-3, TASK-6 | 0 |
| TASK-32 | Run automated accessibility checks and fix findings | agent | M | ai | 15 | TASK-24, TASK-22, TASK-26 | 0 |
| TASK-33 | Review the apps with screen readers | human | S | none | 16 | TASK-32 | 0 |
| TASK-34 | Test on the supported devices, browsers and time zones | agent | S | ai | 15 | TASK-24, TASK-22, TASK-26 | 0 |

## MS-6: Store release

The apps are live on Google Play and the App Store; the web app is live.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-35 | Create the store accounts and signing credentials | human | S | none | 5 | TASK-10 | 0 |
| TASK-36 | Automate store releases with fastlane | agent | M | human | 6 | TASK-35 | 0 |
| TASK-37 | Submit the apps to the stores and launch | human | S | none | 17 | TASK-27, TASK-29, TASK-30, TASK-31, TASK-33, TASK-34, TASK-36 | 0 |

## Open questions

- **Q-9** (TASK-51): TASK-51 must create the Gradle build file of the tests/acceptance module (tests/acceptance/build.gradle.kts), but sdlc/scope.yaml makes all of tests/acceptance/** acceptance-test paths: check_change.py rejects any change there by a task that is not a test task, and check_plan.py rejects a may_change entry there. Checked: check_change.py on TASK-51 with that file gives "implementing task changed an acceptance test". Options: (1) accept TASK-51's change request with this one error as an exception the tech lead approves; (2) before TASK-51, a scope change: `acceptance_tests` in sdlc/scope.yaml becomes `tests/acceptance/src/**` (all test sources, including the infra suite under tests/acceptance/src/infra) and tests/acceptance/build.gradle.kts joins COMP-11's paths, so TASK-51 changes it as an ordinary COMP-11 path and test tasks still own every test; (3) the module's build logic lives outside tests/acceptance (the root build.gradle.kts configures the :acceptance project, whose directory is tests/acceptance), with no rule change but an unusual Gradle layout. Proposal (2). TASK-51 can't start until this is answered.
