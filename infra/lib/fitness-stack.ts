import { Aspects, CfnOutput, Stack, StackProps } from 'aws-cdk-lib';
import { Effect, PolicyStatement } from 'aws-cdk-lib/aws-iam';
import { Secret } from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';
import { FitnessHttpApi } from './api/fitness-http-api';
import { ICertificate } from 'aws-cdk-lib/aws-certificatemanager';
import { ADDRESSES, EnvironmentName } from './config';
import { domainHostedZone } from './domain/hosted-zone';
import { FitnessTable } from './database/fitness-table';
import { backendLambdaCode } from './identity/email/backend-code';
import { CodeCatcher } from './identity/email/code-catcher';
import { APPLE_SECRET_NAME, FitnessUserPool } from './identity/fitness-user-pool';
import { appleTokenStatement } from './identity/inbound-federation';
import { MailForwarder } from './identity/email/mail-forwarder';
import { SenderIdentity } from './identity/email/sender-identity';
import { PreSignUp } from './identity/pre-sign-up';
import { TEST_PROVIDER_LEADING_KEY, TestProvider } from './identity/test-provider/test-provider';
import { LOG_RETENTION, LogRetentionAspect } from './observability/log-retention';
import { AccountDeletionFunction } from './service/account-deletion-function';
import { API_HANDLER, ApiFunction } from './service/api-function';
import { addApiRoutes } from './service/api-routes';
import { FitnessWebHosting } from './web-hosting/fitness-web-hosting';
import { TestRole } from './test-role';

export interface FitnessStackProps extends StackProps {
  readonly environmentName: EnvironmentName;
  /**
   * The environment's CloudFront certificate from its edge stack (ARCH-003 D-2). When given, the web app is served at the
   * environment's web host (D-3, §3.1); otherwise at the distribution's own generated address.
   */
  readonly webCertificate?: ICertificate;
  /**
   * The environment's certificate for the sign-in address from its edge stack (ARCH-004 D-2). When given, the pool gets the
   * Apple and Google providers, the custom domain `authHost` and OAuth on both app clients (D-1).
   */
  readonly authCertificate?: ICertificate;
}

/**
 * CDK context key with the folder of the built web app for this environment, e.g. `-c webAppDir:dev=<folder>` (PLAN-001/TASK-11).
 * The deployment workflow sets it only after it has built the web app with the stack's outputs; one key per environment, so a
 * build for dev can never be uploaded by the prod stack.
 */
export function webAppDirContextKey(environmentName: EnvironmentName): string {
  return `webAppDir:${environmentName}`;
}

/**
 * One stack per environment (DES-001 D-9, §10): the DynamoDB table (COMP-7), the Cognito user pool and its app clients (COMP-4,
 * COMP-9, PLAN-001/TASK-9), the HTTP API with a JWT authorizer for that pool (COMP-5) and 14-day retention on every log group
 * (COMP-10), and the web hosting (COMP-8, PLAN-001/TASK-11) whose CloudFront address is the API's only CORS origin (DES-001 §9).
 * The dev stack also has the dev code catcher (DES-001 §10) and the test role that reads its codes (§9, PLAN-001/TASK-12), and the
 * stand-in provider for tests with its secret (ARCH-004 D-8, PLAN-004/TASK-4); the prod stack never has any of them (§9).
 * Behind the API is the one API function (COMP-6, lib/service, PLAN-001/TASK-28), which starts the account-deletion function
 * asynchronously (DES-001 D-4, AP-8, PLAN-001/TASK-32).
 */
export class FitnessStack extends Stack {
  readonly environmentName: EnvironmentName;
  readonly table: FitnessTable;
  readonly identity: FitnessUserPool;
  readonly httpApi: FitnessHttpApi;
  readonly apiFunction: ApiFunction;
  readonly accountDeletion: AccountDeletionFunction;
  readonly webHosting: FitnessWebHosting;
  readonly preSignUp: PreSignUp;
  /** Dev stack only. */
  readonly codeCatcher?: CodeCatcher;
  /** Dev stack only. */
  readonly testRole?: TestRole;
  /** Dev stack only (ARCH-004 D-8, COMP-13): the stand-in provider for tests, its function URL and its secret. */
  readonly testProvider?: TestProvider;
  /** Prod stack only (ARCH-003 D-7): the SES identity and the sender authentication records. */
  readonly senderIdentity?: SenderIdentity;
  /** Prod stack only (ARCH-003 D-6): inbound mail, its bucket and the forwarder function. */
  readonly mailForwarder?: MailForwarder;

