---
type: feature_spec
feature: accounts
title: "Accounts"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-19
change_proposals: [CP-001]
---

# Accounts — Feature Spec

## 1. Purpose
Lifters create an account with an email and a password, verify it with an emailed code, log in and out, reset a forgotten password, and delete the account with all its data. Each user sees only their own data.

## 2. Stories and acceptance criteria

### Sign up (CP-001/US-1)
As a lifter, I want to create an account, so that my workouts are stored and private to me.

- **CP-001/US-1.AC-1**: Given a visitor without an account, when they submit a valid email and password and accept the privacy notice, then an account is created pending email verification.
- **CP-001/US-1.AC-2**: Given a visitor on the sign-up form, when they submit without accepting the privacy notice, then sign-up is blocked and the privacy-notice checkbox is highlighted.
- **CP-001/US-1.AC-3**: Given a pending account, and no app restart since sign-up, when the user enters the 6-digit code sent to their email on the code entry shown after sign-up, then the account is verified and the user is logged in.
- **CP-001/US-1.AC-4**: Given a visitor on the sign-up form, when they submit a password shorter than 8 characters or without at least one letter and one digit, then sign-up is blocked and the password rule is shown.
- **CP-001/US-1.AC-5**: Given an email that already has an account, when a visitor tries to sign up with it, then no second account is created and the visitor is offered "Log in" and "Forgot password".
- **CP-001/US-1.AC-6**: Given a pending account, and an app restart after sign-up, when the user enters the account's email and the 6-digit code sent to it in "Verify your email" ([CP-001/US-1.AC-7](../artifacts/fitness-tracker/CP-001.md#us-1-ac-7)), then the account is verified, the login screen is shown and the user is not logged in.
- **CP-001/US-1.AC-7**: Given the login screen, when the user chooses "Verify your email", then a form asks for the email and the 6-digit code and offers to send a new code.
- **CP-001/US-1.AC-8**: Given the "Verify your email" form, when the user enters an email and asks for a new code, then the same confirmation is shown whether the email has a pending account, a verified account or no account; a new 6-digit code is emailed if it has a pending account, never if it has no account, and may be emailed to a verified account, where it changes nothing: the account stays verified (FLC-017: Cognito sends it there while it hides which emails have accounts).
- **CP-001/US-1.AC-9**: Given the "Verify your email" form, when the user enters the email of a pending account with a code that was not sent to it (000000), or an email with a verified account or no account with any code, then no account is verified, the user is not logged in, and the same error is shown in every one of these cases: the code is wrong or has expired, with the offer to send a new code ([CP-001/US-1.AC-8](../artifacts/fitness-tracker/CP-001.md#us-1-ac-8)).
- **CP-001/US-1.AC-10**: Given the "Verify your email" form and a pending account whose last code has expired, when the user enters the account's email and that code, then the account stays unverified, the user is not logged in, and the error of [CP-001/US-1.AC-9](../artifacts/fitness-tracker/CP-001.md#us-1-ac-9) is shown: the code is wrong or has expired, with the offer to send a new code ([CP-001/US-1.AC-8](../artifacts/fitness-tracker/CP-001.md#us-1-ac-8)). The app doesn't say which of the two it is: Cognito answers an expired code the same way as any code for a verified or unknown email, so a separate expired-code error would show that an email has an account (FLC-014).
- **CP-001/US-1.AC-11**: Given the code entry shown after sign-up or the "Verify your email" form, and the user has made too many attempts, when the user enters a code or asks for a new code, then an error says there were too many attempts and to try again later, no account is verified and the user is not logged in; in "Verify your email" the same error is shown whether the email has a pending account, a verified account or no account.
- **CP-001/US-1.AC-12**: Given a pending account on the code entry shown after sign-up, when the user asks for a new code, then a new 6-digit code is emailed to the account's email and a confirmation is shown.
- **CP-001/US-1.AC-13**: Given a pending account that asked for a new code on the code entry shown after sign-up ([CP-001/US-1.AC-12](../artifacts/fitness-tracker/CP-001.md#us-1-ac-12)), and no app restart since sign-up, when the user enters the newest 6-digit code, then the account is verified and the user is logged in, as in [CP-001/US-1.AC-3](../artifacts/fitness-tracker/CP-001.md#us-1-ac-3).

### Log in, log out and data isolation (CP-001/US-2)
As a lifter, I want to log in and out securely, so that only I can see my data.

- **CP-001/US-2.AC-1**: Given a verified user, when they log in with correct credentials, then they see their own workouts, calendar and PRs.
- **CP-001/US-2.AC-2**: Given a login attempt, when the email or password is wrong, then a single generic error is shown that does not reveal which field was wrong.
- **CP-001/US-2.AC-3**: Given a logged-in user, when they log out, then the session ends and any screen with user data requires logging in again.
- **CP-001/US-2.AC-4**: Given user A is logged in and user B has a workout with id W, when user A requests W, or any of B's data, through the app or the API, then the request is rejected with "not found" and no data of B is returned.
- **CP-001/US-2.AC-5**: Given a user who forgot their password, when they request a reset and enter the code emailed to them with a new valid password, then the password is changed and they can log in with it.
- **CP-001/US-2.AC-6**: Given an account that signed up but never verified its email, when someone logs in with its correct email and password, then login fails with the same generic error as [CP-001/US-2.AC-2](../artifacts/fitness-tracker/CP-001.md#us-2-ac-2).
- **CP-001/US-2.AC-7**: Given a visitor on the login screen who has made too many attempts, when they log in again, then an error says there were too many attempts and to try again later, and the visitor is not logged in; the same error is shown whether the email has a verified account, a pending account or no account, as with the generic error of [CP-001/US-2.AC-2](../artifacts/fitness-tracker/CP-001.md#us-2-ac-2).
- **CP-001/US-2.AC-8**: Given a visitor resetting a password ([CP-001/US-2.AC-5](../artifacts/fitness-tracker/CP-001.md#us-2-ac-5)) who has made too many attempts, when they ask for a reset code, or enter a reset code with a new valid password, then an error says there were too many attempts and to try again later, the password is not changed and the visitor is not logged in; the same error is shown whether or not the email has an account.

### Delete account (CP-001/US-3)
As a lifter, I want to delete my account, so that my personal data is removed (GDPR).

- **CP-001/US-3.AC-1**: Given a logged-in user, when they confirm account deletion, then they are logged out, can no longer log in, and their account, workouts and custom exercises are no longer retrievable by anyone.
- **CP-001/US-3.AC-2**: Given a user who started account deletion, when the confirmation dialog is shown, then deletion proceeds only after they type their email address to confirm.
- **CP-001/US-3.AC-3**: Given a deleted account, when 30 days have passed, then no copy of the user's data remains in any storage, including backups and logs.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| — | No rule of its own | — |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-2** | Auth via managed identity service; HTTPS only; every API call authorised against the owning user (security) | 0 cross-user data access in tests ([CP-001/US-2.AC-4](../artifacts/fitness-tracker/CP-001.md#us-2-ac-4), [CP-001/US-7.AC-2](../artifacts/fitness-tracker/CP-001.md#us-7-ac-2)) | Automated isolation tests + security review |
| **CP-001/NFR-3** | All user data stored and processed in AWS eu-central-1; privacy notice versioned and acceptance recorded (privacy) | 100% of resources in eu-central-1 | Infrastructure review |

## 5. Out of scope
- {'Social sign-in (Google, Apple)': 'email and password is the only sign-in method.'}
- Changing the account email address.
- Self-service data export; GDPR data-access requests are handled by email.
- A "Liftbook" sender name on the account emails (their subject names Liftbook, see look-and-brand).

## 6. Interfaces
- ARCH-001 API ([ARCH-001.openapi.yaml](../artifacts/fitness-tracker/ARCH-001.openapi.yaml)): `GET /profile` (getProfile), `POST /profile/deletion` (requestAccountDeletion), `GET /exercises/{exerciseId}/previous-performance` (getPreviousPerformance), `GET /workouts/{workoutId}` (getWorkout), `PUT /workouts/{workoutId}` (updateWorkout), `DELETE /workouts/{workoutId}` (deleteWorkout).
- Identity: Cognito user pool, ARCH-001 §3.1 (sign-up, verification codes, login, password reset).

## 7. Tests
- TST-001: TC-1.1.1, TC-1.2.1, TC-1.3.1, TC-1.3.2, TC-1.4.1, TC-1.5.1, TC-1.6.1, TC-1.6.2, TC-1.7.1, TC-1.8.1, TC-1.8.2, TC-1.8.3, TC-1.8.4, TC-1.9.1, TC-1.9.2, TC-1.10.1, TC-1.10.2, TC-1.11.1, TC-1.11.2, TC-1.11.3, TC-1.11.4, TC-1.12.1, TC-1.12.2, TC-1.13.1, TC-1.13.2, TC-2.1.1, TC-2.2.1, TC-2.2.2, TC-2.3.1, TC-2.4.1, TC-2.4.2, TC-2.4.3, TC-2.6.1, TC-2.5.1, TC-2.7.1, TC-2.7.2, TC-2.7.3, TC-2.8.1, TC-2.8.2, TC-2.8.3, TC-3.1.1, TC-3.1.2, TC-3.2.1, TC-3.2.2, TC-3.3.1

## 8. Change log
- 2026-12-19 CP-001 (BRF-001): sign-up with email verification and "Verify your email", login and logout, data isolation, account deletion.
