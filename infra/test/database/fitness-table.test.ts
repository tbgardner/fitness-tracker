import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { buildAccountStacks, buildApp } from '../../bin/fitness';
import { FitnessStack } from '../../lib/fitness-stack';

// PLAN-001/TASK-3: the dev and prod stacks with the table (DES-001 D-5, §5.2), PITR (§8, SPEC-001/US-3.AC-3) and log retention.
function stack(app: App, id: string): FitnessStack {
  return app.node.findChild(id) as FitnessStack;
}

describe('dev and prod stacks', () => {
  const app = buildAccountStacks(buildApp(new App()));

  // ARCH-003 D-2: the edge stacks (`fitness-<env>-edge`, certificates only, no user data) are the one exception, in us-east-1.
  // infra/test/app.test.ts checks which edge stacks the app has.
  test('every stack of the CDK app, the account-level stack included, is in eu-central-1, edge stacks excepted (SPEC-001/NFR-3)', () => {
    const { stacks } = app.synth();
    const isEdge = (name: string) => /^fitness-(dev|prod)-edge$/.test(name);
    const names = stacks.map((s) => s.stackName).sort();
    expect(names.filter((name) => !isEdge(name))).toEqual(['fitness-account', 'fitness-dev', 'fitness-prod']);
    for (const s of stacks) {
      expect([s.stackName, s.environment.region]).toEqual([s.stackName, isEdge(s.stackName) ? 'us-east-1' : 'eu-central-1']);
    }
  });

  test.each(['dev', 'prod'])('%s: one on-demand table fitness-%s with PK/SK and GSI1, PITR 28 days', (env) => {
    const template = Template.fromStack(stack(app, `fitness-${env}`));
    template.resourceCountIs('AWS::DynamoDB::GlobalTable', 1);
    template.hasResourceProperties('AWS::DynamoDB::GlobalTable', {
      TableName: `fitness-${env}`,
      BillingMode: 'PAY_PER_REQUEST',
      KeySchema: [
        { AttributeName: 'PK', KeyType: 'HASH' },
        { AttributeName: 'SK', KeyType: 'RANGE' },
      ],
      GlobalSecondaryIndexes: [
        {
          IndexName: 'GSI1',
          KeySchema: [
            { AttributeName: 'GSI1PK', KeyType: 'HASH' },
            { AttributeName: 'GSI1SK', KeyType: 'RANGE' },
          ],
          Projection: { ProjectionType: 'ALL' },
        },
      ],
      Replicas: [
        {
          Region: 'eu-central-1',
          PointInTimeRecoverySpecification: { PointInTimeRecoveryEnabled: true, RecoveryPeriodInDays: 28 },
        },
      ],
    });
  });

  test('table removal policy is RETAIN in prod', () => {
    Template.fromStack(stack(app, 'fitness-prod')).hasResource('AWS::DynamoDB::GlobalTable', {
      DeletionPolicy: 'Retain',
      UpdateReplacePolicy: 'Retain',
    });
  });

  test('table removal policy is DESTROY in dev', () => {
    Template.fromStack(stack(app, 'fitness-dev')).hasResource('AWS::DynamoDB::GlobalTable', {
      DeletionPolicy: 'Delete',
      UpdateReplacePolicy: 'Delete',
    });
  });
});

describe('log retention in the stacks', () => {
  test.each(['dev', 'prod'] as const)('%s: every log group added to the stack keeps logs 14 days', (environmentName) => {
    const app = new App();
    const s = new FitnessStack(app, `fitness-${environmentName}`, { environmentName, env: { region: 'eu-central-1' } });
    const added = [new LogGroup(s, 'AddedLater'), new LogGroup(s, 'AddedLaterWithOtherRetention', { retention: 365 })];
    const template = Template.fromStack(s);
    const groups = template.findResources('AWS::Logs::LogGroup');
    // The stack's own log groups (e.g. the dev code catcher's, PLAN-001/TASK-9) are checked too (Q-TASK-9-3).
    for (const group of added) {
      expect(groups[s.getLogicalId(group.node.defaultChild as never)]?.Properties.RetentionInDays).toBe(14);
    }
    expect(Object.keys(groups).length).toBeGreaterThanOrEqual(2);
    for (const group of Object.values(groups)) {
      expect(group.Properties.RetentionInDays).toBe(14);
    }
  });
});
