import * as fs from 'fs';
import * as path from 'path';
import { Annotations } from 'aws-cdk-lib';
import { Code } from 'aws-cdk-lib/aws-lambda';
import { Construct } from 'constructs';

/** The backend module's Lambda package, built by `./gradlew :backend:build` (task lambdaZip, PLAN-001/TASK-9). */
export const BACKEND_LAMBDA_PACKAGE = path.resolve(__dirname, '../../../../backend/build/libs/backend-lambda.zip');

/** The name of the deployment workflow (`.github/workflows/deploy.yml`), as GitHub Actions sets it in `GITHUB_WORKFLOW`. */
export const DEPLOY_WORKFLOW = 'deploy';

const NOT_BUILT = path.join(__dirname, 'backend-not-built');

/**
 * The backend's Lambda package as Lambda code.
 * - The package exists: it is used.
 * - It doesn't exist in the deployment workflow: synthesis fails, so a deployment never ships a function that can't run
 *   (in dev that would break every Cognito code delivery, REV-TASK-9-r1 F-4).
 * - It doesn't exist anywhere else (the pull-request pipeline synthesises and tests the CDK app without building the backend):
 *   a stand-in package is used and synthesis shows a warning; a function deployed from it fails on every invocation.
 */
export function backendLambdaCode(
  scope: Construct,
  packagePath: string = BACKEND_LAMBDA_PACKAGE,
  env: NodeJS.ProcessEnv = process.env,
): Code {
  if (fs.existsSync(packagePath)) {
    return Code.fromAsset(packagePath);
  }
  const missing = `${path.relative(process.cwd(), packagePath)} not found`;
  if (env.GITHUB_WORKFLOW === DEPLOY_WORKFLOW) {
    throw new Error(`${missing}: the deploy workflow must build the backend (./gradlew :backend:build) before deploying.`);
  }
  Annotations.of(scope).addWarningV2(
    'fitness:backendNotBuilt',
    `${missing}: using a stand-in Lambda package. Run ./gradlew :backend:build before deploying.`,
  );
  return Code.fromAsset(NOT_BUILT);
}
