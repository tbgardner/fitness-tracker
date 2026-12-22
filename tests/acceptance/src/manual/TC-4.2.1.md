# TST-003 TC-4.2.1 a new address gets its first account email and is verified without a restart

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-4.AC-2. No executable test exists or is needed.
Held by PLAN-003/TASK-31 (human task).

## Given
A visitor on prod with a mailbox the tester controls whose address was never verified with the email service, and no account.

## When
They sign up and, with no app restart, enter the 6-digit code from the account email.

## Then
The email arrives, the account is verified and the user is logged in.

## Evidence to attach
- A screenshot of the received email.
- A screenshot of the app after entering the code, showing the user logged in (the Calendar).
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Use a mailbox whose address was never verified in the SES console (check the identities list first).
2. Sign up in the app on prod.
3. Without closing or restarting the app, read the code from the email and enter it.
4. Check that the user is logged in. Take the screenshots.

## Record
| Check | Result |
|---|---|
| Address was not an SES identity before | |
| Email arrived | |
| Account verified, user logged in, no restart | |

## Result
Where the PM records it: this file (Outputs table of the TASK-31 runbook: "Sign-off of TC-4.2.1").

- Result (confirmed / not confirmed): 
- PM name: 
- Date: 
