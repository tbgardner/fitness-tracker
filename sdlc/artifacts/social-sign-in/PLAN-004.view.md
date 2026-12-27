# PLAN-004 v9 — Fiare — sign in with Apple and Google

> Generated from `PLAN-004.yaml` — do not edit. Status: **in_review**. Parent: ARCH-004 v8, TST-004 v5, UXD-004 v1.

**41 tasks** — 38 agent, 3 human — in 13 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Walking skeleton

The providers, Fiare's sign-in address and the dev stand-in are deployed, the four test harnesses are proven, and a new Google user signs in on the web through the stand-in on dev, accepts the privacy notice and sees the calendar.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Create the Apple and Google records and the two secrets | human | M | none | 1 | — | 0 |
| TASK-2 | Add the new paths to sdlc/scope.yaml, and the certificate and setting of the sign-in address | agent | M | two_ai | 1 | — | 0 |
| TASK-3 | Add the Apple and Google providers, the sign-in address and OAuth to the user pool | agent | M | two_ai | 2 | TASK-1, TASK-2 | 0 |
| TASK-4 | Build the stand-in provider for tests (dev only) | agent | M | two_ai | 2 | TASK-2 | 0 |
| TASK-5 | Add TestApple and TestGoogle to the dev pool, and prove prod has none | agent | S | two_ai | 3 | TASK-3, TASK-4 | 0 |
| TASK-6 | Extend the infra harness: privacy page and app constant | agent | S | ai | 1 | — | 0 |
| TASK-7 | Extend the ui harness: provider buttons, faked client results and string resources | agent | M | ai | 1 | — | 0 |
| TASK-8 | Extend the integration harness: the stand-in's page, Cognito reads, resets and a fake revoker | agent | M | two_ai | 4 | TASK-5 | 0 |
| TASK-9 | Extend the e2e harness: drive the stand-in's page in the browser and on Android | agent | M | ai | 4 | TASK-5 | 0 |
| TASK-10 | Retire the tests of the superseded cases and move the other deletion tests to the word DELETE | agent | M | ai | 1 | — | 0 |
| TASK-11 | Write the integration cases of the notice gate, data isolation and the deletion confirmation | agent | S | ai | 5 | TASK-8, TASK-10 | 0 |
| TASK-12 | Write the ui cases of the buttons, messages and notice step | agent | M | ai | 2 | TASK-7 | 0 |
| TASK-13 | Write the e2e cases of signing up and logging in with Apple and Google | agent | M | ai | 5 | TASK-9 | 0 |
| TASK-14 | Pass the new stack outputs and the testProviders setting to the deploy and the app builds | agent | S | two_ai | 4 | TASK-3, TASK-5 | 0 |
| TASK-15 | Bring the ARCH-004 contract into contracts/ and add a loader for the merged document | agent | S | ai | 2 | TASK-2 | 0 |
| TASK-16 | Add the provider sign-in client and the confirmation-word validator to the shared module | agent | M | ai | 1 | — | 1 |
| TASK-17 | Move to the ARCH-004 contract: deletion by the word DELETE, the new error codes and the notice calls | agent | M | two_ai | 6 | TASK-10, TASK-11, TASK-15, TASK-16 | 1 |
| TASK-18 | Implement acceptPrivacyNotice and the notice gate | agent | M | two_ai | 7 | TASK-5, TASK-11, TASK-15, TASK-17 | 3 |
| TASK-19 | Add the Apple and Google buttons and the messages to the login and sign-up screens | agent | M | ai | 3 | TASK-10, TASK-12, TASK-16 | 4 |
| TASK-20 | Add the notice step and the Signing in screen | agent | M | ai | 8 | TASK-12, TASK-16, TASK-18, TASK-19 | 3 |
| TASK-21 | Web: redirect to Cognito and complete the sign-in on return | agent | M | ai | 9 | TASK-13, TASK-14, TASK-16, TASK-19, TASK-20 | 1 |

## MS-2: Accounts: join, return, delete

Apple and Google work on Android, iOS and the web for new and returning users, a verified password account is joined and an unverified one never is, and deletion with the word DELETE ends Apple's access and removes every stored token.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-22 | Write the integration cases of provider accounts, stored data and refusals | agent | M | ai | 5 | TASK-8 | 0 |
| TASK-23 | Write the integration cases of joining accounts | agent | M | ai | 5 | TASK-8 | 0 |
| TASK-24 | Write the integration cases of account deletion | agent | M | ai | 5 | TASK-8, TASK-10 | 0 |
| TASK-25 | Write the e2e cases of cancel, failure, leaving the notice step and deletion | agent | M | ai | 5 | TASK-9, TASK-10 | 0 |
| TASK-26 | Write the checklists of the manual cases | agent | S | ai | 1 | — | 0 |
| TASK-27 | Pre-sign-up trigger: provider sign-in joins, refuses an unverified email or makes a new account | agent | M | two_ai | 6 | TASK-5, TASK-22, TASK-23 | 6 |
| TASK-28 | Pre-sign-up trigger: drop an unverified sign-up, refuse a password sign-up for a provider email | agent | M | two_ai | 7 | TASK-10, TASK-27, TASK-22, TASK-23 | 4 |
| TASK-29 | Inbound federation trigger: keep Apple's refresh token | agent | M | two_ai | 8 | TASK-5, TASK-18, TASK-22, TASK-28 | 1 |
| TASK-30 | Deletion ends Apple's access and removes the stored token | agent | M | two_ai | 9 | TASK-24, TASK-29, TASK-17 | 3 |
| TASK-31 | Show the Apple note after a deletion and log out | agent | M | two_ai | 10 | TASK-10, TASK-20, TASK-25, TASK-17, TASK-30, TASK-16 | 1 |
| TASK-32 | The notice step's "Log in with your email" removes the new account | agent | S | two_ai | 11 | TASK-20, TASK-25, TASK-17, TASK-31 | 1 |
| TASK-33 | Android and iOS: the browser sheet, the callback and the shared handling of cancel and failure | agent | M | ai | 10 | TASK-13, TASK-14, TASK-21, TASK-25, TASK-27 | 6 |
| TASK-41 | Start page: every provider sign-in ends the previous Cognito session first | agent | M | two_ai | 11 | TASK-21, TASK-31, TASK-33 | 1 |

## MS-3: Notice text, hardening and manual checks

The privacy notice names Apple and Google, the secret scan, the cap alarm and the dev-destructive job are in place, and the PM has checked the real sign-ins and the cost.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-34 | Write the infra case of the privacy notice | agent | S | ai | 2 | TASK-6 | 0 |
| TASK-35 | Add Apple and Google to the privacy notice and bump its version | agent | S | ai | 3 | TASK-34 | 1 |
| TASK-36 | Add the secret scan to the pull-request pipeline | agent | S | two_ai | 1 | — | 0 |
| TASK-37 | Alarm when the stand-in's monthly cap is reached | agent | S | two_ai | 3 | TASK-4 | 0 |
| TASK-38 | Add the dev-destructive job | agent | M | two_ai | 11 | TASK-4, TASK-5, TASK-23, TASK-24, TASK-25, TASK-30, TASK-31 | 0 |
| TASK-39 | Check the real sign-ins on dev with real Apple and Google accounts | human | M | none | 12 | TASK-26, TASK-31, TASK-33, TASK-35, TASK-38 | 2 |
| TASK-40 | Accept the production deployment and review the bill | human | S | none | 13 | TASK-39 | 0 |
