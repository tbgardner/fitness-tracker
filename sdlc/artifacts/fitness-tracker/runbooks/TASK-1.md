# PLAN-001/TASK-1 — runbook: GitHub repository and AWS account access

Executor: human (Tiberiu). Blocks TASK-2, TASK-3 and everything after them.
Definition of done (PLAN-001): repository exists with branch protection on `main`; `cdk bootstrap` done in eu-central-1; OIDC deploy role usable from the repository.

Files: `github-oidc.yaml` (CloudFormation template for the OIDC provider and CI roles). TASK-2 will commit it to the repository under `infra/bootstrap/`.

## Decision: ARCH-001/Q-5 (answered)
The repository is **public, on GitHub's free plan**, and the prod deployment waits for your approval in the GitHub environment `prod` (ARCH-001 v6, D-12). This costs nothing, and standard runners, macOS included, are free on public repositories. In exchange, the code, the `sdlc/` artifacts and the CI logs are readable by anyone, so nothing secret or personal may be committed or printed in a log.

## A. AWS account (~30 min)

1. Create the AWS account. Turn on **MFA for the root user** and create no root access keys.
2. Region for everything: **eu-central-1 (Frankfurt)**.
3. Enable **IAM Identity Center** in eu-central-1. Create a user for yourself with MFA, create a permission set `AdministratorAccess`, and assign it to the account. From now on, use this user, not root.
4. On the Mac: `aws configure sso`. Use profile name `fitness` and region `eu-central-1`. Then run `aws sso login --profile fitness` and check with `aws sts get-caller-identity --profile fitness`.
5. Bootstrap CDK:
   ```bash
   npx aws-cdk@2 bootstrap aws://<ACCOUNT_ID>/eu-central-1 --profile fitness
   ```
6. Create the CI roles. Use the GitHub owner you'll create in part B; the repo name defaults to `fitness-tracker`. If the account already has a GitHub OIDC provider, add `CreateOidcProvider=false`.

   **Immutable OIDC subject.** GitHub repositories created after mid-2026 put the owner and repository ids in the OIDC subject (`repo:owner@<owner-id>/repo@<repo-id>:...`). Check once the repository exists:
   ```bash
   gh api repos/<owner>/fitness-tracker/actions/oidc/customization/sub
   ```
   If it shows `"use_immutable_subject": true`, pass the two ids from `sub_claim_prefix` as `GitHubOwnerId` and `GitHubRepoId`; otherwise leave them out. Getting this wrong makes CI fail with *Not authorized to perform sts:AssumeRoleWithWebIdentity*.
   ```bash
   aws cloudformation deploy --template-file github-oidc.yaml --stack-name fitness-github-oidc \
     --capabilities CAPABILITY_NAMED_IAM --region eu-central-1 --profile fitness \
     --parameter-overrides GitHubOwner=<owner> GitHubOwnerId=<owner-id> GitHubRepoId=<repo-id>
   aws cloudformation describe-stacks --stack-name fitness-github-oidc --region eu-central-1 \
     --profile fitness --query 'Stacks[0].Outputs'
   ```
   Note `DeployRoleArn` and `CheckRoleArn`.
   - `fitness-github-deploy`: only jobs running in the GitHub environments `dev` or `prod` can assume it. It may only assume the CDK bootstrap roles (least privilege).
   - `fitness-github-check`: only pull-request jobs can assume it. It's read-only, for `cdk diff`.

The $8 budget alert is not set up here. TASK-3 creates it in CDK.

## B. GitHub repository (~20 min, free plan)

1. Create the **public** repository `fitness-tracker`, without a licence for now (others can read the code but not reuse it), and with a README so that `main` exists.
2. **Branch protection** (Settings → Rules → Rulesets → New branch ruleset, target `main`, status Active):
   - Require a pull request before merging. Set required approvals to **0**: you work alone, the AI review agent reviews every change request, and the human-review tasks wait for your approval anyway.
   - Block force pushes and restrict deletions.
   - Require linear history.
   - Require status checks: add the `pr-pipeline` check after TASK-2's first pull request has run it.
3. **Environments** (Settings → Environments):
   - `dev`: under deployment branches, choose *Selected branches* and allow `main` only.
   - `prod`: allow `main` only, add **yourself** as a required reviewer, and leave *Prevent self-review* **off**, so you can approve deployments you started.

   Limiting both to `main` is what stops pull-request code from assuming the deploy role.
4. **Fork pull requests** (Settings → Actions → General):
   - Under *Approval for running fork pull request workflows*, choose **Require approval for all external contributors**.
   - Under *Workflow permissions*, choose **Read repository contents**.
5. **Variables** (Settings → Secrets and variables → Actions → Variables). They aren't secret, but CI logs are public, so workflows mustn't print more than they need:
   | Name | Value |
   |---|---|
   | `AWS_REGION` | `eu-central-1` |
   | `AWS_ACCOUNT_ID` | your account id |
   | `AWS_DEPLOY_ROLE_ARN` | `DeployRoleArn` output |
   | `AWS_CHECK_ROLE_ARN` | `CheckRoleArn` output |
6. **Give Claude access** to the repository: install or extend the Claude GitHub app so it includes `fitness-tracker`.

## C. Verify (DoD)

Add this file to `main` with one direct commit before turning on the ruleset, or through a pull request after. Then run it from the Actions tab.

```yaml
# .github/workflows/oidc-check.yml — TASK-2 replaces it with the real pipeline
name: oidc-check
on: workflow_dispatch
permissions: { id-token: write, contents: read }
jobs:
  check:
    runs-on: ubuntu-latest
    environment: dev
    steps:
      - uses: aws-actions/configure-aws-credentials@v4
        with:
          role-to-assume: ${{ vars.AWS_DEPLOY_ROLE_ARN }}
          aws-region: ${{ vars.AWS_REGION }}
      - run: aws sts get-caller-identity --query Arn --output text | sed -E 's/[0-9]{12}/************/'   # logs are public
```

- [ ] `oidc-check` succeeds and prints the `fitness-github-deploy` role (account id masked)
- [ ] The ruleset on `main` is active
- [ ] `CDKToolkit` stack exists in eu-central-1
- [ ] `prod` environment has you as required reviewer; fork workflows need approval
- [ ] ARCH-001 v6, TST-001 v3 and PLAN-001 v4 approved

## D. Hand back to Claude

Tell Claude the repository's owner/name. Clone it on the Mac, for example to `~/Projects/fitness-tracker`, and connect that folder in the Claude desktop app (+ → Add folder). Claude then starts TASK-2.
