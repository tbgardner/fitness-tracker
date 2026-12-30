# PLAN-004/TASK-40 — runbook: production deployment check and the bill

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on TASK-39. No agent runs the production deployment: you start it after reading the digest (`sdlc/run.yaml` → `prod_deploy`).
Definition of done (PLAN-004): the prod pool has only the real providers, the count of accounts with an accepted version is recorded (BRF-004/M-6), the added cost is read, and Google's brand verification is requested.

## Steps
1. After the tech lead has approved the production run: `gh workflow run deploy.yml --ref main -f deploy_prod=true`. A new sign-in address can take up to an hour to answer: wait until `https://auth.fiare.app` does before you try a sign-in.
2. In eu-central-1, `aws cognito-idp list-identity-providers --user-pool-id <the prod pool id>`: only `SignInWithApple` and `Google` exist. No stand-in function and no `fiare/dev/test-provider` secret belong to `fitness-prod`.
3. Count the accounts with `custom:privacy_version` set among the accounts made with Apple or Google (`aws cognito-idp list-users`, query on the attribute, no email printed). The target is 100%.
4. In Cost Explorer, daily costs by service, once one full day after the production deployment is shown (from 2026-12-29): Secrets Manager and Cognito add about $0.04 a day ($1.30 a month), and at the daily costs shown the product stays within $10 a month (CP-001/NFR-4). Changed 2026-12-28 by the PM's decision: no waiting for the monthly bill; the AWS budget alerts watch from then on.
5. Google's brand verification, so that its page shows the name Fiare: in Google Search Console, with the Google account that manages the project, add the domain `fiare.app` and prove it with the CNAME record it offers, added by hand in Route 53 (leave the TXT record at `fiare.app` alone: the CDK owns it). Then Google Cloud, Branding, "Verify branding". Sign-in works while you wait; if Google refuses, write its reason in the Outputs table.
6. `sdlc/run confirm TASK-40`.

## Outputs
| What | Name | Where |
|---|---|---|
| Providers in the prod pool | `SignInWithApple`, `Google` only; read 2026-12-27: these two and no stand-in in the stack | Cognito, `fitness-prod`, eu-central-1 |
| Accounts with an accepted version | 2026-12-27: 1 of 1 (100%). The PM signed in on fiare.app on the iPhone with Google and with Apple, both worked, and Google's page says "Fiare"; the test accounts were deleted in the app, one Google account is left | this table |
| Google brand verification | 2026-12-27: refused first (home page behind a login, purpose of the app not explained); with the public page https://fiare.app/about (PR 958) as the home page, the branding is published | this table |
| Added cost | read 2026-12-29 for 2026-12-28: Secrets Manager $0.040 (about $1.20 a month), the only service it adds. Cognito $1.18 for 215 active accounts, nearly all from test rounds on dev. The product without tests and deployments: about $5.50 a month, with the domain's fee spread over the year; test rounds come on top | this table |
