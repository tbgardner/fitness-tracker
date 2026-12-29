import { App } from 'aws-cdk-lib';
import { Match, Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../../bin/fitness';
import { ADDRESSES, ENVIRONMENTS, REGION } from '../../lib/config';
import { FitnessStack } from '../../lib/fitness-stack';

// PLAN-004/TASK-3, ARCH-004 D-1, D-2, D-9: the Apple and Google providers, the sign-in address and OAuth on the app clients.
const app = buildApp(new App());

describe.each(ENVIRONMENTS)('%s sign-in with Apple and Google', (env) => {
  const stack = app.node.findChild(`fitness-${env}`) as FitnessStack;
  const template = Template.fromStack(stack);
  const authHost = ADDRESSES[env].authHost;

  test('D-2: the Google provider reads its keys from the secret and asks for openid and email only', () => {
    template.hasResourceProperties('AWS::Cognito::UserPoolIdentityProvider', {
      ProviderName: 'Google',
      ProviderType: 'Google',
      AttributeMapping: { email: 'email', email_verified: 'email_verified' },
      ProviderDetails: {
        client_id: '{{resolve:secretsmanager:fiare/identity/google:SecretString:clientId::}}',
        client_secret: '{{resolve:secretsmanager:fiare/identity/google:SecretString:clientSecret::}}',
        authorize_scopes: 'openid email',
      },
    });
  });

  test('D-2: the Apple provider reads its keys from the secret, asks for email only and maps email and its verified flag', () => {
    template.hasResourceProperties('AWS::Cognito::UserPoolIdentityProvider', {
      ProviderName: 'SignInWithApple',
      ProviderType: 'SignInWithApple',
      AttributeMapping: { email: 'email', email_verified: 'email_verified' },
      ProviderDetails: {
        client_id: '{{resolve:secretsmanager:fiare/identity/apple:SecretString:servicesId::}}',
        team_id: '{{resolve:secretsmanager:fiare/identity/apple:SecretString:teamId::}}',
        key_id: '{{resolve:secretsmanager:fiare/identity/apple:SecretString:keyId::}}',
        private_key: '{{resolve:secretsmanager:fiare/identity/apple:SecretString:privateKey::}}',
        authorize_scopes: 'email',
      },
    });
    // Dev has the two stand-in providers too (PLAN-004/TASK-5, test/identity/test-identity-providers.test.ts).
    template.resourceCountIs('AWS::Cognito::UserPoolIdentityProvider', env === 'dev' ? 4 : 2);
  });

  test('D-2: the custom domain is the sign-in address, classic hosted pages, with the edge certificate; no prefix domain', () => {
    template.resourceCountIs('AWS::Cognito::UserPoolDomain', 1);
    template.hasResourceProperties('AWS::Cognito::UserPoolDomain', {
      Domain: authHost,
      ManagedLoginVersion: 1,
      CustomDomainConfig: { CertificateArn: Match.anyValue() },
    });
    expect(JSON.stringify(template.findResources('AWS::Cognito::UserPoolDomain'))).not.toContain('amazoncognito');
  });

  test('D-2: the alias A record of the sign-in address points to the domain attribute CloudFrontDistribution', () => {
    const [domainId] = Object.keys(template.findResources('AWS::Cognito::UserPoolDomain'));
    template.hasResourceProperties('AWS::Route53::RecordSet', {
      Name: `${authHost}.`,
      Type: 'A',
      AliasTarget: { DNSName: { 'Fn::GetAtt': [domainId, 'CloudFrontDistribution'] } },
    });
  });

  test('D-2: the domain waits for the web address A record', () => {
    const records = Object.keys(template.findResources('AWS::Route53::RecordSet', { Properties: { Name: `${ADDRESSES[env].webHost}.`, Type: 'A' } }));
    expect(records).toHaveLength(1);
    const [domain] = Object.values(template.findResources('AWS::Cognito::UserPoolDomain')) as { DependsOn?: string[] }[];
    expect(domain.DependsOn).toContain(records[0]);
  });

  test('D-1: both app clients have the code grant, the three scopes and only the providers', () => {
    const clients = Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as { Properties: Record<string, any> }[];
    expect(clients).toHaveLength(2);
    for (const client of clients) {
      expect(client.Properties.AllowedOAuthFlows).toEqual(['code']);
      expect(client.Properties.AllowedOAuthFlowsUserPoolClient).toBe(true);
      expect([...client.Properties.AllowedOAuthScopes].sort()).toEqual(['aws.cognito.signin.user.admin', 'email', 'openid']);
      expect(client.Properties.SupportedIdentityProviders).toEqual(
        env === 'dev' ? ['Google', 'SignInWithApple', 'TestApple', 'TestGoogle'] : ['Google', 'SignInWithApple'],
      );
      expect(client.Properties.GenerateSecret).toBe(false);
      expect(client.Properties.ExplicitAuthFlows).toContain('ALLOW_USER_SRP_AUTH');
    }
    const callbacks = Object.fromEntries(clients.map((c) => [c.Properties.ClientName, c.Properties.CallbackURLs]));
    expect(callbacks[`fitness-${env}-mobile`]).toEqual(['fiare://auth/callback']);
    expect(callbacks[`fitness-${env}-web`]).toEqual([`https://${ADDRESSES[env].webHost}/app/`]); // ARCH-007 D-6: only the new one
  });

  test('D-11: the start page is the only sign-out address of both clients', () => {
    const clients = Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as { Properties: Record<string, any> }[];
    expect(clients).toHaveLength(2);
    for (const client of clients) {
      expect(client.Properties.LogoutURLs).toEqual([`https://${ADDRESSES[env].webHost}/sign-in-start.html`]);
    }
  });

  test('D-11: the clients are updated in place, not replaced', () => {
    const clients = Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as { Properties: Record<string, any> }[];
    for (const client of clients) {
      expect(client.Properties.ClientName).toMatch(new RegExp(`^fitness-${env}-(mobile|web)$`));
    }
  });

  test('D-1: both app clients wait for both providers', () => {
    const providers = Object.keys(template.findResources('AWS::Cognito::UserPoolIdentityProvider'));
    expect(providers).toHaveLength(env === 'dev' ? 4 : 2);
    const clients = Object.values(template.findResources('AWS::Cognito::UserPoolClient')) as { DependsOn?: string[] }[];
    expect(clients).toHaveLength(2);
    for (const client of clients) expect(client.DependsOn).toEqual(expect.arrayContaining(providers));
  });

  test('the AuthDomain output is the host of the sign-in address', () => {
    expect(template.toJSON().Outputs.AuthDomain).toEqual({ Value: authHost });
  });

  test('NFR-4: the environment stack, with the new domain and providers, is in eu-central-1', () => {
    expect(stack.region).toBe(REGION);
    expect(Object.keys(template.findResources('AWS::Cognito::UserPoolDomain'))).toHaveLength(1);
  });

  test('NFR-4: the pool is updated in place: its name, sign-in alias, Schema and plan are unchanged', () => {
    template.resourceCountIs('AWS::Cognito::UserPool', 1);
    template.hasResourceProperties('AWS::Cognito::UserPool', {
      UserPoolName: `fitness-${env}`,
      UsernameAttributes: ['email'],
      AliasAttributes: Match.absent(),
      UsernameConfiguration: { CaseSensitive: false },
      UserPoolTier: 'LITE',
      Schema: [
        { Mutable: true, Name: 'email', Required: true },
        { AttributeDataType: 'String', Mutable: true, Name: 'privacy_version' },
      ],
    });
  });

  test('D-9: no key or secret value is in the template', () => {
    const text = JSON.stringify(template.toJSON());
    expect(text).not.toMatch(/BEGIN [A-Z ]*PRIVATE KEY|GOCSPX-|eyJ[A-Za-z0-9_-]{10,}\.eyJ/);
    expect(text.match(/\{\{resolve:secretsmanager:[^}]+\}\}/g)).toHaveLength(6);
  });
});
