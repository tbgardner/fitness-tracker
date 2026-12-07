import { CorsHttpMethod, HttpApi, HttpStage } from 'aws-cdk-lib/aws-apigatewayv2';
import { HttpUserPoolAuthorizer } from 'aws-cdk-lib/aws-apigatewayv2-authorizers';
import { IUserPool, IUserPoolClient } from 'aws-cdk-lib/aws-cognito';
import { Construct } from 'constructs';

/** Throttling per stage (DES-001 §9): 50 requests/second burst, 20 requests/second steady rate. */
export const THROTTLE_BURST_LIMIT = 50;
export const THROTTLE_RATE_LIMIT = 20;

/** CORS (DES-001 §9): the methods DES-001.openapi.yaml uses and the two request headers the apps send. */
export const CORS_ALLOWED_METHODS = [CorsHttpMethod.GET, CorsHttpMethod.POST, CorsHttpMethod.PUT, CorsHttpMethod.DELETE];
export const CORS_ALLOWED_HEADERS = ['Authorization', 'Content-Type'];

/**
 * The scope every route requires (DES-001 §6): access tokens from SRP sign-in carry it and id tokens don't, so an id token gets
 * API Gateway's 403 and never reaches the API function.
 */
export const AUTHORIZATION_SCOPE = 'aws.cognito.signin.user.admin';

export interface FitnessHttpApiProps {
  /** The Cognito user pool whose tokens the JWT authorizer accepts (COMP-4). */
  readonly userPool: IUserPool;
  /** The app clients whose tokens the JWT authorizer accepts (the token audience). */
  readonly userPoolClients: IUserPoolClient[];
  /** The web app's origin in the same stack (its CloudFront address, COMP-8): the only origin CORS allows (DES-001 §9). */
  readonly corsAllowedOrigin: string;
}

/**
 * COMP-5: the HTTP API (API Gateway HTTP API) with a Cognito JWT authorizer as the default authorizer of every route
 * (DES-001 §3, §8 NFR-2), which requires [AUTHORIZATION_SCOPE] (§6), throttling on its `$default` stage and CORS (DES-001 §9).
 * Routes are added by later tasks.
 *
 * CORS (PLAN-001/TASK-11): only the web app's origin, the OpenAPI methods and the headers Authorization and Content-Type. API
 * Gateway answers preflight (OPTIONS) requests from this configuration, so they never reach the JWT authorizer; no OPTIONS route
 * is ever added.
 */
export class FitnessHttpApi extends Construct {
  readonly api: HttpApi;
  readonly stage: HttpStage;

  constructor(scope: Construct, id: string, props: FitnessHttpApiProps) {
    super(scope, id);
    const authorizer = new HttpUserPoolAuthorizer('CognitoJwtAuthorizer', props.userPool, {
      userPoolClients: props.userPoolClients,
    });
    this.api = new HttpApi(this, 'HttpApi', {
      defaultAuthorizer: authorizer,
      defaultAuthorizationScopes: [AUTHORIZATION_SCOPE],
      createDefaultStage: false,
      corsPreflight: {
        allowOrigins: [props.corsAllowedOrigin],
        allowMethods: CORS_ALLOWED_METHODS,
        allowHeaders: CORS_ALLOWED_HEADERS,
      },
    });
    this.stage = this.api.addStage('DefaultStage', {
      stageName: '$default',
      autoDeploy: true,
      throttle: { burstLimit: THROTTLE_BURST_LIMIT, rateLimit: THROTTLE_RATE_LIMIT },
    });
  }
}
