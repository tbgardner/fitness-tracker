#!/usr/bin/env node
import { App } from 'aws-cdk-lib';

// CDK app for the fitness tracker (DES-001 D-9). The dev and prod stacks are added by PLAN-001/TASK-3.
// The GitHub OIDC roles are not part of this app: they are bootstrapped once by hand from bootstrap/github-oidc.yaml (TASK-2).
export function buildApp(): App {
  return new App();
}

buildApp().synth();
