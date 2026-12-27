import { Duration, Stack } from 'aws-cdk-lib';
import { IUserPool } from 'aws-cdk-lib/aws-cognito';
import { ITable } from 'aws-cdk-lib/aws-dynamodb';
import { Effect, PolicyDocument, PolicyStatement, Role, WebIdentityPrincipal } from 'aws-cdk-lib/aws-iam';
import { ISecret } from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';
import { GITHUB_REPOSITORY } from './config';

/** GitHub's OIDC token issuer. Its provider exists once per AWS account (infra/bootstrap/github-oidc.yaml, PLAN-001/TASK-2). */
export const GITHUB_OIDC_HOST = 'token.actions.githubusercontent.com';

/**
 * The test role's fixed name, so the post-deployment test job can name it without reading the stack's outputs (the test role
 * itself may not read them). The workflows build its ARN from the AWS account of the deploy role.
 */
export const TEST_ROLE_NAME = 'fitness-github-test-dev';

/** The GitHub environment whose jobs may assume the test role (DES-001 D-12, §9, Q-10). */
export const TEST_ROLE_GITHUB_ENVIRONMENT = 'dev';

/**
 * The OIDC subjects of jobs of this repository in the GitHub environment `dev`, in both of GitHub's subject formats: the
 * name-based one (`repo:<owner>/<repo>:environment:dev`) and the immutable one with the owner and repository ids, which
 * repositories with `use_immutable_subject` get (see infra/bootstrap/github-oidc.yaml). Both name this repository only.
 */
export function testRoleSubjects(): string[] {
  const { owner, ownerId, name, id } = GITHUB_REPOSITORY;
  return [
    `repo:${owner}/${name}:environment:${TEST_ROLE_GITHUB_ENVIRONMENT}`,
    `repo:${owner}@${ownerId}/${name}@${id}:environment:${TEST_ROLE_GITHUB_ENVIRONMENT}`,
  ];
}

export interface TestRoleProps {
  /** The dev code catcher's table, `fitness-test-codes-dev` (DES-001 §10). */
  readonly codeTable: ITable;
  /** The dev user pool. */
  readonly userPool: IUserPool;
  /** The dev data table, `fitness-dev` (DES-001 §5.2): the fixed test accounts' data is removed before each test (FLC-046). */
  readonly dataTable: ITable;
  /** The stand-in provider's secret `fiare/dev/test-provider` (ARCH-004 D-8): the tests read its access code to drive the page. */
  readonly testProviderSecret?: ISecret;
}

/**
 * The test role (DES-001 §9, §10, Q-10; PLAN-001/TASK-12), dev stack only. The acceptance tests in the post-deployment test job
 * and the nightly iOS end-to-end run assume it through GitHub OIDC. It trusts the GitHub OIDC provider only for jobs of this
 * repository in the GitHub environment `dev`, and may only:
 * - query `fitness-test-codes-dev` (`dynamodb:Query`), to read the newest stored code of a test user;
 * - call `cognito-idp:AdminGetUser` and `cognito-idp:AdminDeleteUser` on the dev user pool, to read an account's status and to
 *   remove test users (TST-001 test_data);
 * - query and batch-write the dev data table `fitness-dev` (`dynamodb:Query`, `dynamodb:BatchWriteItem`), to remove a fixed test
 *   account's data before a test (TST-001 test_data, FLC-046). Dev holds only test data (DES-001 §5.2); BatchWriteItem also allows
 *   puts, which IAM can't separate, and the acceptance helper only deletes.
 * - read the stand-in provider's secret (`secretsmanager:GetSecretValue`), for its access code (ARCH-004 D-8).
 * - dev only (ARCH-004 §9, D-8): `cognito-idp:AdminDeleteUserAttributes` on the dev user pool and `dynamodb:DeleteItem` on the dev
 *   data table, to reset a fixed provider account to "not accepted" (removes `custom:privacy_version` and the profile item).
 * - dev only, ARCH-004 §9: `dynamodb:PutItem` on the dev data table, limited to the leading key `APPLETOKEN#*`, to run the inbound
 *   federation trigger in the test JVM for TC-1.5.2 and TC-6.3.2 (FLC-085).
 * No managed policies; nothing else.
 */
export class TestRole extends Construct {
  readonly role: Role;

  constructor(scope: Construct, id: string, props: TestRoleProps) {
    super(scope, id);
    const stack = Stack.of(this);
    const providerArn = stack.formatArn({
      service: 'iam',
      region: '',
      resource: 'oidc-provider',
      resourceName: GITHUB_OIDC_HOST,
    });

    this.role = new Role(this, 'Role', {
      roleName: TEST_ROLE_NAME,
      description:
        'Acceptance tests in the GitHub environment dev: query fitness-test-codes-dev, AdminGetUser and AdminDeleteUser on the dev user pool, query and batch-write fitness-dev',
      // The post-deployment job runs the integration level, the browser and the Android emulator in one session.
      maxSessionDuration: Duration.hours(2),
      assumedBy: new WebIdentityPrincipal(providerArn, {
        StringEquals: {
          [`${GITHUB_OIDC_HOST}:aud`]: 'sts.amazonaws.com',
          [`${GITHUB_OIDC_HOST}:sub`]: testRoleSubjects(),
        },
      }),
      inlinePolicies: {
        AcceptanceTests: new PolicyDocument({
          statements: [
            new PolicyStatement({
              sid: 'ReadStoredCodes',
              effect: Effect.ALLOW,
              actions: ['dynamodb:Query'],
              resources: [props.codeTable.tableArn],
            }),
            new PolicyStatement({
              sid: 'ReadAndRemoveTestUsers',
              effect: Effect.ALLOW,
              actions: ['cognito-idp:AdminGetUser', 'cognito-idp:AdminDeleteUser', 'cognito-idp:AdminDeleteUserAttributes'],
              resources: [props.userPool.userPoolArn],
            }),
            new PolicyStatement({
              sid: 'ResetFixedTestAccountData',
              effect: Effect.ALLOW,
              actions: ['dynamodb:Query', 'dynamodb:BatchWriteItem', 'dynamodb:DeleteItem'],
              resources: [props.dataTable.tableArn],
            }),
            // The condition of the inbound federation trigger's own role (ARCH-004 §9, PLAN-004/TASK-29).
            new PolicyStatement({
              sid: 'StoreAppleTokenForTriggerCase',
              effect: Effect.ALLOW,
              actions: ['dynamodb:PutItem'],
              resources: [props.dataTable.tableArn],
              conditions: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': ['APPLETOKEN#*'] } },
            }),
            ...(props.testProviderSecret
              ? [
                  new PolicyStatement({
                    sid: 'ReadTestProviderAccessCode',
                    effect: Effect.ALLOW,
                    actions: ['secretsmanager:GetSecretValue'],
                    resources: [props.testProviderSecret.secretArn],
                  }),
                ]
              : []),
          ],
        }),
      },
    });
  }
}
