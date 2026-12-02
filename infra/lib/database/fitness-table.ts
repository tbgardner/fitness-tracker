import { RemovalPolicy } from 'aws-cdk-lib';
import { AttributeType, Billing, TableV2 } from 'aws-cdk-lib/aws-dynamodb';
import { Construct } from 'constructs';
import { EnvironmentName } from '../config';

/** Point-in-time recovery window: 28 days, so no backup holds deleted data longer than 30 days (DES-001 §8, SPEC-001/US-3.AC-3). */
export const PITR_RECOVERY_DAYS = 28;

export interface FitnessTableProps {
  readonly environmentName: EnvironmentName;
}

/**
 * COMP-7: the single DynamoDB table (DES-001 D-5, §5.2). Table `fitness-<env>`, keys PK/SK, one GSI `GSI1` (GSI1PK/GSI1SK),
 * on-demand capacity, point-in-time recovery with a 28-day window. Removal policy RETAIN in prod, DESTROY in dev (DES-001 §5.2).
 */
export class FitnessTable extends Construct {
  readonly table: TableV2;

  constructor(scope: Construct, id: string, props: FitnessTableProps) {
    super(scope, id);
    this.table = new TableV2(this, 'Table', {
      tableName: `fitness-${props.environmentName}`,
      partitionKey: { name: 'PK', type: AttributeType.STRING },
      sortKey: { name: 'SK', type: AttributeType.STRING },
      billing: Billing.onDemand(),
      pointInTimeRecoverySpecification: {
        pointInTimeRecoveryEnabled: true,
        recoveryPeriodInDays: PITR_RECOVERY_DAYS,
      },
      globalSecondaryIndexes: [
        {
          indexName: 'GSI1',
          partitionKey: { name: 'GSI1PK', type: AttributeType.STRING },
          sortKey: { name: 'GSI1SK', type: AttributeType.STRING },
        },
      ],
      removalPolicy: props.environmentName === 'prod' ? RemovalPolicy.RETAIN : RemovalPolicy.DESTROY,
    });
  }
}
