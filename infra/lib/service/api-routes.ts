import { HttpApi, HttpMethod } from 'aws-cdk-lib/aws-apigatewayv2';
import { HttpLambdaIntegration } from 'aws-cdk-lib/aws-apigatewayv2-integrations';
import { IAlias } from 'aws-cdk-lib/aws-lambda';

/**
 * The routes of DES-001.openapi.yaml that the API function serves; the task that implements an operation adds its route here.
 * Every route names its method: never ANY, OPTIONS or `$default`, so preflight requests stay out of the JWT authorizer
 * (DES-001 §9).
 */
export const API_ROUTES = [{ path: '/profile', method: HttpMethod.GET }];

/**
 * Makes the API function's alias the integration behind every route (DES-001 D-4). The routes get the API's default
 * authorizer, the Cognito JWT authorizer (§8 NFR-2).
 */
export function addApiRoutes(api: HttpApi, handler: IAlias): void {
  const integration = new HttpLambdaIntegration('ApiFunctionIntegration', handler);
  for (const route of API_ROUTES) {
    api.addRoutes({ path: route.path, methods: [route.method], integration });
  }
}
