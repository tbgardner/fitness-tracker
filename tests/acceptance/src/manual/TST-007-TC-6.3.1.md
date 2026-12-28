# TST-007 TC-6.3.1 the branding in Google's console is shown as published, with https://fiare.app/about as the home page

Manual case (`manual_reason: physical_device_or_service`). Verifies CP-007/US-6.AC-3. No executable test exists or is needed.
Only the PM can open Google's console. Held by a human task of PLAN-007 (after the prod deployment of this change).

## Given
This change is deployed to prod: `https://fiare.app` shows the home page and `https://fiare.app/about` shows the same page.

## When
The PM opens the branding settings in Google's console (Google Auth platform, Branding).

## Then
The branding is shown as published, with `https://fiare.app/about` as the application home page.

## Evidence to attach
- A screenshot of the branding settings, showing the status "published" (not "in testing" or a pending change) and the application home page field with `https://fiare.app/about`.
No real personal address or data in the evidence: hide the PM's own Google account name and address in the screenshot (show only the domain), and never paste a password, code or token.

## Steps
1. After the prod deployment, open `https://fiare.app/about` in a browser and check that the home page is shown at that address.
2. Open Google's console, the project of Fiare's sign-in, then Google Auth platform, Branding.
3. Check that the branding is shown as published, with no unpublished change waiting.
4. Check, character by character, that the application home page is `https://fiare.app/about`. Do not change it.
5. Take the screenshot and save it in `evidence/` as `TST-007-TC-6.3.1-google-branding-<date>.png`.

## Record
| Check | Result |
|---|---|
| `https://fiare.app/about` shows the home page | |
| Branding shown as published | |
| Application home page is `https://fiare.app/about` | |
| Evidence file | |

## Result
Where the PM records it: this file.

- Result (confirmed / not confirmed):
- PM name:
- Date:
