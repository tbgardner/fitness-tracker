---
type: feature_spec
feature: accounts
title: "Accounts"
status: live
owner: "Tiberiu (PM)"
updated: 2026-12-31
change_proposals: [CP-001, CP-003, CP-004, CP-007, CP-006]
---

# Accounts — Feature Spec

## 1. Purpose
Lifters create an account with an email and a password, or with Apple or Google, verify a password account with an emailed code, log in and out, stay logged in on the web for up to 30 days, reset a forgotten password, and delete the account, whichever way they signed in, with all its data. A provider sign-in gets into the account that has the same verified email. A new Apple or Google user accepts the privacy notice once, on a step after the first sign-in. Each user sees only their own data. The privacy notice names the time at which each set was finished and the rest settings, and deleting the account deletes them.

## 2. Stories and acceptance criteria

### Sign up (CP-001/US-1)
As a lifter, I want to create an account, so that my workouts are stored and private to me.

- **CP-001/US-1.AC-1**: Given a visitor without an account, when they submit a valid email and password and accept the privacy notice, then an account is created pending email verification.
- **CP-001/US-1.AC-2**: Given a visitor on the sign-up form, when they submit without accepting the privacy notice, then sign-up is blocked and the privacy-notice checkbox is highlighted.
- **CP-001/US-1.AC-3**: Given a pending account, and no app restart since sign-up, when the user enters the 6-digit code sent to their email on the code entry shown after sign-up, then the account is verified and the user is logged in.
- **CP-001/US-1.AC-4**: Given a visitor on the sign-up form, when they submit a password shorter than 8 characters or without at least one letter and one digit, then sign-up is blocked and the password rule is shown.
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
- **CP-001/US-3.AC-3**: Given a deleted account, when 30 days have passed, then no copy of the user's data remains in any storage, including backups and logs.

### Create an account with Apple or Google (CP-004/US-1)
As a new lifter, I want to create an account with my Apple or Google account, so that I don't invent a password or copy a code.

