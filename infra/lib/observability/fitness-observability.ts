import { Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { CfnStage, IHttpApi, IHttpStage } from 'aws-cdk-lib/aws-apigatewayv2';
import {
  Alarm,
  ComparisonOperator,
  Dashboard,
  Metric,
  GraphWidget,
  IMetric,
  MathExpression,
  SingleValueWidget,
  TreatMissingData,
} from 'aws-cdk-lib/aws-cloudwatch';
import { SnsAction } from 'aws-cdk-lib/aws-cloudwatch-actions';
import { ITable } from 'aws-cdk-lib/aws-dynamodb';
import { IFunction } from 'aws-cdk-lib/aws-lambda';
import { IQueue } from 'aws-cdk-lib/aws-sqs';
import { FilterPattern, ILogGroup, LogGroup, MetricFilter } from 'aws-cdk-lib/aws-logs';
import { Topic } from 'aws-cdk-lib/aws-sns';
import { Construct, IConstruct } from 'constructs';
import { EnvironmentName } from '../config';
import type { FitnessStack } from '../fitness-stack';
import { ForcedServerError } from './forced-server-error';
import { LOG_RETENTION } from './retention-period';

/** The share of 5xx answers that SPEC-001/NFR-5 (99.5% availability) leaves room for, in percent. */
export const SERVER_ERROR_RATE_PERCENT = 0.5;
/** SPEC-001/NFR-1: p95 response time below 500 ms. */
export const LATENCY_P95_MS = 500;
/** The 5xx alarm judges 15 minutes at a time, and needs this many errors besides the rate (PLAN-001 Q-TASK-34-2). */
export const SERVER_ERROR_PERIOD = Duration.minutes(15);
export const SERVER_ERROR_MIN_COUNT = 3;
export const LATENCY_PERIOD = Duration.minutes(5);
/** One slow period is often a single cold start at this traffic (DES-001 §13), so latency must stay high for 15 minutes. */
export const LATENCY_PERIODS = 3;
/** A period with fewer requests says nothing about the p95, so it never counts as slow (PLAN-001 Q-TASK-34-2). */
export const LATENCY_MIN_REQUESTS = 20;
/** The window of the monthly availability figure (SPEC-001/NFR-5). */
export const AVAILABILITY_WINDOW = Duration.days(30);

/**
 * One line per request that reaches the API (SPEC-001/NFR-8). It also covers the 5xx answers the function can't log itself, such
 * as a timeout or a throttled invocation. Only these fields (PLAN-001 Q-TASK-34-4): never the IP address, user agent, query
 * string, headers, body or claims other than the user's `sub`.
 */
export const ACCESS_LOG_FIELDS = {
  requestId: '$context.requestId',
  userId: '$context.authorizer.claims.sub',
  route: '$context.routeKey',
  status: '$context.status',
  latency: '$context.responseLatency',
  integrationError: '$context.integrationErrorMessage',
};

/** The metric requestAccountDeletion logs when it can't start the deletion function, in embedded metric format (DES-001 §9). */
export const DELETION_START_FAILED_NAMESPACE = 'Fitness';
export const DELETION_START_FAILED_METRIC = 'AccountDeletionStartFailed';

/** ARCH-004 D-8: the line the stand-in logs when its monthly cap of billed users refuses a sign-in (backend CAP_REACHED_LOG_MARKER). */
export const TEST_PROVIDER_CAP_LOG_MARKER = 'test provider: cap reached';
export const TEST_PROVIDER_CAP_METRIC = 'TestProviderCapReached';

export interface FitnessObservabilityProps {
  readonly environmentName: EnvironmentName;
  /** The environment's HTTP API and its stage (COMP-5). */
  readonly httpApi: IHttpApi;
  readonly apiStage: IHttpStage;
  /** The environment's table (COMP-7), which dev's forced-5xx switch denies. */
  readonly table: ITable;
  /** The deletion function's on-failure queue (COMP-6): a message in it is a deletion that failed for good. */
  readonly deletionFailedQueue: IQueue;
  /** Prod only (ARCH-003 D-6): the contact address forwarder, COMP-6's function. */
  readonly mailForwarder?: IFunction;
  /** Dev only (ARCH-004 D-8): the stand-in provider's log group (COMP-13). */
  readonly testProviderLogGroup?: ILogGroup;
}

/**
 * COMP-10: the alarms, the availability metric and its dashboard for one environment (DES-001 §8 NFR-5, NFR-8).
 * There is no alarm on Cognito email delivery errors (DES-001 §13): it would read a log Cognito writes, which may hold email
 * addresses, so it was removed; v1 accepts the risk (PLAN-001 Q-TASK-34-5, Q-TASK-34-7; D-13 in DES-001's next version).
 * Every alarm notifies [alertTopic], which has no subscription in code: the tech lead subscribes by hand, so no email address is
 * in the repository or the CI logs (DES-001 §9). See README.md in this folder.
 */
export class FitnessObservability extends Construct {
  readonly alertTopic: Topic;
  /** Prod only (FLC-161): AWS bills a metric math alarm per metric it reads, and dev's two would pass the 10 free ones. */
  readonly serverErrorAlarm?: Alarm;
  /** Prod only (FLC-161), as [serverErrorAlarm]. */
  readonly latencyAlarm?: Alarm;
  /** A failed account deletion is queued (DES-001 §9 "Failed account deletions"). */
  readonly deletionFailedAlarm: Alarm;
  /** A deletion couldn't be started. */
  readonly deletionStartFailedAlarm: Alarm;
  /** Prod only (ARCH-003 D-6): the forwarder function failed; the message stays in its bucket for 14 days. */
  readonly mailForwarderErrorAlarm?: Alarm;
  /** Dev only (ARCH-004 D-8, §11.2): the stand-in refused a sign-in because the month's cap of billed users is reached. */
  readonly testProviderCapAlarm?: Alarm;
  readonly dashboard: Dashboard;

  constructor(scope: Construct, id: string, props: FitnessObservabilityProps) {
    super(scope, id);
    const name = `fitness-${props.environmentName}`;
    this.alertTopic = new Topic(this, 'AlertTopic', { displayName: `Fitness tracker ${props.environmentName} alarms` });

    this.addAccessLog(name, props.apiStage);
    if (props.environmentName === 'dev') {
      new ForcedServerError(this, 'ForcedServerError', props.table);
    }

    const latency = props.httpApi.metric('Latency', { statistic: 'p95', period: LATENCY_PERIOD });
    if (props.environmentName === 'prod') {
      this.serverErrorAlarm = this.addAlarm('ServerErrorRateAlarm', {
        alarmName: `${name}-api-5xx-rate`,
        alarmDescription:
          `More than ${SERVER_ERROR_RATE_PERCENT}% of API requests, and at least ${SERVER_ERROR_MIN_COUNT}, ` +
          'answered 5xx in 15 minutes (SPEC-001/NFR-5).',
        metric: alarmingServerErrorRate(props.httpApi),
        threshold: SERVER_ERROR_RATE_PERCENT,
        evaluationPeriods: 1,
      });
      this.latencyAlarm = this.addAlarm('LatencyAlarm', {
        alarmName: `${name}-api-latency`,
        alarmDescription:
          `API p95 latency above ${LATENCY_P95_MS} ms for 15 minutes, counting only 5-minute periods with at least ` +
          `${LATENCY_MIN_REQUESTS} requests (SPEC-001/NFR-1).`,
        metric: new MathExpression({
          label: 'Latency p95 of busy periods',
          expression: `IF(requests >= ${LATENCY_MIN_REQUESTS}, latency, 0)`,
          usingMetrics: { latency, requests: props.httpApi.metricCount({ statistic: 'Sum', period: LATENCY_PERIOD }) },
          period: LATENCY_PERIOD,
        }),
        threshold: LATENCY_P95_MS,
        evaluationPeriods: LATENCY_PERIODS,
      });
    }
    // SPEC-001/US-3.AC-3: a deletion that fails for good or never starts leaves the user's data in place until someone reruns it.
    // A single occurrence alarms; a quiet queue or log has no data, which is fine.
    this.deletionFailedAlarm = this.addAlarm('DeletionFailedAlarm', {
      alarmName: `${name}-account-deletion-failed`,
      alarmDescription: 'A message is in the failed account deletions queue: rerun it by hand within 14 days (DES-001 §9).',
      metric: props.deletionFailedQueue.metricApproximateNumberOfMessagesVisible({ statistic: 'Maximum', period: Duration.minutes(5) }),
      threshold: 0,
      evaluationPeriods: 1,
    });
    this.deletionStartFailedAlarm = this.addAlarm('DeletionStartFailedAlarm', {
      alarmName: `${name}-account-deletion-start-failed`,
      alarmDescription: 'requestAccountDeletion could not start a deletion: rerun it by hand from the log (DES-001 §9).',
      metric: new Metric({
        namespace: DELETION_START_FAILED_NAMESPACE,
        metricName: DELETION_START_FAILED_METRIC,
        statistic: 'Sum',
        period: Duration.minutes(5),
      }),
      threshold: 0,
      evaluationPeriods: 1,
    });
    if (props.mailForwarder) {
      // CP-003/US-3.AC-1: a single failed invocation alarms. The message stays in the bucket 14 days: see infra/README.md.
      this.mailForwarderErrorAlarm = this.addAlarm('MailForwarderErrorAlarm', {
        alarmName: `${name}-mail-forwarder-errors`,
        alarmDescription: 'The contact address forwarder failed: run it again by hand within 14 days (ARCH-003 D-6, infra/README.md).',
        metric: props.mailForwarder.metricErrors({ statistic: 'Sum', period: Duration.minutes(5) }),
        threshold: 0,
        evaluationPeriods: 1,
      });
    }
    if (props.testProviderLogGroup) {
      new MetricFilter(this, 'TestProviderCapFilter', {
        logGroup: props.testProviderLogGroup,
        filterPattern: FilterPattern.literal(`"${TEST_PROVIDER_CAP_LOG_MARKER}"`),
        metricNamespace: DELETION_START_FAILED_NAMESPACE,
        metricName: TEST_PROVIDER_CAP_METRIC,
        metricValue: '1',
        defaultValue: 0,
      });
      this.testProviderCapAlarm = this.addAlarm('TestProviderCapAlarm', {
        alarmName: `${name}-test-provider-cap-reached`,
        alarmDescription:
          'The stand-in provider refused a sign-in: this month\'s cap of billed test users is reached. Test runs fail until next month ' +
          '(ARCH-004 D-8, §11.2).',
        metric: new Metric({
          namespace: DELETION_START_FAILED_NAMESPACE,
          metricName: TEST_PROVIDER_CAP_METRIC,
          statistic: 'Sum',
          period: Duration.minutes(5),
        }),
        threshold: 0,
        evaluationPeriods: 1,
      });
    }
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
      new GraphWidget({ title: '5xx rate (%)', left: [serverErrorRate(props.httpApi, SERVER_ERROR_PERIOD)], width: 12 }),
    );
    this.dashboard.addWidgets(new GraphWidget({ title: 'Latency p95 (ms)', left: [latency], width: 24 }));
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
    // The `/aws/vendedlogs/` prefix keeps the account's log resource policy small. Destroyed with the stack: a retained group with
    // a fixed name would block the next deployment.
    const logGroup = new LogGroup(this, 'ApiAccessLog', {
      logGroupName: `/aws/vendedlogs/${name}/api-access`,
      retention: LOG_RETENTION,
      removalPolicy: RemovalPolicy.DESTROY,
    });
    // DES-001 §8 NFR-8. The stage is COMP-5's (lib/api), which creates it without access logs; this setting belongs there
    // (PLAN-001 Q-TASK-34-6).
    (stage.node.defaultChild as CfnStage).accessLogSettings = {
      destinationArn: logGroup.logGroupArn,
      format: JSON.stringify(ACCESS_LOG_FIELDS),
    };
  }
}

