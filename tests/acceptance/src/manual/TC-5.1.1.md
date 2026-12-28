# TST-003 TC-5.1.1 fiare.app is registered in the product's AWS account with auto-renew on

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-003/US-5.AC-1. No executable test exists or is needed.
Held by PLAN-003/TASK-6 (human task).

## Given
fiare.app registered.

## When
The PM looks at its registration in the product's AWS account.

## Then
The account holds the registration of fiare.app and its DNS in Route 53, and auto-renew is on.

## Evidence to attach
- A screenshot of Route 53 registered domains showing fiare.app, its expiry and "auto renew" on.
- A screenshot of the Route 53 hosted zone fiare.app (its name servers match the domain's).
No real personal address or data in the evidence: hide the PM's own mailbox address and any user's address in screenshots
and headers (show only the domain), and never paste a password, code or token.

## Steps
1. Sign in to the product's AWS account.
2. Open Route 53, registered domains, and open fiare.app. Read the auto-renew setting and the expiry date.
3. Open hosted zones and check that fiare.app has a zone and that the domain's name servers are the zone's.
4. Take the screenshots.

## Record
Read from the AWS account by Claude Code on 2026-12-22 through the AWS API; the PM checks it in the console.

| Check | Result |
|---|---|
| fiare.app is in this account's registered domains | yes, registered 2026-12-21, status active |
| DNS is the Route 53 hosted zone | yes, the domain's four name servers are those of the zone `fiare.app` |
| Auto-renew is on | yes |
| Expiry date | 2027-12-21 |

## Result
Where the PM records it: this file (Outputs table of the TASK-6 runbook: "Sign-off of TC-5.1.1").

- Result (confirmed / not confirmed): 
- PM name: 
- Date: 