  constructor(scope: Construct, id: string, props: FitnessStackProps) {
    super(scope, id, props);
    this.environmentName = props.environmentName;
    this.table = new FitnessTable(this, 'Database', { environmentName: props.environmentName });

    if (props.environmentName === 'dev') {
      this.codeCatcher = new CodeCatcher(this, 'CodeCatcher', { code: backendLambdaCode(this) });
      this.testProvider = new TestProvider(this, 'TestProvider', { code: backendLambdaCode(this), dataTable: this.table.table });
    }
    if (props.environmentName === 'prod') {
      this.senderIdentity = new SenderIdentity(this, 'SenderIdentity', { zone: domainHostedZone(this, 'SenderZone') });
      this.mailForwarder = new MailForwarder(this, 'MailForwarder', {
        code: backendLambdaCode(this),
        zone: domainHostedZone(this, 'MailZone'),
        identityArn: this.senderIdentity.identity.emailIdentityArn,
      });
    }
    // Both stacks: rejects a sign-up without the privacy-notice attribute (DES-001 D-7, PLAN-001/TASK-59).
    this.preSignUp = new PreSignUp(this, 'PreSignUp', { code: backendLambdaCode(this) });
    // Before the user pool: the sign-in address's domain waits for the web address's A record (ARCH-004 D-2).
    this.webHosting = new FitnessWebHosting(this, 'WebHosting', {
      webAppDir: this.node.tryGetContext(webAppDirContextKey(props.environmentName)),
      domain: props.webCertificate && {
        webHost: ADDRESSES[props.environmentName].webHost,
        redirectHosts: ADDRESSES[props.environmentName].redirectHosts,
        certificate: props.webCertificate,
      },
    });
    this.identity = new FitnessUserPool(this, 'Identity', {
      environmentName: props.environmentName,
      preSignUp: this.preSignUp.function,
      customEmailSender: this.codeCatcher && { function: this.codeCatcher.function, key: this.codeCatcher.key },
      signIn: props.authCertificate && {
        host: ADDRESSES[props.environmentName].authHost,
        certificate: props.authCertificate,
        zone: domainHostedZone(this, 'AuthZone'),
        // The web address's A record (COMP-8 names it `AliasA`); there is none without a web certificate.
        after: this.webHosting.node.tryFindChild('AliasA'),
        webCallbackUrl: `${this.webHosting.origin}/`,
      },
    });
    this.httpApi = new FitnessHttpApi(this, 'Api', {
      userPool: this.identity.userPool,
      userPoolClients: [this.identity.mobileClient, this.identity.webClient],
      corsAllowedOrigin: this.webHosting.origin,
      // Each environment is served at its own API host (ARCH-003 D-4, §3.1).
      domain: props.webCertificate
        ? { apiHost: ADDRESSES[props.environmentName].apiHost, zone: domainHostedZone(this) }
        : undefined,
    });

    // One asset for both functions of the backend.
    const backendCode = backendLambdaCode(this);
    const dataNames = { TABLE_NAME: this.table.table.tableName, USER_POOL_ID: this.identity.userPool.userPoolId };
    this.accountDeletion = new AccountDeletionFunction(this, 'AccountDeletion', {
      code: backendCode,
      // Dev only (ARCH-004 AP-7, D-8): the deletion function counts the deletion of a stand-in user.
      environment: { ...dataNames, ...(this.testProvider ? { COUNT_TEST_PROVIDER_DELETIONS: 'true' } : {}) },
    });
    this.apiFunction = new ApiFunction(this, 'ApiService', {
      code: backendCode,
      handler: API_HANDLER,
      environment: { ...dataNames, DELETION_FUNCTION_NAME: this.accountDeletion.alias.functionArn },
    });
    // Least privilege (DES-001 §8 NFR-2): only what the operations need. getProfile reads and creates the profile item (AP-9)
    // and reads the caller's account in this stack's user pool. requestAccountDeletion disables that account and starts the
    // deletion function (AP-8, §9). acceptPrivacyNotice sets the account's privacy-notice version (ARCH-004 D-4, §9).
    this.table.table.grant(this.apiFunction.function, 'dynamodb:GetItem', 'dynamodb:PutItem');
    this.identity.userPool.grant(
      this.apiFunction.function,
      'cognito-idp:AdminGetUser',
      'cognito-idp:AdminDisableUser',
      'cognito-idp:AdminUpdateUserAttributes',
    );
    this.accountDeletion.alias.grantInvoke(this.apiFunction.function);
    // The deletion function deletes the profile item, then the rest of the user's partition, then the account (AP-8).
    this.table.table.grant(this.accountDeletion.function, 'dynamodb:DeleteItem', 'dynamodb:Query', 'dynamodb:BatchWriteItem');
    this.identity.userPool.grant(this.accountDeletion.function, 'cognito-idp:AdminDeleteUser');
    // Ending Apple's access (ARCH-004 D-6, §9): the deletion path (API function and deletion function) reads and deletes Apple's token
    // item and reads the Apple key `fiare/identity/apple` that the revoker signs with. The API function has GetItem and DeleteItem on
    // the table already (its other operations); the deletion function has DeleteItem, so only its GetItem is added, on APPLETOKEN#*.
    const appleKey = Secret.fromSecretNameV2(this, 'AppleKey', APPLE_SECRET_NAME);
    appleKey.grantRead(this.apiFunction.function);
    appleKey.grantRead(this.accountDeletion.function);
    this.accountDeletion.function.addToRolePolicy(appleTokenStatement(this.table.table, 'dynamodb:GetItem'));
    if (this.testProvider) {
      // Dev only (ARCH-004 AP-7, §9): a DELETED item for a stand-in user, only on the leading key TESTPROVIDER#*.
      this.accountDeletion.function.addToRolePolicy(
        new PolicyStatement({
          effect: Effect.ALLOW,
          actions: ['dynamodb:PutItem'],
          resources: [this.table.table.tableArn],
          conditions: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': [TEST_PROVIDER_LEADING_KEY] } },
        }),
      );
    }
    addApiRoutes(this.httpApi.api, this.apiFunction.alias);

    if (this.codeCatcher) {
      this.testRole = new TestRole(this, 'TestRole', {
        codeTable: this.codeCatcher.table,
        userPool: this.identity.userPool,
        dataTable: this.table.table,
        testProviderSecret: this.testProvider?.secret,
      });
    }

    // The apps' and the acceptance tests' build configuration (DES-001 §3.1 "Construction"); not secrets.
    new CfnOutput(this, 'UserPoolId', { value: this.identity.userPool.userPoolId });
    new CfnOutput(this, 'MobileAppClientId', { value: this.identity.mobileClient.userPoolClientId });
    new CfnOutput(this, 'WebAppClientId', { value: this.identity.webClient.userPoolClientId });
    // ARCH-004 §3.1: the host of the sign-in address (D-2), for the app builds.
    if (this.identity.domain) new CfnOutput(this, 'AuthDomain', { value: ADDRESSES[props.environmentName].authHost });
    new CfnOutput(this, 'ApiUrl', { value: this.httpApi.url });
    // The web app's address (COMP-8), where the browser e2e tests open it.
    new CfnOutput(this, 'WebAppUrl', { value: this.webHosting.origin });

    Aspects.of(this).add(new LogRetentionAspect());
  }

  /**
   * CDK adds the reader of a cross-region reference (ARCH-003 D-2) only after the aspects have run, so `LogRetentionAspect` never
   * sees its function, which would then write to a log group that never expires (CP-001 US-3 / TC-3.3.1). Give each Lambda function
   * of the template that names no log group one with the standard retention.
   */
  protected _toCloudFormation(): any {
    const template = super._toCloudFormation();
    const resources: Record<string, any> = template?.Resources ?? {};
    for (const [id, resource] of Object.entries(resources)) {
      if (resource?.Type !== 'AWS::Lambda::Function' || resource.Properties?.LoggingConfig?.LogGroup !== undefined) continue;
      const logGroupId = `${id}LogGroup`;
      resources[logGroupId] = {
        Type: 'AWS::Logs::LogGroup',
        Properties: { RetentionInDays: LOG_RETENTION },
        UpdateReplacePolicy: 'Delete',
        DeletionPolicy: 'Delete',
      };
      resource.Properties = { ...resource.Properties, LoggingConfig: { ...resource.Properties?.LoggingConfig, LogGroup: { Ref: logGroupId } } };
    }
    return template;
  }
}
