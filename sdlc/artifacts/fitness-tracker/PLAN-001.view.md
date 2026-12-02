# PLAN-001 v8 — Fitness tracker — workout logging, history, calendar and PRs

> Generated from `PLAN-001.yaml` — do not edit. Status: **approved**. Parent: DES-001 v7, TST-001 v4.

**55 tasks** — 51 agent, 4 human — in 17 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

## MS-1: Walking skeleton

A user can sign up, log in and see their profile on Android, iOS and web, against the dev backend, deployed by CI.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Create the GitHub repository and AWS account access | human | S | none | 1 | — | 0 |
| TASK-2 | Create the multiplatform repository skeleton and pull-request pipeline | agent | M | human | 2 | TASK-1 | 0 |
| TASK-3 | Define the core AWS infrastructure in CDK | agent | M | human | 3 | TASK-1, TASK-2 | 1 |
| TASK-4 | Implement the shared domain model and API client | agent | M | ai | 3 | TASK-2 | 0 |
| TASK-5 | Set up continuous deployment for dev and prod | agent | S | human | 4 | TASK-1, TASK-2, TASK-3 | 0 |
| TASK-6 | Define the Cognito client interface, message resources and app root the acceptance tests compile against | agent | M | human | 4 | TASK-4 | 0 |
| TASK-9 | Configure the Cognito user pool and the dev code catcher | agent | M | human | 5 | TASK-3, TASK-5 | 4 |
| TASK-12 | Host the web app on S3 and CloudFront | agent | S | human | 6 | TASK-2, TASK-3, TASK-5, TASK-9 | 0 |
| TASK-13 | Create the acceptance-test harness and the post-deployment test job | agent | M | human | 6 | TASK-2, TASK-5, TASK-9 | 0 |
| TASK-15 | Write Cognito client acceptance tests for sign-up and verification | agent | M | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-16 | Write UI and end-to-end acceptance tests for Walking skeleton | agent | M | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-17 | Write Cognito client acceptance tests for login and password reset | agent | S | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-18 | Write UI and end-to-end acceptance tests for "Verify your email" and new codes | agent | M | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-28 | Implement the shared Cognito client with SRP sign-in and secure token storage | agent | M | human | 8 | TASK-4, TASK-6, TASK-9, TASK-15, TASK-17 | 15 |
| TASK-29 | Implement the API service skeleton and getProfile | agent | M | ai | 9 | TASK-3, TASK-4, TASK-5, TASK-9, TASK-28 | 1 |
| TASK-30 | Build the sign-up and email verification screens | agent | M | human | 9 | TASK-9, TASK-16, TASK-18, TASK-28 | 8 |
| TASK-31 | Build login, logout, password reset and the profile screen | agent | M | human | 10 | TASK-16, TASK-28, TASK-29, TASK-30 | 6 |
| TASK-36 | Build the "Verify your email" form | agent | M | human | 11 | TASK-18, TASK-28, TASK-30, TASK-31 | 6 |

## MS-2: Logging workouts

Users log workouts with exercises from the catalogue or their own, and see previous performance while logging.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-7 | Implement the validation rules in the shared module | agent | M | human | 4 | TASK-4 | 8 |
| TASK-8 | Implement the calculations in the shared module | agent | S | ai | 4 | TASK-4 | 5 |
| TASK-10 | Trim exercise names of Unicode whitespace in the shared module | agent | S | ai | 5 | TASK-7 | 2 |
| TASK-19 | Write API and infrastructure acceptance tests for Logging workouts (part 1) | agent | M | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-20 | Write API and infrastructure acceptance tests for Logging workouts (part 2) | agent | M | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-21 | Write UI and end-to-end acceptance tests for Logging workouts (part 1) | agent | M | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-22 | Write UI and end-to-end acceptance tests for Logging workouts (part 2) | agent | S | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-32 | Implement the exercise endpoints and load the catalogue | agent | M | ai | 10 | TASK-7, TASK-10, TASK-20, TASK-29 | 11 |
| TASK-37 | Implement createWorkout and getWorkout with the performance index | agent | M | ai | 11 | TASK-7, TASK-19, TASK-32 | 10 |
| TASK-38 | Build the exercise picker and custom-exercise screens | agent | M | ai | 11 | TASK-22, TASK-31, TASK-32 | 3 |
| TASK-41 | Implement getPreviousPerformance | agent | S | ai | 12 | TASK-8, TASK-19, TASK-20, TASK-37 | 4 |
| TASK-42 | Build the log-workout screen | agent | M | ai | 12 | TASK-21, TASK-37, TASK-38 | 7 |
| TASK-46 | Show previous performance side by side while logging | agent | S | ai | 13 | TASK-22, TASK-41, TASK-42 | 2 |

