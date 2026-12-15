import { spawnSync } from 'child_process';
import * as fs from 'fs';
import * as os from 'os';
import * as path from 'path';
import { repoPath } from './repo';

// Runs `.github/scripts/check-visual-refresh.sh` (DES-002 D-10) against fixtures built in a temporary folder.

export const SCRIPT = repoPath('.github', 'scripts', 'check-visual-refresh.sh');

export interface ScriptResult {
  status: number;
  stdout: string;
  stderr: string;
}

export function runCheck(...args: string[]): ScriptResult {
  const r = spawnSync('bash', [SCRIPT, ...args], { encoding: 'utf8' });
  return { status: r.status ?? -1, stdout: r.stdout, stderr: r.stderr };
}

export interface Fixtures {
  folder: string;
  cleanup: () => void;
}

export function makeFixtureFolder(): Fixtures {
  const folder = fs.mkdtempSync(path.join(os.tmpdir(), 'visual-refresh-'));
  return { folder, cleanup: () => fs.rmSync(folder, { recursive: true, force: true }) };
}

/** A baseline file holding `bytes`, as `.github/web-size-baseline.txt` does. */
export function writeBaseline(folder: string, bytes: number): string {
  const file = path.join(folder, 'baseline.txt');
  fs.writeFileSync(file, `${bytes}\n`);
  return file;
}

/** A web distribution of exactly `totalBytes`, in two files (one in a sub-folder), as the real distribution has several. */
export function writeDistribution(folder: string, name: string, totalBytes: number): string {
  const dist = path.join(folder, name);
  fs.mkdirSync(path.join(dist, 'sub'), { recursive: true });
  const first = Math.ceil(totalBytes / 2);
  fs.writeFileSync(path.join(dist, 'app.js'), Buffer.alloc(first));
  fs.writeFileSync(path.join(dist, 'sub', 'app.wasm'), Buffer.alloc(totalBytes - first));
  return dist;
}

/** The limit the size check applies: 110% of the baseline, rounded down. */
export function sizeLimit(baseline: number): number {
  return Math.floor((baseline * 110) / 100);
}

/** A distribution just below the limit (110% of the baseline) and one just above it. */
export function writeSizeFixtures(folder: string, baseline: number) {
  return {
    baselineFile: writeBaseline(folder, baseline),
    justBelow: writeDistribution(folder, 'just-below', sizeLimit(baseline) - 1),
    justAbove: writeDistribution(folder, 'just-above', sizeLimit(baseline) + 1),
  };
}

/** A source file with a colour literal, the fixture of the colour check (TC-1.4.2): a Kotlin file outside `ui/theme/`. */
export const COLOUR_LITERAL_SOURCE = [
  'package io.github.tbgardner.fitness.app.ui',
  '',
  'import androidx.compose.ui.graphics.Color',
  '',
  'val fixtureColour = Color(0xFF123456)',
  '',
].join('\n');

/** Writes a source tree (`app/src/commonMain/kotlin/.../Fixture.kt`) holding a colour literal; returns the tree's root. */
export function writeColourLiteralSource(folder: string, name = 'colour-literal'): string {
  const root = path.join(folder, name);
  const dir = path.join(root, 'app', 'src', 'commonMain', 'kotlin', 'io', 'github', 'tbgardner', 'fitness', 'app', 'ui');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'ColourLiteralFixture.kt'), COLOUR_LITERAL_SOURCE);
  return root;
}
