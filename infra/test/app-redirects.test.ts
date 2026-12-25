import { MOBILE_REDIRECT_ADDRESS, webRedirectAddress } from '../lib/config';

// ARCH-004 D-7: the redirect addresses the app builds receive.
describe('redirect addresses', () => {
  test('mobile returns to fiare://auth/callback', () => {
    expect(MOBILE_REDIRECT_ADDRESS).toBe('fiare://auth/callback');
  });
  test('the web returns to its own root address, with no localhost', () => {
    expect(webRedirectAddress('dev')).toBe('https://dev.fiare.app/');
    expect(webRedirectAddress('prod')).toBe('https://fiare.app/');
  });
});

// F-5: the pool's mobile client registers the callback the app builds send (fitness-user-pool.ts is COMP-4's, so the
// two constants are kept equal by this test, not by one definition).
import { MOBILE_CALLBACK_URL } from '../lib/identity/fitness-user-pool';
test('the pool registers the callback the app builds send', () => {
  expect(MOBILE_CALLBACK_URL).toBe(MOBILE_REDIRECT_ADDRESS);
});
