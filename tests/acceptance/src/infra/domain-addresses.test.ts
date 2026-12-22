import { readRepoFile } from './support/repo';
import { searchRepository } from './support/search';
import { resourcesOf, stackNames, synthesisedStacks } from './support/stacks';
import { apiDomainNames, certificates, flatten, outputValue, workflowStepText } from './support/domain';

// Infra level of TST-003 (PLAN-003/TASK-7): the addresses, the budget and the search of the repository for generated addresses.
// The stacks are those the CDK app synthesises (ARCH-003 §3.1, D-2): fitness-dev and fitness-prod, their edge stacks, and
// fitness-account. Every test says which stack or file it read when it fails.

const stackIn = (environment: 'dev' | 'prod') => (name: string) => name === `fitness-${environment}` || name.startsWith(`fitness-${environment}-`);

describe('TST-003 TC-5.2.1 each address has a certificate that renews by itself', () => {
  // address, the environment that owns it, and whether it is an API address (certificate on the API's custom domain name)
  const examples: Array<[string, 'dev' | 'prod', boolean]> = [
    ['fiare.app', 'prod', false],
    ['www.fiare.app', 'prod', false],
    ['dev.fiare.app', 'dev', false],
    ['api.fiare.app', 'prod', true], // the prod API address
    ['api.dev.fiare.app', 'dev', true], // the dev API address
  ];

  test.each(examples)('TST-003 TC-5.2.1 the certificate of %s is issued for it and is eligible for automatic renewal', (address, environment, isApi) => {
    const own = certificates().filter((c) => stackIn(environment)(c.stack) && c.names.includes(address));
    // Issued for that address: an ACM-issued certificate (not imported) naming it.
    expect({ address, issuedCertificates: own.length > 0, stacks: stackNames() }).toEqual({ address, issuedCertificates: true, stacks: stackNames() });
    for (const c of own) {
      // Eligible for automatic renewal: issued by ACM and validated by DNS, with the record written in the hosted zone.
      expect([address, c.stack, c.validationMethod, c.validatedInZone]).toEqual([address, c.stack, 'DNS', true]);
    }
    if (isApi) {
      // In use: the API's custom domain name for the address points at one of these certificates.
      const domain = apiDomainNames().find(([stack, , r]) => stackIn(environment)(stack) && flatten(r.Properties?.DomainName) === address);
      expect({ address, apiDomainName: domain?.[1] }).not.toEqual({ address, apiDomainName: undefined });
      const arn = flatten(domain![2].Properties?.DomainNameConfigurations?.[0]?.CertificateArn);
      expect({ address, certificateOfTheDomainName: arn }).toEqual({
        address,
        certificateOfTheDomainName: expect.stringMatching(new RegExp(`^\\{Ref:(${own.map((c) => c.logicalId).join('|') || 'none'})\\}$`)),
      });
    } else {
      // In use: a web distribution of the environment has the address as an alternate domain name.
      const aliases = synthesisedStacks()
        .filter((s) => stackIn(environment)(s.name))
        .flatMap((s) => Object.values(resourcesOf(s.name, 'AWS::CloudFront::Distribution')))
        .flatMap((d) => (d.Properties?.DistributionConfig?.Aliases ?? []) as unknown[])
        .map(flatten);
      expect({ address, aliases }).toEqual({ address, aliases: expect.arrayContaining([address]) });
    }
  });
});

describe('TST-003 TC-5.3.1 the cost alert counts the domain, DNS and email charges', () => {
  test('TST-003 TC-5.3.1 no budget or anomaly monitor of the account filters out the registration, renewal, DNS or email charges', () => {
    const budgets = Object.entries(resourcesOf('fitness-account', 'AWS::Budgets::Budget'));
    expect(budgets.length).toBeGreaterThan(0);
    // The Cost Explorer charge types that a domain registration, a renewal, a DNS zone or email can be billed under.
    const chargeTypes = ['IncludeSubscription', 'IncludeSupport', 'IncludeOtherSubscription', 'IncludeRecurring', 'IncludeUpfront'];
    for (const [id, budget] of budgets) {
      const b = budget.Properties?.Budget ?? {};
      // No cost filter at all: not by service (Route 53 Domains, Route 53, SES), not by usage type, record type or tag.
      expect([id, 'CostFilters', b.CostFilters ?? {}]).toEqual([id, 'CostFilters', {}]);
      expect([id, 'FilterExpression', b.FilterExpression]).toEqual([id, 'FilterExpression', undefined]);
      for (const type of chargeTypes) expect([id, type, b.CostTypes?.[type] ?? true]).toEqual([id, type, true]);
      expect([id, 'BudgetType', b.BudgetType]).toEqual([id, 'BudgetType', 'COST']);
    }
    // The anomaly monitor looks at every service, so a new service (the registrar, Route 53, SES) is in it too.
    for (const [id, monitor] of Object.entries(resourcesOf('fitness-account', 'AWS::CE::AnomalyMonitor'))) {
      expect([id, monitor.Properties?.MonitorType, monitor.Properties?.MonitorDimension]).toEqual([id, 'DIMENSIONAL', 'SERVICE']);
      expect([id, monitor.Properties?.MonitorSpecification]).toEqual([id, undefined]);
    }
    // The domain, its DNS and the email identity are not given a budget of their own that would take their charges apart.
    const budgetNames = budgets.map(([, r]) => r.Properties?.Budget.BudgetName);
    expect(budgetNames.sort()).toEqual(['fitness-account-daily', 'fitness-account-monthly']);
  });
});

