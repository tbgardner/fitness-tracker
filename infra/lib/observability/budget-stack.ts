import { Stack, StackProps } from 'aws-cdk-lib';
import { CfnBudget } from 'aws-cdk-lib/aws-budgets';
import { CfnAnomalyMonitor, CfnAnomalySubscription } from 'aws-cdk-lib/aws-ce';
import { PolicyStatement, ServicePrincipal } from 'aws-cdk-lib/aws-iam';
import { Topic } from 'aws-cdk-lib/aws-sns';
import { Construct } from 'constructs';

/** Monthly cost limit of SPEC-001/NFR-4, in USD. */
export const MONTHLY_BUDGET_USD = 10;
/** The first monthly alert fires on ACTUAL cost at 80% of the limit, $8 (DES-001 §8). */
export const ALERT_THRESHOLD_PERCENT = 80;
/** FLC-048: daily cost limit before tax, in USD. A normal day costs about $0.12; the alert can fire again every day. */
export const DAILY_BUDGET_USD = 1;
/** FLC-048: an anomaly is reported once its total cost above the expected cost reaches this, in USD. */
export const ANOMALY_IMPACT_USD = 1;

/**
 * COMP-10: the account-level stack (DES-001 D-9, §8 NFR-4), for the cost of the whole AWS account. A monthly budget, a daily budget
 * and Cost Anomaly Detection per service all alert to one SNS topic. The topic has no subscription in code: the tech lead
 * subscribes their email by hand, so no email address is in the repository or the CI logs (DES-001 §9).
 */
export class BudgetStack extends Stack {
  readonly alertTopic: Topic;

  constructor(scope: Construct, id: string, props?: StackProps) {
    super(scope, id, props);

    this.alertTopic = new Topic(this, 'BudgetAlertTopic', { displayName: 'Fitness tracker budget alert' });
    for (const service of ['budgets.amazonaws.com', 'costalerts.amazonaws.com']) {
      this.alertTopic.addToResourcePolicy(
        new PolicyStatement({
          actions: ['sns:Publish'],
          principals: [new ServicePrincipal(service)],
          resources: [this.alertTopic.topicArn],
          conditions: { StringEquals: { 'aws:SourceAccount': this.account } },
        }),
      );
    }

    // CloudFormation replaces a budget when its notifications change, and creates the new one before it deletes the old one. The
    // names are unique in the account, so a change to a budget's alerts needs a new budget name too, or the deployment fails.
    const monthly = new CfnBudget(this, 'MonthlyCostBudget', {
      budget: {
        budgetName: 'fitness-account-monthly',
        budgetType: 'COST',
        timeUnit: 'MONTHLY',
        budgetLimit: { amount: MONTHLY_BUDGET_USD, unit: 'USD' },
      },
      notificationsWithSubscribers: [
        this.alert('ACTUAL', ALERT_THRESHOLD_PERCENT),
        this.alert('ACTUAL', 100),
        this.alert('FORECASTED', 100),
      ],
    });

    // Without tax, which AWS charges on the first of the month, and without credits or refunds, which would hide a day's cost.
    const daily = new CfnBudget(this, 'DailyCostBudget', {
      budget: {
        budgetName: 'fitness-account-daily',
        budgetType: 'COST',
        timeUnit: 'DAILY',
        budgetLimit: { amount: DAILY_BUDGET_USD, unit: 'USD' },
        costTypes: { includeTax: false, includeCredit: false, includeRefund: false },
      },
      notificationsWithSubscribers: [this.alert('ACTUAL', 100)],
    });

    const monitor = new CfnAnomalyMonitor(this, 'ServiceAnomalyMonitor', {
      monitorName: 'fitness-account-services',
      monitorType: 'DIMENSIONAL',
      monitorDimension: 'SERVICE',
    });
    const anomalies = new CfnAnomalySubscription(this, 'AnomalySubscription', {
      subscriptionName: 'fitness-account-anomalies',
      frequency: 'IMMEDIATE', // the only frequency that can alert to an SNS topic
      monitorArnList: [monitor.attrMonitorArn],
      subscribers: [{ type: 'SNS', address: this.alertTopic.topicArn }],
      thresholdExpression: JSON.stringify({
        Dimensions: {
          Key: 'ANOMALY_TOTAL_IMPACT_ABSOLUTE',
          MatchOptions: ['GREATER_THAN_OR_EQUAL'],
          Values: [String(ANOMALY_IMPACT_USD)],
        },
      }),
    });

    // AWS checks that it may publish to the topic when these are created, so the topic and its policy come first.
    for (const resource of [monthly, daily, anomalies]) resource.node.addDependency(this.alertTopic);
  }

  private alert(notificationType: 'ACTUAL' | 'FORECASTED', threshold: number): CfnBudget.NotificationWithSubscribersProperty {
    return {
      notification: { notificationType, comparisonOperator: 'GREATER_THAN', threshold, thresholdType: 'PERCENTAGE' },
      subscribers: [{ subscriptionType: 'SNS', address: this.alertTopic.topicArn }],
    };
  }
}
