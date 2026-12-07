import { Duration } from 'aws-cdk-lib';
import { Alias, Code, Function, Runtime, SnapStartConf } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Construct } from 'constructs';
import { LOG_RETENTION } from '../observability/log-retention';

/** The deletion function's entry point in the backend module (PLAN-001/TASK-32). */
export const ACCOUNT_DELETION_HANDLER = 'io.github.tbgardner.fitness.backend.deletion.AccountDeletionHandler::handleRequest';
export const ACCOUNT_DELETION_MEMORY_MB = 1024;
/** Nobody waits for the function, so it gets time for a large partition. */
export const ACCOUNT_DELETION_TIMEOUT = Duration.minutes(5);

export interface AccountDeletionFunctionProps {
  /** The packaged backend (COMP-6). */
  readonly code: Code;
  /** The names and ids the handler reads from its environment. */
  readonly environment: Record<string, string>;
}

/**
 * COMP-6: the account-deletion function, which the API function invokes asynchronously (DES-001 D-4, AP-8). Java 21 with
 * SnapStart, so that the deletion starts without a long cold start; logs go to its own log group with 14-day retention (§8).
 * Invoke the `alias`, not the function: SnapStart applies only to published versions.
 */
export class AccountDeletionFunction extends Construct {
  readonly function: Function;
  readonly alias: Alias;

  constructor(scope: Construct, id: string, props: AccountDeletionFunctionProps) {
    super(scope, id);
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
    this.alias = new Alias(this, 'LiveAlias', { aliasName: 'live', version: this.function.currentVersion });
  }
}
