import { Duration, Stack } from 'aws-cdk-lib';
import { Effect, PolicyStatement } from 'aws-cdk-lib/aws-iam';
import { Alias, Code, Function, Runtime, SnapStartConf } from 'aws-cdk-lib/aws-lambda';
import { SqsDestination } from 'aws-cdk-lib/aws-lambda-destinations';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Secret } from 'aws-cdk-lib/aws-secretsmanager';
import { Queue } from 'aws-cdk-lib/aws-sqs';
import { Construct } from 'constructs';
import { APPLE_SECRET_NAME } from '../identity/fitness-user-pool';
import { appleTokenStatement, environmentTable } from '../identity/inbound-federation';
import { TEST_PROVIDER_LEADING_KEY } from '../identity/test-provider/test-provider';
import { LOG_RETENTION } from '../observability/log-retention';

/** The deletion function's entry point in the backend module (PLAN-001/TASK-32). */
export const ACCOUNT_DELETION_HANDLER = 'io.github.tbgardner.fitness.backend.deletion.AccountDeletionHandler::handleRequest';
export const ACCOUNT_DELETION_MEMORY_MB = 1024;
/** Nobody waits for the function, so it gets time for a large partition. */
export const ACCOUNT_DELETION_TIMEOUT = Duration.minutes(5);

/** The id of the stand-in provider's construct in the dev stack (`FitnessStack`, ARCH-004 D-8); the prod stack has none. */
const TEST_PROVIDER_CONSTRUCT_ID = 'TestProvider';
/** Dev only: the deletion function counts the deletion of a stand-in user (ARCH-004 AP-7). Read by the backend's deletion handler. */
export const COUNT_TEST_PROVIDER_DELETIONS = 'COUNT_TEST_PROVIDER_DELETIONS';

/** SQS's longest retention, within SPEC-001/US-3.AC-3's 30 days (DES-001 §9 "Failed account deletions"). */
export const FAILED_DELETIONS_RETENTION = Duration.days(14);

export interface AccountDeletionFunctionProps {
  /** The packaged backend (COMP-6). */
  readonly code: Code;
  /** The names and ids the handler reads from its environment. */
  readonly environment: Record<string, string>;
}

/**
 * COMP-6: the account-deletion function, which the API function invokes asynchronously (DES-001 D-4, AP-8). Java 21 with
 * SnapStart, so that the deletion starts without a long cold start; logs go to its own log group with 14-day retention (§8).
 * A run that fails after Lambda's retries leaves its event (user id and username) in [failedQueue] for 14 days; COMP-10 alarms
 * on it, and README.md in this folder describes the rerun by hand (DES-001 §9).
 * Invoke the `alias`, not the function: SnapStart applies only to published versions.
 */
export class AccountDeletionFunction extends Construct {
  readonly function: Function;
  readonly alias: Alias;
  readonly failedQueue: Queue;

  constructor(scope: Construct, id: string, props: AccountDeletionFunctionProps) {
    super(scope, id);
    this.failedQueue = new Queue(this, 'FailedQueue', {
      queueName: `fitness-account-deletion-failed-${environmentNameOf(this)}`,
      retentionPeriod: FAILED_DELETIONS_RETENTION,
      enforceSSL: true,
    });
    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: ACCOUNT_DELETION_HANDLER,
      environment: props.environment,
      memorySize: ACCOUNT_DELETION_MEMORY_MB,
      timeout: ACCOUNT_DELETION_TIMEOUT,
      snapStart: SnapStartConf.ON_PUBLISHED_VERSIONS,
      logGroup: new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION }),
    });
    this.grantApple(props.environment.USER_POOL_ID);
    this.alias = new Alias(this, 'LiveAlias', {
      aliasName: 'live',
      version: this.function.currentVersion,
      // On the alias, not the function: the API function invokes the alias, and Lambda applies the settings of the qualifier invoked.
      onFailure: new SqsDestination(this.failedQueue),
    });
  }

  /**
   * Ending Apple's access (ARCH-004 D-6, §9; the wiring of COMP-4 and COMP-6, the table found as SA-4 describes): the function reads
   * the Apple key `fiare/identity/apple` and, on the leading key APPLETOKEN#*, reads Apple's token item (it can delete items already).
   * In dev only it also puts the stand-in's `DELETED#` item, on the leading key TESTPROVIDER#* (AP-7).
   */
  private grantApple(userPoolId: string | undefined) {
    Secret.fromSecretNameV2(this, 'AppleKey', APPLE_SECRET_NAME).grantRead(this.function);
    const table = environmentTable(this);
    if (table) this.function.addToRolePolicy(appleTokenStatement(table, 'dynamodb:GetItem'));
    // ARCH-004 §9 (Q-TASK-30-2): finds Apple's id when the API function could not, with AdminGetUser on this stack's pool only.
    if (userPoolId) {
      this.function.addToRolePolicy(
        new PolicyStatement({
          effect: Effect.ALLOW,
          actions: ['cognito-idp:AdminGetUser'],
          resources: [Stack.of(this).formatArn({ service: 'cognito-idp', resource: 'userpool', resourceName: userPoolId })],
        }),
      );
    }
    if (table && Stack.of(this).node.tryFindChild(TEST_PROVIDER_CONSTRUCT_ID)) {
      this.function.addEnvironment(COUNT_TEST_PROVIDER_DELETIONS, 'true');
      this.function.addToRolePolicy(
        new PolicyStatement({
          effect: Effect.ALLOW,
          actions: ['dynamodb:PutItem'],
          resources: [table.tableArn],
          conditions: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': [TEST_PROVIDER_LEADING_KEY] } },
        }),
      );
    }
  }
}

/** The environment of the enclosing environment stack (`fitness-<env>`), by its `environmentName`, which FitnessStack has. */
function environmentNameOf(node: Construct): string {
  const stack = Stack.of(node);
  if (!('environmentName' in stack) || typeof stack.environmentName !== 'string') {
    throw new Error('the account-deletion function belongs in an environment stack');
  }
  return stack.environmentName;
}
