import { Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Code, Function, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Construct } from 'constructs';
import { LOG_RETENTION } from '../observability/log-retention';
import { appleTokenStatement, environmentTable } from './inbound-federation';

/** The trigger's Lambda handler in the backend module (package presignup). */
export const PRE_SIGN_UP_HANDLER = 'io.github.tbgardner.fitness.backend.presignup.PreSignUpHandler::handleRequest';
/**
 * A function gets processor time in proportion to its memory; 1769 MB is one whole vCPU. With 512 MB the first provider sign-in on
 * a new instance, which loads the AWS SDK for its Cognito calls, took longer than the 5 s Cognito gives a trigger. Each timeout
 * restarts the instance, so every provider sign-in failed.
 */
export const PRE_SIGN_UP_MEMORY_MB = 1769;
/** Cognito waits at most 5 s for a trigger, so a longer timeout would change nothing. */
export const PRE_SIGN_UP_TIMEOUT = Duration.seconds(5);

export interface PreSignUpProps {
  /** The backend module's Lambda package. */
  readonly code: Code;
}

/** ARCH-004 D-3, §9: the only Cognito calls of the trigger, on its stack's pool. */
export const PRE_SIGN_UP_POOL_ACTIONS = ['cognito-idp:ListUsers', 'cognito-idp:AdminLinkProviderForUser', 'cognito-idp:AdminDeleteUser'];

/**
 * The pre-sign-up trigger of the user pool, in the dev and prod stacks (DES-001 D-7, COMP-4): rejects a sign-up without
 * `custom:privacy_version` and decides a provider sign-in's account (ARCH-004 D-3). Its role may write its own logs and DeleteItem
 * on `APPLETOKEN#*`; the pool construct gives it the pool calls (`PRE_SIGN_UP_POOL_ACTIONS`).
 */
export class PreSignUp extends Construct {
  readonly function: Function;
  readonly role: Role;
  readonly logGroup: LogGroup;

  constructor(scope: Construct, id: string, props: PreSignUpProps) {
    super(scope, id);
    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });
    // No managed policies: only the log statements.
    this.role = new Role(this, 'Role', {
      assumedBy: new ServicePrincipal('lambda.amazonaws.com'),
      description: 'Pre-sign-up trigger: may only write its own logs',
    });
    this.logGroup.grantWrite(this.role);
    // ARCH-004 D-6, AP-8, §9: a refused Apple sign-in deletes the token the inbound federation trigger kept, on `APPLETOKEN#*` only.
    const table = environmentTable(this);
    if (table) this.role.addToPolicy(appleTokenStatement(table, 'dynamodb:DeleteItem'));
    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: PRE_SIGN_UP_HANDLER,
      memorySize: PRE_SIGN_UP_MEMORY_MB,
      timeout: PRE_SIGN_UP_TIMEOUT,
      role: this.role,
      logGroup: this.logGroup,
      // ARCH-004 D-3, D-8 (SA-4: the wiring belongs in the stack, COMP-11): the trigger knows the stand-in's provider prefixes only
      // in a stack that has the stand-in, the child `TestProvider`.
      environment: {
        ...(Stack.of(this).node.tryFindChild('TestProvider') && { STAND_IN_PROVIDERS: 'true' }),
        ...(table && { TABLE_NAME: table.tableName }),
      },
    });
  }
}
