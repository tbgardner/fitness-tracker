import { Stack } from 'aws-cdk-lib';
import { HttpApi, HttpMethod } from 'aws-cdk-lib/aws-apigatewayv2';
import { HttpLambdaIntegration } from 'aws-cdk-lib/aws-apigatewayv2-integrations';
import { IAlias } from 'aws-cdk-lib/aws-lambda';
import { FitnessTable } from '../database/fitness-table';

/**
 * The routes of DES-001.openapi.yaml that the API function serves; the task that implements an operation adds its route here.
 * Every route names its method: never ANY, OPTIONS or `$default`, so preflight requests stay out of the JWT authorizer
 * (DES-001 §9).
 */
export const API_ROUTES = [
  { path: '/profile', method: HttpMethod.GET },
  { path: '/exercises', method: HttpMethod.GET },
  { path: '/exercises', method: HttpMethod.POST },
  { path: '/profile/deletion', method: HttpMethod.POST },
  { path: '/profile/privacy-notice', method: HttpMethod.PUT },
  { path: '/workouts', method: HttpMethod.GET },
  { path: '/workouts', method: HttpMethod.POST },
  { path: '/workouts/{workoutId}', method: HttpMethod.GET },
  { path: '/workouts/{workoutId}', method: HttpMethod.PUT },
  { path: '/workouts/{workoutId}', method: HttpMethod.DELETE },
  { path: '/exercises/{exerciseId}/previous-performance', method: HttpMethod.GET },
  { path: '/personal-records', method: HttpMethod.GET },
  { path: '/rest-settings', method: HttpMethod.GET },
  { path: '/rest-settings/timer', method: HttpMethod.PUT },
  { path: '/rest-settings/exercises/{exerciseId}', method: HttpMethod.PUT },
];

/**
 * What the exercise operations need on the table besides the stack's grants (PLAN-001/TASK-31): the query of a user's custom
 * exercises (DES-001 AP-6) and the profile check in a write's transaction (§9 "Deleted accounts"). The transaction's puts are
 * covered by `dynamodb:PutItem`. The workout operations (PLAN-001/TASK-36) and the query of the performance
 * items (PLAN-001/TASK-40, AP-4) need no more. updateWorkout and deleteWorkout (PLAN-001/TASK-44) also delete the old performance
 * items and the workout item in their transaction.
 */
export const API_TABLE_ACTIONS = ['dynamodb:ConditionCheckItem', 'dynamodb:DeleteItem', 'dynamodb:Query'];

/**
 * Makes the API function's alias the integration behind every route (DES-001 D-4). The routes get the API's default
 * authorizer, the Cognito JWT authorizer (§8 NFR-2). Also grants the function [API_TABLE_ACTIONS] on the stack's table
 * (least privilege, §8 NFR-2). That grant belongs with the others in lib/fitness-stack.ts (COMP-11).
 */
export function addApiRoutes(api: HttpApi, handler: IAlias): void {
  const database = Stack.of(api).node.findChild('Database') as FitnessTable;
  database.table.grant(handler, ...API_TABLE_ACTIONS);
  const integration = new HttpLambdaIntegration('ApiFunctionIntegration', handler);
  for (const route of API_ROUTES) {
    api.addRoutes({ path: route.path, methods: [route.method], integration });
  }
}
