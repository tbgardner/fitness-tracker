# TST-003 TC-4.2.2 the SES daily sending quota is at least 1,000 emails

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-4.AC-2 and CP-003/NFR-2. No executable test exists or is needed.
Held by PLAN-003/TASK-24 (human task).

## Given
The email service that sends prod account emails.

## When
Its daily sending quota is read in the AWS console.

## Then
The quota is at least 1,000 emails per day.

## Evidence to attach
- A screenshot of the SES console's account dashboard (sending limits) in the prod region, showing the 24-hour sending quota and that the account is out of the sandbox.
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Open the AWS console in the product's prod account and the region that sends the emails.
2. Open Amazon SES, account dashboard, and read the sending quota per 24 hours and the production-access status.
3. Take the screenshot.

## Record
Evidence: the quota is the value Tiberiu read on the SES account dashboard on 2026-12-24; production access is from AWS's mail granting it, which Tiberiu shared the same day. No screenshot is attached.

| Check | Value |
|---|---|
| Region | eu-central-1 |
| Production access granted | yes, AWS's mail says the account is out of the SES sandbox in eu-central-1, effective immediately |
| Quota per 24 hours (at least 1,000) | 50,000 |

## Result
Where the PM records it: this file (Outputs table of the TASK-24 runbook: "Sign-off of TC-4.2.2").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-24
