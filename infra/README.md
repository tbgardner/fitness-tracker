# infra

AWS infrastructure for the fitness tracker, in AWS CDK (TypeScript), per DES-001 D-9.

| Path | What |
|---|---|
| `bin/fitness.ts` | CDK app entry point. The dev and prod stacks come with PLAN-001/TASK-3. |
| `lib/` | Stacks and constructs. |
| `test/` | CDK assertion tests (Jest). |
| `bootstrap/github-oidc.yaml` | One-time CloudFormation template for the GitHub OIDC provider and the CI roles. Deployed by hand in PLAN-001/TASK-1 (runbook: PLAN-001/TASK-1's, in the PLAN-001 folder's `runbooks/`; TASK-2 before PLAN-001 v5); not part of the CDK app. |

```bash
npm ci
npm run build    # type check
npm test         # assertion tests
npm run test:cases        # only the assertion test files with a test named after a test case, which the acceptance gate requires
npm run test:acceptance   # the infra level of the acceptance tests (tests/acceptance/src/infra), JUnit results for check_cases.py
npm run synth    # cdk synth
```

Deployment runs only in CI, from `main` and, to dev only, from the branch of a parallel Brief when it is its turn (`.github/workflows/deploy.yml`, PLAN-001/TASK-5): a merge that changes the backend,
`shared/`, the infrastructure or anything else that isn't a record, an acceptance test or the app deploys `fitness-dev` and the
account-level `fitness-account` stack to dev. A run started by hand always deploys to dev, runs the tests there, and then deploys
`fitness-prod` after the tech lead approves it in the GitHub environment `prod` (D-12 in `sdlc/features/product/architecture.md`).

## Domain

Runbook for `fiare.app` (CP-003/US-5.AC-4, ARCH-003 §10). The values come from the registration record (PLAN-003/TASK-6).

| What | Value |
|---|---|
| Domain | `fiare.app`, registered 2026-12-21 in Route 53, product AWS account |
| Renewal date | 2027-12-21 (auto-renew on, transfer lock on, privacy protection on) |
| Yearly fee | $20 / year (Route 53 price for `.app`, without VAT) |

### Cost alerts in the month the fee is billed

The fee is billed once a year, with the domain's renewal (on or shortly before 2027-12-21), in the account's normal Route 53 charges. A $20 charge is far above a normal month (about $2.35) and a normal day (about $0.12). The monthly, daily and anomaly cost alerts are expected to fire in the month the fee is billed; none of them is a fault:

- the monthly budget `fitness-account-monthly` (alerts at 80% and 100% of $10 actual, and 100% forecast),
- the daily budget `fitness-account-daily` ($1 a day),
- the Cost Anomaly Detection alert (impact of $1 or more).

All three go to the budget alert topic. If one fires in the month the renewal is billed and the cost is the $20 fee, nothing is to be done. Any other cost behind an alert is to be looked into as usual.

### Forwarding parameter

Mail to `contact@fiare.app` is forwarded to the address in the SSM parameter `/fiare/prod/contact-forward-to` (eu-central-1, product AWS account, prod stack). It is written by hand and holds only the mailbox address. To change where mail goes, change the parameter value; the forwarder reads it on each message and needs no deploy.

### Run a failed forward again

The forwarder deletes the stored message only after a successful send. A failed forward leaves the message in the mail bucket under `inbound/<SES message id>`; a lifecycle rule deletes what is left after 14 days. The `fitness-prod-mail-forwarder-errors` alarm tells you a forward failed. The function logs `mail forwarder: <message id>: failed (<error>)`, with no address or content.

1. Find the message id in the forwarder's log group, in the line for the failure, or list `inbound/` in the mail bucket.
2. Fix the cause (for example a missing or wrong forwarding parameter).
3. Invoke the forwarder function once with a minimal SES event for that id:

   ```json
   {"Records":[{"ses":{"mail":{"messageId":"<SES message id>"},"receipt":{"virusVerdict":{"status":"PASS"}}}}]}
   ```

4. Check that the log says `mail forwarder: <message id>: forwarded` and that the object is gone from `inbound/`.

Do this within 14 days of the failure; after that the message is deleted and cannot be forwarded. Ask the sender to write again.
