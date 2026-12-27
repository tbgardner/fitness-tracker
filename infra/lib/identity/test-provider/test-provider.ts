import { CfnOutput, Duration, RemovalPolicy } from 'aws-cdk-lib';
import { ITable } from 'aws-cdk-lib/aws-dynamodb';
import { Effect, PolicyStatement, Role, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Code, Function, FunctionUrl, FunctionUrlAuthType, Runtime } from 'aws-cdk-lib/aws-lambda';
import { LogGroup } from 'aws-cdk-lib/aws-logs';
import { ISecret, Secret } from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';
import { LOG_RETENTION } from '../../observability/log-retention';

/** ARCH-004 D-8, §11.1: the secret with the access code (made here) and the signing key (made by the stand-in at its first use). */
export const TEST_PROVIDER_SECRET_NAME = 'fiare/dev/test-provider';
/**
 * The secret's JSON field with the access code. It is never given to Cognito (an identity provider's client secret can be read
 * with DescribeIdentityProvider): the providers `TestApple` and `TestGoogle` use the client id below and a placeholder as secret.
 */
export const TEST_PROVIDER_ACCESS_CODE_FIELD = 'accessCode';
/** The client id the stand-in accepts (the same constant in the backend's package testprovider). */
export const TEST_PROVIDER_CLIENT_ID = 'fiare-test-provider';
/** The stand-in's Lambda handler in the backend module (package testprovider). */
export const TEST_PROVIDER_HANDLER = 'io.github.tbgardner.fitness.backend.testprovider.TestProviderHandler::handleRequest';
/**
 * A function gets processor time in proportion to its memory; 1769 MB is one whole vCPU. With 512 MB the first call after a pause
 * took 4.0 to 4.6 s, and when Cognito's discovery call was that first call, the sign-ins with that provider failed for some minutes.
 */
export const TEST_PROVIDER_MEMORY_MB = 1769;
export const TEST_PROVIDER_TIMEOUT = Duration.seconds(30);
/** AP-7: the partitions of the monthly count of billed users, the only ones the stand-in's role can reach. */
export const TEST_PROVIDER_LEADING_KEY = 'TESTPROVIDER#*';

export interface TestProviderProps {
  /** The backend module's Lambda package (COMP-6 packaging). */
  readonly code: Code;
  /** The dev data table `fitness-dev`, where AP-7 keeps the monthly count. */
  readonly dataTable: ITable;
}

/**
 * COMP-13, the stand-in provider for tests (ARCH-004 D-8), dev stack only: a Lambda function with a function URL that plays
 * Apple and Google as OpenID Connect providers, and the secret `fiare/dev/test-provider`.
 * - The function URL has no IAM authorisation: the sign-in page is public, guarded by the access code in the secret and by the
 *   cap of 45 billed users a month (D-8, §11.2).
 * - The role has only: PutItem and Query on the data table, for items whose partition key starts with `TESTPROVIDER#` (AP-7);
 *   GetSecretValue and PutSecretValue on its own secret (the signing key is created at first use); its own log group. No managed
 *   policies.
 * - The secret: JSON with `accessCode`, generated here. Who else may read it: the test role (infra/lib/test-role.ts).
 */
export class TestProvider extends Construct {
  readonly secret: ISecret;
  readonly function: Function;
  readonly functionUrl: FunctionUrl;
  readonly role: Role;
  readonly logGroup: LogGroup;

  constructor(scope: Construct, id: string, props: TestProviderProps) {
    super(scope, id);

    // Dev holds only test data (ARCH-001 §5.2); the secret goes with the stack. Deleting the stack schedules the secret's deletion
    // for the default recovery window, so deploy the stack again only after it, or restore the secret.
    this.secret = new Secret(this, 'Secret', {
      secretName: TEST_PROVIDER_SECRET_NAME,
      description: 'Dev stand-in provider: the access code (made by CDK) and the signing key (made at first use), ARCH-004 D-8',
      generateSecretString: {
        secretStringTemplate: '{}',
        generateStringKey: TEST_PROVIDER_ACCESS_CODE_FIELD,
        passwordLength: 32,
        excludePunctuation: true,
      },
      removalPolicy: RemovalPolicy.DESTROY,
    });

    this.logGroup = new LogGroup(this, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });

    this.role = new Role(this, 'Role', {
      assumedBy: new ServicePrincipal('lambda.amazonaws.com'),
      description: 'Dev stand-in provider: PutItem and Query on TESTPROVIDER# items of the data table, its own secret and its logs',
    });
    this.role.addToPolicy(
      new PolicyStatement({
        sid: 'MonthlyCountOfBilledUsers',
        effect: Effect.ALLOW,
        actions: ['dynamodb:PutItem', 'dynamodb:Query'],
        resources: [props.dataTable.tableArn],
        conditions: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': [TEST_PROVIDER_LEADING_KEY] } },
      }),
    );
    this.role.addToPolicy(
      new PolicyStatement({
        sid: 'OwnSecret',
        effect: Effect.ALLOW,
        actions: ['secretsmanager:GetSecretValue', 'secretsmanager:PutSecretValue'],
        resources: [this.secret.secretArn],
      }),
    );
    this.logGroup.grantWrite(this.role);

    this.function = new Function(this, 'Function', {
      runtime: Runtime.JAVA_21,
      code: props.code,
      handler: TEST_PROVIDER_HANDLER,
      memorySize: TEST_PROVIDER_MEMORY_MB,
      timeout: TEST_PROVIDER_TIMEOUT,
      role: this.role,
      logGroup: this.logGroup,
      environment: {
        DATA_TABLE_NAME: props.dataTable.tableName,
        TEST_PROVIDER_SECRET_NAME: this.secret.secretName,
      },
    });
    this.functionUrl = this.function.addFunctionUrl({ authType: FunctionUrlAuthType.NONE });

    // The identity providers `TestApple` and `TestGoogle` (a later task) and the tests use this address.
    new CfnOutput(this, 'TestProviderUrl', { value: this.functionUrl.url });
  }
}
