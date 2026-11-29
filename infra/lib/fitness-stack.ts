import { Stack, StackProps } from 'aws-cdk-lib';
import { Construct } from 'constructs';
import { EnvironmentName } from './config';

export interface FitnessStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
}

/**
 * One stack per environment (DES-001 D-9, §10). Empty shell from PLAN-001/TASK-1: the resources
 * (DynamoDB, HTTP API, Lambda, logs, budget) are added by PLAN-001/TASK-3.
 */
export class FitnessStack extends Stack {
  readonly environmentName: EnvironmentName;

  constructor(scope: Construct, id: string, props: FitnessStackProps) {
    super(scope, id, props);
    this.environmentName = props.environmentName;
  }
}
