import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { buildAccountStacks } from '../../bin/fitness';
import { BudgetStack } from '../../lib/observability/budget-stack';

// PLAN-001/TASK-3: the account-level budget stack (DES-001 D-9, §8 SPEC-001/NFR-4, Q-TASK-3-4).
describe('account-level budget stack', () => {
  const app = buildAccountStacks(new App());
  const stack = app.node.findChild('fitness-account') as BudgetStack;
  const template = Template.fromStack(stack);

  test('is in eu-central-1 (SPEC-001/NFR-3)', () => {
    expect(stack.region).toBe('eu-central-1');
  });

  const topicRef = { Ref: stack.getLogicalId(stack.alertTopic.node.defaultChild as never) };
  const budget = (timeUnit: string) => {
    const found = Object.values(template.findResources('AWS::Budgets::Budget')).filter(
      (resource) => resource.Properties.Budget.TimeUnit === timeUnit,
    );
    expect(found).toHaveLength(1);
    return found[0].Properties;
  };
  const alert = (type: string, threshold: number) => ({
    Notification: {
      NotificationType: type,
      ComparisonOperator: 'GREATER_THAN',
      Threshold: threshold,
      ThresholdType: 'PERCENTAGE',
    },
    Subscribers: [{ SubscriptionType: 'SNS', Address: topicRef }],
  });

  test('has a monthly and a daily budget, both for the cost of the whole account', () => {
    template.resourceCountIs('AWS::Budgets::Budget', 2);
    for (const timeUnit of ['MONTHLY', 'DAILY']) {
      expect(budget(timeUnit).Budget.BudgetType).toBe('COST');
      expect(budget(timeUnit).Budget.CostFilters).toBeUndefined();
    }
  });

  // TC-5.3.1 (CP-003/US-5.AC-3): registrar, Route 53 and SES charges count, so no budget filters by service, usage or tag.
  test('TC-5.3.1: no budget filters out a charge, so the domain, DNS and email charges count', () => {
    for (const resource of Object.values(template.findResources('AWS::Budgets::Budget'))) {
      expect(resource.Properties.Budget.CostFilters).toBeUndefined();
      expect(resource.Properties.Budget.PlannedBudgetLimits).toBeUndefined();
      expect(resource.Properties.Budget.CostTypes?.IncludeSupport).toBeUndefined();
    }
    expect(JSON.stringify(template.toJSON())).not.toMatch(/CostFilters|Route 53|Amazon Route 53|Simple Email/);
    expect(budget('MONTHLY').Budget.CostTypes).toBeUndefined();
  });

  test('the monthly budget is $10 and alerts the topic at 80% and 100% of actual and 100% of forecast cost', () => {
    expect(budget('MONTHLY').Budget.BudgetLimit).toEqual({ Amount: 10, Unit: 'USD' });
    expect(budget('MONTHLY').NotificationsWithSubscribers).toEqual([
      alert('ACTUAL', 80),
      alert('ACTUAL', 100),
      alert('FORECASTED', 100),
    ]);
  });

  // FLC-048: the monthly alerts fire once a month; this one can fire every day the cost stays high.
  test('the daily budget is $1 without tax, credits or refunds, and alerts the topic on actual cost', () => {
    expect(budget('DAILY').Budget.BudgetLimit).toEqual({ Amount: 1, Unit: 'USD' });
    expect(budget('DAILY').Budget.CostTypes).toEqual({ IncludeTax: false, IncludeCredit: false, IncludeRefund: false });
    expect(budget('DAILY').NotificationsWithSubscribers).toEqual([alert('ACTUAL', 100)]);
  });

  // FLC-048: notifications can't be changed in place, and a replacement with the same name fails to deploy.
  test('the monthly budget does not reuse the name it had with one alert', () => {
    expect(budget('MONTHLY').Budget.BudgetName).not.toBe('fitness-account-monthly-cost');
  });

  test('anomaly detection watches each service and alerts the topic at once, from $1 (FLC-048)', () => {
    template.hasResourceProperties('AWS::CE::AnomalyMonitor', { MonitorType: 'DIMENSIONAL', MonitorDimension: 'SERVICE' });
    const subscription = Object.values(template.findResources('AWS::CE::AnomalySubscription'))[0].Properties;
    expect(subscription.Frequency).toBe('IMMEDIATE');
    expect(subscription.Subscribers).toEqual([{ Type: 'SNS', Address: topicRef }]);
    expect(JSON.parse(subscription.ThresholdExpression)).toEqual({
      Dimensions: { Key: 'ANOMALY_TOTAL_IMPACT_ABSOLUTE', MatchOptions: ['GREATER_THAN_OR_EQUAL'], Values: ['1'] },
    });
  });

  test.each(['budgets.amazonaws.com', 'costalerts.amazonaws.com'])('the topic lets %s of this account publish', (service) => {
    template.hasResourceProperties('AWS::SNS::TopicPolicy', {
      PolicyDocument: {
        Statement: Match.arrayWith([
          Match.objectLike({
            Action: 'sns:Publish',
            Effect: 'Allow',
            Principal: { Service: service },
            Condition: { StringEquals: { 'aws:SourceAccount': { Ref: 'AWS::AccountId' } } },
          }),
        ]),
      },
    });
  });

  test('has no email subscription and no email address in the template (DES-001 §9)', () => {
    template.resourceCountIs('AWS::SNS::Subscription', 0);
    expect(JSON.stringify(template.toJSON())).not.toMatch(/[^\s"@]+@[^\s"@]+\.[^\s"@]+/);
  });
});
