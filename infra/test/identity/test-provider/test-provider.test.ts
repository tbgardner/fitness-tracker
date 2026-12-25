import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../../bin/fitness';
import { FitnessStack } from '../../../lib/fitness-stack';
import {
  TEST_PROVIDER_HANDLER,
  TEST_PROVIDER_LEADING_KEY,
  TEST_PROVIDER_SECRET_NAME,
} from '../../../lib/identity/test-provider/test-provider';

// PLAN-004/TASK-4 (ARCH-004 D-8, COMP-13): the stand-in provider, its function URL and its secret exist in fitness-dev only.
function stack(env: string): FitnessStack {
  return buildApp(new App()).node.findChild(`fitness-${env}`) as FitnessStack;
}

function logicalId(s: FitnessStack, construct: { node: { defaultChild?: unknown } }): string {
  return s.getLogicalId(construct.node.defaultChild as never);
}

type Statement = { Sid?: string; Effect: string; Action: string | string[]; Resource: unknown; Condition?: unknown };

/** The statements that apply to a role: its inline policies and every policy attached to it. */
function statementsOf(template: Template, roleId: string): Statement[] {
  const attached = Object.values(template.findResources('AWS::IAM::Policy'))
    .filter((p) => JSON.stringify(p.Properties.Roles ?? []).includes(roleId))
    .flatMap((p) => p.Properties.PolicyDocument.Statement as Statement[]);
  const inline = (template.findResources('AWS::IAM::Role')[roleId].Properties.Policies ?? []).flatMap(
    (p: any) => p.PolicyDocument.Statement as Statement[],
  );
  return [...attached, ...inline];
}

describe('dev stack stand-in provider', () => {
  const s = stack('dev');
  const template = Template.fromStack(s);
  const provider = s.testProvider!;

  test('has the function, its URL and its secret', () => {
    template.resourceCountIs('AWS::Lambda::Url', 1);
    template.hasResourceProperties('AWS::Lambda::Url', {
      AuthType: 'NONE',
      TargetFunctionArn: { 'Fn::GetAtt': [logicalId(s, provider.function), 'Arn'] },
    });
    template.hasResourceProperties('AWS::Lambda::Function', {
      Handler: TEST_PROVIDER_HANDLER,
      Runtime: 'java21',
      Role: { 'Fn::GetAtt': [logicalId(s, provider.role), 'Arn'] },
    });
    template.hasResourceProperties('AWS::SecretsManager::Secret', {
      Name: TEST_PROVIDER_SECRET_NAME,
      GenerateSecretString: Match.objectLike({ GenerateStringKey: 'accessCode' }),
    });
    expect(TEST_PROVIDER_SECRET_NAME).toBe('fiare/dev/test-provider');
  });

  test('the function gets the secret name and the data table name, and no secret value', () => {
    const fn = template.findResources('AWS::Lambda::Function')[logicalId(s, provider.function)];
    expect(fn.Properties.Environment.Variables).toEqual({
      DATA_TABLE_NAME: { Ref: logicalId(s, s.table.table) },
      TEST_PROVIDER_SECRET_NAME: expect.anything(),
    });
    expect(JSON.stringify(fn.Properties.Environment.Variables)).not.toContain('resolve:secretsmanager');
  });

  test("its role has only PutItem and Query on the leading key TESTPROVIDER#*, and its own secret (and its logs)", () => {
    const role = template.findResources('AWS::IAM::Role')[logicalId(s, provider.role)];
    expect(role.Properties.ManagedPolicyArns).toBeUndefined();
    expect(role.Properties.PermissionsBoundary).toBeUndefined();
    expect(TEST_PROVIDER_LEADING_KEY).toBe('TESTPROVIDER#*');

    const statements = statementsOf(template, logicalId(s, provider.role));
    const logs = statements.filter((st) => JSON.stringify(st.Action).includes('logs:'));
    const rest = statements.filter((st) => !JSON.stringify(st.Action).includes('logs:'));
    expect(rest).toEqual([
      {
        Sid: 'MonthlyCountOfBilledUsers',
        Effect: 'Allow',
        Action: ['dynamodb:PutItem', 'dynamodb:Query'],
        Resource: { 'Fn::GetAtt': [logicalId(s, s.table.table), 'Arn'] },
        Condition: { 'ForAllValues:StringLike': { 'dynamodb:LeadingKeys': ['TESTPROVIDER#*'] } },
      },
      {
        Sid: 'OwnSecret',
        Effect: 'Allow',
        Action: ['secretsmanager:GetSecretValue', 'secretsmanager:PutSecretValue'],
        Resource: { Ref: logicalId(s, provider.secret as never) },
      },
    ]);
    // Only writes to its own log group.
    expect(logs).toHaveLength(1);
    expect(logs[0].Action).toEqual(['logs:CreateLogStream', 'logs:PutLogEvents']);
    expect(logs[0].Resource).toEqual({ 'Fn::GetAtt': [logicalId(s, provider.logGroup), 'Arn'] });
  });

  test('keeps its logs 14 days', () => {
    template.hasResourceProperties('AWS::Logs::LogGroup', { RetentionInDays: 14 });
    const fn = template.findResources('AWS::Lambda::Function')[logicalId(s, provider.function)];
    expect(fn.Properties.LoggingConfig.LogGroup).toEqual({ Ref: logicalId(s, provider.logGroup) });
  });

  test('no other role reads or writes the secret except the test role (read only)', () => {
    const secretId = logicalId(s, provider.secret as never);
    const holders = Object.entries(template.findResources('AWS::IAM::Role'))
      .map(([id]) => ({
        id,
        actions: statementsOf(template, id)
          .filter((st) => JSON.stringify(st.Resource).includes(secretId))
          .flatMap((st) => [st.Action].flat()),
      }))
      .filter((r) => r.actions.length > 0);
    expect(holders).toEqual([
      { id: logicalId(s, provider.role), actions: ['secretsmanager:GetSecretValue', 'secretsmanager:PutSecretValue'] },
      { id: logicalId(s, s.testRole!.role), actions: ['secretsmanager:GetSecretValue'] },
    ]);
  });

  test('gives its address as an output', () => {
    expect(Object.keys(template.toJSON().Outputs).filter((id) => id.includes('TestProviderUrl'))).toHaveLength(1);
  });
});

describe('prod stack', () => {
  const s = stack('prod');
  const template = Template.fromStack(s);

  test('has no stand-in provider, no function URL and no secret of it', () => {
    expect(s.testProvider).toBeUndefined();
    template.resourceCountIs('AWS::Lambda::Url', 0);
    template.resourceCountIs('AWS::SecretsManager::Secret', 0);
    const text = JSON.stringify(template.toJSON());
    expect(text).not.toContain(TEST_PROVIDER_SECRET_NAME);
    expect(text).not.toContain('testprovider');
    expect(text).not.toContain('TESTPROVIDER#');
  });
});
