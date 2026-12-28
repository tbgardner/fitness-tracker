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
| Demo on dev, computer and iPhone | date, findings, to fill in | this table |
| iPhone app from before this change | build number, Apple, Google and notice, to fill in | this table |
| Screen-reader pass | date, findings, to fill in | this table |
| Release matrix | run and result, to fill in | this table |
| Production deployment | run and date, to fill in | this table |
| Google's branding page | screenshot, to fill in | the project's files, named here |
| AWS costs since the first deployment to dev | daily average before and after, new services, to fill in | this table |
