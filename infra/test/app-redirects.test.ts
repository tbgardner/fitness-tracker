import { App } from 'aws-cdk-lib';
import { Template } from 'aws-cdk-lib/assertions';
import { buildApp } from '../bin/fitness';
import { FitnessStack } from '../lib/fitness-stack';
import { MOBILE_REDIRECT_ADDRESS, webAppAddress, webRedirectAddress } from '../lib/config';

// ARCH-004 D-7: the redirect addresses the app builds receive.
describe('redirect addresses', () => {
  test('mobile returns to fiare://auth/callback', () => {
    expect(MOBILE_REDIRECT_ADDRESS).toBe('fiare://auth/callback');
  });
  test('the web returns to its app address, with no localhost', () => {
    expect(webRedirectAddress('dev')).toBe('https://dev.fiare.app/app/');
    expect(webRedirectAddress('prod')).toBe('https://fiare.app/app/');
  });
});

// ARCH-007 D-7: the web app's own address, the folder app/ with a slash.
describe('web app address', () => {
  test('is the folder app/ of the web host, with a slash', () => {
    expect(webAppAddress('dev')).toBe('https://dev.fiare.app/app/');
    expect(webAppAddress('prod')).toBe('https://fiare.app/app/');
  });
  test('the stacks output it as AppUrl, and WebAppUrl stays without a path', () => {
    const built = buildApp(new App());
    for (const [name, host] of [['dev', 'dev.fiare.app'], ['prod', 'fiare.app']]) {
      const template = Template.fromStack(built.node.findChild(`fitness-${name}`) as FitnessStack);
      template.hasOutput('AppUrl', { Value: `https://${host}/app/` });
      template.hasOutput('WebAppUrl', { Value: `https://${host}` });
    }
  });
});

// F-5: the pool's mobile client registers the callback the app builds send (fitness-user-pool.ts is COMP-4's, so the
// two constants are kept equal by this test, not by one definition).
import { MOBILE_CALLBACK_URL } from '../lib/identity/fitness-user-pool';
test('the pool registers the callback the app builds send', () => {
  expect(MOBILE_CALLBACK_URL).toBe(MOBILE_REDIRECT_ADDRESS);
});
