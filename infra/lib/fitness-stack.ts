import { Aspects, Stack, StackProps } from 'aws-cdk-lib';
import { Construct } from 'constructs';
import { EnvironmentName } from './config';
import { FitnessTable } from './database/fitness-table';
import { LogRetentionAspect } from './observability/log-retention';

export interface FitnessStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
}

/**
 * One stack per environment (DES-001 D-9, §10): the DynamoDB table (COMP-7) and 14-day retention on every log group (COMP-10).
 * FitnessHttpApi (lib/api) is added by PLAN-001/TASK-9 and ApiFunction (lib/service) by PLAN-001/TASK-29.
 */
export class FitnessStack extends Stack {
  readonly environmentName: EnvironmentName;
  readonly table: FitnessTable;

  constructor(scope: Construct, id: string, props: FitnessStackProps) {
    super(scope, id, props);
    this.environmentName = props.environmentName;
    this.table = new FitnessTable(this, 'Database', { environmentName: props.environmentName });
    Aspects.of(this).add(new LogRetentionAspect());
  }
}
