---
type: feature_spec
feature: accounts
title: "Accounts"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-003]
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
- **CP-001/US-1.AC-6**: Given a pending account, and an app restart after sign-up, when the user enters the account's email and the 6-digit code sent to it in "Verify your email" ([CP-001/US-1.AC-7](../../archive/fitness-tracker/CP-001.md#us-1-ac-7)), then the account is verified, the login screen is shown and the user is not logged in.
- **CP-001/US-1.AC-7**: Given the login screen, when the user chooses "Verify your email", then a form asks for the email and the 6-digit code and offers to send a new code.
- **CP-001/US-1.AC-8**: Given the "Verify your email" form, when the user enters an email and asks for a new code, then the same confirmation is shown whether the email has a pending account, a verified account or no account; a new 6-digit code is emailed if it has a pending account, never if it has no account, and may be emailed to a verified account, where it changes nothing: the account stays verified (FLC-017: Cognito sends it there while it hides which emails have accounts).
- **CP-001/US-1.AC-9**: Given the "Verify your email" form, when the user enters the email of a pending account with a code that was not sent to it (000000), or an email with a verified account or no account with any code, then no account is verified, the user is not logged in, and the same error is shown in every one of these cases: the code is wrong or has expired, with the offer to send a new code ([CP-001/US-1.AC-8](../../archive/fitness-tracker/CP-001.md#us-1-ac-8)).
- **CP-001/US-1.AC-10**: Given the "Verify your email" form and a pending account whose last code has expired, when the user enters the account's email and that code, then the account stays unverified, the user is not logged in, and the error of [CP-001/US-1.AC-9](../../archive/fitness-tracker/CP-001.md#us-1-ac-9) is shown: the code is wrong or has expired, with the offer to send a new code ([CP-001/US-1.AC-8](../../archive/fitness-tracker/CP-001.md#us-1-ac-8)). The app doesn't say which of the two it is: Cognito answers an expired code the same way as any code for a verified or unknown email, so a separate expired-code error would show that an email has an account (FLC-014).
- **CP-001/US-1.AC-11**: Given the code entry shown after sign-up or the "Verify your email" form, and the user has made too many attempts, when the user enters a code or asks for a new code, then an error says there were too many attempts and to try again later, no account is verified and the user is not logged in; in "Verify your email" the same error is shown whether the email has a pending account, a verified account or no account.
- **CP-001/US-1.AC-12**: Given a pending account on the code entry shown after sign-up, when the user asks for a new code, then a new 6-digit code is emailed to the account's email and a confirmation is shown.
- **CP-001/US-1.AC-13**: Given a pending account that asked for a new code on the code entry shown after sign-up ([CP-001/US-1.AC-12](../../archive/fitness-tracker/CP-001.md#us-1-ac-12)), and no app restart since sign-up, when the user enters the newest 6-digit code, then the account is verified and the user is logged in, as in [CP-001/US-1.AC-3](../../archive/fitness-tracker/CP-001.md#us-1-ac-3).

### Log in, log out and data isolation (CP-001/US-2)
As a lifter, I want to log in and out securely, so that only I can see my data.

- **CP-001/US-2.AC-1**: Given a verified user, when they log in with correct credentials, then they see their own workouts, calendar and PRs.
- **CP-001/US-2.AC-2**: Given a login attempt, when the email or password is wrong, then a single generic error is shown that does not reveal which field was wrong.
- **CP-001/US-2.AC-3**: Given a logged-in user, when they log out, then the session ends and any screen with user data requires logging in again.
- **CP-001/US-2.AC-4**: Given user A is logged in and user B has a workout with id W, when user A requests W, or any of B's data, through the app or the API, then the request is rejected with "not found" and no data of B is returned.
- **CP-001/US-2.AC-5**: Given a user who forgot their password, when they request a reset and enter the code emailed to them with a new valid password, then the password is changed and they can log in with it.
- **CP-001/US-2.AC-6**: Given an account that signed up but never verified its email, when someone logs in with its correct email and password, then login fails with the same generic error as [CP-001/US-2.AC-2](../../archive/fitness-tracker/CP-001.md#us-2-ac-2).
- **CP-001/US-2.AC-7**: Given a visitor on the login screen who has made too many attempts, when they log in again, then an error says there were too many attempts and to try again later, and the visitor is not logged in; the same error is shown whether the email has a verified account, a pending account or no account, as with the generic error of [CP-001/US-2.AC-2](../../archive/fitness-tracker/CP-001.md#us-2-ac-2).
- **CP-001/US-2.AC-8**: Given a visitor resetting a password ([CP-001/US-2.AC-5](../../archive/fitness-tracker/CP-001.md#us-2-ac-5)) who has made too many attempts, when they ask for a reset code, or enter a reset code with a new valid password, then an error says there were too many attempts and to try again later, the password is not changed and the visitor is not logged in; the same error is shown whether or not the email has an account.

### Delete account (CP-001/US-3)
As a lifter, I want to delete my account, so that my personal data is removed (GDPR).

- **CP-001/US-3.AC-1**: Given a logged-in user, when they confirm account deletion, then they are logged out, can no longer log in, and their account, workouts and custom exercises are no longer retrievable by anyone.
- **CP-001/US-3.AC-2**: Given a user who started account deletion, when the confirmation dialog is shown, then deletion proceeds only after they type their email address to confirm.
- **CP-001/US-3.AC-3**: Given a deleted account, when 30 days have passed, then no copy of the user's data remains in any storage, including backups and logs.

### The privacy notice is at fiare.app/privacy (CP-003/US-2)
As a store visitor or new user, I want the privacy-notice link to show the product's own domain, so that I can trust where it leads.

- **CP-003/US-2.AC-1**: Given the prod deployment, when a visitor opens `https://fiare.app/privacy`, then the privacy notice is shown over HTTPS with a valid certificate.
- **CP-003/US-2.AC-2**: Given a prod build of the Android app, the iOS app or the web app, on the sign-up screen, when the user opens the privacy-notice link, then the browser opens `https://fiare.app/privacy`.
- **CP-003/US-2.AC-3**: Given the app's records in the Google Play Console and in App Store Connect, after the PM set this field as a human task of this Brief and saved it without submitting anything, when the PM reads the privacy-policy URL of each, then it is `https://fiare.app/privacy`.

### Write to a Fiare contact address (CP-003/US-3)
As a user or store visitor, I want to write to an address on Fiare's domain, so that I can ask about my data without a stranger's personal address.

- **CP-003/US-3.AC-1**: Given the contact address, when someone sends an email to it from a mailbox outside the domain, then the email arrives in the PM's mailbox.
- **CP-003/US-3.AC-2**: Given the prod privacy notice, when a visitor reads it, then the contact for data questions and requests is the contact address, as text and as a mail link, and the personal email address does not appear on the page.
- **CP-003/US-3.AC-3**: Given the app's records in the Google Play Console and in App Store Connect, after the PM set this field as a human task of this Brief and saved it without submitting anything, when the PM reads each contact email field that users can see, then it is the contact address.
- **CP-003/US-3.AC-4**: Given the prod privacy notice with the contact address, when a visitor signs up in the Android app, the iOS app or the web app, then the privacy-notice page shows a new version date, later than the one before the contact change, and the new account stores that same date.
- **CP-003/US-3.AC-5**: Given an account that accepted the privacy notice before the contact change, when its user logs in after the change, then they are not asked to accept the notice again, and the account keeps the version date it accepted.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| — | No rule of its own | — |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-2** | Auth via managed identity service; HTTPS only; every API call authorised against the owning user (security) | 0 cross-user data access in tests ([CP-001/US-2.AC-4](../../archive/fitness-tracker/CP-001.md#us-2-ac-4), [CP-001/US-7.AC-2](../../archive/fitness-tracker/CP-001.md#us-7-ac-2)) | Automated isolation tests + security review |
| **CP-001/NFR-3** | All user data stored and processed in AWS eu-central-1; privacy notice versioned and acceptance recorded (privacy) | 100% of resources in eu-central-1 | Infrastructure review |
| **CP-003/NFR-5** | User data stays where [CP-001/NFR-3](../../archive/fitness-tracker/CP-001.md#nfr-3) puts it; the only AWS item outside eu-central-1 that this change adds is what holds no user data (CloudFront's certificate, domain registration and DNS). Mail to the contact address is received and forwarded in AWS eu-central-1; the PM's mailbox is the only step outside it (`source: answer:Q-2`) (privacy) | 0 resources holding user data outside eu-central-1; 0 mail-handling services outside it apart from the PM's mailbox | Infrastructure review |

## 5. Out of scope
- {'Social sign-in (Google, Apple)': 'email and password is the only sign-in method.'}
- Changing the account email address.
- Self-service data export; GDPR data-access requests are handled by email.
- The sender and the subject of the account emails (see look-and-brand).
- Reading or answering mail sent to `no-reply@fiare.app`.
- Sending mail from the contact address.
- Changes to the privacy notice's text other than the contact address and the new version date ([CP-003/US-3.AC-4](../../artifacts/custom-domain/CP-003.md#us-3-ac-4)).

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): sign-up with email verification and "Verify your email", login and logout, data isolation, account deletion.
- 2026-12-31 CP-003 (BRF-002): the privacy notice at `https://fiare.app/privacy`, the contact address `contact@fiare.app` with the notice's new version date, and where the data stays.
