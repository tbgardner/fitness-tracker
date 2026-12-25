#!/usr/bin/env node
import { App } from 'aws-cdk-lib';
import { EDGE_REGION, ENVIRONMENTS, REGION } from '../lib/config';
import { EdgeStack } from '../lib/domain/edge-stack';
import { FitnessStack } from '../lib/fitness-stack';
import { BudgetStack } from '../lib/observability/budget-stack';

// CDK app for the fitness tracker (DES-001 D-9): separate dev and prod stacks in eu-central-1,
// plus one edge stack per environment in us-east-1 (D-2 of ARCH-003).
// The GitHub OIDC roles are not part of this app: they are bootstrapped once by hand from bootstrap/github-oidc.yaml (TASK-2).
export function buildApp(app: App = new App()): App {
  for (const environmentName of ENVIRONMENTS) {
    const account = process.env.CDK_DEFAULT_ACCOUNT;
    // The CloudFront certificate lives in us-east-1 (ARCH-003 D-2); the environment stack will use it by cross-region reference.
    const edge = new EdgeStack(app, `fitness-${environmentName}-edge`, { environmentName, env: { account, region: EDGE_REGION } });
    new FitnessStack(app, `fitness-${environmentName}`, {
      environmentName,
      env: { account, region: REGION },
      crossRegionReferences: true,
      // Each environment is served at its own web host (ARCH-003 D-3).
      webCertificate: edge.certificate,
      // ARCH-004 D-2: the sign-in address's certificate, for the Cognito custom domain.
      authCertificate: edge.authCertificate,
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
