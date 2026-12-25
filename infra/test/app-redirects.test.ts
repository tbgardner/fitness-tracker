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
