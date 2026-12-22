import * as fs from 'fs';
import * as path from 'path';
import { REPO_ROOT } from './repo';

// A search over the repository's own files for a pattern, e.g. generated addresses (TC-7.3.1). It reads what ships or runs
// the product: tests and the sdlc/ records are skipped, because they name the addresses on purpose.

const SKIPPED_FOLDERS = new Set(['node_modules', '.git', 'build', 'cdk.out', '.gradle', '.kotlin', '.idea', 'dist', 'Pods']);
const TEXT_EXTENSIONS_SKIPPED = /\.(png|jpe?g|gif|webp|ico|jar|keystore|jks|zip|gz|woff2?|ttf|otf|class|lock)$/i;

/** True for a path (relative, `/`-separated) that is a test or an sdlc record. */
export function isTestOrRecord(rel: string): boolean {
  const parts = rel.split('/');
  if (parts[0] === 'sdlc') return true;
  if (parts[0] === 'tests') return true;
  const dirs = parts.slice(0, -1);
  if (dirs.some((d) => d === 'test' || d === 'tests' || d === 'androidTest' || /^[a-z]*Test$/.test(d))) return true;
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

/** Every line of a non-test, non-sdlc text file that matches the pattern. */
export function searchRepository(pattern: RegExp, options: SearchOptions = {}): Hit[] {
  const root = options.root ?? REPO_ROOT;
  const extra = options.skip ?? [];
  const hits: Hit[] = [];
  const walk = (dir: string) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      const rel = path.relative(root, full).split(path.sep).join('/');
      if (entry.isDirectory()) {
        if (SKIPPED_FOLDERS.has(entry.name) || isTestOrRecord(rel + '/x') || extra.some((p) => rel.startsWith(p))) continue;
        walk(full);
      } else if (entry.isFile()) {
        if (isTestOrRecord(rel) || TEXT_EXTENSIONS_SKIPPED.test(entry.name) || extra.some((p) => rel.startsWith(p))) continue;
        const buffer = fs.readFileSync(full);
        if (buffer.includes(0)) continue; // binary
        buffer
          .toString('utf8')
          .split('\n')
          .forEach((text, i) => {
            if (new RegExp(pattern.source, pattern.flags.replace('g', '')).test(text)) hits.push({ file: rel, line: i + 1, text: text.trim() });
          });
      }
    }
  };
  walk(root);
  return hits.sort((a, b) => a.file.localeCompare(b.file) || a.line - b.line);
}
