import { App, Stack } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { HttpMethod } from 'aws-cdk-lib/aws-apigatewayv2';
import { HttpUrlIntegration } from 'aws-cdk-lib/aws-apigatewayv2-integrations';
import { UserPool } from 'aws-cdk-lib/aws-cognito';
import { FitnessHttpApi } from '../../lib/api/fitness-http-api';

const WEB_ORIGIN = 'https://d111111abcdef8.cloudfront.net';

// PLAN-001/TASK-3: the FitnessHttpApi construct (COMP-5, DES-001 §3, §9, Q-TASK-3-6). TASK-9 adds it to the stacks.
describe('FitnessHttpApi', () => {
  const stack = new Stack(new App(), 'ApiTest', { env: { region: 'eu-central-1' } });
  const userPool = new UserPool(stack, 'Pool');
  const client = userPool.addClient('App');
  new FitnessHttpApi(stack, 'Api', { userPool, userPoolClients: [client], corsAllowedOrigin: WEB_ORIGIN });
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
    const api = new FitnessHttpApi(s, 'Api', { userPool: pool, userPoolClients: [appClient], corsAllowedOrigin: WEB_ORIGIN });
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
    // PLAN-001/TASK-28 (DES-001 §6): the scope that only access tokens carry.
    t.hasResourceProperties('AWS::ApiGatewayV2::Route', {
      AuthorizationType: 'JWT',
      AuthorizationScopes: ['aws.cognito.signin.user.admin'],
    });
  });

  // PLAN-001/TASK-11 (DES-001 §9): CORS for the web app's origin only.
  test('CORS allows only the given origin, the OpenAPI methods and the headers Authorization and Content-Type', () => {
    template.hasResourceProperties('AWS::ApiGatewayV2::Api', {
      CorsConfiguration: {
        AllowOrigins: [WEB_ORIGIN],
        AllowMethods: Match.arrayEquals(['GET', 'POST', 'PUT', 'DELETE']),
        AllowHeaders: Match.arrayEquals(['Authorization', 'Content-Type']),
        AllowCredentials: Match.absent(),
      },
    });
  });

  test('a preflight request never reaches the JWT authorizer: CORS is configured and there is no OPTIONS route', () => {
    // API Gateway answers OPTIONS from the CORS configuration when no OPTIONS route exists. Add routes the way later tasks do
    // and check that none of them is an OPTIONS (or ANY) route behind the authorizer.
    const s = new Stack(new App(), 'ApiPreflightTest', { env: { region: 'eu-central-1' } });
    const pool = new UserPool(s, 'Pool');
    const appClient = pool.addClient('App');
    const api = new FitnessHttpApi(s, 'Api', { userPool: pool, userPoolClients: [appClient], corsAllowedOrigin: WEB_ORIGIN });
    api.api.addRoutes({
      path: '/workouts/{workoutId}',
      methods: [HttpMethod.GET, HttpMethod.PUT, HttpMethod.DELETE],
      integration: new HttpUrlIntegration('Probe', 'https://example.com'),
    });
    const t = Template.fromStack(s);
    t.hasResourceProperties('AWS::ApiGatewayV2::Api', { CorsConfiguration: { AllowOrigins: [WEB_ORIGIN] } });
    const routeKeys = Object.values(t.findResources('AWS::ApiGatewayV2::Route')).map((r) => r.Properties.RouteKey as string);
    expect(routeKeys.sort()).toEqual(['DELETE /workouts/{workoutId}', 'GET /workouts/{workoutId}', 'PUT /workouts/{workoutId}']);
    expect(routeKeys.filter((k) => k.startsWith('OPTIONS ') || k.startsWith('ANY '))).toEqual([]);
  });
});
