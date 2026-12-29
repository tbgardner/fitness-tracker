import * as fs from 'fs';
import * as path from 'path';
import * as vm from 'vm';
import { SIGN_IN_START_DIR } from '../../lib/web-hosting/fitness-web-hosting';

// PLAN-004/TASK-41, ARCH-004 D-11: the page's script runs against a faked browser. Not a case (TST-004 strategy, infra level).
const html = fs.readFileSync(path.join(SIGN_IN_START_DIR, 'sign-in-start.html'), 'utf8');
const script = /<script>([\s\S]*?)<\/script>/.exec(html)![1];

const KNOWN = ['response_type', 'client_id', 'redirect_uri', 'scope', 'identity_provider', 'state', 'code_challenge', 'code_challenge_method'];

interface Run {
  navigations: string[];
  storage: Map<string, string>;
  replaced: string[];
}

function run(host: string, hash: string, storage = new Map<string, string>()): Run {
  const navigations: string[] = [];
  const replaced: string[] = [];
  const sandbox = {
    location: { host, origin: `https://${host}`, pathname: '/sign-in-start.html', hash, replace: (u: string) => navigations.push(u) },
    history: { replaceState: (_s: unknown, _t: string, url: string) => replaced.push(url) },
    sessionStorage: {
      getItem: (k: string) => storage.get(k) ?? null,
      setItem: (k: string, v: string) => void storage.set(k, v),
      removeItem: (k: string) => void storage.delete(k),
    },
    URLSearchParams,
    encodeURIComponent,
    JSON,
    Array,
  };
  vm.runInNewContext(script, sandbox);
  return { navigations, storage, replaced };
}

const params = 'response_type=code&client_id=example-client&redirect_uri=https%3A%2F%2Fdev.example.com%2F&scope=openid%20email&identity_provider=Google&state=s1&code_challenge=c1&code_challenge_method=S256';

describe.each(['dev.example.com', 'example.com'])('the sign-in start page on %s', (host) => {
  test('step 1: keeps the parameters, clears its address and goes to /logout of its own sign-in host', () => {
    const r = run(host, `#${params}&evil=1&extra=2`);
    expect(r.replaced).toEqual(['/sign-in-start.html']);
    expect(r.navigations).toEqual([
      `https://auth.${host}/logout?client_id=example-client&logout_uri=${encodeURIComponent(`https://${host}/sign-in-start.html`)}`,
    ]);
    const kept = JSON.parse(r.storage.get('fiare.signInStart')!) as string[][];
    expect(kept.map(([n]) => n).sort()).toEqual([...KNOWN].sort());
  });

  test('step 2: goes to /oauth2/authorize with only the known parameters, encoded again, and empties the storage', () => {
    const first = run(host, `#${params}&evil=1`);
    const second = run(host, '', first.storage);
    expect(second.storage.size).toBe(0);
    expect(second.navigations).toHaveLength(1);
    const url = new URL(second.navigations[0]);
    expect(url.origin).toBe(`https://auth.${host}`);
    expect(url.pathname).toBe('/oauth2/authorize');
    expect([...url.searchParams.keys()].sort()).toEqual([...KNOWN].sort());
    expect(url.searchParams.get('scope')).toBe('openid email');
    expect(url.searchParams.get('redirect_uri')).toBe('https://dev.example.com/');
  });

  test('with nothing after # and nothing stored it goes to the web app at /app/', () => {
    expect(run(host, '').navigations).toEqual([`https://${host}/app/`]);
    expect(run(host, '#evil=1&other=2').navigations).toEqual([`https://${host}/app/`]);
  });

  test('stored values with unknown names or a broken text pass on nothing unknown', () => {
    const bad = new Map([['fiare.signInStart', '{not json']]);
    expect(run(host, '', bad).navigations).toEqual([`https://${host}/app/`]);
    const other = new Map([['fiare.signInStart', JSON.stringify([['evil', 'x'], ['state', 's']])]]);
    const url = new URL(run(host, '', other).navigations[0]);
    expect([...url.searchParams.keys()]).toEqual(['state']);
  });

  test('it goes only to /logout and /oauth2/authorize on auth. plus its own host, or to the web app', () => {
    const all = [run(host, `#${params}`).navigations[0], run(host, '', run(host, `#${params}`).storage).navigations[0], run(host, '').navigations[0]];
    for (const u of all.map((a) => new URL(a))) {
      const allowed = u.origin === `https://${host}` ? u.pathname === '/app/' : u.origin === `https://auth.${host}` && ['/logout', '/oauth2/authorize'].includes(u.pathname);
      expect(allowed).toBe(true);
    }
  });
});

test('the page shows only "Signing you in"', () => {
  expect(html).toContain('<h1>Signing you in</h1>');
  expect(html.replace(/<script>[\s\S]*?<\/script>|<style>[\s\S]*?<\/style>|<!--[\s\S]*?-->|<title>[\s\S]*?<\/title>/g, '')).not.toMatch(/<(a|button|input|form)\b/);
});
