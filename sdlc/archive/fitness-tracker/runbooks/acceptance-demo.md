# Acceptance demo: trying fitness-tracker by hand on dev

How a person (the PM, the tech lead, a tester) tries the product on the three clients against the dev stack. This is the
demo script of step 7 (acceptance, `sdlc/agents/acceptance.md`). Part A sets up once. Part B has one check-through per
milestone; an acceptance report (`ACC-001-MS-n`) names its part in `demo.sections` and records what was tried in
`pm_signoff.notes`. Each step names the acceptance criteria it shows (CP-001). The automated cases (TST-001) stay the
proof; this script is for seeing the product and judging what the cases can't, such as wording, layout and how it feels.

Written 2026-12-10 for PLAN-001 v28, from CP-001, ARCH-001 §10 and the code on `main`.

## Part A: set up

### A0. What you need

Only the tools you install yourself. Gradle, Kotlin, Compose and the other libraries come with the build (the Gradle
wrapper fetches them). The versions below follow files in the repository: when those change, check this list.

| For | Tool | Version | Check | Follows |
|---|---|---|---|---|
| Android and iOS builds | JDK | 21 | `java -version` | `JAVA_VERSION` in `.github/workflows/deploy.yml` |
| iOS (A4) | Xcode, the full app | 26.4 or later | `xcodebuild -version` | `kotlin` in `gradle/libs.versions.toml` (2.4.21 on 2026-12-10). A newer Xcode than Kotlin was tested with builds with a warning; if a new Xcode breaks the build, the fix is a newer Kotlin |
| Android (A3) | Android Studio, SDK platform and an emulator image | the SDK platform of `android-compileSdk`; an emulator or phone at or above `android-minSdk` | Android Studio → SDK Manager | `android-compileSdk` (36) and `android-minSdk` (26) in `gradle/libs.versions.toml` |
| Web (A2) | Browser | a current Chrome, Firefox or Safari | | The web app is WebAssembly; old browsers don't run it |
| Codes (A5), dev values (A1) | AWS CLI v2 with credentials for the account; GitHub CLI `gh`, signed in | any current | `aws --version`, `gh auth status` | |

### A1. The dev stack's values

The apps need four values of the stack `fitness-dev` (eu-central-1). Either:

- **From the last deployment** (no AWS access needed). Every deploy of `main` uploads them as the artifact `dev-stack`:
  ```bash
  RUN=$(gh run list --workflow deploy.yml --branch main -L 1 --json databaseId -q '.[0].databaseId')
  gh run download "$RUN" -n dev-stack -D .sdlc/dev-stack && cat .sdlc/dev-stack/dev-stack.json
  ```
  It holds `userPoolId`, `mobileAppClientId`, `webAppClientId`, `apiUrl` and `webAppUrl`. `.sdlc/` is gitignored.
- **From CloudFormation**, with AWS credentials for the account:
  ```bash
  aws cloudformation describe-stacks --region eu-central-1 --stack-name fitness-dev --query 'Stacks[0].Outputs'
  ```
  The outputs are `UserPoolId`, `MobileAppClientId`, `WebAppClientId`, `ApiUrl` and `WebAppUrl`.

None of them is a secret (the apps ship them), but keep them out of public issues anyway.

### A2. The web app

Open `webAppUrl` in a desktop browser. It is the build that the last deployment of `main` put on dev; there is nothing to
build. To try a phone-sized layout, use the browser's device toolbar.

### A3. The Android app

Needs Android Studio (or the Android SDK) and an emulator or a phone with USB debugging.

1. Put the values in `~/.gradle/gradle.properties` (never in the repository):
   ```properties
   fitness.userPoolId=<userPoolId>
   fitness.appClientId=<mobileAppClientId>
   fitness.apiUrl=<apiUrl>
   fitness.webUrl=<webAppUrl>
   ```
   `fitness.appClientId` is the **mobile** app client. `fitness.webUrl` is where the "Read the notice" link points.
2. Start the emulator (or plug in the phone), then from the repository root: `./gradlew :app:installDebug`.
3. Open "fitness-tracker" on the device. Rebuild after `git pull` to try newer code: the app is built from your checkout,
   not from what is deployed.

### A4. The iOS app

Needs macOS with the **full Xcode app**, not only the Command Line Tools. If `xcodebuild -version` fails, install Xcode
from the App Store, then `sudo xcode-select -s /Applications/Xcode.app/Contents/Developer`.

