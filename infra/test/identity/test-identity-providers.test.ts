import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../bin/fitness';
import { ENVIRONMENTS } from '../../lib/config';
import { FitnessStack } from '../../lib/fitness-stack';

// PLAN-004/TASK-5, ARCH-004 D-8, §9: the OpenID Connect providers TestApple and TestGoogle exist in fitness-dev and in no other stack.
const app = buildApp(new App());
const stack = (env: string) => app.node.findChild(`fitness-${env}`) as FitnessStack;

type Resource = { Properties: Record<string, any> };
const providers = (t: Template) => Object.values(t.findResources('AWS::Cognito::UserPoolIdentityProvider')) as Resource[];

describe('fitness-dev', () => {
  const s = stack('dev');
  const template = Template.fromStack(s);
  const byName = (name: string) => providers(template).find((p) => p.Properties.ProviderName === name)!;
  const urlId = Object.keys(template.findResources('AWS::Lambda::Url'))[0];

  test('D-8: TestApple and TestGoogle are OpenID Connect providers; the real two stay', () => {
    expect(providers(template).map((p) => `${p.Properties.ProviderName}:${p.Properties.ProviderType}`).sort()).toEqual([
      'Google:Google',
      'SignInWithApple:SignInWithApple',
      'TestApple:OIDC',
      'TestGoogle:OIDC',
    ]);
  });

  test('D-8: each points at the stand-in, at its own path, and asks for openid and email only', () => {
    for (const [name, path] of [['TestApple', 'apple'], ['TestGoogle', 'google']]) {
      const d = byName(name).Properties.ProviderDetails;
      expect(d.oidc_issuer).toEqual({ 'Fn::Join': ['', [{ 'Fn::GetAtt': [urlId, 'FunctionUrl'] }, path]] });
      expect(d.client_id).toBe('fiare-test-provider');
      expect(d.authorize_scopes).toBe('openid email');
      expect(d.attributes_request_method).toBe('GET');
    }
  });

  test('D-2, D-8: attribute mapping of the real providers (email and its verified flag)', () => {
    expect(byName('TestGoogle').Properties.AttributeMapping).toEqual({ email: 'email', email_verified: 'email_verified' });
    expect(byName('TestApple').Properties.AttributeMapping).toEqual({ email: 'email', email_verified: 'email_verified' });
  });

  test('the access code never reaches Cognito: the client secret is a placeholder', () => {
    const text = JSON.stringify(template.findResources('AWS::Cognito::UserPoolIdentityProvider'));
    expect(text).not.toContain('fiare/dev/test-provider');
    expect(text).not.toContain('accessCode');
    for (const name of ['TestApple', 'TestGoogle']) {
      expect(byName(name).Properties.ProviderDetails.client_secret).toBe('not-used-by-the-test-provider');
    }
  });
});

describe('every stack but dev', () => {
  test('has no OpenID Connect provider', () => {
    for (const env of ENVIRONMENTS.filter((e) => e !== 'dev')) {
      const text = JSON.stringify(Template.fromStack(stack(env)).toJSON());
      expect(providers(Template.fromStack(stack(env))).filter((p) => p.Properties.ProviderType === 'OIDC')).toHaveLength(0);
      expect(text).not.toMatch(/TestApple|TestGoogle/);
    }
  });
});

describe('fitness-prod', () => {
  const s = stack('prod');
  const template = Template.fromStack(s);
  const text = JSON.stringify(template.toJSON());

  test('has no test provider, no stand-in function, no stand-in secret and no OpenID Connect provider', () => {
    expect(s.testProvider).toBeUndefined();
    expect(providers(template).map((p) => p.Properties.ProviderType).sort()).toEqual(['Google', 'SignInWithApple']);
    expect(text).not.toMatch(/TestApple|TestGoogle|TestApple_|TestGoogle_/);
    expect(text).not.toContain('fiare-test-provider');
    expect(text).not.toContain('fiare/dev/test-provider');
    expect(text).not.toContain('TESTPROVIDER#');
    template.resourceCountIs('AWS::Lambda::Url', 0);
    template.resourceCountIs('AWS::SecretsManager::Secret', 0);
    const handlers = Object.values(template.findResources('AWS::Lambda::Function')).map((f: any) => String(f.Properties.Handler));
    expect(handlers.filter((h) => h.includes('testprovider'))).toEqual([]);
  });

  test('its app clients list only the real providers', () => {
    for (const c of Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as Resource[]) {
      expect(c.Properties.SupportedIdentityProviders).toEqual(['Google', 'SignInWithApple']);
    }
  });
});
