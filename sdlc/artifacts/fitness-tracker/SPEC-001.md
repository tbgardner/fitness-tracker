---
id: SPEC-001
type: spec
title: "Fitness tracker — workout logging, history, calendar and PRs"
version: 7
status: approved
parents:
  - id: BRF-001
    version: 4
owner: "Tiberiu (PM)"
drafted_by: "AI (spec agent)"
created: 2026-11-19
updated: 2026-12-11
approved_by: "Tiberiu Gradinariu (PM), through FLC-017"
approved_at: 2026-12-11
---

# Fitness tracker — Specification

## 1. Summary
A multi-user strength-training tracker with a native mobile app (Android, iOS) and a web app, backed by a serverless AWS backend in eu-central-1. Users sign up, log workouts set by set, see their last performance on each exercise while logging, view a calendar coloured by main muscle group, and see a PR per exercise. Past workouts can be edited or deleted, and all derived views (calendar, PRs, previous performance) always reflect the current data.

## 2. Glossary
| Term | Definition |
|---|---|
| User | A person with a registered, verified account. |
| Exercise | A named movement with one **main** muscle group and optionally one **secondary** muscle group. Either a *catalogue exercise* (predefined, visible to all users) or a *custom exercise* (created by a user, visible only to that user). |
| Muscle group | Exactly one of: chest, back, legs, shoulders, arms, core. |
| Workout | A training session of one user, with a date/time and one or more workout exercises. |
| Workout exercise | One exercise within a workout, with an ordered list of one or more sets. |
| Set | One effort: **reps** (whole number) and **weight** (kg). |
| Set score | weight × reps for one set ([BR-1](#br-1)). |
| PR | Personal record: the user's set with the highest set score for an exercise ([BR-2](#br-2)). |
| App restart | Any event after which the app starts again: the user closes the mobile app, the mobile OS ends it in the background, or the web app's tab is closed or the page is reloaded ([Q-6](#q-6)). |
| Whitespace | Any character with the Unicode White_Space property, for example a space, a tab or a non-breaking space ([Q-8](#q-8)). |
| Previous performance | The sets of an exercise in the user's most recent earlier workout that included it ([BR-3](#br-3)). |

## 3. Coverage
| Brief capability | Stories |
|---|---|
| [BRF-001/CAP-1](BRF-001.md#cap-1) | [US-1](#us-1), [US-2](#us-2), [US-3](#us-3) |
| [BRF-001/CAP-2](BRF-001.md#cap-2) | [US-4](#us-4) |
| [BRF-001/CAP-3](BRF-001.md#cap-3) | [US-5](#us-5) |
| [BRF-001/CAP-4](BRF-001.md#cap-4) | [US-6](#us-6), [US-7](#us-7) |
| [BRF-001/CAP-5](BRF-001.md#cap-5) | [US-8](#us-8) |
| [BRF-001/CAP-6](BRF-001.md#cap-6) | [US-9](#us-9) |
| [BRF-001/CAP-7](BRF-001.md#cap-7) | [US-10](#us-10), [US-11](#us-11) |
| [BRF-001/CAP-8](BRF-001.md#cap-8) | [US-1](#us-1) … [US-11](#us-11) (every story applies to both clients), [NFR-6](#nfr-6) |

## 4. User stories

### <a id="us-1"></a>US-1: Sign up
- **Covers:** [BRF-001/CAP-1](BRF-001.md#cap-1)
- **Priority:** must
- **Story:** As a lifter, I want to create an account, so that my workouts are stored and private to me.

**Acceptance criteria**
- <a id="us-1-ac-1"></a>**US-1.AC-1** `source: brief`
  - **Given** a visitor without an account
  - **When** they submit a valid email and password and accept the privacy notice
  - **Then** an account is created pending email verification
- <a id="us-1-ac-2"></a>**US-1.AC-2** `source: brief`
  - **Given** a visitor on the sign-up form
  - **When** they submit without accepting the privacy notice
  - **Then** sign-up is blocked and the privacy-notice checkbox is highlighted
- <a id="us-1-ac-3"></a>**US-1.AC-3** `source: inferred`
  - **Given** a pending account, and no app restart since sign-up
  - **When** the user enters the 6-digit code sent to their email on the code entry shown after sign-up
  - **Then** the account is verified and the user is logged in
- <a id="us-1-ac-4"></a>**US-1.AC-4** `source: inferred`
  - **Given** a visitor on the sign-up form
  - **When** they submit a password shorter than 8 characters or without at least one letter and one digit
  - **Then** sign-up is blocked and the password rule is shown
- <a id="us-1-ac-5"></a>**US-1.AC-5** `source: inferred`
  - **Given** an email that already has an account
  - **When** a visitor tries to sign up with it
  - **Then** no second account is created and the visitor is offered "Log in" and "Forgot password"
- <a id="us-1-ac-6"></a>**US-1.AC-6** `source: answer:DES-001/Q-7`
  - **Given** a pending account, and an app restart after sign-up
  - **When** the user enters the account's email and the 6-digit code sent to it in "Verify your email" ([US-1.AC-7](#us-1-ac-7))
  - **Then** the account is verified, the login screen is shown and the user is not logged in
- <a id="us-1-ac-7"></a>**US-1.AC-7** `source: answer:Q-7`
  - **Given** the login screen
  - **When** the user chooses "Verify your email"
  - **Then** a form asks for the email and the 6-digit code and offers to send a new code
- <a id="us-1-ac-8"></a>**US-1.AC-8** `source: answer:Q-7`
  - **Given** the "Verify your email" form
  - **When** the user enters an email and asks for a new code
  - **Then** the same confirmation is shown whether the email has a pending account, a verified account or no account; a new 6-digit code is emailed if it has a pending account, never if it has no account, and may be emailed to a verified account, where it changes nothing: the account stays verified (FLC-017: Cognito sends it there while it hides which emails have accounts)
- <a id="us-1-ac-9"></a>**US-1.AC-9** `source: answer:Q-7`
  - **Given** the "Verify your email" form
  - **When** the user enters the email of a pending account with a code that was not sent to it (000000), or an email with a verified account or no account with any code
  - **Then** no account is verified, the user is not logged in, and the same error is shown in every one of these cases: the code is wrong or has expired, with the offer to send a new code ([US-1.AC-8](#us-1-ac-8))
- <a id="us-1-ac-10"></a>**US-1.AC-10** `source: answer:Q-7`
  - **Given** the "Verify your email" form and a pending account whose last code has expired
  - **When** the user enters the account's email and that code
  - **Then** the account stays unverified, the user is not logged in, and the error of [US-1.AC-9](#us-1-ac-9) is shown: the code is wrong or has expired, with the offer to send a new code ([US-1.AC-8](#us-1-ac-8)). The app doesn't say which of the two it is: Cognito answers an expired code the same way as any code for a verified or unknown email, so a separate expired-code error would show that an email has an account (FLC-014)
- <a id="us-1-ac-11"></a>**US-1.AC-11** `source: answer:DES-001/Q-8`
  - **Given** the code entry shown after sign-up or the "Verify your email" form, and the user has made too many attempts
  - **When** the user enters a code or asks for a new code
  - **Then** an error says there were too many attempts and to try again later, no account is verified and the user is not logged in; in "Verify your email" the same error is shown whether the email has a pending account, a verified account or no account
- <a id="us-1-ac-12"></a>**US-1.AC-12** `source: answer:Q-9`
  - **Given** a pending account on the code entry shown after sign-up
  - **When** the user asks for a new code
  - **Then** a new 6-digit code is emailed to the account's email and a confirmation is shown
- <a id="us-1-ac-13"></a>**US-1.AC-13** `source: answer:Q-9`
  - **Given** a pending account that asked for a new code on the code entry shown after sign-up ([US-1.AC-12](#us-1-ac-12)), and no app restart since sign-up
  - **When** the user enters the newest 6-digit code
  - **Then** the account is verified and the user is logged in, as in [US-1.AC-3](#us-1-ac-3)

**Edge cases & errors**
- Email and password is the only sign-in method ([Q-1](#q-1)); social sign-in is out of scope.
- An app restart between sign-up and entering the verification code: [US-1.AC-6](#us-1-ac-6), through "Verify your email" ([US-1.AC-7](#us-1-ac-7)).
- A new code is requested, or a wrong or expired code is entered, in "Verify your email": [US-1.AC-8](#us-1-ac-8), [US-1.AC-9](#us-1-ac-9), [US-1.AC-10](#us-1-ac-10).
- "Verify your email" never reveals whether an email has an account: [US-1.AC-8](#us-1-ac-8), [US-1.AC-9](#us-1-ac-9), [US-1.AC-11](#us-1-ac-11).
- Too many attempts at entering codes or asking for new codes: [US-1.AC-11](#us-1-ac-11).
- A new code is requested on the code entry shown after sign-up: [US-1.AC-12](#us-1-ac-12), [US-1.AC-13](#us-1-ac-13).

### <a id="us-2"></a>US-2: Log in, log out and data isolation
- **Covers:** [BRF-001/CAP-1](BRF-001.md#cap-1)
- **Priority:** must
- **Story:** As a lifter, I want to log in and out securely, so that only I can see my data.

**Acceptance criteria**
- <a id="us-2-ac-1"></a>**US-2.AC-1** `source: brief`
  - **Given** a verified user
  - **When** they log in with correct credentials
  - **Then** they see their own workouts, calendar and PRs
- <a id="us-2-ac-2"></a>**US-2.AC-2** `source: inferred`
  - **Given** a login attempt
  - **When** the email or password is wrong
  - **Then** a single generic error is shown that does not reveal which field was wrong
- <a id="us-2-ac-3"></a>**US-2.AC-3** `source: brief`
  - **Given** a logged-in user
  - **When** they log out
  - **Then** the session ends and any screen with user data requires logging in again
- <a id="us-2-ac-4"></a>**US-2.AC-4** `source: brief`
  - **Given** user A is logged in and user B has a workout with id W
  - **When** user A requests W, or any of B's data, through the app or the API
  - **Then** the request is rejected with "not found" and no data of B is returned
- <a id="us-2-ac-5"></a>**US-2.AC-5** `source: inferred`
  - **Given** a user who forgot their password
  - **When** they request a reset and enter the code emailed to them with a new valid password
  - **Then** the password is changed and they can log in with it
- <a id="us-2-ac-6"></a>**US-2.AC-6** `source: answer:TST-001/Q-1`
  - **Given** an account that signed up but never verified its email
  - **When** someone logs in with its correct email and password
  - **Then** login fails with the same generic error as [US-2.AC-2](#us-2-ac-2)
- <a id="us-2-ac-7"></a>**US-2.AC-7** `source: answer:DES-001/Q-8`
  - **Given** a visitor on the login screen who has made too many attempts
  - **When** they log in again
  - **Then** an error says there were too many attempts and to try again later, and the visitor is not logged in; the same error is shown whether the email has a verified account, a pending account or no account, as with the generic error of [US-2.AC-2](#us-2-ac-2)
- <a id="us-2-ac-8"></a>**US-2.AC-8** `source: answer:DES-001/Q-8`
  - **Given** a visitor resetting a password ([US-2.AC-5](#us-2-ac-5)) who has made too many attempts
  - **When** they ask for a reset code, or enter a reset code with a new valid password
  - **Then** an error says there were too many attempts and to try again later, the password is not changed and the visitor is not logged in; the same error is shown whether or not the email has an account

**Edge cases & errors**
- Too many login attempts, with the same error for every email: [US-2.AC-7](#us-2-ac-7).
- Too many attempts at asking for a reset code or entering one, with the same error for every email: [US-2.AC-8](#us-2-ac-8).

### <a id="us-3"></a>US-3: Delete account
- **Covers:** [BRF-001/CAP-1](BRF-001.md#cap-1)
- **Priority:** must
- **Story:** As a lifter, I want to delete my account, so that my personal data is removed (GDPR).

**Acceptance criteria**
- <a id="us-3-ac-1"></a>**US-3.AC-1** `source: brief`
  - **Given** a logged-in user
  - **When** they confirm account deletion
  - **Then** they are logged out, can no longer log in, and their account, workouts and custom exercises are no longer retrievable by anyone
- <a id="us-3-ac-2"></a>**US-3.AC-2** `source: inferred`
  - **Given** a user who started account deletion
  - **When** the confirmation dialog is shown
  - **Then** deletion proceeds only after they type their email address to confirm
- <a id="us-3-ac-3"></a>**US-3.AC-3** `source: inferred`
  - **Given** a deleted account
  - **When** 30 days have passed
  - **Then** no copy of the user's data remains in any storage, including backups and logs

### <a id="us-4"></a>US-4: Log a workout
- **Covers:** [BRF-001/CAP-2](BRF-001.md#cap-2)
- **Priority:** must
- **Story:** As a lifter, I want to record a workout with every set, so that I have an accurate history.

**Acceptance criteria**
- <a id="us-4-ac-1"></a>**US-4.AC-1** `source: brief`
  - **Given** a logged-in user
  - **When** they create a workout with a date/time and at least one exercise with at least one set (reps, weight), and save
  - **Then** the workout is stored and appears on the calendar on that date ([US-8](#us-8))
- <a id="us-4-ac-2"></a>**US-4.AC-2** `source: inferred`
  - **Given** a new workout
  - **When** the user opens it
  - **Then** its date/time defaults to the current date and time in the user's time zone
- <a id="us-4-ac-3"></a>**US-4.AC-3** `source: brief`
  - **Given** a workout exercise with several sets
  - **When** the workout is saved and reopened
  - **Then** the sets are shown numbered 1…n in the order they were entered
- <a id="us-4-ac-4"></a>**US-4.AC-4** `source: inferred`
  - **Given** a set being entered
  - **When** reps is not a whole number from 1 to 100, or weight is not a number greater than 0 and at most 1000 kg with up to 2 decimals ([BR-4](#br-4))
  - **Then** the field shows an error and the workout cannot be saved
- <a id="us-4-ac-5"></a>**US-4.AC-5** `source: inferred`
  - **Given** a workout with no exercises, or an exercise with no sets
  - **When** the user tries to save
  - **Then** saving is blocked with a message naming what is missing ([BR-7](#br-7))
- <a id="us-4-ac-6"></a>**US-4.AC-6** `source: inferred`
  - **Given** a workout that already contains exercise X
  - **When** the user adds X again
  - **Then** no second entry is created and the existing X entry is opened for adding sets ([BR-8](#br-8))
- <a id="us-4-ac-7"></a>**US-4.AC-7** `source: inferred`
  - **Given** the device has no connection (online-only, [BRF-001/Q-14](BRF-001.md#q-14))
  - **When** the user saves a workout
  - **Then** an error says the workout was not saved, and everything entered stays on screen so the user can retry

- <a id="us-4-ac-8"></a>**US-4.AC-8** `source: answer:Q-2`
  - **Given** a new workout
  - **When** the user sets its date/time to any moment in the past and saves
  - **Then** it is saved and shown on the calendar on that past date
- <a id="us-4-ac-9"></a>**US-4.AC-9** `source: answer:Q-2`
  - **Given** a new or edited workout
  - **When** the user sets its date/time later than the current time
  - **Then** saving is blocked with "Workouts can't be dated in the future" ([BR-10](#br-10))
- <a id="us-4-ac-10"></a>**US-4.AC-10** `source: answer:DES-001/Q-3`
  - **Given** a workout that already has 40 exercises
  - **When** the user tries to add another exercise
  - **Then** it is not added and the message "A workout can have at most 40 exercises" is shown ([BR-11](#br-11))
- <a id="us-4-ac-11"></a>**US-4.AC-11** `source: answer:DES-001/Q-3`
  - **Given** a workout exercise that already has 50 sets
  - **When** the user tries to add another set
  - **Then** it is not added and the message "An exercise can have at most 50 sets" is shown ([BR-11](#br-11))

### <a id="us-5"></a>US-5: See previous performance while logging
- **Covers:** [BRF-001/CAP-3](BRF-001.md#cap-3)
- **Priority:** must
- **Story:** As a lifter, I want to see what I did last time on an exercise while I log it, so that I can decide whether to add weight or reps.

**Acceptance criteria**
- <a id="us-5-ac-1"></a>**US-5.AC-1** `source: brief`
  - **Given** the user has earlier workouts that include exercise X
  - **When** they add X to a workout
  - **Then** the date and sets (set number, reps × weight) of the previous performance ([BR-3](#br-3)) are shown side by side with the sets being entered
- <a id="us-5-ac-2"></a>**US-5.AC-2** `source: inferred`
  - **Given** previous performance has 3 sets and the user enters 4
  - **When** the side-by-side view is shown
  - **Then** rows are aligned by set number and set 4 has an empty previous-performance cell
- <a id="us-5-ac-3"></a>**US-5.AC-3** `source: inferred`
  - **Given** the user has never logged exercise X before the workout's date
  - **When** they add X
  - **Then** the previous-performance column shows "First time logging this exercise"
- <a id="us-5-ac-4"></a>**US-5.AC-4** `source: inferred`
  - **Given** the user edits a past workout dated D
  - **When** previous performance is shown
  - **Then** it comes from the most recent workout before D that includes the exercise, not from later workouts ([BR-3](#br-3))

### <a id="us-6"></a>US-6: Choose an exercise
- **Covers:** [BRF-001/CAP-4](BRF-001.md#cap-4)
- **Priority:** must
- **Story:** As a lifter, I want to pick exercises quickly from a list, so that logging is fast.

**Acceptance criteria**
- <a id="us-6-ac-1"></a>**US-6.AC-1** `source: brief`
  - **Given** a user adding an exercise to a workout
  - **When** the exercise picker opens
  - **Then** it lists all catalogue exercises and the user's own custom exercises, each with its main muscle group
- <a id="us-6-ac-2"></a>**US-6.AC-2** `source: inferred`
  - **Given** the exercise picker
  - **When** the user types text or selects a muscle group filter
  - **Then** only exercises whose name contains the text (case-insensitive) and whose main muscle group matches the filter are listed
- <a id="us-6-ac-3"></a>**US-6.AC-3** `source: brief`
  - **Given** any exercise
  - **When** the user views its details
  - **Then** its main muscle group and, if set, its secondary muscle group are shown
- <a id="us-6-ac-4"></a>**US-6.AC-4** `source: answer:Q-3`
  - **Given** the exercise catalogue approved by the PM in the Design step (about 60 exercises, drafted by AI)
  - **When** any user opens the exercise picker
  - **Then** exactly those catalogue exercises are listed, with at least one exercise for each of the six main muscle groups

### <a id="us-7"></a>US-7: Create a custom exercise
- **Covers:** [BRF-001/CAP-4](BRF-001.md#cap-4)
- **Priority:** must
- **Story:** As a lifter, I want to add exercises that are not in the catalogue, so that I can log everything I do.

**Acceptance criteria**
- <a id="us-7-ac-1"></a>**US-7.AC-1** `source: brief`
  - **Given** a logged-in user
  - **When** they create an exercise with a name, a main muscle group and a secondary muscle group
  - **Then** it is saved and immediately available in their exercise picker
- <a id="us-7-ac-5"></a>**US-7.AC-5** `source: answer:Q-5`
  - **Given** a logged-in user
  - **When** they create an exercise with a name and a main muscle group but no secondary muscle group
  - **Then** it is saved and immediately available in their exercise picker
- <a id="us-7-ac-2"></a>**US-7.AC-2** `source: brief`
  - **Given** user A created custom exercise X
  - **When** user B opens the exercise picker or requests X through the API
  - **Then** X is not listed or returned ([BR-6](#br-6))
- <a id="us-7-ac-3"></a>**US-7.AC-3** `source: inferred`
  - **Given** a catalogue or own custom exercise named "Bench Press"
  - **When** the user creates a custom exercise named "bench press"
  - **Then** creation is blocked with "An exercise with this name already exists" ([BR-6](#br-6))
- <a id="us-7-ac-4"></a>**US-7.AC-4** `source: inferred`
  - **Given** the create-exercise form
  - **When** a secondary muscle group is set and it is the same as the main muscle group
  - **Then** creation is blocked with "Secondary muscle group must differ from the main one"
- <a id="us-7-ac-6"></a>**US-7.AC-6** `source: answer:PLAN-001/Q-TASK-11-2`
  - **Given** a catalogue or own custom exercise named "Bench Press"
  - **When** the user creates a custom exercise named " bench press " (one space before and one after)
  - **Then** creation is blocked with "An exercise with this name already exists" ([BR-6](#br-6))
- <a id="us-7-ac-7"></a>**US-7.AC-7** `source: answer:PLAN-001/Q-TASK-11-2`
  - **Given** a catalogue or own custom exercise named "Bench Press", and no exercise named "Bench  Press"
  - **When** the user creates a custom exercise named "Bench  Press" (two spaces between the words)
  - **Then** it is saved and immediately available in their exercise picker ([BR-6](#br-6))
- <a id="us-7-ac-8"></a>**US-7.AC-8** `source: answer:Q-8`
  - **Given** a logged-in user with no exercise named "Landmine Press"
  - **When** they create a custom exercise named " Landmine Press " (one space before and one after) with a main muscle group
  - **Then** it is saved, and their exercise picker lists it as "Landmine Press" ([BR-6](#br-6))
- <a id="us-7-ac-9"></a>**US-7.AC-9** `source: answer:Q-8`
  - **Given** the create-exercise form
  - **When** the name is empty or only whitespace (for example three spaces, or one tab)
  - **Then** creation is blocked with a message naming what is missing ([BR-6](#br-6))

**Edge cases & errors**
- A name that differs from an existing one only in letter case or in leading and trailing whitespace: [US-7.AC-3](#us-7-ac-3), [US-7.AC-6](#us-7-ac-6).
- A name that differs from an existing one in the whitespace inside it: [US-7.AC-7](#us-7-ac-7).
- A name with leading or trailing whitespace is saved and shown without it: [US-7.AC-8](#us-7-ac-8).
- An empty name, or a name of only whitespace: [US-7.AC-9](#us-7-ac-9).

### <a id="us-8"></a>US-8: Workout calendar
- **Covers:** [BRF-001/CAP-5](BRF-001.md#cap-5)
- **Priority:** must
- **Story:** As a lifter, I want a calendar coloured by muscle group, so that I see what I trained and when.

**Acceptance criteria**
- <a id="us-8-ac-1"></a>**US-8.AC-1** `source: brief`
  - **Given** a day with one or more workouts
  - **When** the user views the month containing it
  - **Then** the day shows one dot per distinct main muscle group trained that day, in the colours and order of [BR-5](#br-5)
- <a id="us-8-ac-2"></a>**US-8.AC-2** `source: brief`
  - **Given** a day with a chest-and-back workout (bench press main = chest, row main = back)
  - **When** the month is shown
  - **Then** that day shows exactly two dots: chest and back; secondary muscle groups produce no dots
- <a id="us-8-ac-3"></a>**US-8.AC-3** `source: inferred`
  - **Given** the calendar screen
  - **When** it opens
  - **Then** it shows the current month, weeks starting on Monday, with controls for previous/next month and a colour legend
- <a id="us-8-ac-4"></a>**US-8.AC-4** `source: inferred`
  - **Given** a day with workouts
  - **When** the user taps/clicks the day
  - **Then** the workouts of that day are listed with their exercises, and each can be opened to view or edit ([US-10](#us-10))
- <a id="us-8-ac-5"></a>**US-8.AC-5** `source: brief`
  - **Given** a workout is edited or deleted ([US-10](#us-10), [US-11](#us-11))
  - **When** the calendar is next shown
  - **Then** its dots reflect the current data

### <a id="us-9"></a>US-9: PR dashboard
- **Covers:** [BRF-001/CAP-6](BRF-001.md#cap-6)
- **Priority:** must
- **Story:** As a lifter, I want to see my PR for every exercise, so that I can track progress.

**Acceptance criteria**
- <a id="us-9-ac-1"></a>**US-9.AC-1** `source: brief`
  - **Given** a user who has logged at least one set of an exercise
  - **When** they open the PR dashboard
  - **Then** the exercise is listed with its PR set: weight, reps, set score and workout date
- <a id="us-9-ac-2"></a>**US-9.AC-2** `source: brief`
  - **Given** a user's only sets of squat are 100 kg × 5 (score 500) and 80 kg × 8 (score 640)
  - **When** the PR dashboard is shown
  - **Then** the squat PR is 80 kg × 8 (640) ([BR-2](#br-2))
- <a id="us-9-ac-3"></a>**US-9.AC-3** `source: inferred`
  - **Given** two sets with the same highest set score
  - **When** the PR is determined
  - **Then** the earlier set is the PR (earliest workout date/time, then lowest set number) ([BR-2](#br-2))
- <a id="us-9-ac-4"></a>**US-9.AC-4** `source: brief`
  - **Given** the PR set of an exercise is edited or its workout deleted
  - **When** the dashboard is next shown
  - **Then** the PR is recalculated from the remaining data; an exercise with no remaining sets is not listed
- <a id="us-9-ac-5"></a>**US-9.AC-5** `source: inferred`
  - **Given** the PR dashboard
  - **When** it opens
  - **Then** exercises are sorted alphabetically and can be filtered by main muscle group

### <a id="us-10"></a>US-10: Edit a past workout
- **Covers:** [BRF-001/CAP-7](BRF-001.md#cap-7)
- **Priority:** must
- **Story:** As a lifter, I want to correct a workout I logged, so that typos don't corrupt my history and PRs.

**Acceptance criteria**
- <a id="us-10-ac-1"></a>**US-10.AC-1** `source: brief`
  - **Given** a saved workout
  - **When** the user changes its date/time, adds or removes exercises, or adds, removes or changes sets, and saves
  - **Then** the changes are stored, with the same validation as [US-4.AC-4](#us-4-ac-4) to [US-4.AC-6](#us-4-ac-6) [US-4.AC-9](#us-4-ac-9), [US-4.AC-10](#us-4-ac-10) and [US-4.AC-11](#us-4-ac-11)
- <a id="us-10-ac-2"></a>**US-10.AC-2** `source: brief`
  - **Given** an edited workout is saved
  - **When** the calendar, PR dashboard or previous performance is next shown
  - **Then** they reflect the edited data ([US-8.AC-5](#us-8-ac-5), [US-9.AC-4](#us-9-ac-4))
- <a id="us-10-ac-3"></a>**US-10.AC-3** `source: inferred`
  - **Given** a workout being edited
  - **When** the user removes its last exercise
  - **Then** saving is blocked and the user is offered to delete the workout instead ([US-11](#us-11))

### <a id="us-11"></a>US-11: Delete a workout
- **Covers:** [BRF-001/CAP-7](BRF-001.md#cap-7)
- **Priority:** must
- **Story:** As a lifter, I want to delete a workout logged by mistake, so that it doesn't affect my history.

**Acceptance criteria**
- <a id="us-11-ac-1"></a>**US-11.AC-1** `source: brief`
  - **Given** a saved workout
  - **When** the user confirms deletion
  - **Then** it no longer appears anywhere: calendar, workout lists, PRs, previous performance
- <a id="us-11-ac-2"></a>**US-11.AC-2** `source: inferred`
  - **Given** the user chooses "Delete workout"
  - **When** the action is triggered
  - **Then** a confirmation dialog showing the workout's date is required before deletion

## 5. Business rules
| ID | Rule | Applies to |
|---|---|---|
| <a id="br-1"></a>BR-1 | Set score = weight (kg) × reps. | [US-9](#us-9) |
| <a id="br-2"></a>BR-2 | PR of an exercise = the user's set with the highest set score for that exercise, over all their workouts. Ties: earliest workout date/time, then lowest set number. | [US-9](#us-9) |
| <a id="br-3"></a>BR-3 | Previous performance of exercise X for a workout dated D = the sets of X in the user's latest workout dated before D that contains X, excluding the workout itself. | [US-5](#us-5) |
| <a id="br-4"></a>BR-4 | Reps: whole number 1–100. Weight: number > 0 and ≤ 1000 kg, max 2 decimals. *(proposed)* | [US-4](#us-4), [US-10](#us-10) |
| <a id="br-5"></a>BR-5 | Calendar colours and dot order (fixed): chest, back, legs, shoulders, arms, core — one distinct colour each, colour-blind-safe palette chosen in Design. | [US-8](#us-8) |
| <a id="br-6"></a>BR-6 | A custom exercise is visible only to its creator. Exercise names are unique per user across catalogue + that user's custom exercises. Two names are the same if they are equal after removing leading and trailing whitespace and ignoring letter case; whitespace inside a name is compared as it is (not collapsed). A custom exercise's name is saved and shown without leading and trailing whitespace; a name that is empty after that counts as missing. | [US-6](#us-6), [US-7](#us-7) |
| <a id="br-7"></a>BR-7 | A workout has ≥ 1 workout exercise; a workout exercise has ≥ 1 set. | [US-4](#us-4), [US-10](#us-10) |
| <a id="br-8"></a>BR-8 | An exercise appears at most once per workout. | [US-4](#us-4), [US-10](#us-10) |
| <a id="br-9"></a>BR-9 | Calendar, PRs and previous performance are always derived from current workout data, never from stored snapshots. | [US-5](#us-5), [US-8](#us-8), [US-9](#us-9) |
| <a id="br-10"></a>BR-10 | A workout's date/time may be any moment up to the current time; never in the future. | [US-4](#us-4), [US-10](#us-10) |
| <a id="br-11"></a>BR-11 | A workout has at most 40 workout exercises; a workout exercise has at most 50 sets. | [US-4](#us-4), [US-10](#us-10) |

## 6. Non-functional requirements
<!-- All NFRs are AI proposals; accepted via the Approval checklist. -->
| ID | Category | Requirement | Threshold | Verification |
|---|---|---|---|---|
| <a id="nfr-1"></a>NFR-1 | performance | API response time for all user operations | p95 < 500 ms at expected load: 100 users × 4 workouts/week ([Q-4](#q-4)) | Load test |
| <a id="nfr-2"></a>NFR-2 | security | Auth via managed identity service; HTTPS only; every API call authorised against the owning user | 0 cross-user data access in tests ([US-2.AC-4](#us-2-ac-4), [US-7.AC-2](#us-7-ac-2)) | Automated isolation tests + security review |
| <a id="nfr-3"></a>NFR-3 | privacy | All user data stored and processed in AWS eu-central-1; privacy notice versioned and acceptance recorded | 100% of resources in eu-central-1 | Infrastructure review |
| <a id="nfr-4"></a>NFR-4 | cost | AWS running cost | ≤ $10 / month at 100 users × 4 workouts/week ([Q-4](#q-4)); budget alert at 80% | AWS Budgets + monthly Cost Explorer review |
| <a id="nfr-5"></a>NFR-5 | availability | Backend availability | ≥ 99.5% monthly | AWS monitoring |
| <a id="nfr-6"></a>NFR-6 | compatibility | Supported clients | Android 8.0+, iOS 16+; latest 2 versions of Chrome, Safari, Firefox, Edge | Device/browser test matrix |
| <a id="nfr-7"></a>NFR-7 | accessibility | Web app meets WCAG 2.1 AA; mobile touch targets ≥ 48 dp; calendar dots distinguishable without colour (legend + labels in day view) | WCAG 2.1 AA | Automated a11y scan + manual review |
| <a id="nfr-8"></a>NFR-8 | observability | Errors logged with request id and user id (no passwords or tokens in logs) | 100% of 5xx errors logged | Log review in test |
| <a id="nfr-9"></a>NFR-9 | data structure | All workout data retrievable per user as structured JSON via the API (future AI service, BRF-001 §7) | Contract covers every glossary entity | API contract review in Design |
| <a id="nfr-10"></a>NFR-10 | localisation | UI in English; dates and times in the device's locale and time zone | — | Manual test |

## 7. Out of scope
- Social sign-in (Google, Apple) ([Q-1](#q-1)).
- AI suggestions, routines/templates, cardio/timed/bodyweight-only exercises, offline logging, social features, nutrition/body tracking, wearables (BRF-001 non-goals).
- *(proposed)* Units other than kg.
- *(proposed)* Editing or deleting custom exercises after creation.
- *(proposed)* Self-service data export; GDPR data-access requests are handled manually by email in v1.
- *(proposed)* Changing the account email address.

## 8. Open questions
| ID | Question | Raised by | Affects | Status | Answer |
|---|---|---|---|---|---|
| <a id="q-1"></a>Q-1 | Sign-up/login with email + password only, or also "Sign in with Google / Apple"? (If Google is offered on iOS, Apple sign-in is typically required too.) | Spec agent | [US-1](#us-1), [US-2](#us-2) | answered | Email and password only |
| <a id="q-2"></a>Q-2 | Can a workout be dated in the past (logging later)? In the future? | Spec agent | [US-4](#us-4), [US-10](#us-10) | answered | Past yes, future no |
| <a id="q-3"></a>Q-3 | Who provides the predefined exercise catalogue? Proposal: AI drafts ~60 common exercises with main/secondary groups for PM approval in Design. | Spec agent | [US-6](#us-6) | answered | AI drafts ~60 exercises in Design; PM approves |
| <a id="q-4"></a>Q-4 | Expected v1 usage for the cost and performance targets (e.g. 100 users × 4 workouts/week)? | Spec agent | [NFR-1](#nfr-1), [NFR-4](#nfr-4) | answered | 100 users × 4 workouts/week |
| <a id="q-5"></a>Q-5 | Some exercises (e.g. biceps curl, plank) have no obvious secondary group among the six. Should the secondary group be optional? | Spec agent | [US-6](#us-6), [US-7](#us-7), [BR-6](#br-6) | answered | Yes, optional (BRF-001 updated to v4) |
| <a id="q-6"></a>Q-6 | [US-1.AC-3](#us-1-ac-3) and [US-1.AC-6](#us-1-ac-6) depend on whether the app "was closed" after sign-up. Which events count as closed? Proposal: every event after which the app starts again: the user closes the mobile app, the mobile OS ends it in the background, or the web app's tab is closed or the page is reloaded. | Spec agent | [US-1.AC-3](#us-1-ac-3), [US-1.AC-6](#us-1-ac-6) | answered | As proposed; defined as "App restart" in the glossary |
| <a id="q-7"></a>Q-7 | [US-1.AC-6](#us-1-ac-6) has the user enter the code after opening the app again, but no AC says how they reach the code entry then: login of the pending account fails with the generic error ([US-2.AC-6](#us-2-ac-6)), and signing up again with the same email offers only "Log in" and "Forgot password" ([US-1.AC-5](#us-1-ac-5)). How does the user reach it? Options: (1) the login screen offers "Verify your email", which asks for the email and the code; (2) signing up again with the email of a pending account sends a new code and opens the code entry; (3) code entry stays open only while the app is open, and the edge case is that the code entered earlier is not lost (then [US-1.AC-6](#us-1-ac-6) changes). | Spec agent | [US-1.AC-6](#us-1-ac-6), [US-1.AC-5](#us-1-ac-5), [US-2.AC-6](#us-2-ac-6) | answered | (1): the login screen offers "Verify your email", which asks for the email and the 6-digit code and lets the user ask for a new code; it never reveals whether an email has an account ([US-1.AC-7](#us-1-ac-7) … [US-1.AC-10](#us-1-ac-10)) |
| <a id="q-8"></a>Q-8 | [BR-6](#br-6) ignores leading and trailing spaces when comparing exercise names. Is the name also saved and shown without them? It matters for the picker ([US-6.AC-1](#us-6-ac-1)), the alphabetical PR dashboard ([US-9.AC-5](#us-9-ac-5)), where a leading space would sort first, and a name of only spaces. Options: (1) the name is saved and shown without leading and trailing spaces, and a name that is empty after that is blocked like a missing name; (2) the name is saved and shown exactly as typed. Proposal: (1). | Spec agent | [BR-6](#br-6), [US-7.AC-1](#us-7-ac-1), [US-7.AC-5](#us-7-ac-5), [US-6.AC-1](#us-6-ac-1), [US-9.AC-5](#us-9-ac-5) | answered | (1) ([US-7.AC-8](#us-7-ac-8), [US-7.AC-9](#us-7-ac-9)); "spaces" means all whitespace, both when comparing names and when trimming the saved name (glossary "Whitespace", [BR-6](#br-6)) |
| <a id="q-9"></a>Q-9 | [US-1.AC-11](#us-1-ac-11) covers asking for a new code on the code entry shown after sign-up, but no AC says that screen offers it; only "Verify your email" does ([US-1.AC-7](#us-1-ac-7), [US-1.AC-8](#us-1-ac-8)). Does the code entry shown after sign-up offer to send a new code? | Test design agent (noticed while updating TST-001) | [US-1.AC-3](#us-1-ac-3), [US-1.AC-11](#us-1-ac-11) | answered | Yes (PM, 2026-11-30): it sends a new 6-digit code to the pending account and shows a confirmation; the newest code verifies the account, and with no app restart the user is logged in ([US-1.AC-12](#us-1-ac-12), [US-1.AC-13](#us-1-ac-13)); too many attempts: [US-1.AC-11](#us-1-ac-11) |

## 9. Approval checklist
- [x] Coverage table complete and correct
- [x] All `source: inferred` ACs reviewed and accepted: [US-1.AC-3](#us-1-ac-3), [US-1.AC-4](#us-1-ac-4), [US-1.AC-5](#us-1-ac-5), [US-2.AC-2](#us-2-ac-2), [US-2.AC-5](#us-2-ac-5), [US-3.AC-2](#us-3-ac-2), [US-3.AC-3](#us-3-ac-3), [US-4.AC-2](#us-4-ac-2), [US-4.AC-4](#us-4-ac-4), [US-4.AC-5](#us-4-ac-5), [US-4.AC-6](#us-4-ac-6), [US-4.AC-7](#us-4-ac-7), [US-5.AC-2](#us-5-ac-2), [US-5.AC-3](#us-5-ac-3), [US-5.AC-4](#us-5-ac-4), [US-6.AC-2](#us-6-ac-2), [US-7.AC-3](#us-7-ac-3), [US-7.AC-4](#us-7-ac-4), [US-8.AC-3](#us-8-ac-3), [US-8.AC-4](#us-8-ac-4), [US-9.AC-3](#us-9-ac-3), [US-9.AC-5](#us-9-ac-5), [US-10.AC-3](#us-10-ac-3), [US-11.AC-2](#us-11-ac-2)
- [x] Business rules and NFRs (all proposed) accepted
- [x] Out of scope agreed
- [x] No open questions remain

## Changelog
| Version | Date | Author | Change |
|---|---|---|---|
| 1 | 2026-11-19 | AI (spec agent) | Initial draft from BRF-001 v3 |
| 2 | 2026-11-19 | AI (spec agent) | Applied answers [Q-1](#q-1)..[Q-5](#q-5): email-only sign-in, past-dated workouts ([US-4.AC-8](#us-4-ac-8)/9, [BR-10](#br-10)), PM-approved catalogue ([US-6.AC-4](#us-6-ac-4)), usage target in [NFR-1](#nfr-1)/4, optional secondary group ([US-7.AC-5](#us-7-ac-5)); parent → BRF-001 v4 |
| 3 | 2026-11-19 | AI (design agent) | Workout size limits accepted by PM (answer to [DES-001/Q-3](DES-001.md#q-3)): [BR-11](#br-11), [US-4.AC-10](#us-4-ac-10), [US-4.AC-11](#us-4-ac-11); v2 was approved on 2026-11-19 by Tiberiu (PM) |
| 4 | 2026-11-20 | AI (test agent) | [US-2.AC-6](#us-2-ac-6): login of an unverified account fails with the generic error (PM answer to TST-001 Q-1); v3 was approved on 2026-11-20 by Tiberiu (PM) |
| 5 | 2026-11-30 | AI (spec agent) | PM answer to [DES-001/Q-7](DES-001.md#q-7) (from PLAN-001/TASK-39 question Q-TASK-39-1), option (1): new [US-1.AC-6](#us-1-ac-6), after an app restart between sign-up and entering the code, the account is verified and the login screen is shown instead of logging the user in; [US-1.AC-3](#us-1-ac-3) now applies when there was no app restart. PM answers to [Q-6](#q-6) (glossary term "App restart") and [Q-7](#q-7) ("Verify your email" on the login screen: [US-1.AC-7](#us-1-ac-7) … [US-1.AC-10](#us-1-ac-10), without revealing whether an email has an account); edge cases under [US-1](#us-1) updated. PM answer to PLAN-001/TASK-11 question Q-TASK-11-2: [BR-6](#br-6) also ignores leading and trailing spaces when comparing exercise names, inner spaces are not collapsed; new [US-7.AC-6](#us-7-ac-6) and [US-7.AC-7](#us-7-ac-7), edge cases added under [US-7](#us-7); PM answer to [Q-8](#q-8), option (1): the name is saved and shown without leading and trailing whitespace and a name empty after that is blocked ([US-7.AC-8](#us-7-ac-8), [US-7.AC-9](#us-7-ac-9)); PM decision that "spaces" means all whitespace, for comparing and for trimming (glossary "Whitespace", [BR-6](#br-6)); edge cases under [US-7](#us-7) updated. PM answer to [DES-001/Q-8](DES-001.md#q-8), option (1): too many attempts at entering codes, asking for new codes or logging in show an error that says so and to try again later, without verifying an account or logging the user in, and without revealing in "Verify your email" whether the email has an account ([US-1.AC-11](#us-1-ac-11), [US-2.AC-7](#us-2-ac-7)); the message text is a UI string; edge cases under [US-1](#us-1) and [US-2](#us-2) updated. PM extension of that answer: the login error for too many attempts is the same for every email ([US-2.AC-7](#us-2-ac-7)), and the rule also applies to password reset, without changing the password or revealing whether the email has an account ([US-2.AC-8](#us-2-ac-8)); edge cases under [US-2](#us-2) updated. PM answer to [Q-9](#q-9) (raised from a point the test design agent noticed): the code entry shown after sign-up also offers to send a new code ([US-1.AC-12](#us-1-ac-12)), and the newest code verifies the account and logs the user in when there was no app restart ([US-1.AC-13](#us-1-ac-13)); edge cases under [US-1](#us-1) updated; v4 was approved on 2026-11-20 by Tiberiu (PM) |
| 6 | 2026-12-10 | Claude (chat), for the PM | FLC-014 (small_change), PM's choice of option 1: [US-1.AC-9](#us-1-ac-9) and [US-1.AC-10](#us-1-ac-10) show one error, "the code is wrong or has expired", with the offer to send a new code. Evidence: on the dev pool, ConfirmSignUp answers ExpiredCodeException for a verified and an unknown email (deploy run 48616118317, TC-1.9.1), the same answer as for an expired code, so AC-9 and the separate expired-code error of AC-10 could not both hold. v5 was approved on 2026-12-01 by Tiberiu (PM) |
| 7 | 2026-12-11 | Claude (chat), for the PM | FLC-017 (small_change), PM's choice of option 1: [US-1.AC-8](#us-1-ac-8) no longer says a new code is emailed only to a pending account: it may also reach a verified account, where it changes nothing; an email without an account never gets one. Evidence: TC-1.8.3 fails on every deploy run since 2026-12-07 because a code is stored for verified.user@example.com after "send a new code"; the dev code catcher logged no error (2026-12-11, 3 hours: 306 sign-up, 60 resend, 19 reset codes stored), and AWS documents that with "prevent user existence errors" on, Cognito sends a confirmation code to an existing user's email. v6 was approved on 2026-12-10 by Tiberiu Gradinariu (PM), through FLC-014 |
