import { Aspects, CfnOutput, Stack, StackProps } from 'aws-cdk-lib';
import { Construct } from 'constructs';
import { FitnessHttpApi } from './api/fitness-http-api';
import { EnvironmentName } from './config';
import { FitnessTable } from './database/fitness-table';
import { backendLambdaCode } from './identity/email/backend-code';
import { CodeCatcher } from './identity/email/code-catcher';
import { FitnessUserPool } from './identity/fitness-user-pool';
import { LogRetentionAspect } from './observability/log-retention';

export interface FitnessStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
}

/**
 * One stack per environment (DES-001 D-9, §10): the DynamoDB table (COMP-7), the Cognito user pool and its app clients (COMP-4,
 * COMP-9, PLAN-001/TASK-9), the HTTP API with a JWT authorizer for that pool (COMP-5) and 14-day retention on every log group
 * (COMP-10). The dev stack also has the dev code catcher (DES-001 §10); the prod stack never has it (§9).
 * ApiFunction (lib/service) is added by PLAN-001/TASK-29.
 */
export class FitnessStack extends Stack {
  readonly environmentName: EnvironmentName;
  readonly table: FitnessTable;
  readonly identity: FitnessUserPool;
  readonly httpApi: FitnessHttpApi;
  /** Dev stack only. */
  readonly codeCatcher?: CodeCatcher;

  constructor(scope: Construct, id: string, props: FitnessStackProps) {
    super(scope, id, props);
    this.environmentName = props.environmentName;
    this.table = new FitnessTable(this, 'Database', { environmentName: props.environmentName });

    if (props.environmentName === 'dev') {
      this.codeCatcher = new CodeCatcher(this, 'CodeCatcher', { code: backendLambdaCode(this) });
    }
    this.identity = new FitnessUserPool(this, 'Identity', {
      environmentName: props.environmentName,
      customEmailSender: this.codeCatcher && { function: this.codeCatcher.function, key: this.codeCatcher.key },
    });
    this.httpApi = new FitnessHttpApi(this, 'Api', {
      userPool: this.identity.userPool,
      userPoolClients: [this.identity.mobileClient, this.identity.webClient],
    });

    // The apps' and the acceptance tests' Cognito configuration (DES-001 §3.1 "Construction"); not secrets.
    new CfnOutput(this, 'UserPoolId', { value: this.identity.userPool.userPoolId });
    new CfnOutput(this, 'MobileAppClientId', { value: this.identity.mobileClient.userPoolClientId });
    new CfnOutput(this, 'WebAppClientId', { value: this.identity.webClient.userPoolClientId });

    Aspects.of(this).add(new LogRetentionAspect());
  }
}
