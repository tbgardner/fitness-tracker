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

Deployment runs only in CI, from `main` (`.github/workflows/deploy.yml`, PLAN-001/TASK-5): every merge deploys `fitness-dev` and the
account-level `fitness-account` stack to dev, then `fitness-prod` after the tech lead approves the run in the GitHub environment `prod`
(DES-001 D-12, §10).