1. The same `~/.gradle/gradle.properties` as A3. The Xcode build runs Gradle, which reads them.
2. Open `iosApp/iosApp.xcodeproj`, choose the `iosApp` scheme and an iPhone simulator, and Run.

### A5. Accounts and codes

Dev sends **no email**. Its code catcher (ARCH-001 §10) stores the verification and password-reset codes of `@example.com`
addresses in the DynamoDB table `fitness-test-codes-dev` for 24 hours, and drops every other address's code. So:

- **Sign up only with `@example.com` addresses**, a new one for each run, for example `tibi+ms1-01@example.com`. A real
  address can sign up but never gets a code, so it can never be verified.
- **Read the newest code** with AWS credentials for the account:
  ```bash
  EMAIL='tibi+ms1-01@example.com'   # lower case
  KIND=VERIFY                       # or RESET for a password reset
  aws dynamodb query --region eu-central-1 --table-name fitness-test-codes-dev \
    --key-condition-expression 'PK = :e AND begins_with(SK, :k)' \
    --expression-attribute-values "{\":e\":{\"S\":\"$EMAIL\"},\":k\":{\"S\":\"$KIND#\"}}" \
    --no-scan-index-forward --max-items 1 --query 'Items[0].code.S' --output text
  ```
  Or in the AWS console: DynamoDB → Tables → `fitness-test-codes-dev` → Explore items → Query, partition key = the
  address in lower case; the newest sort key (`VERIFY#…` or `RESET#…`) holds the newest code.
- **Clean up** by deleting the account in the app (MS-4, Profile → Delete account). The automated tests delete their own
  accounts; accounts made by hand stay until someone deletes them.
- The "too many attempts" checks (US-1.AC-11, US-2.AC-7, US-2.AC-8) lock that address for a while. Use a separate address
  for them, last.

### A6. What to note

For each step: the client, pass or not, and anything that surprised you. A step that doesn't match its acceptance
criterion is an issue for the acceptance report (`issues`); the PM classifies it as `bug` or `proposal_change`. Screenshots
help: on Android and iOS the simulator's screenshot button, in the browser the OS screenshot.

## Part B: check-through per milestone

Do each milestone on all three clients unless a step says otherwise. Steps marked *(inferred)* show acceptance criteria
the Change proposal inferred rather than took from the Brief: the PM's reaction to them is the most useful note.

### MS-1: Walking skeleton (sign up, log in, profile)

1. Open the app. The login screen is shown with "Log in", "Sign up" and "Verify your email".
2. Sign up: choose "Sign up", enter a new `@example.com` address and the password `Lift2026`, and **don't** tick the
   privacy notice. Submit: blocked, and the checkbox is highlighted (US-1.AC-2).
3. Enter `short1` as the password and submit: blocked, and the password rule is shown (US-1.AC-4, *inferred*).
4. Enter `Lift2026` again, tick the privacy notice, open "Read the notice" once, and submit: the code entry is shown
   (US-1.AC-1).
5. On the code entry, ask for a new code: a confirmation is shown (US-1.AC-12). Read the **newest** code (A5) and enter
   it: you are logged in and see the signed-in screen with "Log out" (US-1.AC-13, US-1.AC-3, *inferred*).
6. Log out: the login screen is shown. Go back (Android back, browser back): no screen with your data opens (US-2.AC-3).
7. Log in with a wrong password: one generic error that doesn't say which field was wrong (US-2.AC-2, *inferred*). Log in
   with the right one: logged in, with your (still empty) calendar and PRs and your profile (US-2.AC-1).
8. Sign up again with the same address: no second account, and "Log in" and "Forgot password" are offered (US-1.AC-5,
   *inferred*).
9. Forgot password: request a reset for your address, read the `RESET` code (A5), enter it with a new password
   `Lift2027`, then log in with it (US-2.AC-5, *inferred*).
10. Verify after a restart: sign up with a second new address, close the app at the code entry (on the web, close the
    tab), open it again, choose "Verify your email", and enter the address and its code: the account is verified, the
    login screen is shown and you are **not** logged in (US-1.AC-6, US-1.AC-7). Then log in with it.
11. "Verify your email" with an address that has no account, then with your verified address: asking for a new code shows
    the same confirmation each time, and entering `000000` shows the same wrong-code error each time (US-1.AC-8,
    US-1.AC-9).
