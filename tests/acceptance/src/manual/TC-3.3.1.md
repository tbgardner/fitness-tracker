# TST-003 TC-3.3.1 each contact email field of the store records is the contact address

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-3.AC-3. No executable test exists or is needed.
Held by PLAN-003/TASK-30 (human task).

## Given
The app's records in the Google Play Console and in App Store Connect, after the PM set the contact email fields as a human task of this Brief and saved them without submitting anything.

## When
The PM reads each contact email field that users can see.

## Then
Each is the contact address.

## Evidence to attach
- A screenshot of each contact email field in the Google Play Console.
- A screenshot of each contact email field in App Store Connect.
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. List every contact email field users can see in each store record (for example the store listing contact email, the support and marketing fields).
2. Read each one and compare it with the contact address.
3. Take the screenshots.

## Record
Evidence, read by Claude in both consoles on 2026-12-24, for Tiberiu to confirm:
- Google Play Console, "Store listing contact details", which Play shows to users: [evidence/TASK-30-play-contact-details-2026-12-24.jpg](evidence/TASK-30-play-contact-details-2026-12-24.jpg).
- App Store Connect, the version's product page fields: [evidence/TASK-30-app-store-support-url-2026-12-24.jpg](evidence/TASK-30-app-store-support-url-2026-12-24.jpg). They are the support and marketing URLs; no contact email field for users was found in the record. The App Review contact email is for Apple's reviewers only; it is contact@fiare.app too (saved later the same day).

Play has no draft state for the contact details: its only save button is "Save and publish". Tiberiu approved using it, and Play answered "Change published". The app itself is still an unpublished draft, and nothing was sent for review.

| Store | Field | Value read | Is the contact address |
|---|---|---|---|
| Google Play Console | Store listing contact details, email address | contact@fiare.app | yes |
| App Store Connect | none that users can see | not applicable | not applicable |

## Result
Where the PM records it: this file (Outputs table of the TASK-30 runbook: "Sign-off of TC-3.3.1").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-24
