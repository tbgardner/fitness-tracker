import { App, Stack } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { HttpUrlIntegration } from 'aws-cdk-lib/aws-apigatewayv2-integrations';
import { UserPool } from 'aws-cdk-lib/aws-cognito';
import { FitnessHttpApi } from '../../lib/api/fitness-http-api';

// PLAN-001/TASK-3: the FitnessHttpApi construct (COMP-5, DES-001 §3, §9, Q-TASK-3-6). TASK-9 adds it to the stacks.
describe('FitnessHttpApi', () => {
  const stack = new Stack(new App(), 'ApiTest', { env: { region: 'eu-central-1' } });
  const userPool = new UserPool(stack, 'Pool');
  const client = userPool.addClient('App');
  new FitnessHttpApi(stack, 'Api', { userPool, userPoolClients: [client] });
  const template = Template.fromStack(stack);

  test('is one HTTP API', () => {
    template.resourceCountIs('AWS::ApiGatewayV2::Api', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', { ProtocolType: 'HTTP' });
  });

  test('has one stage, $default, with throttling burst 50 and rate 20 requests/second', () => {
    template.resourceCountIs('AWS::ApiGatewayV2::Stage', 1);
    template.hasResourceProperties('AWS::ApiGatewayV2::Stage', {
      StageName: '$default',
      AutoDeploy: true,
      DefaultRouteSettings: { ThrottlingBurstLimit: 50, ThrottlingRateLimit: 20 },
    });
  });

  test('the default authorizer is a Cognito JWT authorizer for the user pool and its app client', () => {
    // The authorizer resource is created when the first route is added (by later tasks); add one to see it.
    const s = new Stack(new App(), 'ApiRouteTest', { env: { region: 'eu-central-1' } });
    const pool = new UserPool(s, 'Pool');
    const appClient = pool.addClient('App');
    const api = new FitnessHttpApi(s, 'Api', { userPool: pool, userPoolClients: [appClient] });
    api.api.addRoutes({
      path: '/probe',
      integration: new HttpUrlIntegration('Probe', 'https://example.com'),
    });
    const t = Template.fromStack(s);
    t.hasResourceProperties('AWS::ApiGatewayV2::Authorizer', {
      AuthorizerType: 'JWT',
      IdentitySource: ['$request.header.Authorization'],
      JwtConfiguration: {
        Audience: [{ Ref: Match.stringLikeRegexp('^PoolApp') }],
        Issuer: Match.anyValue(),
      },
    });
    t.hasResourceProperties('AWS::ApiGatewayV2::Route', { AuthorizationType: 'JWT' });
  });
});
