import { CfnResource } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { IConstruct } from 'constructs';
import { buildApp } from '../../bin/fitness';
import { FitnessStack } from '../../lib/fitness-stack';
import { ACCOUNT_DELETION_HANDLER } from '../../lib/service/account-deletion-function';

// PLAN-001/TASK-32: the account-deletion function in the dev and prod stacks (DES-001 D-4, AP-8, §8, §9).
describe.each(['dev', 'prod'] as const)('account deletion in the %s stack', (environmentName) => {
  const stack = buildApp().node.findChild(`fitness-${environmentName}`) as FitnessStack;
  const template = Template.fromStack(stack);

  const logicalId = (construct: IConstruct) => stack.getLogicalId(construct.node.defaultChild as CfnResource);

  test("has its own function with this stack's table and user pool, and no route to it", () => {
    template.hasResourceProperties('AWS::Lambda::Function', {
      Handler: ACCOUNT_DELETION_HANDLER,
      Runtime: 'java21',
      MemorySize: 1024,
      Timeout: 300,
      SnapStart: { ApplyOn: 'PublishedVersions' },
      Environment: {
        Variables: {
          TABLE_NAME: { Ref: logicalId(stack.table.table) },
          USER_POOL_ID: { Ref: logicalId(stack.identity.userPool) },
        },
      },
    });
    const permissions = Object.values(template.findResources('AWS::Lambda::Permission'));
    expect(JSON.stringify(permissions)).not.toContain(logicalId(stack.accountDeletion.alias));
  });

  test("its policy allows only deleting from and querying this stack's table, and deleting an account of its pool", () => {
    const roleId = logicalId(stack.accountDeletion.function.role!);
    const statements: Array<{ Action: string | string[]; Resource: unknown }> = Object.values(
      template.findResources('AWS::IAM::Policy'),
    )
      .filter((p) => JSON.stringify(p.Properties.Roles).includes(roleId))
      .flatMap((p) => p.Properties.PolicyDocument.Statement);
    expect(statements.flatMap((s) => [s.Action].flat()).sort()).toEqual([
      'cognito-idp:AdminDeleteUser',
      // ARCH-004 §9 (Q-TASK-30-2): Apple's id when the API function could not find it.
      'cognito-idp:AdminGetUser',
      'dynamodb:BatchWriteItem',
      'dynamodb:DeleteItem',
      'dynamodb:Query',
      // The on-failure destination (DES-001 §9 "Failed account deletions").
      'sqs:GetQueueAttributes',
      'sqs:GetQueueUrl',
      'sqs:SendMessage',
    ]);
    const tables = JSON.stringify(statements.filter((s) => JSON.stringify(s.Action).includes('dynamodb:')).map((s) => s.Resource));
    expect(tables).toContain(logicalId(stack.table.table));
    expect(tables).not.toContain('"*"');
    if (stack.codeCatcher) expect(tables).not.toContain(logicalId(stack.codeCatcher.table));
  });

  // PLAN-001/TASK-62 (DES-001 §9 "Failed account deletions").
  test('sends the events of failed runs to a queue that keeps them 14 days', () => {
    template.hasResourceProperties('AWS::SQS::Queue', {
      QueueName: `fitness-account-deletion-failed-${environmentName}`,
      MessageRetentionPeriod: 14 * 24 * 60 * 60,
    });
    template.hasResourceProperties('AWS::Lambda::EventInvokeConfig', {
      FunctionName: { Ref: logicalId(stack.accountDeletion.function) },
      DestinationConfig: { OnFailure: { Destination: { 'Fn::GetAtt': [logicalId(stack.accountDeletion.failedQueue), 'Arn'] } } },
    });
    // The qualifier is the alias the API function invokes, not $LATEST: Lambda applies the settings of the qualifier invoked.
    const configs = Object.values(template.findResources('AWS::Lambda::EventInvokeConfig'));
    expect(configs).toHaveLength(1);
    expect(configs[0].Properties.Qualifier).not.toBe('$LATEST');
    expect(JSON.stringify(configs[0].Properties.Qualifier)).toContain(logicalId(stack.accountDeletion.alias));
  });
});