12. Last, with a third address: enter wrong codes until the "too many attempts" error shows (US-1.AC-11), and log in with
    a wrong password until it shows (US-2.AC-7).

### MS-2: Logging workouts

Logged in with a verified account from MS-1.

1. Start a new workout: its date and time default to now, in your time zone (US-4.AC-2, *inferred*).
2. Open the exercise picker: catalogue exercises (about 60, every main muscle group) with their main muscle group
   (US-6.AC-1, US-6.AC-4). Type `press`, then pick a muscle-group filter: only matching exercises are listed (US-6.AC-2).
   Open an exercise's details: main and, if set, secondary muscle group (US-6.AC-3).
3. Add Barbell Bench Press with three sets: 10 × 60, 8 × 62.5, 6 × 65. Try reps `0` and weight `-5`: the field shows an
   error and the workout can't be saved (US-4.AC-4, *inferred*).
4. Try to save a workout with no exercise, and one with an exercise but no set: blocked, with a message naming what is
   missing (US-4.AC-5, *inferred*).
5. Add Barbell Bench Press again: no second entry; the existing one opens for more sets (US-4.AC-6, *inferred*).
6. Set the date to tomorrow: "Workouts can't be dated in the future" (US-4.AC-9). Set it to last week and save: it is
   saved (US-4.AC-8).
