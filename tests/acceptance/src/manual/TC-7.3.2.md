# TST-003 TC-7.3.2 no store record gives a generated address

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-7.AC-3. No executable test exists or is needed.
Held by PLAN-003/TASK-30 (human task).

## Given
The app's records in the Google Play Console and in App Store Connect.

## When
The addresses given to users in them are read at acceptance.

## Then
0 of them are generated addresses ("cloudfront.net" or "execute-api").

## Evidence to attach
- A screenshot of each address field (website, privacy policy, support, marketing and any link in the description) in each store record.
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. List every address a user can see in each store record.
2. Check each for "cloudfront.net" or "execute-api".
3. Take the screenshots and write the count.

## Record
| Store | Addresses read | Generated addresses found |
|---|---|---|
| Google Play Console | | |
| App Store Connect | | |

Total generated addresses (must be 0): 

## Result
Where the PM records it: this file (Outputs table of the TASK-30 runbook: "Sign-off of TC-7.3.2").

- Result (confirmed / not confirmed): 
- PM name: 
- Date: 
