import { readRepoFile } from './repo';

// The privacy page and the infra README, read as text for the page and runbook cases (TST-003 level infra).

const PRIVACY_PAGE = ['web', 'privacy', 'privacy.html'];
const INFRA_README = ['infra', 'README.md'];

export interface PrivacyPage {
  html: string;
  /** The `privacy-notice-version` meta tag. */
  version: string | undefined;
  /** The text shown on the page: comments, scripts, styles and tags removed, white space collapsed. */
  text: string;
  /** Every email address in the text of the page and in its links, lower case, without duplicates, sorted. */
  emailAddresses: string[];
}

const EMAIL = /[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}/g;

export function privacyPage(): PrivacyPage {
  const html = readRepoFile(...PRIVACY_PAGE);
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
  return { html, version, text, emailAddresses: [...addresses].sort() };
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
