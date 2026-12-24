# TST-003 TC-2.3.1 the privacy-policy URL of both store records is https://fiare.app/privacy

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-2.AC-3. No executable test exists or is needed.
Held by PLAN-003/TASK-30 (human task).

## Given
The app's records in the Google Play Console and in App Store Connect, after the PM set the privacy-policy URL as a human task of this Brief and saved it without submitting anything.

## When
The PM reads the privacy-policy URL of each.

## Then
It is https://fiare.app/privacy in both.

## Evidence to attach
- A screenshot of the privacy-policy URL field in the Google Play Console, with the saved state visible.
- A screenshot of the privacy-policy URL field in App Store Connect, with the saved state visible.
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Open the app's record in the Google Play Console and find the privacy-policy URL.
2. Open the app's record in App Store Connect and find the privacy-policy URL.
3. Compare each, character by character, with https://fiare.app/privacy. Check that nothing was submitted for review.
4. Take the screenshots.

## Record
Evidence, from Tiberiu's screenshots of 2026-12-24:
- App Store Connect, App Privacy page: [evidence/TC-2.3.1-app-store-connect-2026-12-24.png](evidence/TC-2.3.1-app-store-connect-2026-12-24.png). The version shows as "1.0 Prepare for Submission".
- Google Play Console, the "App content" change "Set Privacy policy URL": [evidence/TC-2.3.1-play-console-2026-12-24.png](evidence/TC-2.3.1-play-console-2026-12-24.png). It is saved only: Publishing overview lists it under "Changes not yet submitted for review", see [evidence/TASK-30-play-publishing-overview-2026-12-24.jpg](evidence/TASK-30-play-publishing-overview-2026-12-24.jpg).

| Store | URL read | Is https://fiare.app/privacy |
|---|---|---|
| Google Play Console | https://fiare.app/privacy | yes |
| App Store Connect | https://fiare.app/privacy | yes |

## Result
Where the PM records it: this file (Outputs table of the TASK-30 runbook: "Sign-off of TC-2.3.1").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-24
