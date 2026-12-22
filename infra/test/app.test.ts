import { buildApp } from '../bin/fitness';

// PLAN-001/TASK-1 skeleton, changed by PLAN-003/TASK-12: four stacks; only the edge stacks are outside eu-central-1 (ARCH-003 D-2).
describe('CDK app skeleton', () => {
  const assembly = buildApp().synth();

  test('has one stack per environment and one edge stack per environment', () => {
    expect(assembly.stacks.map((s) => s.stackName).sort()).toEqual([
      'fitness-dev',
      'fitness-dev-edge',
      'fitness-prod',
      'fitness-prod-edge',
    ]);
  });

  test('every stack targets eu-central-1, except the edge stacks in us-east-1', () => {
    for (const stack of assembly.stacks) {
      expect(stack.environment.region).toBe(stack.stackName.endsWith('-edge') ? 'us-east-1' : 'eu-central-1');
    }
  });

  test('the only resources outside eu-central-1 are the edge stacks', () => {
    const outside = assembly.stacks.filter((s) => s.environment.region !== 'eu-central-1').map((s) => s.stackName).sort();
    expect(outside).toEqual(['fitness-dev-edge', 'fitness-prod-edge']);
  });
});
