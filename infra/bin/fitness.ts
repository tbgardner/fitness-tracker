#!/usr/bin/env node
import { App } from 'aws-cdk-lib';
import { ENVIRONMENTS, REGION } from '../lib/config';
import { FitnessStack } from '../lib/fitness-stack';
import { BudgetStack } from '../lib/observability/budget-stack';

// CDK app for the fitness tracker (DES-001 D-9): separate dev and prod stacks in eu-central-1.
// The GitHub OIDC roles are not part of this app: they are bootstrapped once by hand from bootstrap/github-oidc.yaml (TASK-2).
export function buildApp(app: App = new App()): App {
  for (const environmentName of ENVIRONMENTS) {
    new FitnessStack(app, `fitness-${environmentName}`, {
      environmentName,
      env: { account: process.env.CDK_DEFAULT_ACCOUNT, region: REGION },
    });
  }
  return app;
}

// The account-level stack with the one budget for the AWS account (DES-001 D-9, §8 NFR-4), also in eu-central-1.
export function buildAccountStacks(app: App): App {
  new BudgetStack(app, 'fitness-account', {
    env: { account: process.env.CDK_DEFAULT_ACCOUNT, region: REGION },
  });
  return app;
}

if (require.main === module) {
  buildAccountStacks(buildApp()).synth();
}
