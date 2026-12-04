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

describe('dev stack test role', () => {
  const s = stack('dev');
  const template = Template.fromStack(s);
  const roles = oidcRoles(template);

  test('is the only role the GitHub OIDC provider can assume, with a fixed name and one-hour sessions', () => {
    expect(Object.keys(roles)).toEqual([logicalId(s, s.testRole!.role)]);
    template.hasResourceProperties('AWS::IAM::Role', {
      RoleName: TEST_ROLE_NAME,
      MaxSessionDuration: 3600,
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

  test('allows only dynamodb:Query on fitness-test-codes-dev and AdminGetUser and AdminDeleteUser on the dev user pool', () => {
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
              Action: ['cognito-idp:AdminGetUser', 'cognito-idp:AdminDeleteUser'],
              Resource: { 'Fn::GetAtt': [logicalId(s, s.identity.userPool), 'Arn'] },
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

  test('no other role or resource policy grants access to fitness-test-codes-dev reads or the admin calls', () => {
    const roleId = logicalId(s, s.testRole!.role);
    const reads = ['dynamodb:Query', 'dynamodb:GetItem', 'dynamodb:Scan', 'dynamodb:BatchGetItem', 'dynamodb:*', 'cognito-idp:AdminGetUser', 'cognito-idp:AdminDeleteUser', 'cognito-idp:*'];
    for (const [id, policy] of Object.entries(template.findResources('AWS::IAM::Policy'))) {
      const actions = JSON.stringify(policy.Properties.PolicyDocument);
      for (const action of reads) {
        expect({ id, grants: actions.includes(`"${action}"`) }).toEqual({ id, grants: false });
      }
    }
    for (const [id, role] of Object.entries(template.findResources('AWS::IAM::Role'))) {
      if (id === roleId) continue;
      const actions = JSON.stringify(role.Properties.Policies ?? []);
      for (const action of reads) {
        expect({ id, grants: actions.includes(`"${action}"`) }).toEqual({ id, grants: false });
      }
    }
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
