import { Resource, resourcesOf, synthesisedStacks } from './stacks';

// Readers for the address cases of PLAN-003 (TC-5.2.1, TC-5.3.1, TC-6.2.2, TC-7.1.1): a template value as text, the
// certificates, budgets, user pools and APIs of the synthesised stacks, and the text of a workflow step.

/**
 * A template value as text. A literal is itself; a reference is written `{Ref:Id}` or `{GetAtt:Id.Attribute}`, so a test
 * can tell an address that is written down (`https://api.fiare.app`) from one that CloudFormation makes up.
 */
export function flatten(value: unknown): string {
  if (typeof value === 'string') return value;
  if (value === null || typeof value !== 'object') return String(value);
  const v = value as Record<string, any>;
  if ('Ref' in v) return `{Ref:${v.Ref}}`;
  if ('Fn::GetAtt' in v) return `{GetAtt:${[].concat(v['Fn::GetAtt']).join('.')}}`;
  if ('Fn::Join' in v) return (v['Fn::Join'][1] as unknown[]).map(flatten).join(v['Fn::Join'][0]);
  if ('Fn::Sub' in v) return `{Sub:${flatten([].concat(v['Fn::Sub'])[0])}}`;
  if ('Fn::ImportValue' in v) return `{Import:${flatten(v['Fn::ImportValue'])}}`;
  return JSON.stringify(value);
}

/** The value of a stack output as text (see `flatten`); undefined when the stack has no such output. */
export function outputValue(stack: string, output: string): string | undefined {
  const outputs = synthesisedStacks().find((s) => s.name === stack)?.template.toJSON().Outputs ?? {};
  return output in outputs ? flatten(outputs[output].Value) : undefined;
}

export interface CertificateInfo {
  stack: string;
  region: string | undefined;
  logicalId: string;
  /** The domain name and the alternative names, as text. */
  names: string[];
  validationMethod: string | undefined;
  /** The `DomainValidationOptions` have a hosted zone for each name (DNS validation that CDK writes itself). */
  validatedInZone: boolean;
  resource: Resource;
}

/** Every ACM certificate of the app. */
export function certificates(): CertificateInfo[] {
  return synthesisedStacks().flatMap((s) =>
    Object.entries(resourcesOf(s.name, 'AWS::CertificateManager::Certificate')).map(([logicalId, resource]) => {
      const p = resource.Properties ?? {};
      const options: any[] = p.DomainValidationOptions ?? [];
      return {
        stack: s.name,
        region: s.region,
        logicalId,
        names: [p.DomainName, ...(p.SubjectAlternativeNames ?? [])].filter((n) => n !== undefined).map(flatten),
        validationMethod: p.ValidationMethod,
        validatedInZone: options.length > 0 && options.every((o) => o.HostedZoneId !== undefined),
        resource,
      };
    }),
  );
}

/** The API Gateway custom domain names of the app: `[stack, logical id, resource]`. */
export function apiDomainNames(): Array<[string, string, Resource]> {
  return synthesisedStacks().flatMap((s) =>
    Object.entries(resourcesOf(s.name, 'AWS::ApiGatewayV2::DomainName')).map(([id, r]) => [s.name, id, r] as [string, string, Resource]),
  );
}

/** The text of the workflow step with this name: from its `- name:` line to the next step. Undefined when there is none. */
export function workflowStepText(workflow: string, stepName: string): string | undefined {
  const lines = workflow.split('\n');
  const start = lines.findIndex((l) => /^\s*- name:/.test(l) && l.includes(stepName));
  if (start < 0) return undefined;
  const indent = /^(\s*)/.exec(lines[start])![1].length;
  let end = lines.length;
  for (let i = start + 1; i < lines.length; i++) {
    const m = /^(\s*)- /.exec(lines[i]);
    if (m && m[1].length <= indent) {
      end = i;
      break;
    }
  }
  return lines.slice(start, end).join('\n');
}
