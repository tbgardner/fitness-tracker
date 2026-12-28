import { CfnResource } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { IConstruct } from 'constructs';
import { buildApp } from '../../bin/fitness';
import { FitnessStack } from '../../lib/fitness-stack';
import { API_HANDLER } from '../../lib/service/api-function';

// PLAN-001/TASK-28: the API function in the dev and prod stacks, as the integration of FitnessHttpApi (DES-001 D-4, §8, §9).
describe.each(['dev', 'prod'] as const)('API service in the %s stack', (environmentName) => {
  const stack = buildApp().node.findChild(`fitness-${environmentName}`) as FitnessStack;
  const template = Template.fromStack(stack);

  const logicalId = (construct: IConstruct) => stack.getLogicalId(construct.node.defaultChild as CfnResource);
  const functionId = logicalId(stack.apiFunction.function);
  const aliasId = logicalId(stack.apiFunction.alias);
  const apiId = logicalId(stack.httpApi.api);

  test('has the API function with the router as its handler, the table and the user pool', () => {
    template.hasResourceProperties('AWS::Lambda::Function', {
      Handler: API_HANDLER,
      Runtime: 'java21',
      SnapStart: { ApplyOn: 'PublishedVersions' },
      Environment: {
        Variables: {
          TABLE_NAME: { Ref: logicalId(stack.table.table) },
          USER_POOL_ID: { Ref: logicalId(stack.identity.userPool) },
          DELETION_FUNCTION_NAME: { Ref: logicalId(stack.accountDeletion.alias) },
        },
      },
    });
  });

  test('the function alias is the integration of FitnessHttpApi, behind the JWT authorizer', () => {
    template.resourceCountIs('AWS::ApiGatewayV2::Integration', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::Integration', {
      ApiId: { Ref: apiId },
      IntegrationType: 'AWS_PROXY',
      IntegrationUri: { Ref: aliasId },
      PayloadFormatVersion: '2.0',
    });
    const integrationId = Object.keys(template.findResources('AWS::ApiGatewayV2::Integration'))[0];
    const routes = Object.values(template.findResources('AWS::ApiGatewayV2::Route'));
    expect(routes.map((r) => r.Properties.RouteKey).sort()).toEqual([
      'DELETE /workouts/{workoutId}',
      'GET /exercises',
      'GET /exercises/{exerciseId}/previous-performance',
      'GET /personal-records',
      'GET /profile',
      'GET /rest-settings',
      'GET /workouts',
      'GET /workouts/{workoutId}',
      'POST /exercises',
      'POST /profile/deletion',
      'POST /workouts',
      'PUT /profile/privacy-notice',
      'PUT /rest-settings/exercises/{exerciseId}',
      'PUT /rest-settings/timer',
      'PUT /workouts/{workoutId}',
    ]);
    for (const route of routes) {
      expect(route.Properties.AuthorizationType).toBe('JWT');
      // Only access tokens carry this scope (DES-001 §6).
      expect(route.Properties.AuthorizationScopes).toEqual(['aws.cognito.signin.user.admin']);
      expect(route.Properties.Target).toEqual({ 'Fn::Join': ['', ['integrations/', { Ref: integrationId }]] });
    }
    template.hasResourceProperties('AWS::Lambda::Permission', {
      Action: 'lambda:InvokeFunction',
      Principal: 'apigateway.amazonaws.com',
      FunctionName: { Ref: aliasId },
    });
  });

  test("the function's own policy allows only its own table, its account calls and starting the account deletion", () => {
    const roleId = (template.findResources('AWS::Lambda::Function')[functionId].Properties.Role['Fn::GetAtt'] as string[])[0];
    const policies = Object.values(template.findResources('AWS::IAM::Policy')).filter((p) =>
      JSON.stringify(p.Properties.Roles).includes(roleId),
    );
    const statements: Array<{ Action: string | string[]; Resource: unknown }> = policies.flatMap(
      (p) => p.Properties.PolicyDocument.Statement,
    );
    expect(statements.flatMap((s) => [s.Action].flat()).sort()).toEqual([
      'cognito-idp:AdminDisableUser',
      'cognito-idp:AdminGetUser',
      'cognito-idp:AdminUpdateUserAttributes',
      'dynamodb:ConditionCheckItem',
      'dynamodb:DeleteItem',
      'dynamodb:GetItem',
      'dynamodb:PutItem',
      'dynamodb:Query',
      'lambda:InvokeFunction',
      // The revoker's read of the Apple key (ARCH-004 D-6, §9).
      'secretsmanager:DescribeSecret',
      'secretsmanager:GetSecretValue',
    ]);
    // ARCH-004 §9: the Apple key, by name, and nothing else in Secrets Manager.
    const secrets = statements.filter((s) => JSON.stringify(s.Action).includes('secretsmanager:'));
    expect(JSON.stringify(secrets.map((s) => s.Resource))).toContain(':secret:fiare/identity/apple-');
    expect(JSON.stringify(secrets.map((s) => s.Resource))).not.toContain('"*"');
    const invoke = statements.filter((s) => s.Action === 'lambda:InvokeFunction');
    expect(invoke.map((s) => s.Resource)).toEqual([{ Ref: logicalId(stack.accountDeletion.alias) }]);
    // The reads name this environment's table only, so they never reach the dev code table (DES-001 §9, §10).
    const reads = JSON.stringify(statements.filter((s) => JSON.stringify(s.Action).includes('dynamodb:')).map((s) => s.Resource));
    expect(reads).toContain(logicalId(stack.table.table));
    expect(reads).not.toContain('"*"');
    if (stack.codeCatcher) expect(reads).not.toContain(logicalId(stack.codeCatcher.table));
    template.hasResourceProperties('AWS::IAM::Policy', {
      PolicyDocument: {
        Statement: Match.arrayWith([
          Match.objectLike({
            Action: ['cognito-idp:AdminGetUser', 'cognito-idp:AdminDisableUser', 'cognito-idp:AdminUpdateUserAttributes'],
            Resource: { 'Fn::GetAtt': [logicalId(stack.identity.userPool), 'Arn'] },
          }),
        ]),
      },
    });
  });
});
