import * as path from 'path';
import { App, Stack } from 'aws-cdk-lib';
import { Annotations, Match } from 'aws-cdk-lib/assertions';
import { backendLambdaCode } from '../../lib/identity/email/backend-code';

// PLAN-001/TASK-9, REV-TASK-9-r1 F-4: a missing backend package stops a deployment and only warns elsewhere.
describe('backendLambdaCode', () => {
  const missing = path.join(__dirname, 'no-such-dir', 'backend-lambda.zip');
  const existing = __filename; // any existing file stands in for the package

  test('uses the package when it exists, also in the deploy workflow', () => {
    const stack = new Stack(new App(), 'Built');
    expect(() => backendLambdaCode(stack, existing, { GITHUB_WORKFLOW: 'deploy' })).not.toThrow();
    Annotations.fromStack(stack).hasNoWarning('*', Match.anyValue());
  });

  test('fails in the deploy workflow when the package is missing', () => {
    const stack = new Stack(new App(), 'DeployMissing');
    expect(() => backendLambdaCode(stack, missing, { GITHUB_WORKFLOW: 'deploy' })).toThrow(/must build the backend/);
  });

  test.each([{ GITHUB_WORKFLOW: 'pr-pipeline' }, {}])('only warns outside the deploy workflow (%p)', (env) => {
    const stack = new Stack(new App(), 'PrMissing');
    expect(() => backendLambdaCode(stack, missing, env)).not.toThrow();
    Annotations.fromStack(stack).hasWarning('*', Match.stringLikeRegexp('stand-in Lambda package'));
  });
});
