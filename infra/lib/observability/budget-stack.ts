import { Stack, StackProps } from 'aws-cdk-lib';
import { CfnBudget } from 'aws-cdk-lib/aws-budgets';
import { PolicyStatement, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Topic } from 'aws-cdk-lib/aws-sns';
import { Construct } from 'constructs';

/** Monthly cost limit of SPEC-001/NFR-4, in USD. */
export const MONTHLY_BUDGET_USD = 10;
/** The alert fires on ACTUAL cost at 80% of the limit, $8 (DES-001 §8). */
export const ALERT_THRESHOLD_PERCENT = 80;

/**
 * COMP-10: the account-level stack (DES-001 D-9, §8 NFR-4). One AWS Budgets budget for the whole account that alerts on ACTUAL
 * cost at $8 (80% of $10) to an SNS topic. The topic has no subscription in code: the tech lead subscribes their email by hand,
 * so no email address is in the repository or the CI logs (DES-001 §9).
 */
export class BudgetStack extends Stack {
  readonly alertTopic: Topic;

  constructor(scope: Construct, id: string, props?: StackProps) {
    super(scope, id, props);

    this.alertTopic = new Topic(this, 'BudgetAlertTopic', { displayName: 'Fitness tracker budget alert' });
    this.alertTopic.addToResourcePolicy(
      new PolicyStatement({
        actions: ['sns:Publish'],
        principals: [new ServicePrincipal('budgets.amazonaws.com')],
        resources: [this.alertTopic.topicArn],
        conditions: { StringEquals: { 'aws:SourceAccount': this.account } },
      }),
    );

    const budget = new CfnBudget(this, 'MonthlyCostBudget', {
      budget: {
        budgetName: 'fitness-account-monthly-cost',
        budgetType: 'COST',
        timeUnit: 'MONTHLY',
        budgetLimit: { amount: MONTHLY_BUDGET_USD, unit: 'USD' },
      },
      notificationsWithSubscribers: [
        {
          notification: {
            notificationType: 'ACTUAL',
            comparisonOperator: 'GREATER_THAN',
            threshold: ALERT_THRESHOLD_PERCENT,
            thresholdType: 'PERCENTAGE',
          },
          subscribers: [{ subscriptionType: 'SNS', address: this.alertTopic.topicArn }],
        },
      ],
    });
    // Budgets checks that it may publish to the topic when the budget is created.
    budget.node.addDependency(this.alertTopic);
  }
}
