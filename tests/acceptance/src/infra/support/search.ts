import * as fs from 'fs';
import * as path from 'path';
import { execFileSync } from 'child_process';
import { REPO_ROOT } from './repo';

// A search over the repository's own files for a pattern, e.g. generated addresses (TC-7.3.1). It reads what ships or runs
// the product: tests and the sdlc/ records are skipped, because they name the addresses on purpose. In a git work tree it
// reads only the files git tracks, so untracked and gitignored files (.sdlc/, build output, dev-stack outputs) never count.
// A folder that is not a git work tree is walked on the file system.

const SKIPPED_FOLDERS = new Set(['node_modules', '.git', 'build', 'cdk.out', '.gradle', '.kotlin', '.idea', 'dist', 'Pods']);
const TEXT_EXTENSIONS_SKIPPED = /\.(png|jpe?g|gif|webp|ico|jar|keystore|jks|zip|gz|woff2?|ttf|otf|class|lock)$/i;

/** True for a path (relative, `/`-separated) that is a test or an sdlc record. */
export function isTestOrRecord(rel: string): boolean {
  const parts = rel.split('/');
  if (parts[0] === 'sdlc') return true;
  if (parts[0] === 'tests') return true;
  const dirs = parts.slice(0, -1);
  if (dirs.some((d) => d === 'test' || d === 'tests' || d === 'androidTest' || /^[a-z][A-Za-z]*Test$/.test(d))) return true;
  return /\.(test|spec)\.[a-z]+$/.test(parts[parts.length - 1]) || /Tests?\.(kt|swift)$/.test(parts[parts.length - 1]);
}

export interface Hit {
  file: string;
  line: number;
  text: string;
}

export interface SearchOptions {
  /** The folder to search; defaults to the repository root. Paths in hits are relative to it. */
  root?: string;
  /** Extra relative paths (prefix match) to skip. */
  skip?: string[];
}

/** The tracked files (relative, `/`-separated) when the root is the top of a git work tree; undefined otherwise. */
function trackedFiles(root: string): string[] | undefined {
  try {
    const top = execFileSync('git', ['rev-parse', '--show-toplevel'], { cwd: root, encoding: 'utf8', stdio: ['ignore', 'pipe', 'ignore'] }).trim();
    if (fs.realpathSync(top) !== fs.realpathSync(root)) return undefined;
    const out = execFileSync('git', ['ls-files', '-z'], { cwd: root, encoding: 'utf8', maxBuffer: 1 << 28 });
    return out.split('\0').filter((f) => f !== '' && fs.existsSync(path.join(root, f)));
  } catch {
    return undefined;
  }
}

function walkFiles(root: string, extra: string[]): string[] {
  const files: string[] = [];
  const walk = (dir: string) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      const rel = path.relative(root, full).split(path.sep).join('/');
      if (entry.isDirectory()) {
        if (SKIPPED_FOLDERS.has(entry.name) || entry.name === '.sdlc' || extra.some((p) => rel.startsWith(p))) continue;
        walk(full);
      } else if (entry.isFile()) files.push(rel);
    }
  };
  walk(root);
  return files;
}

/** Every line of a non-test, non-sdlc text file of the repository that matches the pattern. */
export function searchRepository(pattern: RegExp, options: SearchOptions = {}): Hit[] {
  const root = options.root ?? REPO_ROOT;
  const extra = options.skip ?? [];
  const candidates = trackedFiles(root) ?? walkFiles(root, extra);
  const hits: Hit[] = [];
  const re = new RegExp(pattern.source, pattern.flags.replace(/[gy]/g, ''));
  for (const rel of candidates) {
    if (isTestOrRecord(rel) || TEXT_EXTENSIONS_SKIPPED.test(rel) || extra.some((p) => rel.startsWith(p))) continue;
    if (rel.split('/').some((d) => SKIPPED_FOLDERS.has(d) || d === '.sdlc')) continue;
    const buffer = fs.readFileSync(path.join(root, rel));
    if (buffer.includes(0)) continue; // binary
    buffer
      .toString('utf8')
      .split('\n')
      .forEach((text, i) => {
        if (re.test(text)) hits.push({ file: rel, line: i + 1, text: text.trim() });
      });
  }
  return hits.sort((a, b) => a.file.localeCompare(b.file) || a.line - b.line);
}
