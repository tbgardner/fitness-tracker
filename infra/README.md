# infra

AWS infrastructure for the fitness tracker, in AWS CDK (TypeScript), per DES-001 D-9.

| Path | What |
|---|---|
| `bin/fitness.ts` | CDK app entry point. The dev and prod stacks come with PLAN-001/TASK-3. |
| `lib/` | Stacks and constructs. |
| `test/` | CDK assertion tests (Jest). |
| `bootstrap/github-oidc.yaml` | One-time CloudFormation template for the GitHub OIDC provider and the CI roles. Deployed by hand in PLAN-001/TASK-1 (runbook: `sdlc/artifacts/fitness-tracker/runbooks/TASK-1.md`; TASK-2 before PLAN-001 v5); not part of the CDK app. |

```bash
npm ci
npm run build    # type check
npm test         # assertion tests
npm run synth    # cdk synth
```
