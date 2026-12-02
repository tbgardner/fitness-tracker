import * as fs from 'fs';
import * as path from 'path';
import { Annotations } from 'aws-cdk-lib';
import { Code } from 'aws-cdk-lib/aws-lambda';
import { Construct } from 'constructs';

/** The backend module's Lambda package, built by `./gradlew :backend:build` (task lambdaZip, PLAN-001/TASK-9). */
export const BACKEND_LAMBDA_PACKAGE = path.resolve(__dirname, '../../../../backend/build/libs/backend-lambda.zip');

const NOT_BUILT = path.join(__dirname, 'backend-not-built');

/**
 * The backend's Lambda package as Lambda code. The deploy workflow builds the backend before every deployment, so deployments
 * always use the real package. When it doesn't exist (the pull-request pipeline synthesises and tests the CDK app without
 * building the backend), a stand-in package is used and synthesis shows a warning; a function deployed from it fails on
 * every invocation.
 */
export function backendLambdaCode(scope: Construct): Code {
  if (fs.existsSync(BACKEND_LAMBDA_PACKAGE)) {
    return Code.fromAsset(BACKEND_LAMBDA_PACKAGE);
  }
  Annotations.of(scope).addWarningV2(
    'fitness:backendNotBuilt',
    `${path.relative(process.cwd(), BACKEND_LAMBDA_PACKAGE)} not found: using a stand-in Lambda package. ` +
      'Run ./gradlew :backend:build before deploying.',
  );
  return Code.fromAsset(NOT_BUILT);
}