## MS-3: History and PRs

Calendar, PR dashboard, editing and deleting workouts.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-23 | Write API and infrastructure acceptance tests for History and PRs | agent | M | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-24 | Write UI and end-to-end acceptance tests for History and PRs | agent | M | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-43 | Implement listWorkouts for the calendar | agent | S | human | 12 | TASK-23, TASK-37 | 1 |
| TASK-44 | Implement listPersonalRecords | agent | S | ai | 12 | TASK-8, TASK-23, TASK-37 | 2 |
| TASK-45 | Implement updateWorkout and deleteWorkout | agent | M | ai | 12 | TASK-23, TASK-37 | 7 |
| TASK-47 | Build the calendar screen | agent | M | ai | 13 | TASK-8, TASK-24, TASK-31, TASK-43 | 3 |
| TASK-48 | Build the PR dashboard screen | agent | S | ai | 13 | TASK-24, TASK-31, TASK-44 | 1 |
| TASK-51 | Build editing and deleting of past workouts | agent | M | ai | 14 | TASK-24, TASK-42, TASK-45, TASK-47 | 4 |

## MS-4: Account and privacy

Account deletion, privacy notice and data retention complete (GDPR).

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-25 | Write infrastructure acceptance tests for Account and privacy | agent | S | ai | 7 | TASK-13 | 0 |
| TASK-26 | Write UI and end-to-end acceptance tests for Account and privacy | agent | S | ai | 7 | TASK-2, TASK-6, TASK-9, TASK-13 | 0 |
| TASK-33 | Implement account deletion | agent | M | human | 10 | TASK-29 | 2 |
| TASK-34 | Publish the privacy notice and record its acceptance | agent | S | ai | 10 | TASK-12, TASK-30 | 0 |
| TASK-39 | Build the delete-account screen | agent | S | human | 11 | TASK-26, TASK-31, TASK-33 | 2 |
| TASK-40 | Verify data retention end to end | agent | S | ai | 11 | TASK-3, TASK-25, TASK-33 | 1 |

## MS-5: Hardening

Every NFR measured and met.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-27 | Write API and infrastructure acceptance tests for Hardening | agent | S | ai | 7 | TASK-6, TASK-9, TASK-13 | 0 |
| TASK-35 | Add alarms and the availability dashboard | agent | S | human | 10 | TASK-3, TASK-29 | 0 |
| TASK-49 | Verify cross-user isolation for every operation | agent | M | human | 13 | TASK-27, TASK-32, TASK-33, TASK-41, TASK-43, TASK-44, TASK-45 | 2 |
| TASK-50 | Load test the API and project the monthly cost | agent | M | ai | 13 | TASK-41, TASK-43, TASK-44, TASK-45 | 0 |
| TASK-52 | Run automated accessibility checks and fix findings | agent | M | ai | 15 | TASK-39, TASK-48, TASK-51 | 0 |
| TASK-53 | Test on the supported devices, browsers and time zones | agent | S | ai | 15 | TASK-39, TASK-48, TASK-51 | 0 |
| TASK-54 | Review the apps with screen readers | human | S | none | 16 | TASK-52 | 0 |

## MS-6: Store release

The apps are live on Google Play and the App Store; the web app is live.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-11 | Create the store accounts and signing credentials | human | S | none | 5 | TASK-5 | 0 |
| TASK-14 | Automate store releases with fastlane | agent | M | human | 6 | TASK-11 | 0 |
| TASK-55 | Submit the apps to the stores and launch | human | S | none | 17 | TASK-14, TASK-34, TASK-35, TASK-49, TASK-50, TASK-53, TASK-54 | 0 |
