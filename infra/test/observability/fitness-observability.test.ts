import { mkdtempSync, rmSync, writeFileSync } from 'fs';
import { tmpdir } from 'os';
import { join } from 'path';
import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { REGION } from '../../lib/config';
import { FitnessStack, webAppDirContextKey } from '../../lib/fitness-stack';
import { FitnessObservability } from '../../lib/observability/fitness-observability';
import { LOG_RETENTION } from '../../lib/observability/log-retention';

// PLAN-001/TASK-34: alarms, availability dashboard and logs (DES-001 §8 NFR-5, NFR-8), on the real environment stacks.
describe.each(['dev', 'prod'] as const)('observability of %s', (environmentName) => {
  const stack = new FitnessStack(new App(), `fitness-${environmentName}`, {
    environmentName,
    env: { region: REGION },
  });
  // Synthesis runs the stack's aspects, which add the construct: the test creates nothing itself.
  const template = Template.fromStack(stack);
  const observability = stack.node.findChild('Observability') as FitnessObservability;
  const topic = { Ref: stack.getLogicalId(observability.alertTopic.node.defaultChild as never) };
  const apiId = { Ref: stack.getLogicalId(stack.httpApi.api.node.defaultChild as never) };

  test('has its alarms, each notifying the alarm topic and quiet without traffic', () => {
    const alarms = Object.values(template.findResources('AWS::CloudWatch::Alarm'));
    expect(alarms.map((a) => a.Properties.AlarmName).sort()).toEqual([
      `fitness-${environmentName}-account-deletion-failed`,
      `fitness-${environmentName}-account-deletion-start-failed`,
      ...(environmentName === 'prod'
        ? ['fitness-prod-api-5xx-rate', 'fitness-prod-api-latency', 'fitness-prod-mail-forwarder-errors']
        : ['fitness-dev-test-provider-cap-reached']),
    ].sort());
    for (const alarm of alarms) {
      expect(alarm.Properties.AlarmActions).toEqual([topic]);
      expect(alarm.Properties.TreatMissingData).toBe('notBreaching');
      expect(alarm.Properties.ComparisonOperator).toBe('GreaterThanThreshold');
    }
  });

  // PLAN-001/TASK-62 (DES-001 §9 "Failed account deletions"): one alarm on the failed-deletions queue, one on the metric.
  test('alarms on a message in the failed-deletions queue', () => {
    const queueId = stack.getLogicalId(stack.accountDeletion.failedQueue.node.defaultChild as never);
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: `fitness-${environmentName}-account-deletion-failed`,
      Namespace: 'AWS/SQS',
      MetricName: 'ApproximateNumberOfMessagesVisible',
      Dimensions: [{ Name: 'QueueName', Value: { 'Fn::GetAtt': [queueId, 'QueueName'] } }],
      Threshold: 0,
      EvaluationPeriods: 1,
    });
  });

  // PLAN-003/TASK-23 (ARCH-003 D-6): one alarm on the forwarder's errors, in prod, where the forwarder is.
  test('alarms on any error of the mail forwarder, in prod only', () => {
    if (environmentName === 'dev') {
      expect(JSON.stringify(template.toJSON())).not.toContain('mail-forwarder');
      return;
    }
    const fn = stack.getLogicalId(stack.mailForwarder!.function.node.defaultChild as never);
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: 'fitness-prod-mail-forwarder-errors',
      Namespace: 'AWS/Lambda',
      MetricName: 'Errors',
      Dimensions: [{ Name: 'FunctionName', Value: { Ref: fn } }],
      Statistic: 'Sum',
      Threshold: 0,
      EvaluationPeriods: 1,
    });
  });

  // PLAN-004/TASK-37 (ARCH-004 D-8, §11.2): a metric filter on the stand-in's cap line and one alarm, in dev only.
  test('alarms when the stand-in reaches its monthly cap, in dev only', () => {
    if (environmentName === 'prod') {
      expect(template.findResources('AWS::Logs::MetricFilter')).toEqual({});
      expect(JSON.stringify(template.toJSON())).not.toContain('test-provider-cap');
      return;
    }
    const logGroup = stack.getLogicalId(stack.testProvider!.logGroup.node.defaultChild as never);
    template.hasResourceProperties('AWS::Logs::MetricFilter', {
      LogGroupName: { Ref: logGroup },
      FilterPattern: '"test provider: cap reached"',
      MetricTransformations: [
        { MetricNamespace: 'Fitness', MetricName: 'TestProviderCapReached', MetricValue: '1', DefaultValue: 0 },
      ],
    });
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: 'fitness-dev-test-provider-cap-reached',
      Namespace: 'Fitness',
      MetricName: 'TestProviderCapReached',
      Statistic: 'Sum',
      Threshold: 0,
      EvaluationPeriods: 1,
      AlarmActions: [topic],
    });
  });

  test('alarms on any AccountDeletionStartFailed', () => {
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: `fitness-${environmentName}-account-deletion-start-failed`,
      Namespace: 'Fitness',
      MetricName: 'AccountDeletionStartFailed',
      Statistic: 'Sum',
      Threshold: 0,
      EvaluationPeriods: 1,
    });
  });

  // FLC-161: AWS bills an alarm per metric it reads, and 10 are free for the whole account.
  test('has alarms that read 7 metrics in prod and 3 in dev, the 10 that are free', () => {
    const metrics = Object.values(template.findResources('AWS::CloudWatch::Alarm')).map(
      (a) => a.Properties.Metrics?.filter((q: { MetricStat?: object }) => q.MetricStat).length ?? 1,
    );
    expect(metrics.reduce((sum, n) => sum + n, 0)).toBe(environmentName === 'prod' ? 7 : 3);
  });

  /** The alarm's properties, its expression and the API Gateway metrics the expression reads. */
  const mathAlarm = (name: string) => {
    const [alarm] = Object.values(
      template.findResources('AWS::CloudWatch::Alarm', { Properties: { AlarmName: `fitness-${environmentName}-${name}` } }),
    );
    type Query = { Id: string; Expression?: string; MetricStat?: { Metric: object; Stat: string; Period: number } };
    const queries: Query[] = alarm.Properties.Metrics;
    return {
      properties: alarm.Properties,
      expression: queries.find((q) => q.Expression)?.Expression,
      metrics: Object.fromEntries(queries.filter((q) => q.MetricStat).map((q) => [q.Id, q.MetricStat])),
    };
  };
  const apiMetric = (name: string, stat: string, period: number) => ({
    Stat: stat,
    Period: period,
    Metric: { Namespace: 'AWS/ApiGateway', MetricName: name, Dimensions: [{ Name: 'ApiId', Value: apiId }] },
  });

  test('alarms when over 0.5% of the requests, and at least 3, answer 5xx in 15 minutes (NFR-5), in prod only', () => {
    if (environmentName === 'dev') {
      return; // the first test lists dev's alarms
    }
    const alarm = mathAlarm('api-5xx-rate');
    expect(alarm.expression).toBe('IF(FILL(errors, 0) >= 3, 100 * FILL(errors, 0) / requests, 0)');
    expect(alarm.metrics).toEqual({ errors: apiMetric('5xx', 'Sum', 900), requests: apiMetric('Count', 'Sum', 900) });
    expect(alarm.properties).toMatchObject({ Threshold: 0.5, EvaluationPeriods: 1 });
  });

  test('alarms when the p95 latency of three busy 5-minute periods in a row is above 500 ms, in prod only', () => {
    if (environmentName === 'dev') {
      return; // the first test lists dev's alarms
    }
    const alarm = mathAlarm('api-latency');
    expect(alarm.expression).toBe('IF(requests >= 20, latency, 0)');
    expect(alarm.metrics).toEqual({ latency: apiMetric('Latency', 'p95', 300), requests: apiMetric('Count', 'Sum', 300) });
    expect(alarm.properties).toMatchObject({ Threshold: 500, EvaluationPeriods: 3 });
  });

  test('has the forced-5xx switch in dev only: a deny on the table, attached to nothing (Q-TASK-34-3)', () => {
    const policies = Object.values(
      template.findResources('AWS::IAM::ManagedPolicy', {
        Properties: { ManagedPolicyName: 'fitness-dev-force-server-error' },
      }),
    );
    if (environmentName === 'prod') {
      expect(policies).toHaveLength(0);
      expect(JSON.stringify(template.toJSON())).not.toMatch(/force-server-error|ForcedServerError/);
      return;
    }
    expect(policies).toHaveLength(1);
    const table = stack.getLogicalId(stack.table.table.node.defaultChild as never);
    expect(policies[0].Properties.PolicyDocument.Statement).toEqual([
      { Effect: 'Deny', Action: 'dynamodb:*', Resource: { 'Fn::GetAtt': [table, 'Arn'] } },
    ]);
    expect(policies[0].Properties.Roles).toBeUndefined();
  });

  test('asks Cognito for no log, which could hold email addresses (DES-001 §8, Q-TASK-34-5)', () => {
    template.resourceCountIs('AWS::Cognito::LogDeliveryConfiguration', 0);
  });

  test('has the availability dashboard (NFR-5)', () => {
    template.hasResourceProperties('AWS::CloudWatch::Dashboard', { DashboardName: `fitness-${environmentName}-availability` });
    const body = JSON.stringify(Object.values(template.findResources('AWS::CloudWatch::Dashboard'))[0].Properties.DashboardBody);
    expect(body).toContain('100 - 100 * FILL(errors, 0) / requests');
    expect(body).toContain('-P30D');
  });

  test('logs each API request with request id and user id, and no header, body or token (NFR-8)', () => {
    const stage = Object.values(template.findResources('AWS::ApiGatewayV2::Stage'))[0];
    expect(JSON.parse(stage.Properties.AccessLogSettings.Format)).toEqual({
      requestId: '$context.requestId',
      userId: '$context.authorizer.claims.sub',
      route: '$context.routeKey',
      status: '$context.status',
      latency: '$context.responseLatency',
      integrationError: '$context.integrationErrorMessage',
    });
    expect(stage.Properties.AccessLogSettings.DestinationArn).toBeDefined();
  });

  test('keeps every log group 14 days', () => {
    const groups = Object.values(template.findResources('AWS::Logs::LogGroup'));
    const names = groups.map((g) => g.Properties.LogGroupName).filter(Boolean);
    expect(names).toContain(`/aws/vendedlogs/fitness-${environmentName}/api-access`);
    for (const group of groups) {
      expect(group.Properties.RetentionInDays).toBe(LOG_RETENTION);
    }
  });

  test('writes no CloudFront or S3 access log, which would hold IP addresses (NFR-8)', () => {
    for (const distribution of Object.values(template.findResources('AWS::CloudFront::Distribution'))) {
      expect(distribution.Properties.DistributionConfig.Logging).toBeUndefined();
    }
    for (const bucket of Object.values(template.findResources('AWS::S3::Bucket'))) {
      expect(bucket.Properties?.LoggingConfiguration).toBeUndefined();
    }
  });

  test('puts no email subscription or address into the template (DES-001 §9)', () => {
    template.resourceCountIs('AWS::SNS::Subscription', 0);
  });
});