describe('TST-003 TC-6.2.2 a dev account is unknown to prod', () => {
  const own = (environment: 'dev' | 'prod') => {
    const stack = `fitness-${environment}`;
    const pools = Object.keys(resourcesOf(stack, 'AWS::Cognito::UserPool'));
    const clients = Object.entries(resourcesOf(stack, 'AWS::Cognito::UserPoolClient'));
    const authorizers = Object.values(resourcesOf(stack, 'AWS::ApiGatewayV2::Authorizer'));
    const api = Object.values(resourcesOf(stack, 'AWS::ApiGatewayV2::Api'))[0];
    return { stack, pools, clients, authorizers, api };
  };

  test('TST-003 TC-6.2.2 prod logs in and checks tokens against its own user pool, and the web address fiare.app is prod only', () => {
    const dev = own('dev');
    const prod = own('prod');
    for (const e of [dev, prod]) {
      // One pool per environment, in the environment's own stack; its clients and its API's authorizer use that pool.
      expect([e.stack, e.pools.length]).toEqual([e.stack, 1]);
      expect(e.clients.length).toBeGreaterThan(0);
      for (const [id, client] of e.clients) expect([e.stack, id, flatten(client.Properties?.UserPoolId)]).toEqual([e.stack, id, `{Ref:${e.pools[0]}}`]);
      expect(e.authorizers).toHaveLength(1);
      expect(flatten(e.authorizers[0].Properties?.JwtConfiguration?.Issuer)).toContain(`{Ref:${e.pools[0]}}`);
      expect((e.authorizers[0].Properties?.JwtConfiguration?.Audience ?? []).map(flatten).sort()).toEqual(
        e.clients.map(([id]) => `{Ref:${id}}`).sort(),
      );
      // Nothing is shared with the other environment's stacks.
      const text = JSON.stringify(synthesisedStacks().find((s) => s.name === e.stack)!.template.toJSON());
      expect([e.stack, text.includes('Fn::ImportValue')]).toEqual([e.stack, false]);
    }
    // The address of prod's web app and API are prod's, and the API allows the web address of its own environment only.
    expect(outputValue('fitness-prod', 'WebAppUrl')).toBe('https://fiare.app');
    expect(outputValue('fitness-dev', 'WebAppUrl')).toBe('https://dev.fiare.app');
    expect(prod.api.Properties?.CorsConfiguration?.AllowOrigins).toEqual(['https://fiare.app']);
    expect(dev.api.Properties?.CorsConfiguration?.AllowOrigins).toEqual(['https://dev.fiare.app']);
    // The web app built for fiare.app is built from prod's stack outputs only.
    const step = workflowStepText(readRepoFile('.github', 'workflows', 'deploy.yml'), 'Build the web app for prod');
    expect(step).toBeDefined();
    expect(step).toContain('"fitness-prod"');
    expect(step).not.toContain('fitness-dev');
    expect(step).toContain('output UserPoolId');
    expect(step).toContain('output WebAppClientId');
  });
});

describe('TST-003 TC-7.1.1 the prod builds use the prod API address', () => {
  const apps: Array<[string, () => void]> = [
    [
      'Android',
      () => {
        // The store builds take apiUrl from prod-stack.json, which the prod deployment writes from the prod stack's ApiUrl.
        expect(readRepoFile('.github', 'workflows', 'deploy.yml')).toContain('apiUrl: .ApiUrl');
        expect(readRepoFile('.github', 'scripts', 'release-prepare.sh')).toContain('fitness.apiUrl=');
      },
    ],
    [
      'iOS',
      () => {
        expect(readRepoFile('.github', 'workflows', 'deploy.yml')).toContain('apiUrl: .ApiUrl');
        expect(readRepoFile('.github', 'scripts', 'release-prepare.sh')).toContain('fitness.apiUrl=');
      },
    ],
    [
      'web',
      () => {
        const step = workflowStepText(readRepoFile('.github', 'workflows', 'deploy.yml'), 'Build the web app for prod');
        expect(step).toContain('api_url=$(output ApiUrl)');
        expect(step).toContain('-Pfitness.apiUrl="$api_url"');
      },
    ],
  ];

  test.each(apps)('TST-003 TC-7.1.1 the prod build of the %s app reads the prod API address, on the domain, over HTTPS', (_app, buildReadsApiUrl) => {
    // Every API request of a prod build goes to the stack output ApiUrl of fitness-prod: https://api.fiare.app.
    buildReadsApiUrl();
    const apiUrl = outputValue('fitness-prod', 'ApiUrl');
    expect(apiUrl).toBe('https://api.fiare.app');
    expect(apiUrl).toMatch(/^https:\/\/[a-z.]+\.fiare\.app$/); // HTTPS, on the domain
    expect(apiUrl).not.toContain('execute-api');
    // None goes to an execute-api address: the endpoint is off, so no request can reach it either.
    const apis = Object.entries(resourcesOf('fitness-prod', 'AWS::ApiGatewayV2::Api'));
    expect(apis).toHaveLength(1);
    expect(apis[0][1].Properties?.DisableExecuteApiEndpoint).toBe(true);
    // The prod API is served on the domain name api.fiare.app only.
    expect(apiDomainNames().filter(([s]) => s === 'fitness-prod').map(([, , r]) => flatten(r.Properties?.DomainName))).toEqual(['api.fiare.app']);
  });
});

describe('TST-003 TC-7.3.1 no generated address is left in the repository', () => {
  test('TST-003 TC-7.3.1 the files that configure, build, publish or document the product hold no generated address, and the README names https://fiare.app', () => {
    // The search skips tests and sdlc/ records (support/search.ts) and reads the tracked files only.
    const hits = searchRepository(/cloudfront\.net|execute-api/i).map((h) => `${h.file}:${h.line}: ${h.text}`);
    expect(hits).toEqual([]);
    expect(readRepoFile('README.md')).toContain('https://fiare.app');
  });
});
