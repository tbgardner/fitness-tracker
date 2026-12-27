// ARCH-004 D-7, §3.1: prints the redirect addresses of one environment as JSON, for the deploy workflows to pass to the app
// builds. Usage: npx ts-node --prefer-ts-exts bin/app-redirects.ts <dev|prod>
import { ADDRESSES, EnvironmentName, MOBILE_REDIRECT_ADDRESS, webRedirectAddress } from '../lib/config';

const environment = process.argv[2] as EnvironmentName;
if (!Object.keys(ADDRESSES).includes(environment)) {
  console.error(`usage: app-redirects.ts <${Object.keys(ADDRESSES).join('|')}>`);
  process.exit(2);
}
console.log(JSON.stringify({ mobileRedirectUrl: MOBILE_REDIRECT_ADDRESS, webRedirectUrl: webRedirectAddress(environment) }));
