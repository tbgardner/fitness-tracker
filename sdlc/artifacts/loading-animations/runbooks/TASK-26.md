# PLAN-008/TASK-26 — runbook: try the result on phones and a computer, deploy to production

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on every agent task. No agent runs the production deployment.
Definition of done (PLAN-008): the Outputs table is filled in, the signs and shapes are seen on an Android phone, an iPhone and a computer, also with reduced motion, the release matrix is green, and the AWS costs show no rise from this Brief.

Waits are short on a good connection. To see them, slow the connection down: in Chrome's developer tools, Network, "Slow 4G"; on the iPhone, Settings, Developer, Network Link Conditioner, "3G"; on the Android phone, limit the mobile network to 3G or stand far from the Wi-Fi.

## Steps
1. **On dev, on a computer:** open `https://dev.fiare.app/app/` in a private window with the slow connection: the barbell is there while the app is downloaded. Log in with email, then log out: the sign is at the pressed button, and nothing else reacts.
2. **On dev, with Apple and with Google:** the sign is on both "Signing you in" pages, on the way there and on the way back.
3. **On dev, logged in:** open the calendar, another month, a day, a saved workout, the exercise picker, PRs and Profile, and add an exercise to a workout: grey shapes with a light band until the content is there. Save a workout: the sign is on the card "Saving workout…".
4. **On the Android phone and on the iPhone**, with test builds that use dev: steps 1 to 3 in short. On the iPhone also create an exercise: the check mark in Apple's bar turns into the barbell while it is saved, and it looks and moves like the one on "Log in".
5. **Reduced motion:** on the iPhone, Settings, Accessibility, Motion, Reduce Motion; on the Android phone, Settings, Accessibility, Remove animations. The signs and shapes stand still, with words such as "Logging in…"; while a new exercise is saved, the bar's title says "Saving…". Switch it off again afterwards.
6. **Screen reader** (VoiceOver on the iPhone, TalkBack on the Android phone): log in, open PRs, save a workout and log out. What the app is doing is said once each time, and no shape is read out.
7. **Browsers:** start the workflow `release-matrix` from `main`.
8. **AWS costs so far**, before production: in Cost Explorer, daily costs by service, from two weeks before this Brief's first deployment to dev until yesterday. No new service, and no rise from this Brief.
9. **Production:** `gh workflow run deploy.yml --ref main -f deploy_prod=true`, and approve the run after its tests. Then open `https://fiare.app/app/`, log in and log out once.
10. **New test builds** of both apps from `main`, as for the Briefs before.
11. `sdlc/run --plan PLAN-008 confirm TASK-26`.

## Outputs
| What | Name | Where |
|---|---|---|
| Demo on dev: computer, Android phone, iPhone | date, findings, to fill in | this table |
| Reduced motion on both phones | date, findings, to fill in | this table |
| Screen-reader pass on both phones | date, findings, to fill in | this table |
| Release matrix | run and result, to fill in | this table |
| AWS costs since the first deployment to dev | daily average before and after, new services, to fill in | this table |
| Production deployment | run and date, to fill in | this table |
| New test builds | build numbers for Android and iOS, to fill in | this table |
