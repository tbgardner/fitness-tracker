# PLAN-001 v37 — Fitness tracker — workout logging, history, calendar and PRs

> Generated from `PLAN-001.yaml` — do not edit. Status: **approved**. Parent: ARCH-001 v23, TST-001 v11.

**65 tasks** — 61 agent, 4 human — in 20 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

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
| TASK-11 | Host the web app on S3 and CloudFront | agent | M | human | 6 | TASK-2, TASK-3, TASK-5, TASK-9 | 0 |
| TASK-12 | Create the acceptance-test harness and the post-deployment test job | agent | M | human | 7 | TASK-2, TASK-5, TASK-9, TASK-11 | 0 |
| TASK-13 | Write Cognito client acceptance tests for sign-up and verification | agent | M | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-14 | Write UI and end-to-end acceptance tests for Walking skeleton | agent | M | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-15 | Write Cognito client acceptance tests for login and password reset | agent | S | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-16 | Write UI and end-to-end acceptance tests for "Verify your email" and new codes | agent | M | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-17 | Write the end-to-end acceptance test for TC-1.6.2's Android row "the OS ends the app in the background" | agent | S | ai | 9 | TASK-2, TASK-6, TASK-9, TASK-12, TASK-16 | 0 |
| TASK-27 | Implement the shared Cognito client with SRP sign-in and secure token storage | agent | M | human | 9 | TASK-4, TASK-6, TASK-9, TASK-13, TASK-15 | 15 |
| TASK-28 | Implement the API service skeleton and getProfile | agent | M | human | 10 | TASK-3, TASK-4, TASK-5, TASK-9, TASK-27 | 1 |
| TASK-29 | Build the sign-up and email verification screens | agent | M | human | 10 | TASK-9, TASK-14, TASK-16, TASK-27 | 8 |
| TASK-30 | Build login, logout, password reset and the profile screen | agent | M | human | 11 | TASK-14, TASK-27, TASK-28, TASK-29 | 6 |
| TASK-35 | Build the "Verify your email" form | agent | M | human | 12 | TASK-16, TASK-17, TASK-27, TASK-29, TASK-30 | 6 |

## MS-2: Logging workouts

Users log workouts with exercises from the catalogue or their own, and see previous performance while logging.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-7 | Implement the validation rules in the shared module | agent | M | human | 4 | TASK-4 | 8 |
| TASK-8 | Implement the calculations in the shared module | agent | S | ai | 4 | TASK-4 | 5 |
| TASK-10 | Trim exercise names of Unicode whitespace in the shared module | agent | S | ai | 5 | TASK-7 | 2 |
| TASK-18 | Write API and infrastructure acceptance tests for Logging workouts (part 1) | agent | M | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-19 | Write API and infrastructure acceptance tests for Logging workouts (part 2) | agent | M | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-20 | Write UI and end-to-end acceptance tests for Logging workouts (part 1) | agent | M | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-21 | Write UI and end-to-end acceptance tests for Logging workouts (part 2) | agent | S | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-31 | Implement the exercise endpoints and load the catalogue | agent | M | ai | 11 | TASK-7, TASK-10, TASK-19, TASK-28 | 11 |
| TASK-36 | Implement createWorkout and getWorkout with the performance index | agent | M | ai | 12 | TASK-7, TASK-18, TASK-31 | 10 |
| TASK-37 | Build the exercise picker and custom-exercise screens | agent | M | ai | 12 | TASK-21, TASK-30, TASK-31 | 3 |
| TASK-40 | Implement getPreviousPerformance | agent | S | ai | 13 | TASK-8, TASK-18, TASK-19, TASK-36 | 4 |
| TASK-41 | Build the log-workout screen | agent | M | ai | 13 | TASK-20, TASK-36, TASK-37 | 7 |
| TASK-45 | Show previous performance side by side while logging | agent | S | ai | 14 | TASK-21, TASK-40, TASK-41 | 2 |
| TASK-61 | Commit a local stand-in for the browser end-to-end tests | agent | M | human | 11 | TASK-12, TASK-29 | 0 |

## MS-3: History and PRs

