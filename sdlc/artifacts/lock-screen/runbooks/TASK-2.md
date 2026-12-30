# PLAN-009/TASK-2 — runbook: create the identifier and the profile of the iPhone extension

Executor: human (Tiberiu, PM and tech lead), `when: setup`, before any agent starts. About 10 minutes on the Mac. It costs nothing and changes nothing in the App Store.
Definition of done (PLAN-009): the Outputs table is filled in; the secret exists in the environment `release`.

## Why
The card on the iPhone's lock screen is a small second program inside the app. Apple wants an identifier and a signing profile for each program.

## Steps
1. [developer.apple.com/account](https://developer.apple.com/account) → Certificates, Identifiers & Profiles → **Identifiers** → "+" → App IDs → App. Description `Fiare WorkoutView`, Bundle ID **Explicit**: `io.github.tbgardner.fitness.WorkoutView`. Tick no capability. Continue, Register.
2. **Profiles** → "+" → Distribution → **App Store Connect**. App ID: the one of step 1. Certificate: the distribution certificate that the app's profile uses. Name: `Fiare WorkoutView App Store`. Generate and download it.
3. In the folder of the download, on the Mac:
   ```
   base64 -i Fiare_WorkoutView_App_Store.mobileprovision | gh secret set IOS_WIDGET_PROVISIONING_PROFILE_BASE64 --env release --repo tbgardner/fitness-tracker
   ```
   Check the file's name first; the browser may have changed it. Don't commit the file and don't paste it anywhere else.
4. Note the day on which the profile expires, and the app's profile too: both are renewed together.
5. `sdlc/run --plan PLAN-009 confirm TASK-2`. It works only once PR 1095 is merged and the Mac's folder has the newest `main`; before that it says "no Plan file". The step at Apple can be done earlier; Claude then reminds you to run this command.

## Outputs
| What | Name | Where |
|---|---|---|
| Identifier of the extension | `io.github.tbgardner.fitness.WorkoutView` | Apple Developer, Identifiers |
| Distribution profile | `Fiare WorkoutView App Store` | Apple Developer, Profiles |
| The profile, base64 | `IOS_WIDGET_PROVISIONING_PROFILE_BASE64` | secret of the GitHub environment `release` |
| The extension's profile expires on | 2027-12-13 (steps 1 to 3 done by Tiberiu, 2026-12-30; name, identifier and secret checked from the commands' output) | this table |
| The app's profile expires on | to fill in | this table |
