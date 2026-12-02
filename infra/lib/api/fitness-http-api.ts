import { HttpApi, HttpStage } from 'aws-cdk-lib/aws-apigatewayv2';
import { HttpUserPoolAuthorizer } from 'aws-cdk-lib/aws-apigatewayv2-authorizers';
import { IUserPool, IUserPoolClient } from 'aws-cdk-lib/aws-cognito';
import { Construct } from 'constructs';

/** Throttling per stage (DES-001 §9): 50 requests/second burst, 20 requests/second steady rate. */
export const THROTTLE_BURST_LIMIT = 50;
export const THROTTLE_RATE_LIMIT = 20;

export interface FitnessHttpApiProps {
  /** The Cognito user pool whose tokens the JWT authorizer accepts (COMP-4). */
  readonly userPool: IUserPool;
  /** The app clients whose tokens the JWT authorizer accepts (the token audience). */
  readonly userPoolClients: IUserPoolClient[];
}

/**
 * COMP-5: the HTTP API (API Gateway HTTP API) with a Cognito JWT authorizer as the default authorizer of every route
 * (DES-001 §3, §8 NFR-2) and throttling on its `$default` stage (DES-001 §9). Routes and CORS are added by later tasks.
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
      createDefaultStage: false,
    });
    this.stage = this.api.addStage('DefaultStage', {
      stageName: '$default',
      autoDeploy: true,
      throttle: { burstLimit: THROTTLE_BURST_LIMIT, rateLimit: THROTTLE_RATE_LIMIT },
    });
  }
}
