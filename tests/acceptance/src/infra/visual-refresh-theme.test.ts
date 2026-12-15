import { spawnSync } from 'child_process';
import { readRepoFile, repoPath } from './support/repo';
import { makeFixtureFolder, runCheck, writeColourLiteralSource, Fixtures } from './support/visual-refresh-script';

// Infra level (TST-002 levels: infra): the contrast of the theme file (check_ux.py) and the colour check of
// .github/scripts/check-visual-refresh.sh (DES-002 D-10). Case IDs also exist in TST-001, so names start with TST-002 where they do.

const MUSCLE_GROUPS = ['chest', 'back', 'legs', 'shoulders', 'arms', 'core'];

interface Pair {
  foreground: string;
  background: string;
  ratio: number;
  needs: number;
}

/** Runs check_ux.py on UXD-002 and reads the contrast table it prints: `dark text on background 17.27:1 (needs 4.5:1, ...)`. */
function contrastTable(): { status: number; output: string; pairs: Pair[] } {
  const r = spawnSync(
    'python3',
    [
      repoPath('sdlc', 'tools', 'check_ux.py'),
      repoPath('sdlc', 'artifacts', 'visual-refresh', 'UXD-002.md'),
      repoPath('sdlc', 'artifacts', 'visual-refresh', 'SPEC-002.md'),
    ],
    { encoding: 'utf8', cwd: repoPath('sdlc', 'tools') },
  );
  const output = `${r.stdout ?? ''}${r.stderr ?? ''}`;
  const pairs: Pair[] = [];
  for (const line of output.split('\n')) {
    const m = line.match(/^\s*dark\s+(\w+) on (\w+)\s+([\d.]+):1 \(needs ([\d.]+):1/);
    if (m) pairs.push({ foreground: m[1], background: m[2], ratio: parseFloat(m[3]), needs: parseFloat(m[4]) });
  }
  return { status: r.status ?? -1, output, pairs };
}

/** The colours of the dark theme in UXD-002-theme.yaml (`  key: "#RRGGBB"` lines before `typography:`). */
function darkThemeColours(): Record<string, string> {
  const text = readRepoFile('sdlc', 'artifacts', 'visual-refresh', 'UXD-002-theme.yaml');
  const block = text.split(/^typography:/m)[0];
  const colours: Record<string, string> = {};
  for (const m of block.matchAll(/^\s+(\w+):\s*"(#[0-9A-Fa-f]{6})"/gm)) colours[m[1]] = m[2];
  return colours;
}

function luminance(hex: string): number {
  const channel = (i: number) => {
    const c = parseInt(hex.slice(i, i + 2), 16) / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  return 0.2126 * channel(1) + 0.7152 * channel(3) + 0.0722 * channel(5);
}

function contrastRatio(a: string, b: string): number {
  const [hi, lo] = [luminance(a), luminance(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

describe('Visual refresh: the theme file contrast', () => {
  test('TST-002 TC-1.3.2 every text colour is at least 4.5:1 and every control, focus mark and muscle-group dot colour at least 3:1', () => {
    const { status, output, pairs } = contrastTable();
    expect([status, output]).toEqual([0, expect.stringContaining('ux checks passed')]);

    // The text colours: 4.5:1 against their backgrounds.
    const text = pairs.filter((p) => ['text', 'text_muted', 'on_accent', 'error'].includes(p.foreground));
    expect(text.map((p) => `${p.foreground} on ${p.background}`)).toEqual(
      expect.arrayContaining(['text on background', 'text_muted on background', 'on_accent on accent', 'error on background']),
    );
    for (const p of text) expect([`${p.foreground} on ${p.background}`, p.ratio >= 4.5]).toEqual([`${p.foreground} on ${p.background}`, true]);

    // Every text colour of the theme file, including those check_ux.py prints no pair for (text_secondary), on the
    // backgrounds the screens put text on.
    const colours = darkThemeColours();
    const textRoles = ['text', 'text_muted', 'text_secondary'];
    for (const role of textRoles) {
      for (const bg of ['background', 'surface']) {
        const ratio = contrastRatio(colours[role], colours[bg]);
        expect([`${role} on ${bg}`, ratio >= 4.5]).toEqual([`${role} on ${bg}`, true]);
      }
    }
    expect(Object.keys(colours).filter((k) => k.startsWith('text'))).toEqual(textRoles);

    // The controls and the focus mark: 3:1.
    const controls = pairs.filter((p) => ['accent', 'focus'].includes(p.foreground));
    expect(controls.map((p) => p.foreground)).toEqual(expect.arrayContaining(['accent', 'focus']));
    for (const p of controls) expect([`${p.foreground} on ${p.background}`, p.ratio >= 3]).toEqual([`${p.foreground} on ${p.background}`, true]);

    // The six muscle-group dots, on the surface they sit on: 3:1.
    const dots = pairs.filter((p) => MUSCLE_GROUPS.includes(p.foreground));
    expect(dots.map((p) => p.foreground)).toEqual(MUSCLE_GROUPS);
    for (const p of dots) {
      expect(p.background).toBe('surface');
      expect([p.foreground, p.ratio >= 3]).toEqual([p.foreground, true]);
    }
  });
});

describe('Visual refresh: the colour check', () => {
  let fixtures: Fixtures;
  beforeEach(() => {
    fixtures = makeFixtureFolder();
  });
  afterEach(() => fixtures.cleanup());

  test('TST-002 TC-1.4.1 the colour check finds 0 colour values written in screen code outside the theme', () => {
    // No source root given: the check reads the app's own sources (app/src).
    const r = runCheck('colours');
    expect([r.status, `${r.stdout}${r.stderr}`]).toEqual([0, expect.stringMatching(/\b0 colour values?\b/)]);
  });

  test('TC-1.4.2 a screen source file with Color(0xFF123456) fails the colour check, which finds 1 colour value', () => {
    const root = writeColourLiteralSource(fixtures.folder);
    const r = runCheck('colours', root);
    expect(r.status).toBe(1);
    expect(`${r.stdout}${r.stderr}`).toMatch(/\b1 colour values?\b/);
  });
});
