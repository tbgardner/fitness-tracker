import { Duration, RemovalPolicy, Stack } from 'aws-cdk-lib';
import { ITable } from 'aws-cdk-lib/aws-dynamodb';
import { Effect, PolicyStatement, Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Code, Function, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { Construct } from 'constructs';
import { FitnessTable } from '../database/fitness-table';
import { LOG_RETENTION } from '../observability/log-retention';

/** The trigger's Lambda handler in the backend module (package federation). */
export const INBOUND_FEDERATION_HANDLER = 'io.github.tbgardner.fitness.backend.federation.InboundFederationHandler::handleRequest';
/** As the pre-sign-up trigger: one whole vCPU, so the first sign-in on a new instance fits in the 5 s Cognito gives a trigger. */
export const INBOUND_FEDERATION_MEMORY_MB = 1769;
/** Cognito waits at most 5 s for a trigger. */
export const INBOUND_FEDERATION_TIMEOUT = Duration.seconds(5);

/**
 * ARCH-004 AP-8, §9: the only items the two triggers and the deletion path touch for Apple's token in the environment's table, as a
 * DynamoDB leading key pattern.
 */
export const APPLE_TOKEN_LEADING_KEY = 'APPLETOKEN#*';

/** The id of the table construct in the environment's stack (`FitnessStack`, COMP-7). */
const TABLE_CONSTRUCT_ID = 'Database';

/**
 * The environment's table, as a child of the stack (ARCH-004 D-6, SA-4: the wiring belongs in the stack, COMP-11). The two triggers
 * keep Apple's refresh token there; without a table (a construct on its own in a test) they have no token store.
 */
export function environmentTable(scope: Construct): ITable | undefined {
  return (Stack.of(scope).node.tryFindChild(TABLE_CONSTRUCT_ID) as FitnessTable | undefined)?.table;
}

/** The statement of a trigger on Apple's token items only: a role gets the one action it needs (ARCH-004 §9). */
export function appleTokenStatement(table: ITable, action: 'dynamodb:PutItem' | 'dynamodb:DeleteItem' | 'dynamodb:GetItem'): PolicyStatement {
  return new PolicyStatement({
    effect: Effect.ALLOW,
    actions: [action],
    resources: [table.tableArn],
    conditions: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': [APPLE_TOKEN_LEADING_KEY] } },
  });
}

export interface InboundFederationProps {
  /** The backend module's Lambda package. */
  readonly code: Code;
  /** The environment's table, where the token is kept. */
  readonly table: ITable;
}

/**
 * Cognito's inbound federation trigger of the user pool, in the dev and prod stacks (ARCH-004 D-6, COMP-6 code, COMP-4 wiring):
 * keeps Apple's refresh token. Its role may write its own logs and PutItem on the leading key `APPLETOKEN#*`; nothing else.
 */
export class InboundFederation extends Construct {
  readonly function: Function;
  readonly role: Role;
  readonly logGroup: LogGroup;

  constructor(scope: Construct, id: string, props: InboundFederationProps) {
    super(scope, id);
    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });
    this.role = new Role(this, 'Role', {
      assumedBy: new ServicePrincipal('lambda.amazonaws.com'),
      description: 'Inbound federation trigger: may only write its logs and put Apple token items',
    });
    this.logGroup.grantWrite(this.role);
    this.role.addToPolicy(appleTokenStatement(props.table, 'dynamodb:PutItem'));
    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: INBOUND_FEDERATION_HANDLER,
      memorySize: INBOUND_FEDERATION_MEMORY_MB,
      timeout: INBOUND_FEDERATION_TIMEOUT,
      role: this.role,
      logGroup: this.logGroup,
      environment: { TABLE_NAME: props.table.tableName },
    });
  }
}
