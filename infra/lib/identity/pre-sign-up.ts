import { Duration, RemovalPolicy } from 'aws-cdk-lib';
import { Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Code, Function, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Construct } from 'constructs';
import { LOG_RETENTION } from '../observability/log-retention';

/** The trigger's Lambda handler in the backend module (package presignup). */
export const PRE_SIGN_UP_HANDLER = 'io.github.tbgardner.fitness.backend.presignup.PreSignUpHandler::handleRequest';
export const PRE_SIGN_UP_MEMORY_MB = 512;
export const PRE_SIGN_UP_TIMEOUT = Duration.seconds(5);

export interface PreSignUpProps {
  /** The backend module's Lambda package. */
  readonly code: Code;
}

/**
 * The pre-sign-up trigger of the user pool, in the dev and prod stacks (DES-001 D-7, COMP-4): rejects a sign-up without
 * `custom:privacy_version`. Its role has no permission beyond writing its own logs.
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
    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: PRE_SIGN_UP_HANDLER,
      memorySize: PRE_SIGN_UP_MEMORY_MB,
      timeout: PRE_SIGN_UP_TIMEOUT,
      role: this.role,
      logGroup: this.logGroup,
    });
  }
}
