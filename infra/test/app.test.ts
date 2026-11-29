import { App } from 'aws-cdk-lib';
import { REGION, ENVIRONMENTS } from '../lib/config';

// Skeleton check for PLAN-001/TASK-1: the CDK toolchain compiles, runs and synthesises in the pipeline.
describe('CDK app skeleton', () => {
  test('an empty app synthesises', () => {
    const assembly = new App().synth();
    expect(assembly.stacks).toHaveLength(0);
  });

  test('targets eu-central-1 with dev and prod environments', () => {
    expect(REGION).toBe('eu-central-1');
    expect(ENVIRONMENTS).toEqual(['dev', 'prod']);
  });
});
