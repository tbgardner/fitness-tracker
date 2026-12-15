import * as fs from 'fs';
import * as path from 'path';

/** The repository root, from tests/acceptance/src/infra/support. */
export const REPO_ROOT = path.resolve(__dirname, '../../../../..');

export function repoPath(...parts: string[]): string {
  return path.join(REPO_ROOT, ...parts);
}

export function readRepoFile(...parts: string[]): string {
  return fs.readFileSync(repoPath(...parts), 'utf8');
}

/** Files (relative to the repository root, sorted) under a folder whose name matches; an empty list when the folder is missing. */
export function filesUnder(folder: string, name: RegExp): string[] {
  const start = repoPath(folder);
  if (!fs.existsSync(start)) return [];
  const found: string[] = [];
  const walk = (dir: string) => {
    for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
      const full = path.join(dir, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (name.test(entry.name)) found.push(path.relative(REPO_ROOT, full));
    }
  };
  walk(start);
  return found.sort();
}
