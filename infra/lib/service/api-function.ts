import { Duration } from 'aws-cdk-lib';
import { Alias, Code, Function, Runtime, SnapStartConf } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Secret } from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';
import { APPLE_SECRET_NAME } from '../identity/fitness-user-pool';
import { LOG_RETENTION } from '../observability/log-retention';

/** DES-001 §8 NFR-1: 1,024 MB Lambda memory. */
export const API_FUNCTION_MEMORY_MB = 1024;
/** DES-001 D-3: the API function has a 10-second timeout. */
export const API_FUNCTION_TIMEOUT = Duration.seconds(10);
/** The router's entry point in the backend module (PLAN-001/TASK-28). */
export const API_HANDLER = 'io.github.tbgardner.fitness.backend.api.ApiHandler::handleRequest';

export interface ApiFunctionProps {
  /** The packaged backend (COMP-6). */
  readonly code: Code;
  /** The router's handler, which serves every API operation (DES-001 D-4). */
  readonly handler: string;
  /** The names and ids the handler reads from its environment. */
  readonly environment?: Record<string, string>;
}

/**
 * COMP-6: the one API function with an internal router (DES-001 D-3, D-4). Java 21 managed runtime, SnapStart on published
 * versions, 1,024 MB, 10-second timeout; logs go to its own log group with 14-day retention (DES-001 §8).
 * Integrate the `alias`, not the function: SnapStart applies only to published versions.
 */
export class ApiFunction extends Construct {
  readonly function: Function;
  readonly alias: Alias;
  readonly logGroup: LogGroup;

  constructor(scope: Construct, id: string, props: ApiFunctionProps) {
    super(scope, id);
    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION });
    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: props.handler,
      environment: props.environment,
      memorySize: API_FUNCTION_MEMORY_MB,
      timeout: API_FUNCTION_TIMEOUT,
      snapStart: SnapStartConf.ON_PUBLISHED_VERSIONS,
      logGroup: this.logGroup,
    });
    // requestAccountDeletion signs Apple's client secret with this key (ARCH-004 D-6, §9). Its GetItem and DeleteItem on Apple's token
    // item come with the function's table grants.
    Secret.fromSecretNameV2(this, 'AppleKey', APPLE_SECRET_NAME).grantRead(this.function);
    this.alias = new Alias(this, 'LiveAlias', { aliasName: 'live', version: this.function.currentVersion });
  }
}
