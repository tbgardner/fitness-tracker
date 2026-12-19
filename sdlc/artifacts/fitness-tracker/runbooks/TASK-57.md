# PLAN-001/TASK-57 — runbook: store accounts and signing credentials

Executor: human (Tiberiu). Blocks TASK-58 (store releases with fastlane) and TASK-63 (submission and launch).
Definition of done (PLAN-001): both accounts active, app records created; secrets available only to the release workflow.
Architecture: ARCH-001 D-10 (signed builds uploaded by fastlane from GitHub Actions; Android uses Play App Signing), D-12
(public repository: nothing secret committed or printed in a log).

Written after the fact (LESSONS L-011): TASK-57 was confirmed without a runbook, and TASK-58 had to ask which secrets and
environment it had created (Q-TASK-58-1, Q-TASK-58-2). The names below are the answers to those questions.

## Outputs (exact names: TASK-58's `release.yml` and `fastlane/` read them)

| What | Name | Where |
|---|---|---|
| GitHub environment | `release` (deployment tags `v*` only) | repository settings → Environments |
| Android app | `io.github.tbgardner.fitness` | Google Play Console |
| iOS App ID and app | `io.github.tbgardner.fitness` | Apple developer portal, App Store Connect |
| Upload keystore, base64 | `ANDROID_UPLOAD_KEYSTORE_BASE64` | secret of environment `release` |
| Keystore password | `ANDROID_UPLOAD_KEYSTORE_PASSWORD` | secret of environment `release` |
| Key alias | `ANDROID_UPLOAD_KEY_ALIAS` (value `upload`) | secret of environment `release` |
| Key password | `ANDROID_UPLOAD_KEY_PASSWORD` | secret of environment `release` |
| Play service account key (whole JSON) | `PLAY_SERVICE_ACCOUNT_JSON` | secret of environment `release` |
| Apple Distribution certificate (.p12), base64 | `IOS_DISTRIBUTION_CERTIFICATE_BASE64` | secret of environment `release` |
| Its export password | `IOS_DISTRIBUTION_CERTIFICATE_PASSWORD` | secret of environment `release` |
| App Store provisioning profile, base64 | `IOS_PROVISIONING_PROFILE_BASE64` | secret of environment `release` |
| Apple team id | `IOS_TEAM_ID` | secret of environment `release` |
| App Store Connect API key id | `APP_STORE_CONNECT_KEY_ID` | secret of environment `release` |
| Its issuer id | `APP_STORE_CONNECT_ISSUER_ID` | secret of environment `release` |
| The key's `.p8` text, pasted as is (not base64) | `APP_STORE_CONNECT_KEY` | secret of environment `release` |

iOS signing: a distribution certificate and a provisioning profile stored as secrets (not fastlane match, not Xcode
automatic signing).

## A. GitHub (~5 min)
1. Settings → Environments → **New environment** `release`.
2. Deployment branches and tags → **Selected branches and tags** → add the tag rule `v*` (the release workflow runs on
   tags `vX.Y.Z`). Optional: yourself as required reviewer, as for `prod`.
3. Every secret below goes into this environment, never into repository secrets.

## B. Google Play (~1 h, plus account verification)
1. Create the Google Play developer account ($25 once) and finish its identity verification.
2. Play Console → **Create app** with package `io.github.tbgardner.fitness`. Leave Play App Signing on (the default):
   Google keeps the app signing key; yours is only the upload key.
3. Create the upload key on the Mac:
   ```bash
   keytool -genkeypair -v -keystore upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   base64 -i upload.jks | pbcopy      # → ANDROID_UPLOAD_KEYSTORE_BASE64
   ```
   Secrets: the keystore, its password, alias `upload`, the key password.
4. Google Cloud console: create a project (or use one), a **service account** in it, and a **JSON key** for it. Play
   Console → Users and permissions → invite the service account's email with release permissions for this app.
   Secret: `PLAY_SERVICE_ACCOUNT_JSON` = the whole JSON file.
5. **First upload by hand:** upload one signed AAB to the internal testing track in Play Console. Google's upload API
   doesn't accept a new app's first build, so fastlane fails until this is done.

## C. Apple (~1 h, plus enrolment)
1. Enrol in the Apple Developer Program ($99/year); wait for it to be active.
2. Developer portal → Identifiers → register the App ID `io.github.tbgardner.fitness`. App Store Connect → Apps → new app
   with that bundle id.
3. Distribution certificate: Keychain Access → Certificate Assistant → *Request a Certificate From a Certificate
   Authority* (save to disk). Portal → Certificates → **Apple Distribution** → upload the request, download the
   certificate, open it, then export it from Keychain as a `.p12` with a password.
   ```bash
   base64 -i distribution.p12 | pbcopy      # → IOS_DISTRIBUTION_CERTIFICATE_BASE64
   ```
4. Portal → Profiles → **App Store Connect** distribution profile for the App ID and that certificate; download it.
   ```bash
   base64 -i *.mobileprovision | pbcopy     # → IOS_PROVISIONING_PROFILE_BASE64
   ```
5. `IOS_TEAM_ID`: portal → Membership details.
6. App Store Connect → Users and Access → Integrations → App Store Connect API → generate a key with the **App Manager**
   role. Note the key id and the issuer id; download the `.p8` (only possible once) and paste its text as
   `APP_STORE_CONNECT_KEY`.

## D. Keep and clean up
- Store `upload.jks`, the `.p12`, the `.p8`, the service-account JSON and all passwords in your password manager.
  Losing the upload key means asking Google to reset it; losing the `.p8` means making a new API key.
- Then delete them from Downloads and the Desktop. Nothing of this goes into the repository.

## Done when
- Every row of *Outputs* exists with exactly that name.
- The first AAB is in Play internal testing (B5).
- Confirm with `sdlc/run confirm TASK-57 --minutes M`. (Already confirmed on 2026-12-12 before this runbook existed:
  check the list again before TASK-58's first tagged release.)