- **CP-004/US-1.AC-1**: Given a visitor with no Fiare account, on the sign-up screen of the Android app, the iOS app or the web app, when they choose Google and finish Google's page with a Google account whose email has no Fiare account, then they are back in Fiare on the notice step, and they were not asked for a password or a code.
- **CP-004/US-1.AC-2**: Given a visitor with no Fiare account, on the sign-up screen of the Android app, the iOS app or the web app, when they choose Apple and finish Apple's page with an Apple account whose email has no Fiare account, then they are back in Fiare on the notice step, and they were not asked for a password or a code.
- **CP-004/US-1.AC-3**: Given a new user on the notice step after a provider sign-in, when they accept the privacy notice ([CP-004/US-5.AC-3](../../artifacts/social-sign-in/CP-004.md#us-5-ac-3)), then the account is created and usable, the calendar is shown, and the user typed no password and no code from the sign-up screen on.
- **CP-004/US-1.AC-4**: Given a provider account, when someone logs in with its email and any password, then login fails with the generic error of [CP-001/US-2.AC-2](../../archive/fitness-tracker/CP-001.md#us-2-ac-2).
- **CP-004/US-1.AC-5**: Given a provider sign-in of a new user whose provider account has a name and a photo, when the account is created, then the only things Fiare stores about the user from the provider are the email address and the provider's id for the user, and, for Apple only, Apple's refresh token ([CP-004/BR-4](../../artifacts/social-sign-in/CP-004.md#br-4)).

### Log in again with Apple or Google (CP-004/US-2)
As a returning lifter with a provider account, I want to log in with the same Apple or Google account on any of the three platforms, so that I see my workouts everywhere.

- **CP-004/US-2.AC-1**: Given a provider account made with Google that has logged workouts, and a client where nobody is logged in, when the user chooses Google on the login screen and finishes Google's page with the same Google account, then they are logged in and see the same workouts, calendar and PRs, on each of Android, iOS and the web.
- **CP-004/US-2.AC-2**: Given a provider account made with Apple that has logged workouts, and a client where nobody is logged in, when the user chooses Apple on the login screen and finishes Apple's page with the same Apple account, then they are logged in and see the same workouts, calendar and PRs, on each of Android, iOS and the web.
- **CP-004/US-2.AC-3**: Given a provider account that accepted the privacy notice, when the user logs in with the provider again, then the calendar is shown and the notice step is not shown.
- **CP-004/US-2.AC-4**: Given a user who logged out, when they open a screen with user data, then login is required again, as in [CP-001/US-2.AC-3](../../archive/fitness-tracker/CP-001.md#us-2-ac-3), whichever way they logged in.

### Get into an existing account with the same verified email (CP-004/US-3)
As a lifter with a password account, I want to sign in with Apple or Google under the same email address and get into my account, so that I keep my workouts.

- **CP-004/US-3.AC-1**: Given a password account with a verified email and logged workouts, and a Google account with the same verified email address, when the user signs in with Google, then they are logged in to that password account and see its workouts, no second account exists for that email address, and no notice step is shown.
- **CP-004/US-3.AC-2**: Given a password account with a verified email and logged workouts, and an Apple account whose email is the same address and is not hidden, when the user signs in with Apple, then they are logged in to that password account and see its workouts, and no second account exists for that email address.
- **CP-004/US-3.AC-3**: Given a password account that was joined by a provider sign-in, when the user logs in with the email and password, then they are logged in to the same account.
- **CP-004/US-3.AC-4**: Given a password account whose email was never verified (someone signed up with the address and did not enter the code), and a Google account with that verified email address, when the user signs in with Google, then the unverified sign-up is dropped, the Google sign-in does not get into it, the user is taken to the notice step of a new account, and the dropped sign-up's password and 6-digit code no longer let anyone in.
- **CP-004/US-3.AC-5**: Given a provider account made with Google, and an Apple account whose email is the same verified address and is not hidden, when the user signs in with Apple, then they are logged in to the same account, with the same workouts, and no second account exists.

### Three ways to sign in on the login and sign-up screens (CP-004/US-4)
As a lifter, I want the login and sign-up screens to show Apple, Google and email and password, and to tell me what happened when a sign-in doesn't work, so that I know what to do next.

- **CP-004/US-4.AC-1**: Given the login screen, on the Android app, the iOS app or the web app, when it is shown, then a button for Apple and a button for Google are above the email and password form, and logging in with an email and a password works as before.
- **CP-004/US-4.AC-2**: Given the sign-up screen, on the Android app, the iOS app or the web app, when it is shown, then a button for Apple and a button for Google are above the email and password form, and signing up with an email and a password works as before ([CP-001/US-1.AC-1](../../archive/fitness-tracker/CP-001.md#us-1-ac-1)).
- **CP-004/US-4.AC-3**: Given a visitor who started a provider sign-in, when they cancel it in the provider's page, then they are back on the screen they started from, a message says the sign-in was cancelled, no account is created and nobody is logged in.
- **CP-004/US-4.AC-4**: Given a visitor who started a provider sign-in, when the provider's page cannot be opened or finishes with an error, or the network fails, then they are back on the screen they started from, a message says the sign-in failed and to try again or to use email and password, no account is created and nobody is logged in.
- **CP-004/US-4.AC-5**: Given a Google account whose email Google does not report as verified, when the user signs in with Google, then the sign-in is refused with the message of [CP-004/US-4.AC-4](../../artifacts/social-sign-in/CP-004.md#us-4-ac-4), no account is created, and nobody is logged in.
- **CP-004/US-4.AC-6**: Given an email that already has an account, a password account or a provider account, when a visitor tries to sign up with it and a password, then no second account is created, and the visitor is offered "Log in" and "Forgot password" and is told that they can use the Apple and Google buttons.
- **CP-004/US-4.AC-7**: Given the email of a provider account, when a visitor asks to reset a password for it, then the same confirmation is shown as for any other email, no email is sent, and the account stays without a password.

### Accept the privacy notice after the first sign-in (CP-004/US-5)
As a new lifter signing in with Apple or Google, I want to accept the privacy notice once, and to see what Apple and Google are used for in it, so that I know what happens with my data.

- **CP-004/US-5.AC-1**: Given a new user after a first provider sign-in, when the notice step is shown, then it has the privacy-notice checkbox with the same text and link as the sign-up form ([CP-001/US-1.AC-2](../../archive/fitness-tracker/CP-001.md#us-1-ac-2)) and a way to continue.
- **CP-004/US-5.AC-2**: Given the notice step, when the user continues without checking the box, then they do not continue, the checkbox is highlighted, and the account cannot be used.
- **CP-004/US-5.AC-3**: Given the notice step, when the user checks the box and continues, then the account can be used and the privacy-notice version that was shown is recorded for it, as for a password account (100% of provider accounts have a version recorded).
- **CP-004/US-5.AC-4**: Given a new user on the notice step, when they leave without accepting (close the app, close the page or choose to go back) and later sign in with the same provider account, then the notice step is shown again, and until they accept, no workout or other data of theirs can be read or written.
- **CP-004/US-5.AC-5**: Given the notice step, when it is shown, then it says "Already have an account? Log in with your email", and choosing that leaves the step, creates nothing and shows the login screen.
- **CP-004/US-5.AC-6**: Given the privacy notice at its address, when a user opens it, then it is a new version with a new date, and it names Apple and Google and says what they are used for: signing in, and that Fiare takes only the email address and the provider's id from them, and from Apple also a token that it keeps only to end its access to the user's Apple account when they delete their Fiare account.

### Delete an account made with Apple or Google (CP-004/US-6)
As a lifter, I want to delete my account in the app whichever way I signed in, so that my personal data is removed and Fiare no longer has access to my Apple account.

- **CP-004/US-6.AC-1**: Given a logged-in user, with a password account or a provider account, who started account deletion, when the confirmation dialog is shown, then deletion proceeds only after they type the confirmation word DELETE (in any capitalisation, such as "delete").
- **CP-004/US-6.AC-2**: Given the confirmation dialog, when the user types anything other than the confirmation word, such as "DELET" or their email address, then deletion does not proceed and the account stays ([Q-1](../../artifacts/social-sign-in/CP-004.md#q-1)).
- **CP-004/US-6.AC-3**: Given a logged-in user with an Apple account who typed DELETE, when the deletion completes, then the user is logged out, can no longer log in to that account, their account, workouts and custom exercises are no longer retrievable by anyone ([CP-001/US-3.AC-1](../../archive/fitness-tracker/CP-001.md#us-3-ac-1)), and Fiare no longer appears in the apps the user has signed in to with Apple.
- **CP-004/US-6.AC-4**: Given a logged-in user with a Google account who typed DELETE, when the deletion completes, then the user is logged out and their account, workouts and custom exercises are no longer retrievable by anyone; signing in with the same Google account again makes a new account with no workouts, which starts on the notice step.
- **CP-004/US-6.AC-5**: Given a logged-in Apple user who typed DELETE, and Apple does not accept the end of Fiare's access, when the deletion runs, then the account and its data are deleted anyway, and the app says that the user can remove Fiare in their Apple account settings ([Q-2](../../artifacts/social-sign-in/CP-004.md#q-2)).

### Hide the email address with Apple (CP-004/US-7)
As a privacy-minded lifter, I want to hide my email address with Apple and still use everything in Fiare, so that I don't give the app my real address.

- **CP-004/US-7.AC-1**: Given a visitor who signs in with Apple and chooses to hide their email address, when they accept the notice step, then an account is created with the hidden email, and they can log a workout, see it on the calendar and see its PR, and log in again later with Apple to the same account.
- **CP-004/US-7.AC-2**: Given a logged-in user whose account has a hidden email, when they delete their account, then they type only DELETE ([CP-004/US-6.AC-1](../../artifacts/social-sign-in/CP-004.md#us-6-ac-1)) and deletion completes as in [CP-004/US-6.AC-3](../../artifacts/social-sign-in/CP-004.md#us-6-ac-3), without knowing the hidden address.
- **CP-004/US-7.AC-3**: Given a user with a password account who signs in with Apple and hides their email, when they accept the notice step, then a second account with no workouts is created, as nothing links the two addresses, and the password account stays as it was.

### Stay logged in on the web (CP-007/US-4)
As a lifter who uses the web app, I want my browser to remember that I'm logged in, so that fiare.app takes me straight to my workouts.

- **CP-007/US-4.AC-1**: Given a user who logged in on a browser less than 30 days ago and did not log out, when they close the tab, or the whole browser, and open `https://fiare.app` in a new tab, then the calendar with their workouts is shown at the app address, without a tap or a typed field, whether they logged in with an email and a password, with Apple or with Google.
- **CP-007/US-4.AC-2**: Given a user who logged in on a browser 30 days ago and has used the app every day since, when they open `https://fiare.app`, and then the app address, then the first shows the home page and the second the login screen.
- **CP-007/US-4.AC-3**: Given a user who is logged in on a browser, when they log out, or delete their account, and open `https://fiare.app` in a new tab, then the home page is shown, and the app address shows the login screen.
- **CP-007/US-4.AC-4**: Given a user with the web app open in two tabs of one browser, when they log out in one of them, then within 5 seconds the other tab shows the login screen and no workout data.
- **CP-007/US-4.AC-5**: Given a browser that remembers a login of an account that was deleted on another device, when someone opens `https://fiare.app`, then no data of the account is shown, the login screen says that the session has ended, and the browser no longer remembers the login, so `https://fiare.app` shows the home page the next time.
- **CP-007/US-4.AC-6**: Given a new user who signed in with Apple or Google and closed the tab on the notice step without accepting, when they open `https://fiare.app` in a new tab, then the notice step is shown, and until they accept, no workout or other data of theirs can be read or written ([CP-004/BR-5](../../artifacts/social-sign-in/CP-004.md#br-5)).
- **CP-007/US-4.AC-7**: Given the privacy notice at `https://fiare.app/privacy`, when a visitor reads it, then it has a new version date; it says that the web app keeps the login in the browser until the user logs out, for at most 30 days, and no longer that it is kept only for the tab session; and it says that an account deletion is confirmed by typing DELETE.

### Sign in with Apple or Google at the new address (CP-007/US-5)
As a lifter, I want Apple and Google sign-in to keep working on the web and in my phone app, so that the new address doesn't lock me out.

- **CP-007/US-5.AC-1**: Given a provider account that accepted the privacy notice, on the login screen of the web app, when the user chooses Google, or Apple, and finishes the provider's page, then the calendar is shown at the app address and the home page is not shown on the way.
- **CP-007/US-5.AC-2**: Given a visitor who started a provider sign-in on the login or the sign-up screen of the web app, when they cancel it in the provider's page, then they are back on that screen at the app address with the message of [CP-004/US-4.AC-3](../../artifacts/social-sign-in/CP-004.md#us-4-ac-3), not on the home page.
- **CP-007/US-5.AC-3**: Given an Android app and an iOS app installed before this change, when a user signs in with Apple and with Google, and opens the privacy-notice link on the sign-up screen, then both sign-ins show the calendar, and the link shows the privacy notice, without an update of the app.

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

### Know and remove what is kept (CP-006/US-8)
As a user, I want the privacy notice to name the new data and account deletion to remove it, so that I stay in control of it.

- **CP-006/US-8.AC-1**: Given the privacy notice at `https://fiare.app/privacy`, when anyone opens it after this change is in production, then it names the time at which each set was finished and the rest settings among the training data, and has a new version date; new accounts accept that version.
- **CP-006/US-8.AC-2**: Given an account that accepted an earlier version of the notice, when its user opens the app, then they are not asked to accept again, as in [CP-003/US-3.AC-5](../../artifacts/custom-domain/CP-003.md#us-3-ac-5).
- **CP-006/US-8.AC-3**: Given a user with own rest times, the rest timer turned on, and workouts with set times, when they delete their account, then all of these are deleted with the account, and nothing of them stays on that device.

## 3. Business rules
| Rule | Statement | Applies to |
|---|---|---|
| **CP-004/BR-1** | A provider sign-in joins an existing account only when the existing account's email and the provider's email are the same address and both are verified. An unverified password sign-up with that address is dropped, never joined. | [CP-004/US-3](../../artifacts/social-sign-in/CP-004.md#us-3) |
| **CP-004/BR-2** | An email address has one account, whether it was made with a password, Apple or Google. | [CP-004/US-3](../../artifacts/social-sign-in/CP-004.md#us-3), [CP-004/US-4](../../artifacts/social-sign-in/CP-004.md#us-4) |
| **CP-004/BR-3** | A provider account has no password, and a password cannot be added to it. | [CP-004/US-1](../../artifacts/social-sign-in/CP-004.md#us-1), [CP-004/US-4](../../artifacts/social-sign-in/CP-004.md#us-4) |
| **CP-004/BR-4** | Fiare stores only the email address and the provider's id for the user from Apple or Google, and from Apple also its refresh token. That token is used only to end Fiare's access to the user's Apple account at deletion ([CP-004/US-6.AC-3](../../artifacts/social-sign-in/CP-004.md#us-6-ac-3)), and is deleted with the account. | [CP-004/US-1](../../artifacts/social-sign-in/CP-004.md#us-1), [CP-004/US-6](../../artifacts/social-sign-in/CP-004.md#us-6) |
| **CP-004/BR-5** | A provider account can be used only after the privacy notice is accepted and its version is recorded. | [CP-004/US-5](../../artifacts/social-sign-in/CP-004.md#us-5) |
| **CP-004/BR-6** | Account deletion is confirmed by typing the confirmation word DELETE, in any capitalisation, for every account. | [CP-004/US-6](../../artifacts/social-sign-in/CP-004.md#us-6), [CP-004/US-7](../../artifacts/social-sign-in/CP-004.md#us-7) |
| **CP-004/BR-7** | Email and password stays: Apple and Google are a choice, never a requirement. | [CP-004/US-4](../../artifacts/social-sign-in/CP-004.md#us-4) |
| **CP-007/BR-2** | A remembered login ends when the user logs out, when the account is deleted, or 30 days after the user logged in, whichever comes first. Using the app doesn't extend it. Safari may end it earlier, after 7 days in which the user doesn't tap or type on the site ([Q-1](../../artifacts/public-home-page/CP-007.md#q-1)). | [CP-007/US-4](../../artifacts/public-home-page/CP-007.md#us-4) |
| **CP-007/BR-3** | A browser has at most one remembered login, and all its tabs share it. | [CP-007/US-4](../../artifacts/public-home-page/CP-007.md#us-4) |

## 4. Non-functional requirements
| NFR | Requirement | Threshold | Verified by |
|---|---|---|---|
| **CP-001/NFR-2** | Auth via managed identity service; HTTPS only; every API call authorised against the owning user (security) | 0 cross-user data access in tests ([CP-001/US-2.AC-4](../../archive/fitness-tracker/CP-001.md#us-2-ac-4), [CP-001/US-7.AC-2](../../archive/fitness-tracker/CP-001.md#us-7-ac-2)) | Automated isolation tests + security review |
| **CP-001/NFR-3** | All user data stored and processed in AWS eu-central-1; privacy notice versioned and acceptance recorded (privacy) | 100% of resources in eu-central-1 | Infrastructure review |
| **CP-003/NFR-5** | User data stays where [CP-001/NFR-3](../../archive/fitness-tracker/CP-001.md#nfr-3) puts it; the only AWS item outside eu-central-1 that this change adds is what holds no user data (CloudFront's certificate, domain registration and DNS). Mail to the contact address is received and forwarded in AWS eu-central-1; the PM's mailbox is the only step outside it (`source: answer:Q-2`) (privacy) | 0 resources holding user data outside eu-central-1; 0 mail-handling services outside it apart from the PM's mailbox | Infrastructure review |
| **CP-004/NFR-3** | An unverified sign-up never becomes a way into another person's account ([CP-004/BR-1](../../artifacts/social-sign-in/CP-004.md#br-1)) (security) | 0 test runs in which a password sign-up with an unverified email gets into a provider account or the reverse | Named test cases ([CP-004/US-3.AC-4](../../artifacts/social-sign-in/CP-004.md#us-3-ac-4)), review by two review agents |
| **CP-004/NFR-4** | Fiare's own data of provider accounts stays in AWS eu-central-1 ([CP-001/NFR-3](../../archive/fitness-tracker/CP-001.md#nfr-3)) and holds only the fields of [CP-004/BR-4](../../artifacts/social-sign-in/CP-004.md#br-4) (privacy) | 100% of resources in eu-central-1; 0 stored provider fields other than email address, provider id and, for Apple, the refresh token; 0 refresh tokens left of a deleted account | Infrastructure assertions, test of [CP-004/US-1.AC-5](../../artifacts/social-sign-in/CP-004.md#us-1-ac-5), check of the stored token after a deletion |
| **CP-004/NFR-5** | The new buttons and the notice step keep [CP-001/NFR-7](../../archive/fitness-tracker/CP-001.md#nfr-7) and follow Apple's and Google's button rules (accessibility) | 0 violations in the automated accessibility scan (WCAG 2.1 AA); touch targets ≥ 48 dp; each button's design checked against the provider's rules | Automated accessibility scan in every UI test run, manual review before release |
| **CP-004/NFR-6** | Time from the sign-up screen to the calendar for a new user on a phone already signed in to the provider ([BRF-004/M-2](../../artifacts/social-sign-in/BRF-004.md#m-2)) (performance) | ≤ 30 s, on Apple and on Google | Timed manual test at acceptance, one per provider |
| **CP-006/NFR-4** | Set times and rest settings are readable only by their own account (privacy) | 0 cross-user reads or writes in the isolation tests; 0 items left after account deletion | Integration tests |

## 5. Out of scope
- Removing or replacing email and password; any other sign-in (Facebook, passkeys, SMS codes, links by email).
- Taking a name, photo or contacts from Apple or Google.
- A screen to connect or disconnect Apple and Google on an existing account, and adding a password to a provider account ([CP-004/BR-3](../../artifacts/social-sign-in/CP-004.md#br-3)).
- Matching a hidden Apple email to an existing account: the second account of [CP-004/US-7.AC-3](../../artifacts/social-sign-in/CP-004.md#us-7-ac-3) is accepted.
- Progress indicators on the "Log in" button and other account screens.
- Changes to what the app does after the login, to the look of the login and sign-up screens, and to how long the phone apps stay logged in.
- A login kept after a private window is closed, or without a connection.
- Asking existing users to accept the new privacy-notice version ([CP-004/Q-3](../../artifacts/social-sign-in/CP-004.md#q-3)).
- Recovering a provider account whose owner lost their Apple or Google account: they write to the contact address.
- Emails to hidden Apple addresses: no account email goes to provider accounts.
- Changing the account email address.
- Self-service data export; GDPR data-access requests are handled by email.
- The sender and the subject of the account emails (see look-and-brand).
- Reading or answering mail sent to `no-reply@fiare.app`.
- Sending mail from the contact address.
- Changes to the privacy notice's text other than the contact address and the new version date ([CP-003/US-3.AC-4](../../artifacts/custom-domain/CP-003.md#us-3-ac-4)).

## 6. Change log
- 2026-12-19 CP-001 (BRF-001): sign-up with email verification and "Verify your email", login and logout, data isolation, account deletion.
- 2026-12-31 CP-003 (BRF-002): the privacy notice at `https://fiare.app/privacy`, the contact address `contact@fiare.app` with the notice's new version date, and where the data stays.
- 2026-12-31 CP-004 (BRF-004): sign-in and sign-up with Apple or Google on all three platforms, joining the account with the same verified email, the notice step, deletion confirmed by typing DELETE (which replaces typing the email), ending Fiare's access to an Apple account at deletion, and the hidden Apple email.
- 2026-12-31 CP-007 (BRF-007): the web app remembers a login for up to 30 days, its tabs follow a log-out, a remembered login of a new provider user comes back to the notice step, Apple and Google return to the web app at `/app/`, and the privacy notice says how long the browser keeps the login.
- 2026-12-31 CP-006 (BRF-006): the privacy notice names the set times and the rest settings, with a new version date, and account deletion removes them; set times and rest settings are readable only by their own account.
- 2027-01-01 FLC-169: the privacy notice says that the time of each finished set is kept, no longer only when the rest timer is used, with a new version date.
