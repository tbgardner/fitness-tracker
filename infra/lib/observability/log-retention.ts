import { IAspect } from 'aws-cdk-lib';
import { CfnLogGroup, RetentionDays } from 'aws-cdk-lib/aws-logs';
import { IConstruct } from 'constructs';

/** CloudWatch Logs retention: 14 days (DES-001 §8, SPEC-001/NFR-8, SPEC-001/US-3.AC-3). */
export const LOG_RETENTION = RetentionDays.TWO_WEEKS;

/**
 * COMP-10: sets the 14-day retention on every CloudWatch log group in the scope it is applied to, so log groups that later tasks
 * add to the stacks keep no log longer than 14 days.
 */
export class LogRetentionAspect implements IAspect {
  visit(node: IConstruct): void {
    if (node instanceof CfnLogGroup) {
      node.retentionInDays = LOG_RETENTION;
    }
  }
}
