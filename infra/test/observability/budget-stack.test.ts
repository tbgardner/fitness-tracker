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

  test('has one budget for the account: monthly cost, $10', () => {
    template.resourceCountIs('AWS::Budgets::Budget', 1);
    template.hasResourceProperties('AWS::Budgets::Budget', {
      Budget: {
        BudgetType: 'COST',
        TimeUnit: 'MONTHLY',
        BudgetLimit: { Amount: 10, Unit: 'USD' },
        CostFilters: Match.absent(),
      },
    });
  });

  test('alerts on ACTUAL cost at $8 (80% of $10) to the SNS topic, and nowhere else', () => {
    const budgets = template.findResources('AWS::Budgets::Budget');
    const notifications = Object.values(budgets)[0].Properties.NotificationsWithSubscribers;
    expect(notifications).toHaveLength(1);
    expect(notifications[0].Notification).toEqual({
      NotificationType: 'ACTUAL',
      ComparisonOperator: 'GREATER_THAN',
      Threshold: 80,
      ThresholdType: 'PERCENTAGE',
    });
    expect(notifications[0].Subscribers).toEqual([
      { SubscriptionType: 'SNS', Address: { Ref: stack.getLogicalId(stack.alertTopic.node.defaultChild as never) } },
    ]);
  });

  test('the topic lets AWS Budgets of this account publish', () => {
    template.hasResourceProperties('AWS::SNS::TopicPolicy', {
      PolicyDocument: {
        Statement: Match.arrayWith([
          Match.objectLike({
            Action: 'sns:Publish',
            Effect: 'Allow',
            Principal: { Service: 'budgets.amazonaws.com' },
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
