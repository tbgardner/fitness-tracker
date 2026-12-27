import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../bin/fitness';
import { FitnessStack } from '../lib/fitness-stack';
import { TEST_ROLE_NAME } from '../lib/test-role';

// PLAN-001/TASK-12: the test role exists only in the dev stack, trusts only jobs of this repository in the GitHub environment dev,
// and may only query fitness-test-codes-dev and call AdminGetUser and AdminDeleteUser on the dev user pool (DES-001 D-12, §9, §10, Q-10).
function stack(env: string): FitnessStack {
  return buildApp(new App()).node.findChild(`fitness-${env}`) as FitnessStack;
}

function logicalId(s: FitnessStack, construct: { node: { defaultChild?: unknown } }): string {
  return s.getLogicalId(construct.node.defaultChild as never);
}

/** Every IAM role of a template whose trust policy names a web identity (OIDC) principal. */
function oidcRoles(template: Template): Record<string, { [key: string]: any }> {
  return template.findResources('AWS::IAM::Role', {
    Properties: {
      AssumeRolePolicyDocument: {
        Statement: Match.arrayWith([Match.objectLike({ Principal: { Federated: Match.anyValue() } })]),
      },
    },
  });
}

// PLAN-001/TASK-28 (Q-TASK-28-1): who else may read DynamoDB or make Cognito admin calls is checked by resource.
const TABLE_READS = ['dynamodb:Query', 'dynamodb:GetItem', 'dynamodb:Scan', 'dynamodb:BatchGetItem'];
const ADMIN_CALLS = [
  'cognito-idp:AdminGetUser',
  'cognito-idp:AdminDisableUser',
  'cognito-idp:AdminDeleteUser',
  'cognito-idp:AdminDeleteUserAttributes',
  'cognito-idp:AdminLinkProviderForUser',
];

type Statement = { Effect: string; Action?: string | string[]; NotAction?: unknown; Resource?: unknown; NotResource?: unknown };
type Grant = { roles: string[]; statement: Statement };

/** Every statement of the template's IAM policies, with the logical ids of the roles that get it. */
function grants(template: Template): Grant[] {
  const attached = ['AWS::IAM::Policy', 'AWS::IAM::ManagedPolicy'].flatMap((type) =>
    Object.values(template.findResources(type)).flatMap((p) =>
      (p.Properties.PolicyDocument.Statement as Statement[]).map((statement) => ({
        roles: ((p.Properties.Roles ?? []) as Array<{ Ref: string }>).map((r) => r.Ref),
        statement,
      })),
    ),
  );
  const inline = Object.entries(template.findResources('AWS::IAM::Role')).flatMap(([id, role]) =>
    ((role.Properties.Policies ?? []) as Array<{ PolicyDocument: { Statement: Statement[] } }>).flatMap((p) =>
      p.PolicyDocument.Statement.map((statement) => ({ roles: [id], statement })),
    ),
  );
  return [...attached, ...inline];
}

/** Whether an allowed action, which may hold IAM wildcards, includes one that [matches]. */
function allows(statement: Statement, actions: string[], matches: RegExp = /(?!)/): boolean {
  if (statement.Effect !== 'Allow') return false;
  if (statement.NotAction !== undefined) return true;
  return [statement.Action ?? []].flat().some((pattern) => {
    const wildcard = new RegExp(`^${pattern.replace(/\*/g, '.*').replace(/\?/g, '.')}$`, 'i');
    return actions.some((action) => wildcard.test(action)) || matches.test(pattern);
  });
}

/** A table of this template other than the code table, or the indexes of one: never `*` or an ARN written by hand. */
function isOtherTable(resource: any, tables: string[], codeTable: string): boolean {
  const join = resource?.['Fn::Join'];
  const arn = join && join[0] === '' && join[1].length === 2 && join[1][1] === '/index/*' ? join[1][0] : resource;
  const [id, attribute] = arn?.['Fn::GetAtt'] ?? [];
  return attribute === 'Arn' && tables.includes(id) && id !== codeTable;
}

interface Allowed {
  readonly testRole: string;
  readonly codeTable: string;
  readonly tables: string[];
  readonly userPool: string;
  /** The product roles that may make Cognito admin calls, each with exactly the calls it may make. */
  readonly adminCalls: Record<string, string[]>;
}

