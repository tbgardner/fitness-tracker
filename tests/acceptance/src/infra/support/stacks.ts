import { Template } from 'aws-cdk-lib/assertions';
import { buildAccountStacks, buildApp } from '../../../../../infra/bin/fitness';

// The synthesised CDK app, read stack by stack (TST-003 level infra, ARCH-003 §10). Includes every stack the app defines
// (today fitness-dev, fitness-prod and fitness-account; the edge stacks once the app adds them), so a test names the stack it
// reads and finds it, or fails with the list of stacks that exist.

export type Resource = { Type: string; Properties?: Record<string, any>; [key: string]: any };

export interface SynthesisedStack {
  name: string;
  /** The region the stack is deployed to (its `env.region`). */
  region: string | undefined;
  template: Template;
}

let cached: SynthesisedStack[] | undefined;

/** Every stack of the app, synthesised once per test file. Cross-region references need the stack's own region: that is why it is read here. */
export function synthesisedStacks(): SynthesisedStack[] {
  if (!cached) {
    const assembly = buildAccountStacks(buildApp()).synth();
    cached = assembly.stacks.map((s) => ({ name: s.stackName, region: s.environment.region, template: Template.fromJSON(s.template) }));
  }
  return cached;
}

export function stackNames(): string[] {
  return synthesisedStacks().map((s) => s.name).sort();
}

/** The stack with this name; throws, naming the stacks that exist, when there is none. */
export function stackNamed(name: string): SynthesisedStack {
  const found = synthesisedStacks().find((s) => s.name === name);
  if (!found) throw new Error(`No stack ${name}; the app has: ${stackNames().join(', ')}`);
  return found;
}

/** The region of the stack. */
export function stackRegion(name: string): string | undefined {
  return stackNamed(name).region;
}

/** The resources of the stack by logical id, optionally only of one type (`AWS::CloudFront::Distribution`). */
export function resourcesOf(name: string, type?: string): Record<string, Resource> {
  const all = stackNamed(name).template.toJSON().Resources as Record<string, Resource>;
  return Object.fromEntries(Object.entries(all ?? {}).filter(([, r]) => type === undefined || r.Type === type));
}

/** The resources of one type in every stack: `[stack name, region, logical id, resource]`, sorted by stack name. */
export function resourcesOfTypeInAllStacks(type: string): Array<[string, string | undefined, string, Resource]> {
  return synthesisedStacks()
    .slice()
    .sort((a, b) => a.name.localeCompare(b.name))
    .flatMap((s) =>
      Object.entries(resourcesOf(s.name, type)).map(([id, r]) => [s.name, s.region, id, r] as [string, string | undefined, string, Resource]),
    );
}
