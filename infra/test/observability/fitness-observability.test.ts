import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { REGION } from '../../lib/config';
import { FitnessStack } from '../../lib/fitness-stack';
import { FitnessObservability } from '../../lib/observability/fitness-observability';
import { LOG_RETENTION } from '../../lib/observability/log-retention';

// PLAN-001/TASK-34: alarms, availability dashboard and logs (DES-001 §8 NFR-5, NFR-8, §13), on the real environment stacks.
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

  test('has three alarms, each notifying the alarm topic and quiet without traffic', () => {
    const alarms = Object.values(template.findResources('AWS::CloudWatch::Alarm'));
    expect(alarms.map((a) => a.Properties.AlarmName).sort()).toEqual([
      `fitness-${environmentName}-api-5xx-rate`,
      `fitness-${environmentName}-api-latency`,
      `fitness-${environmentName}-email-delivery-errors`,
    ]);
    for (const alarm of alarms) {
      expect(alarm.Properties.AlarmActions).toEqual([topic]);
      expect(alarm.Properties.TreatMissingData).toBe('notBreaching');
      expect(alarm.Properties.ComparisonOperator).toBe('GreaterThanThreshold');
    }
  });

  test('alarms when more than 0.5% of the API requests answer 5xx (NFR-5)', () => {
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: `fitness-${environmentName}-api-5xx-rate`,
      Threshold: 0.5,
      EvaluationPeriods: 1,
      Metrics: Match.arrayWith([Match.objectLike({ Expression: '100 * FILL(errors, 0) / requests' })]),
    });
    const alarm = Object.values(
      template.findResources('AWS::CloudWatch::Alarm', {
        Properties: { AlarmName: `fitness-${environmentName}-api-5xx-rate` },
      }),
    )[0];
    const metrics = alarm.Properties.Metrics.filter((m: { MetricStat?: unknown }) => m.MetricStat).map(
      (m: { Id: string; MetricStat: { Metric: object; Stat: string; Period: number } }) => ({ id: m.Id, ...m.MetricStat }),
    );
    const metric = (id: string, name: string) => ({
      id,
      Stat: 'Sum',
      Period: 300,
      Metric: { Namespace: 'AWS/ApiGateway', MetricName: name, Dimensions: [{ Name: 'ApiId', Value: apiId }] },
    });
    expect(metrics).toHaveLength(2);
    expect(metrics).toEqual(expect.arrayContaining([metric('errors', '5xx'), metric('requests', 'Count')]));
  });

  test('alarms when the p95 latency stays above 500 ms for 15 minutes', () => {
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: `fitness-${environmentName}-api-latency`,
      Namespace: 'AWS/ApiGateway',
      MetricName: 'Latency',
      Dimensions: [{ Name: 'ApiId', Value: apiId }],
      ExtendedStatistic: 'p95',
      Period: 300,
      EvaluationPeriods: 3,
      Threshold: 500,
    });
  });

  test("exports Cognito's email delivery errors to a log group and alarms on any of them (DES-001 §13)", () => {
    template.hasResourceProperties('AWS::Cognito::LogDeliveryConfiguration', {
      UserPoolId: { Ref: stack.getLogicalId(stack.identity.userPool.node.defaultChild as never) },
      LogConfigurations: [
        { EventSource: 'userNotification', LogLevel: 'ERROR', CloudWatchLogsConfiguration: { LogGroupArn: Match.anyValue() } },
      ],
    });
    template.hasResourceProperties('AWS::Logs::MetricFilter', {
      FilterPattern: '',
      MetricTransformations: [
        { MetricNamespace: `FitnessTracker/${environmentName}`, MetricName: 'EmailDeliveryErrors', MetricValue: '1' },
      ],
    });
    template.hasResourceProperties('AWS::CloudWatch::Alarm', {
      AlarmName: `fitness-${environmentName}-email-delivery-errors`,
      Namespace: `FitnessTracker/${environmentName}`,
      MetricName: 'EmailDeliveryErrors',
      Statistic: 'Sum',
      Threshold: 0,
    });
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
    });
    expect(stage.Properties.AccessLogSettings.DestinationArn).toBeDefined();
  });

  test("masks email addresses in Cognito's error log (DES-001 §8)", () => {
    template.hasResourceProperties('AWS::Logs::LogGroup', {
      LogGroupName: `/aws/vendedlogs/fitness-${environmentName}/email-errors`,
      DataProtectionPolicy: Match.objectLike({
        Statement: Match.arrayWith([Match.objectLike({ Operation: { Deidentify: { MaskConfig: {} } } })]),
      }),
    });
    expect(JSON.stringify(template.findResources('AWS::Logs::LogGroup'))).toContain('data-identifier/EmailAddress');
  });

  test('keeps every log group 14 days', () => {
    const groups = Object.values(template.findResources('AWS::Logs::LogGroup'));
    const names = groups.map((g) => g.Properties.LogGroupName).filter(Boolean);
    expect(names).toEqual(
      expect.arrayContaining([
        `/aws/vendedlogs/fitness-${environmentName}/api-access`,
        `/aws/vendedlogs/fitness-${environmentName}/email-errors`,
      ]),
    );
    for (const group of groups) {
      expect(group.Properties.RetentionInDays).toBe(LOG_RETENTION);
    }
  });

  test('puts no email subscription or address into the template (DES-001 §9)', () => {
    template.resourceCountIs('AWS::SNS::Subscription', 0);
  });
});