/** The grants of other roles than the test role that read the code table or make Cognito admin calls they may not. */
function forbidden(all: Grant[], allowed: Allowed): Grant[] {
  return all.filter(({ roles, statement }) => {
    if (roles.length === 1 && roles[0] === allowed.testRole) return false;
    const resources = [statement.Resource ?? []].flat();
    const anyResource = statement.NotResource !== undefined;
    if (allows(statement, TABLE_READS)) {
      if (anyResource || !resources.every((r) => isOtherTable(r, allowed.tables, allowed.codeTable))) return true;
    }
    if (allows(statement, ADMIN_CALLS, /^cognito-idp:Admin/i)) {
      const actions = [statement.Action ?? []].flat();
      const named = roles.length > 0 && roles.every((r) => actions.every((a) => allowed.adminCalls[r]?.includes(a)));
      const pool = JSON.stringify({ 'Fn::GetAtt': [allowed.userPool, 'Arn'] });
      if (anyResource || !named || !resources.every((r) => JSON.stringify(r) === pool)) return true;
    }
    return false;
  });
}

describe('dev stack test role', () => {
  const s = stack('dev');
  const template = Template.fromStack(s);
  const roles = oidcRoles(template);

  test('is the only role the GitHub OIDC provider can assume, with a fixed name and two-hour sessions', () => {
    expect(Object.keys(roles)).toEqual([logicalId(s, s.testRole!.role)]);
    template.hasResourceProperties('AWS::IAM::Role', {
      RoleName: TEST_ROLE_NAME,
      MaxSessionDuration: 7200,
    });
  });

  test('trusts the GitHub OIDC provider only for jobs of this repository in the environment dev', () => {
    const [role] = Object.values(roles);
    expect(role.Properties.AssumeRolePolicyDocument).toEqual({
      Version: '2012-10-17',
      Statement: [
        {
          Effect: 'Allow',
          Action: 'sts:AssumeRoleWithWebIdentity',
          Principal: {
            Federated: {
              'Fn::Join': [
                '',
                ['arn:', { Ref: 'AWS::Partition' }, ':iam::', { Ref: 'AWS::AccountId' }, ':oidc-provider/token.actions.githubusercontent.com'],
              ],
            },
          },
          Condition: {
            StringEquals: {
              'token.actions.githubusercontent.com:aud': 'sts.amazonaws.com',
              'token.actions.githubusercontent.com:sub': [
                'repo:tbgardner/fitness-tracker:environment:dev',
                'repo:tbgardner@107433798/fitness-tracker@1475268116:environment:dev',
              ],
            },
          },
        },
      ],
    });
  });

  test('allows only dynamodb:Query on fitness-test-codes-dev, AdminGetUser and AdminDeleteUser on the dev user pool, Query and BatchWriteItem on fitness-dev (FLC-046), AdminDeleteUserAttributes on the dev user pool and DeleteItem on fitness-dev (ARCH-004 D-8 reset), PutItem on fitness-dev for the leading key APPLETOKEN#* only (ARCH-004 §9, FLC-085), and GetSecretValue on the secret of the stand-in provider (ARCH-004 D-8)', () => {
    const [role] = Object.values(roles);
    expect(role.Properties.ManagedPolicyArns).toBeUndefined();
    expect(role.Properties.PermissionsBoundary).toBeUndefined();
    expect(role.Properties.Policies).toEqual([
      {
        PolicyName: 'AcceptanceTests',
        PolicyDocument: {
          Version: '2012-10-17',
          Statement: [
            {
              Sid: 'ReadStoredCodes',
              Effect: 'Allow',
              Action: 'dynamodb:Query',
              Resource: { 'Fn::GetAtt': [logicalId(s, s.codeCatcher!.table), 'Arn'] },
            },
            {
              Sid: 'ReadAndRemoveTestUsers',
              Effect: 'Allow',
              Action: ['cognito-idp:AdminGetUser', 'cognito-idp:AdminDeleteUser', 'cognito-idp:AdminDeleteUserAttributes'],
              Resource: { 'Fn::GetAtt': [logicalId(s, s.identity.userPool), 'Arn'] },
            },
            {
              Sid: 'ResetFixedTestAccountData',
              Effect: 'Allow',
              Action: ['dynamodb:Query', 'dynamodb:BatchWriteItem', 'dynamodb:DeleteItem'],
              Resource: { 'Fn::GetAtt': [logicalId(s, s.table.table), 'Arn'] },
            },
            {
              Sid: 'StoreAppleTokenForTriggerCase',
              Effect: 'Allow',
              Action: 'dynamodb:PutItem',
              Resource: { 'Fn::GetAtt': [logicalId(s, s.table.table), 'Arn'] },
              Condition: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': ['APPLETOKEN#*'] } },
            },
            {
              Sid: 'ReadTestProviderAccessCode',
              Effect: 'Allow',
              Action: 'secretsmanager:GetSecretValue',
              Resource: { Ref: logicalId(s, s.testProvider!.secret as never) },
            },
          ],
        },
      },
    ]);
  });

  test('has no other policy attached', () => {
    const roleId = logicalId(s, s.testRole!.role);
    const attached = Object.values(template.findResources('AWS::IAM::Policy')).filter((p) =>
      JSON.stringify(p.Properties.Roles ?? []).includes(roleId),
    );
    expect(attached).toEqual([]);
    const managed = Object.values(template.findResources('AWS::IAM::ManagedPolicy')).filter((p) =>
      JSON.stringify(p.Properties.Roles ?? []).includes(roleId),
    );
    expect(managed).toEqual([]);
  });

  const allowed = (): Allowed => ({
    testRole: logicalId(s, s.testRole!.role),
    codeTable: logicalId(s, s.codeCatcher!.table),
    tables: [
      ...Object.keys(template.findResources('AWS::DynamoDB::Table')),
      ...Object.keys(template.findResources('AWS::DynamoDB::GlobalTable')),
    ],
    userPool: logicalId(s, s.identity.userPool),
    // The API function reads the caller's account (getProfile, PLAN-001/TASK-28), disables it (requestAccountDeletion) and sets its
    // privacy-notice version (acceptPrivacyNotice, ARCH-004 D-4, PLAN-004/TASK-18); the
    // deletion function deletes it (PLAN-001/TASK-32, DES-001 §9) and reads its identities to find Apple's id (ARCH-004 §9,
    // PLAN-004/TASK-30).
    adminCalls: {
      [logicalId(s, s.apiFunction.function.role!)]: [
        'cognito-idp:AdminGetUser',
        'cognito-idp:AdminDisableUser',
        'cognito-idp:AdminUpdateUserAttributes',
      ],
      [logicalId(s, s.accountDeletion.function.role!)]: ['cognito-idp:AdminDeleteUser', 'cognito-idp:AdminGetUser'],
      // The pre-sign-up trigger joins a provider sign-in to an account and drops an unconfirmed one (ARCH-004 D-3, PLAN-004/TASK-27).
      [logicalId(s, s.preSignUp.role)]: ['cognito-idp:ListUsers', 'cognito-idp:AdminLinkProviderForUser', 'cognito-idp:AdminDeleteUser'],
    },
  });

  test('no other role or resource policy grants access to fitness-test-codes-dev reads or the admin calls', () => {
    expect(forbidden(grants(template), allowed())).toEqual([]);
  });

  test('that check rejects reads that can reach the code table and admin calls beyond the named roles and the pool', () => {
    const a = allowed();
    const [apiRole, deletionRole, triggerRole] = Object.keys(a.adminCalls);
    const pool = { 'Fn::GetAtt': [a.userPool, 'Arn'] };
    const codeTable = { 'Fn::GetAtt': [a.codeTable, 'Arn'] };
    const grant = (role: string, Action: string, Resource: unknown): Grant => ({
      roles: [role],
      statement: { Effect: 'Allow', Action, Resource },
    });
    const bad = [
      grant(apiRole, 'dynamodb:GetItem', codeTable),
      grant(apiRole, 'dynamodb:Query', { 'Fn::Join': ['', [codeTable, '/index/*']] }),
      grant(apiRole, 'dynamodb:Scan', '*'),
      grant(apiRole, 'dynamodb:Get*', '*'),
      grant(apiRole, 'dynamodb:*', 'arn:aws:dynamodb:eu-central-1:000000000000:table/*'),
      grant(apiRole, '*', '*'),
      grant('OtherRole', 'cognito-idp:AdminGetUser', pool),
      grant(apiRole, 'cognito-idp:AdminDeleteUser', pool),
      grant(apiRole, 'cognito-idp:AdminSetUserPassword', pool),
      grant(apiRole, 'cognito-idp:*', pool),
      grant(apiRole, 'cognito-idp:AdminGetUser', '*'),
      grant(deletionRole, 'cognito-idp:AdminDisableUser', pool),
      grant(deletionRole, 'cognito-idp:AdminDeleteUser', '*'),
      grant('OtherRole', 'cognito-idp:AdminDisableUser', pool),
      grant('OtherRole', 'cognito-idp:AdminUpdateUserAttributes', pool),
      grant(deletionRole, 'cognito-idp:AdminUpdateUserAttributes', pool),
      grant(apiRole, 'cognito-idp:AdminUpdateUserAttributes', '*'),
      grant(triggerRole, 'cognito-idp:AdminLinkProviderForUser', '*'),
      grant(triggerRole, 'cognito-idp:AdminDisableUser', pool),
      grant(triggerRole, 'cognito-idp:AdminUpdateUserAttributes', pool),
      grant(apiRole, 'cognito-idp:AdminLinkProviderForUser', pool),
    ];
    expect(forbidden(bad, a)).toEqual(bad);
  });
});