// PLAN-001/TASK-39: the stacks as the deployment workflow builds them, with the web app folder (SPEC-001/US-3.AC-3).
describe.each(['dev', 'prod'] as const)('%s built with the web app upload', (environmentName) => {
  const webAppDir = mkdtempSync(join(tmpdir(), 'web-app-'));
  writeFileSync(join(webAppDir, 'index.html'), '<!doctype html>');
  const app = new App({ context: { [webAppDirContextKey(environmentName)]: webAppDir } });
  const template = Template.fromStack(
    new FitnessStack(app, `fitness-${environmentName}`, { environmentName, env: { region: REGION } }),
  );
  afterAll(() => rmSync(webAppDir, { recursive: true }));

  test('every function, the upload included, logs to a log group of the stack that keeps logs 14 days', () => {
    template.resourceCountIs('Custom::CDKBucketDeployment', 1);
    const groups = template.findResources('AWS::Logs::LogGroup');
    const functions = Object.entries(template.findResources('AWS::Lambda::Function'));
    expect(functions.some(([id]) => id.startsWith('CustomCDKBucketDeployment'))).toBe(true);
    for (const [id, fn] of functions) {
      const group = groups[fn.Properties.LoggingConfig?.LogGroup?.Ref];
      expect([id, group?.Properties.RetentionInDays]).toEqual([id, LOG_RETENTION]);
    }
  });
});