/** Adds [FitnessObservability] to [node] if it is an environment stack that doesn't have it yet; see LogRetentionAspect. */
export function addObservability(node: IConstruct): void {
  const isEnvironmentStack = Stack.isStack(node) && 'environmentName' in node && 'httpApi' in node;
  if (!isEnvironmentStack || node.node.tryFindChild('Observability')) {
    return;
  }
  const stack = node as FitnessStack;
  new FitnessObservability(stack, 'Observability', {
    environmentName: stack.environmentName,
    httpApi: stack.httpApi.api,
    apiStage: stack.httpApi.stage,
    table: stack.table.table,
    deletionFailedQueue: stack.accountDeletion.failedQueue,
    mailForwarder: stack.mailForwarder?.function,
    testProviderLogGroup: stack.testProvider?.logGroup,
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

/** The 5xx rate, or 0 while there are too few errors to alarm on. */
function alarmingServerErrorRate(api: IHttpApi): MathExpression {
  return new MathExpression({
    label: '5xx rate, from the third error',
    expression: `IF(FILL(errors, 0) >= ${SERVER_ERROR_MIN_COUNT}, 100 * FILL(errors, 0) / requests, 0)`,
    usingMetrics: requestMetrics(api, SERVER_ERROR_PERIOD),
    period: SERVER_ERROR_PERIOD,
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
