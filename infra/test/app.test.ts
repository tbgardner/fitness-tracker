import { buildApp } from '../bin/fitness';

// Skeleton check for PLAN-001/TASK-1: the CDK app synthesises its dev and prod stacks in eu-central-1 (DES-001 D-9, §10).
describe('CDK app skeleton', () => {
  const assembly = buildApp().synth();

  test('has one stack per environment', () => {
    expect(assembly.stacks.map((s) => s.stackName).sort()).toEqual(['fitness-dev', 'fitness-prod']);
  });

  test('every stack targets eu-central-1', () => {
    for (const stack of assembly.stacks) {
      expect(stack.environment.region).toBe('eu-central-1');
    }
  });
});
