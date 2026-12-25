# TST-003 TC-4.1.2 SPF, DKIM and DMARC pass on an account email

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-4.AC-1 and CP-003/NFR-4. No executable test exists or is needed.
Held by PLAN-003/TASK-31 (human task).

## Given
A sign-up on prod with a new mailbox the tester controls.

## When
The account email arrives and its message headers are read.

## Then
SPF, DKIM and DMARC all show "pass".

## Evidence to attach
- The message headers of the account email (the Authentication-Results lines), with addresses of users hidden or example.com style.
- A screenshot of the mail service's own "authentication" view, if it has one.
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Sign up on prod with the new mailbox.
2. When the email arrives, open its original message source or headers.
3. Find the Authentication-Results (or Received-SPF) lines and read SPF, DKIM and DMARC.
4. Save the lines as evidence.

## Record
Evidence, from Tiberiu's screenshot of 2026-12-25: Gmail's summary of the headers of the sign-up email received at 07:23 (UTC+2), with the recipient hidden: [evidence/TC-4.1.2-headers-2026-12-25.png](evidence/TC-4.1.2-headers-2026-12-25.png).

| Check | Value in the headers | pass |
|---|---|---|
| SPF | PASS, IP 69.169.224.5 | yes |
| DKIM | PASS, domain fiare.app | yes |
| DMARC | PASS | yes |

## Result
Where the PM records it: this file (Outputs table of the TASK-31 runbook: "Sign-off of TC-4.1.2").

- Result (confirmed / not confirmed): confirmed
- PM name: Tiberiu Gradinariu
- Date: 2026-12-25