Calendar, PR dashboard, editing and deleting workouts.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-22 | Write API and infrastructure acceptance tests for History and PRs | agent | M | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-23 | Write UI and end-to-end acceptance tests for History and PRs | agent | M | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-42 | Implement listWorkouts for the calendar | agent | S | human | 13 | TASK-18, TASK-22, TASK-36 | 1 |
| TASK-43 | Implement listPersonalRecords | agent | S | ai | 13 | TASK-8, TASK-22, TASK-36 | 2 |
| TASK-44 | Implement updateWorkout and deleteWorkout | agent | M | ai | 13 | TASK-22, TASK-36 | 7 |
| TASK-46 | Build the calendar screen | agent | M | ai | 14 | TASK-8, TASK-20, TASK-23, TASK-30, TASK-41, TASK-42 | 4 |
| TASK-49 | Complete TC-2.1.1's Given and its calendar check | agent | S | ai | 9 | TASK-14 | 0 |
| TASK-50 | Build the PR dashboard screen | agent | S | ai | 15 | TASK-23, TASK-30, TASK-43, TASK-46, TASK-49 | 2 |
| TASK-53 | Build editing and deleting of past workouts | agent | M | ai | 15 | TASK-23, TASK-41, TASK-44, TASK-46 | 4 |
| TASK-64 | Make TC-4.1.1's browser test use the shared calendar dot helper | agent | S | ai | 12 | TASK-61 | 0 |
| TASK-65 | Pass TC-4.1.1 (log a workout, see its dot on the calendar) end to end | agent | S | ai | 15 | TASK-46, TASK-64 | 1 |

## MS-4: Account and privacy

Account deletion, privacy notice and data retention complete (GDPR).

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-24 | Write infrastructure acceptance tests for Account and privacy | agent | S | ai | 8 | TASK-12 | 0 |
| TASK-25 | Write UI and end-to-end acceptance tests for Account and privacy | agent | S | ai | 8 | TASK-2, TASK-6, TASK-9, TASK-12 | 0 |
| TASK-32 | Implement account deletion | agent | M | human | 11 | TASK-28 | 2 |
| TASK-33 | Publish the privacy notice and record its acceptance | agent | S | ai | 11 | TASK-11, TASK-29 | 0 |
| TASK-38 | Build the delete-account screen | agent | S | human | 12 | TASK-25, TASK-30, TASK-32 | 2 |
| TASK-39 | Verify data retention end to end | agent | S | ai | 12 | TASK-3, TASK-24, TASK-32 | 1 |
| TASK-47 | Make TC-3.1.1's Android and iOS tests find controls in the merged tree | agent | S | human | 9 | TASK-12, TASK-25 | 0 |
| TASK-48 | Pass the account-deletion journey end to end | agent | S | human | 15 | TASK-38, TASK-41, TASK-46, TASK-47 | 1 |
| TASK-59 | Reject sign-ups without the privacy-notice attribute (pre-sign-up trigger) | agent | S | human | 6 | TASK-9 | 0 |
| TASK-60 | Write the acceptance test for a still-valid token after account deletion | agent | S | ai | 8 | TASK-12 | 0 |

## MS-5: Hardening

Every NFR measured and met.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-26 | Write API and infrastructure acceptance tests for Hardening | agent | S | ai | 8 | TASK-6, TASK-9, TASK-12 | 0 |
| TASK-34 | Add alarms and the availability dashboard | agent | S | human | 11 | TASK-3, TASK-28 | 0 |
| TASK-51 | Verify cross-user isolation for every operation | agent | M | human | 14 | TASK-26, TASK-31, TASK-32, TASK-40, TASK-42, TASK-43, TASK-44 | 2 |
| TASK-52 | Load test the API and project the monthly cost | agent | M | ai | 14 | TASK-40, TASK-42, TASK-43, TASK-44 | 0 |
| TASK-54 | Run automated accessibility checks and fix findings | agent | M | ai | 16 | TASK-38, TASK-50, TASK-53 | 0 |
| TASK-55 | Test on the supported devices, browsers and time zones | agent | S | ai | 16 | TASK-38, TASK-50, TASK-53 | 0 |
| TASK-56 | Review the apps with screen readers | human | S | none | 17 | TASK-54 | 0 |
| TASK-62 | Close the deletion race and alarm on failed account deletions | agent | M | human | 12 | TASK-32, TASK-34, TASK-60 | 1 |

## MS-6: Store-ready release

Tested, signed builds of the apps are in Google Play internal testing and TestFlight with the store listings ready; the web app is live. Publishing to the public stores is a later step, when the tech lead chooses.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-57 | Create the store accounts and signing credentials | human | S | none | 18 | TASK-34, TASK-51, TASK-52, TASK-55, TASK-56 | 0 |
| TASK-58 | Automate store releases with fastlane | agent | M | human | 19 | TASK-57 | 0 |
| TASK-63 | Prepare the store listings and keep the apps ready to launch | human | S | none | 20 | TASK-58, TASK-33, TASK-34, TASK-48, TASK-51, TASK-52, TASK-55, TASK-56, TASK-59, TASK-62 | 0 |
