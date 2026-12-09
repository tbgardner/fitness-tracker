import { IAspect, RemovalPolicy } from 'aws-cdk-lib';
import { CfnFunction } from 'aws-cdk-lib/aws-lambda';
import { CfnLogGroup, LogGroup } from 'aws-cdk-lib/aws-logs';
import { IConstruct } from 'constructs';
import { addObservability } from './fitness-observability';
import { LOG_RETENTION } from './retention-period';

export { LOG_RETENTION };

/**
 * COMP-10: sets the 14-day retention on every CloudWatch log group in the scope it is applied to, so log groups that later tasks
 * add to the stacks keep no log longer than 14 days.
 *
 * A Lambda function that names no log group writes to one that Lambda creates, which is not in the template and never expires.
 * The aspect gives such a function a log group of its own (PLAN-001/TASK-39). CDK adds one like this, the upload of the web app,
 * when a stack is built with its web app folder.
 *
 * It also adds [FitnessObservability] to an environment stack, because this aspect is the one thing of COMP-10 that those stacks
 * apply. Creating it (DES-001 §8 NFR-5) belongs in lib/fitness-stack.ts (COMP-11); move it there with a fast-lane change
 * (PLAN-001 Q-TASK-34-1).
 */
export class LogRetentionAspect implements IAspect {
  visit(node: IConstruct): void {
    addObservability(node);
    if (node instanceof CfnFunction && node.loggingConfig === undefined) {
      // A child of the function, so the aspect visits it too and sets its retention.
      const logGroup = new LogGroup(node, 'LogGroup', { retention: LOG_RETENTION, removalPolicy: RemovalPolicy.DESTROY });
      node.loggingConfig = { logGroup: logGroup.logGroupName };
    }
    if (node instanceof CfnLogGroup) {
      node.retentionInDays = LOG_RETENTION;
    }
  }
}
