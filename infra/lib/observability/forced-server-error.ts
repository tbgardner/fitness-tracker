import { ITable } from 'aws-cdk-lib/aws-dynamodb';
import { Effect, ManagedPolicy, PolicyStatement } from 'aws-cdk-lib/aws-iam';
import { Construct } from 'constructs';

export const FORCED_SERVER_ERROR_POLICY_NAME = 'fitness-dev-force-server-error';

/**
 * The switch that forces real 5xx answers in dev, to test the 5xx alarm once (PLAN-001 Q-TASK-34-3); never in prod.
 * A policy that only denies, attached to nothing. Attached by hand to the API function's role, it keeps the function from its
 * table, so requests that read it answer 500; detaching it restores the function. See README.md in this folder.
 */
export class ForcedServerError extends Construct {
  constructor(scope: Construct, id: string, table: ITable) {
    super(scope, id);
    new ManagedPolicy(this, 'Policy', {
      managedPolicyName: FORCED_SERVER_ERROR_POLICY_NAME,
      description: 'Attach to the dev API function role to force 5xx answers; detach right after the alarm test.',
      statements: [new PolicyStatement({ effect: Effect.DENY, actions: ['dynamodb:*'], resources: [table.tableArn] })],
    });
  }
}
