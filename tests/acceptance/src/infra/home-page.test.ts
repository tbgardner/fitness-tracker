import { aboutPage, privacyPage } from './support/pages';
import { readRepoFile } from './support/repo';

// Infra level (TST-007 strategy: infra): the text, links and buttons of web/about/about.html and the text of
// web/privacy/privacy.html, read from the files, on every pull request (PLAN-007/TASK-14). Case IDs also exist in earlier Test
// designs, so every name starts with TST-007. The last describe is a check without a case id: the page's colours are the theme's.

const SITE = 'https://fiare.app';
/** The address in Google's branding settings (TST-007 strategy: infra). */
const GOOGLE_PRIVACY_ADDRESS = 'https://fiare.app/privacy';
/** The version date of the privacy notice before this change (CP-007/US-4.AC-7). */
const PREVIOUS_NOTICE_VERSION = '2026-12-26';

const resolved = (href: string): string => new URL(href, `${SITE}/about`).href;
const sentences = (text: string): string[] => text.split(/(?<=[.!?])\s+/);

describe('TST-007 the home page and the privacy notice', () => {
  test('TST-007 TC-1.2.1 the home page names Fiare, says what it is and what a user can do, and links the privacy notice and the contact address', () => {
    const page = aboutPage();
    const text = page.text;

    expect(text).toMatch(/\bFiare\b/);
    expect(text).toMatch(/workout log for people who lift weights/i);
    // A user can log workouts, compare with the last time, see their training days and follow their records.
    expect(text).toMatch(/log (your )?workouts/i);
    expect(text).toMatch(/compare with last time/i);
    expect(text).toMatch(/(see )?(your )?training days/i);
    expect(text).toMatch(/follow (your )?records/i);

    const hrefs = page.links.map((link) => link.href);
    expect(hrefs.some((href) => resolved(href) === GOOGLE_PRIVACY_ADDRESS)).toBe(true);
    expect(hrefs).toContain('mailto:contact@fiare.app');
  });

  test('TST-007 TC-1.5.1 nothing on the home page mentions or links the App Store, Google Play or an app to install', () => {
    const { html } = aboutPage();
    // Everything: text, text alternatives, link targets and attributes (comments are not part of the page).
    const everything = html.replace(/<!--[\s\S]*?-->/g, '');
    expect(everything).not.toMatch(/\bapp\s+store\b(?!s)/i);
    expect(everything).not.toMatch(/google\s*play/i);
    expect(everything).not.toMatch(/play\.google\.com|apps\.apple\.com|itunes\.apple\.com|market:\/\//i);
    expect(everything).not.toMatch(/\binstall/i);
    expect(everything).not.toMatch(/download (the|our|an?) app/i);
  });

  test('TST-007 TC-2.3.1 "Get started" is there once and is the only button, no other control leads to the app, and there is no "Sign up" or "Log in"', () => {
    const page = aboutPage();
    const html = page.html.replace(/<!--[\s\S]*?-->/g, '');

    // The buttons: <button> elements, inputs drawn as buttons and links drawn as buttons.
    const buttonLinks = page.links.filter((link) => link.button);
    const inputButtons = [...html.matchAll(/<input\b[^>]*\btype\s*=\s*"(button|submit|image|reset)"/gi)];
    expect(page.buttons.length).toBe(0);
    expect(inputButtons.length).toBe(0);
    expect(buttonLinks.map((link) => link.text)).toEqual(['Get started']);
    expect(page.links.filter((link) => link.text === 'Get started').length).toBe(1);
    expect(page.text.match(/Get started/g)?.length ?? 0).toBe(1);

    // Other controls: no form, field, select or summary that could lead into the app.
    expect(html).not.toMatch(/<(form|input|select|textarea|summary)\b/i);

    // No other control leads to the app: every other link goes to the privacy notice or the contact address.
    const others = page.links.filter((link) => !link.button);
    expect(others.length).toBeGreaterThan(0);
    for (const link of others) {
      const ok = link.href.startsWith('mailto:') || resolved(link.href) === GOOGLE_PRIVACY_ADDRESS;
      expect({ href: link.href, ok }).toEqual({ href: link.href, ok: true });
    }

    // No control is labelled "Sign up" or "Log in": the text of each link and button, and the label of each picture in a link.
    const linkedLabels = [...html.matchAll(/<a\b[^>]*>([\s\S]*?)<\/a>/gi)].flatMap((m) =>
      [...m[1].matchAll(/\b(?:aria-label|alt|title)\s*=\s*"([^"]*)"/gi)].map((l) => l[1]),
    );
    const controlLabels = [...page.links.map((link) => link.text), ...page.buttons, ...linkedLabels];
    for (const label of controlLabels) {
      expect(label).not.toMatch(/sign[ -]?up/i);
      expect(label).not.toMatch(/log[ -]?in\b/i);
    }
  });

  test('TST-007 TC-4.7.1 the privacy notice has a later version date, a 30-day browser login, and an account deletion confirmed by typing DELETE', () => {
    const page = privacyPage();

    expect(page.version).toMatch(/^\d{4}-\d{2}-\d{2}$/);
    expect(page.version! > PREVIOUS_NOTICE_VERSION).toBe(true);
    expect(page.versionLine).toBe(page.version);

    const onDevice = (page.sections['On your device'] ?? []).join(' ');
    expect(onDevice).toMatch(/web app keeps them in the browser until you log out, for at most 30 days/i);
    expect(onDevice).not.toMatch(/only for the current tab session/i);
    expect(page.text).not.toMatch(/only for the (current )?tab session/i);

    expect(page.text).toMatch(/confirm by typing DELETE/);
    expect(page.text).not.toMatch(/confirm with your email address/i);
  });

  test('TST-007 TC-6.2.1 the page says why Fiare asks for a Google account, what it takes, and links the notice of Google\'s branding settings', () => {
    const page = aboutPage();

    // Why Fiare asks for a Google account: to sign the user in.
    const why = sentences(page.text).filter((s) => /Google/.test(s) && /sign (you )?in/i.test(s));
    expect(why.length).toBeGreaterThan(0);
    expect(page.text).toMatch(/only your email address and your Google user id/i);
    expect(page.text).toMatch(/only to sign you in/i);

    const privacyLinks = page.links.filter((link) => /privacy/i.test(link.href));
    expect(privacyLinks.length).toBeGreaterThan(0);
    for (const link of privacyLinks) expect(resolved(link.href)).toBe(GOOGLE_PRIVACY_ADDRESS);
  });
});

describe('TST-007 the home page uses the theme colours (no case id)', () => {
  test('TST-007 every colour of web/about/about.html is a colour of contracts/theme.yaml', () => {
    const theme = readRepoFile('contracts', 'theme.yaml').split(/^typography:/m)[0];
    const allowed = new Set([...theme.matchAll(/:\s*"(#[0-9A-Fa-f]{6})"/g)].map((m) => m[1].toLowerCase()));
    expect(allowed.size).toBeGreaterThan(0);

    const html = aboutPage().html.replace(/<!--[\s\S]*?-->/g, '');
    const used = [...html.matchAll(/#[0-9A-Fa-f]{3,8}\b/g)].map((m) => m[0].toLowerCase());
    expect(used.length).toBeGreaterThan(0);
    const notInTheme = [...new Set(used.filter((colour) => !allowed.has(colour)))];
    expect(notInTheme).toEqual([]);
    // No colour written another way.
    expect(html).not.toMatch(/\b(rgba?|hsla?)\(/i);
  });
});
