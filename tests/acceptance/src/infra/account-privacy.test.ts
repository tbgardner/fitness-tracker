import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../../../infra/bin/fitness';

// Infra level (TST-001 levels: infra): CDK assertions on the synthesised dev and prod templates.
const MAX_DAYS = 30;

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
    expect(Object.keys(all).sort()).toEqual(['fitness-dev', 'fitness-prod']);

    for (const [stackName, template] of Object.entries(all)) {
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
