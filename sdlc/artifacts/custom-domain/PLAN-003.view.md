# PLAN-003 v1 — Fiare — custom domain for the web app and account emails

> Generated from `PLAN-003.yaml` — do not edit. Status: **approved**. Parent: ARCH-003 v1, TST-003 v1.

**31 tasks** — 25 agent, 6 human — in 11 waves (tasks in the same wave can run in parallel). Review = Review rule 6: the task's `review` field, else the defaults (human for infra, release and the first implementing task of a milestone); `none` for human tasks.

## MS-1: Dev on the domain

The domain is registered, the harnesses for the new levels are proven, and dev is served at dev.fiare.app with its API at api.dev.fiare.app, with the deploy gate to prod proven.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-1 | Write the checklists of the manual cases | agent | S | ai | 1 | — | 0 |
| TASK-2 | Extend the infra harness: synthesised-stack, page, README and workflow helpers | agent | M | ai | 1 | — | 0 |
| TASK-3 | Extend the ui harness: prod build configuration and notice version | agent | S | ai | 1 | — | 0 |
| TASK-4 | Extend the e2e harness for the custom domain: addresses, request log, no execute-api filter | agent | M | ai | 1 | — | 0 |
| TASK-5 | Build the e2e-prod harness and its local stand-in | agent | M | ai | 1 | — | 0 |
| TASK-6 | Register fiare.app and prepare the AWS account | human | S | none | 2 | TASK-1 | 1 |
| TASK-7 | Write the infra cases for the addresses, the budget and the repository search | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-8 | Write the e2e cases for the dev and prod web app and the API addresses | agent | M | ai | 2 | TASK-4 | 0 |
| TASK-9 | Write the infra cases of the pipeline gate, mail, privacy page and runbook, and retire the old sender tests | agent | M | ai | 2 | TASK-2 | 0 |
| TASK-10 | Write the ui cases of the privacy link and the notice version | agent | S | ai | 2 | TASK-3 | 0 |
| TASK-11 | Write the e2e-prod cases of the prod addresses | agent | M | ai | 2 | TASK-5 | 0 |
| TASK-12 | Add the domain, the hosted zone reference, the edge stacks and the address settings | agent | M | human | 3 | TASK-6 | 0 |
| TASK-13 | Serve the dev web app at dev.fiare.app | agent | M | human | 4 | TASK-12, TASK-8 | 2 |
| TASK-14 | Serve the dev API at api.dev.fiare.app and switch the execute-api endpoint off | agent | M | human | 5 | TASK-13, TASK-8 | 1 |
| TASK-15 | Prove the deploy pipeline gates prod on the dev acceptance run | agent | S | human | 6 | TASK-9, TASK-14 | 1 |

## MS-2: Prod web and API on the domain

The prod web app answers at https://fiare.app, www redirects to it, and the prod API answers at api.fiare.app, checked after each prod deployment.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-16 | Serve the prod web app at fiare.app and redirect www | agent | M | human | 5 | TASK-13, TASK-7, TASK-8 | 6 |
| TASK-17 | Serve the prod API at api.fiare.app | agent | S | human | 6 | TASK-14, TASK-16, TASK-7 | 2 |
| TASK-18 | Run the e2e-prod checks after each prod deployment and in the release matrix | agent | M | human | 7 | TASK-11, TASK-5, TASK-16, TASK-17 | 0 |

## MS-3: Contact address and sender

Mail to contact@fiare.app reaches the PM, prod account emails come from Fiare through SES, and the privacy notice names the new contact with a new version date.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-19 | Write the prod forwarding address parameter | human | S | none | 3 | TASK-6 | 0 |
| TASK-20 | Add the SES identity and the sender authentication records to the prod stack | agent | M | human | 6 | TASK-6, TASK-16 | 0 |
| TASK-21 | Write the mail forwarder function | agent | M | human | 1 | — | 0 |
| TASK-22 | Deploy the receipt rule, bucket and forwarder in the prod stack | agent | M | human | 7 | TASK-19, TASK-20, TASK-21, TASK-9 | 1 |
| TASK-23 | Alarm on forwarder errors and check the budgets count the domain charges | agent | S | human | 8 | TASK-22, TASK-7 | 1 |
| TASK-24 | Request SES production access and read the sending quota | human | S | none | 8 | TASK-1, TASK-20, TASK-22 | 0 |
| TASK-25 | Send a test message to the contact address | human | S | none | 9 | TASK-1, TASK-22, TASK-24 | 0 |
| TASK-26 | Send prod account emails through SES as Fiare | agent | S | human | 9 | TASK-24, TASK-20 | 2 |
| TASK-27 | Change the privacy notice contact and version | agent | S | ai | 10 | TASK-25, TASK-9, TASK-10, TASK-16 | 3 |
| TASK-28 | Write the Domain section of infra/README.md | agent | S | ai | 8 | TASK-6, TASK-9, TASK-22 | 1 |

## MS-4: Clean-up and sign-off

No generated address is left in the repository or the app records in the stores, and the PM has checked the account emails and the bill.

| Task | Title | Who | Size | Review | Wave | Depends on | ACs |
|---|---|---|---|---|---|---|---|
| TASK-29 | Remove generated addresses from the repository and name fiare.app in the README | agent | M | human | 7 | TASK-7, TASK-10, TASK-16, TASK-17 | 2 |
| TASK-30 | Set the store listing fields | human | S | none | 11 | TASK-1, TASK-16, TASK-27, TASK-29 | 2 |
| TASK-31 | Accept the account emails on prod and review the bill | human | S | none | 11 | TASK-1, TASK-26, TASK-27, TASK-29 | 0 |
