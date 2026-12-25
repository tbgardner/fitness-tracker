# PLAN-004/TASK-40 — runbook: production deployment check and the bill

Executor: human (Tiberiu, PM and tech lead), `when: final`. Depends on TASK-39. No agent runs the production deployment: you start it after reading the digest (`sdlc/run.yaml` → `prod_deploy`).
Definition of done (PLAN-004): the prod pool has only the real providers, the count of accounts with an accepted version is recorded (BRF-004/M-6), and the added cost is read.

## Steps
1. After the tech lead has approved the production run: `gh workflow run deploy.yml --ref main -f deploy_prod=true`.
2. In eu-central-1, `aws cognito-idp list-identity-providers --user-pool-id <the prod pool id>`: only `SignInWithApple` and `Google` exist. No stand-in function and no `fiare/dev/test-provider` secret belong to `fitness-prod`.
3. Count the accounts with `custom:privacy_version` set among the accounts made with Apple or Google (`aws cognito-idp list-users`, query on the attribute, no email printed). The target is 100%.
4. In Cost Explorer, the following month, read Secrets Manager and Cognito: the added cost is about $1.30 a month and the product stays within $10 (CP-001/NFR-4).
5. `sdlc/run confirm TASK-40`.

## Outputs
| What | Name | Where |
|---|---|---|
| Providers in the prod pool | `SignInWithApple`, `Google` only | Cognito, `fitness-prod`, eu-central-1 |
| Accounts with an accepted version | count and share, date | this table, filled at confirm |
| Added monthly cost | amount, date read | this table, filled at confirm |