// PLAN-001/TASK-28, TASK-32 (DES-001 §9): the product functions' Cognito calls, in both stacks.
describe.each(['dev', 'prod'])('%s stack Cognito calls', (env) => {
  const s = stack(env);
  const template = Template.fromStack(s);
  const apiRole = logicalId(s, s.apiFunction.function.role!);
  const deletionRole = logicalId(s, s.accountDeletion.function.role!);
  const triggerRole = logicalId(s, s.preSignUp.role);
  const pool = { 'Fn::GetAtt': [logicalId(s, s.identity.userPool), 'Arn'] };
  const cognitoStatements = (role: string) =>
    grants(template)
      .filter((g) => g.roles.includes(role))
      .map((g) => g.statement)
      .filter((statement) => JSON.stringify(statement.Action).includes('cognito'));

  test("the API function's role may call only AdminGetUser, AdminDisableUser and AdminUpdateUserAttributes, on this stack's user pool", () => {
    expect(cognitoStatements(apiRole)).toEqual([
      {
        Effect: 'Allow',
        Action: ['cognito-idp:AdminGetUser', 'cognito-idp:AdminDisableUser', 'cognito-idp:AdminUpdateUserAttributes'],
        Resource: pool,
      },
    ]);
  });

  test("the deletion function's role may call only AdminDeleteUser and AdminGetUser, on this stack's user pool", () => {
    expect(cognitoStatements(deletionRole)).toEqual([
      { Effect: 'Allow', Action: ['cognito-idp:AdminDeleteUser', 'cognito-idp:AdminGetUser'], Resource: pool },
    ]);
  });

  test('no other product role makes a Cognito admin call', () => {
    const others = grants(template).filter(
      (g) =>
        allows(g.statement, ADMIN_CALLS, /^cognito-idp:Admin/i) && !g.roles.includes(apiRole) &&
        !g.roles.includes(deletionRole) &&
        !g.roles.includes(triggerRole),
    );
    expect(others.flatMap((g) => g.roles)).toEqual(s.testRole ? [logicalId(s, s.testRole.role)] : []);
  });
});

describe('prod stack', () => {
  const s = stack('prod');
  const template = Template.fromStack(s);

  test('has no test role and no role the GitHub OIDC provider can assume', () => {
    expect(s.testRole).toBeUndefined();
    expect(oidcRoles(template)).toEqual({});
    template.resourcePropertiesCountIs('AWS::IAM::Role', { RoleName: TEST_ROLE_NAME }, 0);
    expect(JSON.stringify(template.toJSON())).not.toContain('token.actions.githubusercontent.com');
  });
});

describe.each(['dev', 'prod'])('%s stack outputs', (env) => {
  test('give the acceptance tests the API address', () => {
    const template = Template.fromStack(stack(env));
    expect(Object.keys(template.findOutputs('ApiUrl'))).toEqual(['ApiUrl']);
  });
});
