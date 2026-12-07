import { ArnFormat, Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { CfnStage, IHttpApi, IHttpStage } from 'aws-cdk-lib/aws-apigatewayv2';
import {
  Alarm,
  ComparisonOperator,
  Dashboard,
  GraphWidget,
  IMetric,
  MathExpression,
  SingleValueWidget,
  TreatMissingData,
} from 'aws-cdk-lib/aws-cloudwatch';
import { SnsAction } from 'aws-cdk-lib/aws-cloudwatch-actions';
import { CfnLogDeliveryConfiguration, IUserPool } from 'aws-cdk-lib/aws-cognito';
import { DataIdentifier, DataProtectionPolicy, FilterPattern, LogGroup, MetricFilter } from 'aws-cdk-lib/aws-logs';
import { Topic } from 'aws-cdk-lib/aws-sns';
import { Construct, IConstruct } from 'constructs';
import { EnvironmentName } from '../config';
import type { FitnessStack } from '../fitness-stack';
import { LOG_RETENTION } from './retention-period';

/** The share of 5xx answers that SPEC-001/NFR-5 (99.5% availability) leaves room for, in percent. */
export const SERVER_ERROR_RATE_PERCENT = 0.5;
/** SPEC-001/NFR-1: p95 response time below 500 ms. */
export const LATENCY_P95_MS = 500;
export const ALARM_PERIOD = Duration.minutes(5);
/** One slow period is often a single cold start at this traffic (DES-001 §13), so latency must stay high for 15 minutes. */
export const LATENCY_PERIODS = 3;
/** The window of the monthly availability figure (SPEC-001/NFR-5). */
export const AVAILABILITY_WINDOW = Duration.days(30);

/**
 * One line per request that reaches the API (SPEC-001/NFR-8). It also covers the 5xx answers the function can't log itself, such
 * as a timeout or a throttled invocation. Only these fields: never headers, bodies, query strings or claims other than the user id.
 */
export const ACCESS_LOG_FIELDS = {
  requestId: '$context.requestId',
  userId: '$context.authorizer.claims.sub',
  route: '$context.routeKey',
  status: '$context.status',
};

export interface FitnessObservabilityProps {
  readonly environmentName: EnvironmentName;
  /** The environment's HTTP API and its stage (COMP-5). */
  readonly httpApi: IHttpApi;
  readonly apiStage: IHttpStage;
  /** The environment's user pool, which sends the emails (COMP-4, COMP-9). */
  readonly userPool: IUserPool;
}

/**
 * COMP-10: the alarms, the availability metric and its dashboard for one environment (DES-001 §8 NFR-5, NFR-8, §13).
 * Every alarm notifies [alertTopic], which has no subscription in code: the tech lead subscribes by hand, so no email address is
 * in the repository or the CI logs (DES-001 §9). See README.md in this folder.
 */
export class FitnessObservability extends Construct {
  readonly alertTopic: Topic;
  readonly serverErrorAlarm: Alarm;
  readonly latencyAlarm: Alarm;
  readonly emailDeliveryAlarm: Alarm;
  readonly dashboard: Dashboard;

  constructor(scope: Construct, id: string, props: FitnessObservabilityProps) {
    super(scope, id);
    const name = `fitness-${props.environmentName}`;
    this.alertTopic = new Topic(this, 'AlertTopic', { displayName: `Fitness tracker ${props.environmentName} alarms` });

    this.addAccessLog(name, props.apiStage);
    const emailErrors = this.emailDeliveryErrors(name, props.environmentName, props.userPool);

    this.serverErrorAlarm = this.addAlarm('ServerErrorRateAlarm', {
      alarmName: `${name}-api-5xx-rate`,
      alarmDescription: `More than ${SERVER_ERROR_RATE_PERCENT}% of API requests answered 5xx (SPEC-001/NFR-5).`,
      metric: serverErrorRate(props.httpApi, ALARM_PERIOD),
      threshold: SERVER_ERROR_RATE_PERCENT,
      evaluationPeriods: 1,
    });
    const latency = props.httpApi.metric('Latency', { statistic: 'p95', period: ALARM_PERIOD });
    this.latencyAlarm = this.addAlarm('LatencyAlarm', {
      alarmName: `${name}-api-latency`,
      alarmDescription: `API p95 latency above ${LATENCY_P95_MS} ms (SPEC-001/NFR-1).`,
      metric: latency,
      threshold: LATENCY_P95_MS,
      evaluationPeriods: LATENCY_PERIODS,
    });
    this.emailDeliveryAlarm = this.addAlarm('EmailDeliveryAlarm', {
      alarmName: `${name}-email-delivery-errors`,
      alarmDescription: 'Cognito could not deliver an email (DES-001 §13).',
      metric: emailErrors,
      threshold: 0,
      evaluationPeriods: 1,
    });

    this.dashboard = new Dashboard(this, 'Dashboard', {
      dashboardName: `${name}-availability`,
      defaultInterval: AVAILABILITY_WINDOW,
    });
    this.dashboard.addWidgets(
      new SingleValueWidget({
        title: 'Availability over the shown time range (target: at least 99.5% monthly)',
        metrics: [availability(props.httpApi, AVAILABILITY_WINDOW)],
        setPeriodToTimeRange: true,
        fullPrecision: true,
        width: 24,
      }),
    );
    this.dashboard.addWidgets(
      new GraphWidget({ title: 'Availability per day (%)', left: [availability(props.httpApi, Duration.days(1))], width: 12 }),
      new GraphWidget({ title: '5xx rate (%)', left: [serverErrorRate(props.httpApi, ALARM_PERIOD)], width: 12 }),
    );
    this.dashboard.addWidgets(
      new GraphWidget({ title: 'Latency p95 (ms)', left: [latency], width: 12 }),
      new GraphWidget({ title: 'Email delivery errors', left: [emailErrors], width: 12 }),
    );
  }

  /** An alarm above [threshold] that notifies the topic. No traffic means no data, which is not a problem. */
  private addAlarm(
    id: string,
    props: { alarmName: string; alarmDescription: string; metric: IMetric; threshold: number; evaluationPeriods: number },
  ): Alarm {
    const alarm = new Alarm(this, id, {
      ...props,
      comparisonOperator: ComparisonOperator.GREATER_THAN_THRESHOLD,
      treatMissingData: TreatMissingData.NOT_BREACHING,
    });
    alarm.addAlarmAction(new SnsAction(this.alertTopic));
    return alarm;
  }

  private addAccessLog(name: string, stage: IHttpStage): void {
    const logGroup = this.vendedLogGroup('ApiAccessLog', `/aws/vendedlogs/${name}/api-access`);
    // DES-001 §8 NFR-8. The stage is COMP-5's (lib/api), which creates it without access logs; this setting belongs there
    // (PLAN-001 Q-TASK-34-6).
    (stage.node.defaultChild as CfnStage).accessLogSettings = {
      destinationArn: logGroup.logGroupArn,
      format: JSON.stringify(ACCESS_LOG_FIELDS),
    };
  }

  /**
   * Cognito has no metric for emails it can't deliver. It exports those errors to a log group (event source `userNotification`),
   * and this counts them. The group receives nothing else, so every event counts.
   */
  private emailDeliveryErrors(name: string, environmentName: EnvironmentName, userPool: IUserPool): IMetric {
    // Cognito writes these entries. An email address in one is masked when read, but still stored for the retention period, and
    // logs:Unmask shows it. DES-001 §8 wants no email addresses in logs: not verified for these entries (PLAN-001 Q-TASK-34-5).
    const logGroup = this.vendedLogGroup(
      'EmailErrorLog',
      `/aws/vendedlogs/${name}/email-errors`,
      new DataProtectionPolicy({ identifiers: [DataIdentifier.EMAILADDRESS] }),
    );
    new CfnLogDeliveryConfiguration(this, 'EmailErrorLogDelivery', {
      userPoolId: userPool.userPoolId,
      logConfigurations: [
        {
          eventSource: 'userNotification',
          logLevel: 'ERROR',
          cloudWatchLogsConfiguration: {
            // Without the trailing `:*` of LogGroup.logGroupArn.
            logGroupArn: Stack.of(this).formatArn({
              service: 'logs',
              resource: 'log-group',
              resourceName: logGroup.logGroupName,
              arnFormat: ArnFormat.COLON_RESOURCE_NAME,
            }),
          },
        },
      ],
    });
    const filter = new MetricFilter(this, 'EmailErrorFilter', {
      logGroup,
      filterPattern: FilterPattern.allEvents(),
      metricNamespace: `FitnessTracker/${environmentName}`,
      metricName: 'EmailDeliveryErrors',
      metricValue: '1',
    });
    return filter.metric({ statistic: 'Sum', period: ALARM_PERIOD });
  }

  /** A log group for logs an AWS service delivers; the `/aws/vendedlogs/` prefix keeps the account's log resource policy small. */
  private vendedLogGroup(id: string, logGroupName: string, dataProtectionPolicy?: DataProtectionPolicy): LogGroup {
    // Destroyed with the stack: a retained group with a fixed name would block the next deployment.
    return new LogGroup(this, id, {
      logGroupName,
      dataProtectionPolicy,
      retention: LOG_RETENTION,
      removalPolicy: RemovalPolicy.DESTROY,
    });
  }
}

/** Adds [FitnessObservability] to [node] if it is an environment stack that doesn't have it yet; see LogRetentionAspect. */
export function addObservability(node: IConstruct): void {
  const isEnvironmentStack = Stack.isStack(node) && 'environmentName' in node && 'httpApi' in node && 'identity' in node;
  if (!isEnvironmentStack || node.node.tryFindChild('Observability')) {
    return;
  }
  const stack = node as FitnessStack;
  new FitnessObservability(stack, 'Observability', {
    environmentName: stack.environmentName,
    httpApi: stack.httpApi.api,
    apiStage: stack.httpApi.stage,
    userPool: stack.identity.userPool,
  });
}

/** The metrics API Gateway publishes for the whole API, for use in an expression. */
function requestMetrics(api: IHttpApi, period: Duration) {
  return {
    requests: api.metricCount({ statistic: 'Sum', period }),
    errors: api.metricServerError({ statistic: 'Sum', period }),
  };
}

/** The share of requests answered with 5xx, in percent. */
function serverErrorRate(api: IHttpApi, period: Duration): MathExpression {
  return new MathExpression({
    label: '5xx rate',
    expression: '100 * FILL(errors, 0) / requests',
    usingMetrics: requestMetrics(api, period),
    period,
  });
}

/** The availability metric of SPEC-001/NFR-5: the share of requests not answered with 5xx, in percent. */
function availability(api: IHttpApi, period: Duration): MathExpression {
  return new MathExpression({
    label: 'Availability',
    expression: '100 - 100 * FILL(errors, 0) / requests',
    usingMetrics: requestMetrics(api, period),
    period,
  });
}
