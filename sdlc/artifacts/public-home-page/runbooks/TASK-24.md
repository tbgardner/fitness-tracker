# PLAN-007/TASK-24 — runbook: try the result, deploy to production, look at Google's branding page

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-007): the Outputs table is filled in, the e2e-prod part of the production run is green, and TC-6.3.1 has its screenshot.

## Steps
1. **On dev, on a computer:** open `https://dev.fiare.app` in a private window: the home page. Choose "Get started", log in, close the tab and open `https://dev.fiare.app` again: the calendar. Open a second tab, log out in the first: the second shows the login screen.
2. **On dev, on an iPhone in Safari:** the same, and `https://dev.fiare.app/about` still shows the home page while you are logged in.
3. **iPhone app from before this change** (the TestFlight build on your phone): sign in with Apple and with Google, and open the privacy notice on the sign-up screen. This build uses production, so do it after step 7.
4. **Screen reader** (VoiceOver): the home page's headings, the three pictures and the button are read as words.
5. **Four browsers:** start the workflow `release-matrix` from `main`, and open the site once in Safari on the Mac. The e2e-prod part of the matrix is right only after step 7.
6. **AWS costs so far**, before production: in Cost Explorer, daily costs by service, from two weeks before this Brief's first deployment to dev until yesterday. No new service, and no rise that would take the product over $10 a month. Changed 2026-12-28 by the PM's decision: no waiting for the monthly bill; the AWS budget alerts watch from then on.
7. **Production:** `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests. While it runs, the app can't be opened for some minutes; choose a quiet moment. Then log in at `https://fiare.app/app`, and with Google and Apple.
8. **Google's branding page** (TC-6.3.1): Google Cloud console, project "Fiare", Google Auth Platform, Branding. It says published, with `https://fiare.app/about` as the home page. Take a screenshot.
9. `sdlc/run --plan PLAN-007 confirm TASK-24`.

## Outputs
| What | Name | Where |
|---|---|---|
| Demo on dev, computer and iPhone | 2026-12-29: "dev.fiare.app looks and works ok", on the computer (also in Safari on the Mac) and the iPhone. 2026-12-30: "dev.fiare.app works in firefox" | this table |
| iPhone app from before this change | 2026-12-30: TestFlight, newest build 1.2.0 (8). Apple, Google and the privacy notice (version 2026-12-28) "all seem to work ok" | this table |
| Screen-reader pass | 2026-12-29: "voice over also works" | this table |
| Release matrix | [52553316030](https://github.com/tbgardner/fitness-tracker/actions/runs/52553316030), 2026-12-29, the first run of this workflow: red, with no fault found in the web app. The causes are the tests and their setup (browsers used before they were installed, most likely no WebGL for Firefox, tests that look too early). The iOS jobs got no machine. The e2e-prod part ran before the production deployment. No policy message in the console of Firefox and WebKit on dev, checked apart from the matrix. Fixes follow in a pull request of their own | this table |
| Production deployment | [52683913849](https://github.com/tbgardner/fitness-tracker/actions/runs/52683913849), 2026-12-30, live since 08:08 (UTC+2). e2e-prod green with TC-1.1.1, TC-1.1.2, TC-3.1.1, TC-3.4.1 and TC-6.1.2. Log-ins at fiare.app/app with the password, Google and Apple work | this table |
| Google's branding page | 2026-12-30: verified and shown to users, home page `https://fiare.app/about` (TC-6.3.1) | the project's files: `home-page/TC-6.3.1-google-branding-2026-12-30.png` |
| AWS costs since the first deployment to dev | $1.37 on 2026-12-28, the only full day since the first deployment. Before: $0.63 to $3.81 a day from 22 to 27 December, $9.61 to $19.05 from 14 to 18 December, nearly all Cognito for test sign-ups. No new service, no rise | this table |
