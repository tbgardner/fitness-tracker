# PLAN-007 v1 — Fiare — public home page at fiare.app

> Generated from `PLAN-007.yaml` — do not edit. Status: **in_review**. Parent: ARCH-007 v1, TST-007 v1, UXD-007 v1.

**24 tasks** — 23 agent, 1 human — in 8 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks. `two_ai`: two AI reviewers, no human.

## MS-1: Walking skeleton: addresses and harnesses

The web app's address is a setting of its own, the local stand-in can serve the site as it will be, and every test level is ready for the new cases. Users see no change.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Give the web app's address a setting of its own | agent | M | two_ai | 1 | — | 0 |
| TASK-2 | Let the local stand-in serve the site in both layouts | agent | M | ai | 1 | — | 0 |
| TASK-3 | Extend the browser e2e harness: app address, days, tabs and browser restarts | agent | M | ai | 2 | TASK-1, TASK-2 | 0 |
| TASK-4 | Extend the ui harness: the real web token storage with faked Cognito answers | agent | M | ai | 1 | — | 0 |
| TASK-5 | Extend the infra, integration and e2e-prod harnesses | agent | M | ai | 1 | — | 0 |
| TASK-6 | Retire the tests of the superseded cases of TST-003 | agent | S | ai | 3 | TASK-3, TASK-5 | 0 |

## MS-2: The remembered login

On dev the web app stays logged in for 30 days after the login, all tabs follow a log-out, and an open notice step comes back.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-7 | Write the ui cases of the remembered login and the notice | agent | S | ai | 2 | TASK-4 | 0 |
| TASK-8 | Write the integration cases of a used-up login and the notice gate | agent | S | ai | 2 | TASK-5 | 0 |
| TASK-9 | Write the e2e cases of the remembered login | agent | M | ai | 4 | TASK-3, TASK-6 | 0 |
| TASK-10 | Write the refresh token's 30 days into the user pool's clients | agent | S | two_ai | 1 | — | 0 |
| TASK-11 | Keep the web's login in the browser's local storage, with its end | agent | M | two_ai | 5 | TASK-7, TASK-8, TASK-9 | 3 |
| TASK-12 | Let all tabs follow a log-out or another login | agent | M | two_ai | 6 | TASK-9, TASK-11 | 1 |
| TASK-13 | Show the notice step whenever the API asks for it | agent | S | two_ai | 3 | TASK-7, TASK-8 | 1 |

## MS-3: The home page

On dev the new page with the three app pictures is at /about, and the privacy notice says what the browser keeps.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-14 | Write the infra cases of the home page and the privacy notice | agent | S | ai | 2 | TASK-5 | 0 |
| TASK-15 | Take the three app pictures from the real app | agent | M | ai | 1 | — | 1 |
| TASK-16 | Build the home page in about.html | agent | M | ai | 3 | TASK-14, TASK-15 | 4 |
| TASK-17 | Publish a new version of the privacy notice | agent | S | two_ai | 3 | TASK-7, TASK-14 | 1 |

## MS-4: The move

The home page is at the root and the app at /app/, on dev and, after the PM's checks, for everyone.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-18 | Write the e2e cases of the home page | agent | M | ai | 4 | TASK-3, TASK-6 | 0 |
| TASK-19 | Keep an earlier Android app for the tests | agent | S | two_ai | 1 | — | 0 |
| TASK-20 | Write the provider cases on the web and in the earlier app | agent | M | ai | 4 | TASK-3, TASK-6, TASK-19 | 0 |
| TASK-21 | Write the e2e-prod cases and the checklist for the Google page | agent | S | ai | 4 | TASK-5, TASK-6 | 0 |
| TASK-22 | Send security headers with every file of the web address | agent | M | two_ai | 4 | TASK-2, TASK-16 | 0 |
| TASK-23 | Move the web app to /app/ and open fiare.app with the home page | agent | M | two_ai | 7 | TASK-1, TASK-2, TASK-9, TASK-10, TASK-12, TASK-13, TASK-16, TASK-17, TASK-18, TASK-20, TASK-22 | 19 |
| TASK-24 | Try the result, deploy to production and look at Google's branding page | human | M | none | 8 | TASK-21, TASK-23 | 1 |
