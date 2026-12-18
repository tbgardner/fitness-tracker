import { Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { AttributeType, BillingMode, Table } from 'aws-cdk-lib/aws-dynamodb';
import { Effect, PolicyStatement, Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Key } from 'aws-cdk-lib/aws-kms';
import { Code, Function, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Construct } from 'constructs';
import { LOG_RETENTION } from '../../observability/log-retention';

/** The code table of the dev stack (DES-001 §10). */
export const CODE_TABLE_NAME = 'fitness-test-codes-dev';
/** The table's TTL attribute: epoch seconds, 24 hours after the code was stored (DES-001 §10). */
export const CODE_TTL_ATTRIBUTE = 'expiresAt';
/** The trigger's Lambda handler in the backend module (package codecatcher). */
export const CODE_CATCHER_HANDLER = 'io.github.tbgardner.fitness.backend.codecatcher.CodeCatcherHandler::handleRequest';
export const CODE_CATCHER_MEMORY_MB = 512;
export const CODE_CATCHER_TIMEOUT = Duration.seconds(30);

export interface CodeCatcherProps {
  /** The backend module's Lambda package (COMP-6 packaging). */
  readonly code: Code;
}

/**
 * The dev code catcher (DES-001 §10, §9), dev stack only: the Cognito custom email-sender trigger that stores the verification and
 * reset codes of test users (`@example.com`) in `fitness-test-codes-dev`, so the tests can read them, and sends no email.
 * - `key`: symmetric customer managed KMS key that Cognito encrypts the codes with (the user pool's `KMSKeyID`).
 * - `table`: on-demand, PK = lower-cased email, SK = `VERIFY#<utcInstant>` or `RESET#<utcInstant>`, TTL on `expiresAt`, DESTROY.
 * - `function`: Kotlin/JVM 21 Lambda from the backend module. Its role may only write to the table (PutItem, and UpdateItem for the
 *   monthly sign-up count of FLC-047), decrypt with the key
 *   and write its own logs. The test role that reads the table is PLAN-001/TASK-13's.
 */
export class CodeCatcher extends Construct {
  readonly key: Key;
  readonly table: Table;
  readonly function: Function;
  readonly role: Role;
  readonly logGroup: LogGroup;

  constructor(scope: Construct, id: string, props: CodeCatcherProps) {
    super(scope, id);
    const stack = Stack.of(this);

    this.key = new Key(this, 'CodeKey', {
      description: 'Dev code catcher: Cognito encrypts verification and reset codes with this key (DES-001 §10)',
      removalPolicy: RemovalPolicy.DESTROY,
      pendingWindow: Duration.days(7),
    });
    // Cognito encrypts the codes with the key for the custom sender trigger of a user pool in this account and region.
    // A wildcard user pool ARN avoids a dependency cycle (the user pool refers to the key).
    this.key.addToResourcePolicy(
      new PolicyStatement({
        sid: 'AllowCognitoToEncryptCodes',
        effect: Effect.ALLOW,
        principals: [new ServicePrincipal('cognito-idp.amazonaws.com')],
        actions: ['kms:Encrypt'],
        resources: ['*'],
        conditions: {
          StringEquals: { 'aws:SourceAccount': stack.account },
          ArnLike: { 'aws:SourceArn': stack.formatArn({ service: 'cognito-idp', resource: 'userpool', resourceName: '*' }) },
        },
      }),
    );

    // A plain single-region table (AWS::DynamoDB::Table): dev test data only.
    this.table = new Table(this, 'CodeTable', {
      tableName: CODE_TABLE_NAME,
      partitionKey: { name: 'PK', type: AttributeType.STRING },
      sortKey: { name: 'SK', type: AttributeType.STRING },
      billingMode: BillingMode.PAY_PER_REQUEST,
      timeToLiveAttribute: CODE_TTL_ATTRIBUTE,
      removalPolicy: RemovalPolicy.DESTROY,
    });

    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });

    // No managed policies: only the statements below.
    this.role = new Role(this, 'Role', {
      assumedBy: new ServicePrincipal('lambda.amazonaws.com'),
      description: 'Dev code catcher: may only write codes to fitness-test-codes-dev, decrypt them and write its logs',
    });
    // FLC-047: UpdateItem adds one to the month's sign-up count (DES-001 §10); still writes only.
    this.table.grant(this.role, 'dynamodb:PutItem', 'dynamodb:UpdateItem');
    this.key.grantDecrypt(this.role);
    this.logGroup.grantWrite(this.role);

    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: CODE_CATCHER_HANDLER,
      memorySize: CODE_CATCHER_MEMORY_MB,
      timeout: CODE_CATCHER_TIMEOUT,
      role: this.role,
      logGroup: this.logGroup,
      environment: {
        CODE_TABLE_NAME: this.table.tableName,
        CODE_KEY_ARN: this.key.keyArn,
      },
    });
  }
}
