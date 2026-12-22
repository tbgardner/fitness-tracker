import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../../../infra/bin/fitness';

// Infra level (TST-001 levels: infra): CDK assertions on the synthesised dev and prod templates.
const MAX_DAYS = 30;
const EDGE_STACKS = ['fitness-dev-edge', 'fitness-prod-edge'];
const DATA_STORES = [
  'AWS::DynamoDB::GlobalTable',
  'AWS::DynamoDB::Table',
  'AWS::S3::Bucket',
  'AWS::Cognito::UserPool',
  'AWS::Logs::LogGroup',
  'AWS::Backup::BackupPlan',
];

type Resource = { Type: string; Properties?: Record<string, any> };

function templates(): Record<string, Template> {
  const app: App = buildApp();
  const result: Record<string, Template> = {};
  for (const stack of app.synth().stacks) {
    result[stack.stackName] = Template.fromJSON(stack.template);
  }
  return result;
}

function resourcesOf(template: Template, type: string): Array<[string, Resource]> {
  return Object.entries(template.toJSON().Resources as Record<string, Resource>).filter(([, r]) => r.Type === type);
}

describe('Account and privacy: infra', () => {
  const all = templates();

  test('TC-3.3.1 no store keeps user data for more than 30 days after deletion', () => {
    // ARCH-003 D-2: the edge stacks hold a certificate and no user data, so they have nothing to keep; any other stack is checked.
    const isEdge = (name: string) => EDGE_STACKS.includes(name);
    expect(Object.keys(all).filter((name) => !isEdge(name)).sort()).toEqual(['fitness-dev', 'fitness-prod']);

    for (const [stackName, template] of Object.entries(all)) {
      if (isEdge(stackName)) {
        const stores = DATA_STORES.flatMap((type) => resourcesOf(template, type).map(([id]) => id));
        expect([stackName, stores]).toEqual([stackName, []]);
        continue;
      }

      // Backups: every DynamoDB table has point-in-time recovery on, with a window of at most 30 days.
      const tables = [
        ...resourcesOf(template, 'AWS::DynamoDB::GlobalTable'),
        ...resourcesOf(template, 'AWS::DynamoDB::Table'),
      ];
      expect(tables.length).toBeGreaterThan(0);
      for (const [id, table] of tables) {
        const specs: any[] = table.Properties?.Replicas
          ? table.Properties.Replicas.map((r: any) => r.PointInTimeRecoverySpecification)
          : [table.Properties?.PointInTimeRecoverySpecification];
        for (const spec of specs) {
          const days = spec?.RecoveryPeriodInDays ?? (spec?.PointInTimeRecoveryEnabled ? 35 : 0);
          expect([stackName, id, days <= MAX_DAYS]).toEqual([stackName, id, true]);
        }
      }

      // No AWS Backup plan keeps a recovery point for more than 30 days (and none may keep one forever).
      for (const [id, plan] of resourcesOf(template, 'AWS::Backup::BackupPlan')) {
        for (const rule of plan.Properties?.BackupPlan?.BackupPlanRule ?? []) {
          const days = rule.Lifecycle?.DeleteAfterDays ?? Infinity;
          expect([stackName, id, days <= MAX_DAYS]).toEqual([stackName, id, true]);
        }
      }

      // Logs: every log group has a retention of at most 30 days.
      for (const [id, group] of resourcesOf(template, 'AWS::Logs::LogGroup')) {
        const days = group.Properties?.RetentionInDays ?? Infinity;
        expect([stackName, id, days <= MAX_DAYS]).toEqual([stackName, id, true]);
      }

      // A Lambda function without an explicit log group writes to an implicit group that never expires and is not in the
      // template. So every function names a log group of this template, which the check above covers.
      const logGroupIds = new Set(resourcesOf(template, 'AWS::Logs::LogGroup').map(([id]) => id));
      const refId = (value: any): string | undefined => value?.Ref ?? value?.['Fn::GetAtt']?.[0];
      for (const [id, fn] of resourcesOf(template, 'AWS::Lambda::Function')) {
        const target = refId(fn.Properties?.LoggingConfig?.LogGroup);
        expect([stackName, id, target !== undefined && logGroupIds.has(target)]).toEqual([stackName, id, true]);
      }

      // Any API stage access log goes to a log group of this template.
      for (const [id, stage] of [
        ...resourcesOf(template, 'AWS::ApiGatewayV2::Stage'),
        ...resourcesOf(template, 'AWS::ApiGateway::Stage'),
      ]) {
        const destination = stage.Properties?.AccessLogSettings?.DestinationArn;
        if (destination === undefined) continue;
        const target = refId(destination);
        expect([stackName, id, target !== undefined && logGroupIds.has(target)]).toEqual([stackName, id, true]);
      }

      // Versioned buckets expire old versions within 30 days.
      for (const [id, bucket] of resourcesOf(template, 'AWS::S3::Bucket')) {
        if (bucket.Properties?.VersioningConfiguration?.Status !== 'Enabled') continue;
        const rules: any[] = bucket.Properties?.LifecycleConfiguration?.Rules ?? [];
        const days = Math.min(
          ...rules
            .filter((r) => r.Status === 'Enabled')
            .map((r) => r.NoncurrentVersionExpiration?.NoncurrentDays ?? r.NoncurrentVersionExpirationInDays ?? Infinity),
          Infinity,
        );
        expect([stackName, id, days <= MAX_DAYS]).toEqual([stackName, id, true]);
      }
    }
  });
});
