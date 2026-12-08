import { IAspect } from 'aws-cdk-lib';
import { CfnLogGroup } from 'aws-cdk-lib/aws-logs';
import { IConstruct } from 'constructs';
import { addObservability } from './fitness-observability';
import { LOG_RETENTION } from './retention-period';

export { LOG_RETENTION };

/**
 * COMP-10: sets the 14-day retention on every CloudWatch log group in the scope it is applied to, so log groups that later tasks
 * add to the stacks keep no log longer than 14 days.
 *
 * It also adds [FitnessObservability] to an environment stack, because this aspect is the one thing of COMP-10 that those stacks
 * apply. Creating it (DES-001 §8 NFR-5) belongs in lib/fitness-stack.ts (COMP-11); move it there with a fast-lane change
 * (PLAN-001 Q-TASK-34-1).
 */
export class LogRetentionAspect implements IAspect {
  visit(node: IConstruct): void {
    addObservability(node);
    if (node instanceof CfnLogGroup) {
      node.retentionInDays = LOG_RETENTION;
    }
  }
}
