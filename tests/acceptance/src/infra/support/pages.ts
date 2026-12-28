import { filesUnder, readRepoFile } from './repo';

// The privacy page and the infra README, read as text for the page and runbook cases (TST-003 level infra).

const PRIVACY_PAGE = ['web', 'privacy', 'privacy.html'];
const INFRA_README = ['infra', 'README.md'];

export interface PrivacyPage {
  html: string;
  /** The `privacy-notice-version` meta tag. */
  version: string | undefined;
  /** The date in the "Version" line of the page (`Version 2026-12-25`). */
  versionLine: string | undefined;
  /** Each `<h2>` heading to the text of the `<p>` paragraphs under it, up to the next `<h2>`. A heading repeated keeps the last. */
  sections: Record<string, string[]>;
  /** The text shown on the page: comments, scripts, styles and tags removed, white space collapsed. */
  text: string;
  /** Every email address in the text of the page and in its links, lower case, without duplicates, sorted. */
  emailAddresses: string[];
}

const EMAIL = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;

/** The privacy page of this checkout, read from `web/privacy/privacy.html`: its text and its version (TST-006 infra). */
export function privacyPage(): PrivacyPage {
  return parsePrivacyPage(readRepoFile(...PRIVACY_PAGE));
}

/** The text and the version of a privacy page given as HTML: the file's, or any other copy of it. */
export function parsePrivacyPage(html: string): PrivacyPage {
  const withoutComments = html.replace(/<!--[\s\S]*?-->/g, '');
  const version = /<meta\s+name\s*=\s*"privacy-notice-version"\s+content\s*=\s*"([^"]*)"/.exec(withoutComments)?.[1];
  const text = withoutComments
    .replace(/<(script|style)\b[\s\S]*?<\/\1>/gi, ' ')
    .replace(/<[^>]*>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  const hrefs = [...withoutComments.matchAll(/href\s*=\s*"mailto:([^"?]*)/gi)].map((m) => m[1]).join(' ');
  const addresses = new Set([...(text + ' ' + hrefs).matchAll(EMAIL)].map((m) => m[0].toLowerCase()));
  const versionLine = /<p>\s*Version\s+([^<\s]+)\s*<\/p>/.exec(withoutComments)?.[1];
  return { html, version, versionLine, sections: pageSections(withoutComments), text, emailAddresses: [...addresses].sort() };
}

const plain = (fragment: string): string =>
  fragment
    .replace(/<[^>]*>/g, ' ')
    .replace(/&nbsp;/g, ' ')
    .replace(/&amp;/g, '&')
    .replace(/\s+/g, ' ')
    .trim();

function pageSections(html: string): Record<string, string[]> {
  const sections: Record<string, string[]> = {};
  const parts = html.split(/<h2\b[^>]*>/i).slice(1);
  for (const part of parts) {
    const end = part.search(/<\/h2>/i);
    if (end < 0) continue;
    const heading = plain(part.slice(0, end));
    const body = part.slice(end).replace(/<\/main>[\s\S]*$/i, '');
    sections[heading] = [...body.matchAll(/<p\b[^>]*>([\s\S]*?)<\/p>/gi)].map((m) => plain(m[1]));
  }
  return sections;
}

/** The value of `PRIVACY_NOTICE_VERSION` in the app's sources (ARCH-004 D-10), undefined when it is not declared. */
export function appPrivacyNoticeVersion(): string | undefined {
  const [file] = filesUnder('app/src/commonMain', /^SignUpScreen\.kt$/);
  if (!file) return undefined;
  return /\bconst\s+val\s+PRIVACY_NOTICE_VERSION\s*=\s*"([^"]*)"/.exec(readRepoFile(file))?.[1];
}

export interface Readme {
  text: string;
  /** Heading text (without the `#`s) to the lines under it, up to the next heading of the same or a higher level. */
  sections: Record<string, string>;
}

/** The infra README split by heading. A heading repeated keeps the last. Lines inside code fences are not headings. */
export function infraReadme(): Readme {
  const text = readRepoFile(...INFRA_README);
  return { text, sections: splitSections(text) };
}

export function splitSections(markdown: string): Record<string, string> {
  const sections: Record<string, string> = {};
  const open: Array<{ level: number; title: string; lines: string[] }> = [];
  let fenced = false;
  const close = (downTo: number) => {
    while (open.length && open[open.length - 1].level >= downTo) {
      const s = open.pop()!;
      sections[s.title] = s.lines.join('\n').trim();
    }
  };
  for (const line of markdown.split('\n')) {
    if (/^\s*```/.test(line)) fenced = !fenced;
    const h = fenced ? null : /^(#{1,6})\s+(.*?)\s*#*\s*$/.exec(line);
    if (h) {
      close(h[1].length);
      open.push({ level: h[1].length, title: h[2], lines: [] });
    } else {
      open.forEach((s) => s.lines.push(line));
    }
  }
  close(1);
  return sections;
}