7. Reopen it: the sets are numbered 1, 2, 3 in the order entered (US-4.AC-3, *inferred*).
8. Turn off the network (airplane mode; in the browser, the developer tools' offline mode) and save a new workout: an error
   says it was not saved, and everything entered stays on screen (US-4.AC-7, *inferred*). Turn the network on and save.
9. Start another workout today and add Barbell Bench Press: last week's date and sets are shown side by side with the sets
   you enter. Enter four sets: row 4 has an empty previous cell (US-5.AC-1, US-5.AC-2, *inferred*). Add an exercise you
   never logged: "First time logging this exercise" (US-5.AC-3, *inferred*).
10. Create a custom exercise "Landmine Press" (main: shoulders), then one with a secondary group the same as the main
    one: "Secondary muscle group must differ from the main one" (US-7.AC-5, US-7.AC-4, *inferred*). Create
    " bench press ": "An exercise with this name already exists" (US-7.AC-3, US-7.AC-6). The picker lists Landmine Press
    at once (US-7.AC-1).
11. Log in as your second MS-1 account: Landmine Press is not in its picker (US-7.AC-2).

### MS-3: History and PRs

1. Open the calendar: the current month, weeks starting on Monday, previous/next month controls and a colour legend
   (US-8.AC-3, *inferred*).
2. Log a workout today with Barbell Bench Press (chest) and Barbell Row (back): today shows exactly two dots, chest then
   back (US-8.AC-1, US-8.AC-2). Last week's workout from MS-2 shows its dot on its own day.
3. Tap today: its workouts are listed with their exercises, and each opens (US-8.AC-4).
4. Open the PR dashboard: exercises sorted alphabetically, each with its PR set (weight, reps, score, date), and a filter
   by main muscle group (US-9.AC-1, US-9.AC-5, *inferred*). Log Back Squat 100 × 5 and 80 × 8: its PR is 80 kg × 8 (640)
   (US-9.AC-2).
5. Edit a past workout: change a set and save. The calendar, the PR dashboard and previous performance show the change
   (US-10.AC-1, US-10.AC-2, US-8.AC-5, US-9.AC-4). Remove its last exercise: saving is blocked and deleting the workout is
   offered (US-10.AC-3, *inferred*).
6. Delete a workout: a confirmation shows its date (US-11.AC-2, *inferred*). Confirm: it is gone from the calendar, the
   lists, the PRs and previous performance (US-11.AC-1).

### MS-4: Account and privacy

1. On the sign-up form, "Read the notice" opens the published privacy notice (FLC-009).
2. Profile → Delete account: deletion proceeds only after you type your email address (US-3.AC-2, *inferred*). Confirm:
   you are logged out and can't log in again (US-3.AC-1).
3. Log in as your second account: none of the deleted account's workouts or custom exercises show anywhere (US-3.AC-1).
4. US-3.AC-3 (no copy after 30 days, backups and logs included) can't be seen in a demo: its proof is TC-3.3.1 (infra level) in the
   acceptance report.

### MS-5 and MS-6

MS-5 (every NFR measured) is shown by the report's `nfr_checks`, not a demo. MS-6 (store release) gets its demo when its
tasks exist: installing from Google Play, the App Store and the live web address. For a release made with the iOS override (FLC-037),
Part C below is the check the release record needs before the iOS build is promoted.

## Part C: iOS check of a TestFlight build

For a store release made with the iOS end-to-end override (ARCH-001 D-10, FLC-037): the release workflow ran by hand with
`override_ios_e2e`, so no automated end-to-end run proved this iOS build. A person checks the **signed TestFlight build**
on a real iPhone before it is promoted to the App Store, and the result goes into the release record (`REL-NNN`). Until
this is recorded, the iOS build stays in TestFlight. Google Play's internal testing build is not part of this check.

**This build talks to prod, not dev.** The release workflow builds the apps with the newest prod deployment's
configuration (`release.yml`), and prod has no code catcher (ARCH-001 §9): Cognito emails real codes. So:

- Use a **real mailbox you can read**, not `@example.com` (A5 doesn't apply), and a new address or alias for each run,
  for example `tibi+rel-1.0.0@gmail.com`. Not the store reviewer's account.
- Every account you make here is a real prod account: **delete it at the end** (step 9). Its data is real users' data
  as far as prod knows (US-3.AC-3 retention applies).
- Cognito's default email sender sends only a few dozen emails a day per account: don't spend codes on retries.

### C1. Install

1. In App Store Connect → TestFlight, add yourself as an internal tester (once), then install **TestFlight** on the
   iPhone and accept the invitation.
2. Install the build the release run uploaded. Note its **version and build number** (TestFlight → the app → the build),
   the **iPhone model** and the **iOS version** (Settings → General → About). Use the oldest iOS you support if you have
   such a device; otherwise the iOS version you have, and note it.

### C2. Check-through

On the TestFlight build, in this order. Each step names the acceptance criteria it shows; the steps follow Part B, cut
to what the iOS-only failures were about (sign-up, sign-in, storing the session in the Keychain) and one pass through
each milestone.

1. Open the app: the login screen with "Log in", "Sign up" and "Verify your email" (MS-1).
2. Sign up with your address, the password `Lift2026` and the privacy notice ticked; open "Read the notice" once: the
   published notice opens (US-1.AC-1, FLC-009). Enter the emailed code: you are logged in (US-1.AC-3).
3. **Session after a restart (Keychain):** close the app from the app switcher and open it again: you are still logged in
   (ARCH-001 D-11: the tokens are kept in the iOS Keychain). The iOS end-to-end runs failed around signing in and storing
   the session (FLC-030, FLC-033).
4. Log out, then log in again: your (empty) calendar, PRs and profile are shown (US-2.AC-1).
5. Log a workout today with Barbell Bench Press 60 kg × 8 and a custom exercise of your own; save (MS-2: US-4, US-6,
   US-7). Start a second workout with Bench Press: the previous performance shows 60 × 8 (US-5).
6. The calendar shows today's dot(s), and tapping today lists the workout (US-8.AC-1, US-8.AC-4). The PR dashboard shows
   Bench Press 60 kg × 8 (US-9.AC-1).
7. Edit the workout (change a set) and save; then delete it: the calendar and the PRs follow both changes (US-10.AC-1,
   US-11.AC-1).
8. Forgot password: request a reset, enter the emailed code and a new password `Lift2027`, then log in with it (US-2.AC-5).
9. Profile → Delete account: type your address and confirm. You are logged out and can't log in again (US-3.AC-1,
   US-3.AC-2).

Also note anything iOS-specific: layout on this screen size, the keyboard covering a field, Dynamic Type, VoiceOver on
one screen, and dark mode if the phone uses it.

### C3. Record it

In the release record, under `evidence.open_issues`, next to the override reason and the PM's acceptance:

```yaml
- id: iOS-e2e-override
  issue: "No automated iOS end-to-end run for <commit>; released with the override (release run <link>): <reason>"
  manual_check: { runbook: "acceptance-demo.md Part C", build: "1.0.0 (42)", device: "iPhone 13, iOS 18.2",
                  by: "<name>", at: YYYY-MM-DD, result: pass, notes: "" }
  accepted_by_pm: { by: "<name>", at: YYYY-MM-DD }
```

A step that fails: don't promote the iOS build. Note the step and what you saw; it becomes an FLC (bug), and the next
release goes through the gate again. Android and web can still go ahead (D-10 promotes each store by hand).

