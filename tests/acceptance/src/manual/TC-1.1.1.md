# TST-002 TC-1.1.1 every screen matches the approved direction-A mockups

Manual case (`manual_reason: human_judgement`). Verifies SPEC-002/US-1.AC-1. No executable test exists or is needed.
Held by PLAN-002/TASK-31 (human task, runbook `sdlc/artifacts/visual-refresh/runbooks/TASK-31.md`).

## Given
The app on Android, on iOS and on the web, signed in as a user with workouts.

## When
The PM opens each of these screens, on each of the three platforms: sign-up, login, verify your email, password reset,
Calendar, log workout, exercise picker, exercise details, create exercise, PRs and Profile.

## Then
Each screen shows the theme's dark background, lime accent, condensed headings and fixed-width numbers, and the PM signs
off that each matches the approved direction-A mockups (the boards of UXD-002, canvas "Liftbook UX design (UXD-002)").

## Evidence to attach
- The screenshot evidence of the latest browser, Android and iOS e2e runs on `main` (pipeline outputs, one screenshot per case).
- The direction-A boards of UXD-002 (`mockups` in the UXD-002 header): Calendar, Log workout, Exercise picker, Exercise details,
  Create exercise, PRs, Profile, Log in, Sign up, Verify your email, Password reset.
- For a screen the e2e runs do not photograph, a screenshot the PM takes on the device or in the browser.

## Steps
1. Download the screenshot evidence of the latest e2e runs on `main`. Note the run links in the table below.
2. For each screen and platform, compare it with its board. Check: dark background, lime accent, condensed upper-case
   headings, fixed-width numbers.
3. Tick the cell. Write a finding for any difference (fixed, or logged as a fast-lane change or issue).

## Record
| Screen | Android | iOS | Web | Finding (and its fix or log) |
|---|---|---|---|---|
| Sign up | | | | |
| Log in | | | | |
| Verify your email | | | | |
| Password reset | | | | |
| Calendar | | | | |
| Log workout | | | | |
| Exercise picker | | | | |
| Exercise details | | | | |
| Create exercise | | | | |
| PRs | | | | |
| Profile | | | | |

E2E run links (browser / Android / iOS): 

## Result
Where the PM records it: this file (Outputs table of `runbooks/TASK-31.md`: "Sign-off of TC-1.1.1").

- Result (signed off / not signed off): 
- PM name: 
- Date: 
