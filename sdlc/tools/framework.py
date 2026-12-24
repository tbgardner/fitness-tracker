"""Install, upgrade and check the sdlc framework in a product repository.

The framework lives in its own repository (framework.yaml there lists the files it owns). A product repository holds a
copy of one tagged release at the same paths, and sdlc/framework.lock.yaml records which release and the checksum of
every file. The product never edits those files: a change is made in the framework repository, released as a tag, and
brought in with `upgrade`.

  sdlc/framework status                         which release is installed, and where it came from
  sdlc/framework check                          the installed files match the lock (run by sdlc-validate.sh)
  sdlc/framework upgrade v0.3.0 [--from SRC]    replace the installed release with another tag
  python3 <checkout>/sdlc/tools/framework.py install --from <checkout|git URL> [--version TAG] [--repo DIR]
                                                first install into a product repository (run from the product's root)

SRC is a git URL (cloned at the tag, shallow) or a local checkout of the framework repository (used as it is; its tag
is read with `git describe`). Plain Python 3.9+ and PyYAML.
"""
import argparse, datetime, os, shutil, subprocess, sys, tempfile
import yaml

sys.dont_write_bytecode = True  # a checkout installed from must stay clean
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sdlc_lib import matches, sha256  # noqa: E402

LOCK = 'sdlc/framework.lock.yaml'
MANIFEST = 'framework.yaml'


def git(*args, cwd=None):
    p = subprocess.run(['git', *args], cwd=cwd, capture_output=True, text=True)
    if p.returncode:
        raise RuntimeError(f"git {' '.join(args)}: {(p.stderr or p.stdout).strip()}")
    return p.stdout.strip()


def owned_files(root, owned, ignore):
    """Files under root that the manifest owns, as sorted POSIX paths relative to root."""
    out = []
    for d, dirs, files in os.walk(root):
        dirs[:] = [x for x in dirs if x != '.git']
        for f in files:
            rel = os.path.relpath(os.path.join(d, f), root).replace(os.sep, '/')
            if matches(rel, owned) and not matches(rel, ignore):
                out.append(rel)
    return sorted(out)


def fetch(src, version, tmp):
    """A framework checkout at the release to install -> (dir, version, commit)."""
    if os.path.isdir(src):
        d = os.path.abspath(src)
        commit = git('rev-parse', 'HEAD', cwd=d)
        if version:
            tagged = git('rev-list', '-n', '1', version, cwd=d)
            if tagged != commit:
                raise RuntimeError(f'{src} is at {commit[:7]}, not at {version} ({tagged[:7]}): check out the tag first')
        else:
            try:
                version = git('describe', '--tags', '--exact-match', cwd=d)
            except RuntimeError:
                version = f'untagged-{commit[:7]}'
        if git('status', '--porcelain', cwd=d):
            raise RuntimeError(f'{src} has uncommitted changes: install from a committed state')
        return d, version, commit
    if not version:
        raise RuntimeError('a git URL needs --version <tag>')
    d = os.path.join(tmp, 'framework')
    git('clone', '--quiet', '--depth', '1', '--branch', version, src, d)
    return d, version, git('rev-parse', 'HEAD', cwd=d)


def load_lock(repo):
    p = os.path.join(repo, LOCK)
    if not os.path.isfile(p):
        return None
    with open(p, encoding='utf-8') as f:
        return yaml.safe_load(f)


def problems(repo, lock):
    """Installed files that differ from the lock: edited, missing, or new under an owned path."""
    out = []
    files = lock.get('files') or {}
    for rel, digest in files.items():
        p = os.path.join(repo, rel)
        if not os.path.isfile(p):
            out.append(f'missing: {rel}')
        elif sha256(p) != digest:
            out.append(f'edited:  {rel}')
    for rel in owned_files(repo, lock.get('owned') or [], lock.get('ignore') or []):
        if rel not in files:
            out.append(f'not in the release: {rel}')
    return out


def install(repo, src, version, force, upgrading):
    lock = load_lock(repo)
    if upgrading and not lock:
        raise RuntimeError(f'no {LOCK}: install the framework first')
    if not upgrading and lock and not force:
        raise RuntimeError(f'{LOCK} exists ({lock.get("version")}): use `sdlc/framework upgrade <tag>`')
    if lock and not force:
        found = problems(repo, lock)
        if found:
            raise RuntimeError('the installed framework was changed locally; make the change in the framework '
                               'repository instead, or pass --force to overwrite it:\n  ' + '\n  '.join(found))
    src = src or (lock or {}).get('source')
    if not src:
        raise RuntimeError('--from <framework checkout or git URL> is needed')
    with tempfile.TemporaryDirectory() as tmp:
        d, version, commit = fetch(src, version, tmp)
        with open(os.path.join(d, MANIFEST), encoding='utf-8') as f:
            manifest = yaml.safe_load(f)
        owned, ignore = manifest['owned'], manifest.get('ignore') or []
        committed = set(git('ls-files', '-z', cwd=d).split('\0'))   # a local checkout can hold files git ignores
        new = [rel for rel in owned_files(d, owned, ignore) if rel in committed]
        old = set((lock or {}).get('files') or {})
        # a path this release starts to own, where the product already has a file of its own
        own = [rel for rel in new if rel not in old and os.path.isfile(os.path.join(repo, rel))
               and sha256(os.path.join(repo, rel)) != sha256(os.path.join(d, rel))]
        if own and not force:
            raise RuntimeError(f'the framework {version} has files where this repository has its own; move them, or '
                               'pass --force to overwrite them:\n  ' + '\n  '.join(own))
        removed = sorted(old - set(new))
        for rel in removed:
            p = os.path.join(repo, rel)
            if os.path.isfile(p):
                os.remove(p)
                try:
                    os.removedirs(os.path.dirname(p))   # the folders this left empty
                except OSError:
                    pass
        changed = []
        for rel in new:
            s, t = os.path.join(d, rel), os.path.join(repo, rel)
            if not os.path.isfile(t) or sha256(s) != sha256(t):
                changed.append(rel)
            os.makedirs(os.path.dirname(t), exist_ok=True)
            shutil.copy2(s, t)
        files = {rel: sha256(os.path.join(repo, rel)) for rel in new}
    if os.path.isdir(src):
        try:
            src = git('remote', 'get-url', 'origin', cwd=src)
        except RuntimeError:
            src = os.path.abspath(src)
    previous = (lock or {}).get('version')
    data = {'source': src, 'version': version, 'commit': commit,
            'installed': datetime.date.today().isoformat(), 'owned': owned, 'ignore': ignore, 'files': files}
    with open(os.path.join(repo, LOCK), 'w', encoding='utf-8') as f:
        f.write('# Written by sdlc/framework (sdlc/tools/framework.py). Do not edit: run `sdlc/framework upgrade <tag>`.\n')
        yaml.safe_dump(data, f, sort_keys=False, allow_unicode=True, width=120)
    what = f'{previous} → {version}' if previous else version
    print(f'Done: sdlc framework {what} ({commit[:7]}) from {src}')
    print(f'Found: {len(changed)} file(s) added or changed, {len(removed)} removed, {len(new)} in the release')
    for rel in changed:
        print(f'  ~ {rel}')
    for rel in removed:
        print(f'  - {rel}')
    extra = [rel for rel in owned_files(repo, owned, ignore) if rel not in files]
    if extra:
        print("Not in the release, but under a path it owns. They stay, and `sdlc/framework check` fails until you move "
              'them:')
        for rel in extra:
            print(f'  ? {rel}')
    print('Next: review the diff, run `bash sdlc/ci/sdlc-validate.sh`, and commit everything with a message such as')
    print(f'  "sdlc framework {what}" and the line "Lesson: none — framework {"upgrade" if previous else "install"}, '
          f'its lessons are in the framework repository"')


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument('--repo', default='.', help='the product repository (default: the current folder)')
    sub = ap.add_subparsers(dest='cmd', required=True)
    sub.add_parser('status')
    sub.add_parser('check')
    i = sub.add_parser('install')
    i.add_argument('--from', dest='src', required=True)
    i.add_argument('--version')
    i.add_argument('--force', action='store_true', help='install over an existing lock or locally changed files')
    u = sub.add_parser('upgrade')
    u.add_argument('version')
    u.add_argument('--from', dest='src', help="default: the lock's source")
    u.add_argument('--force', action='store_true', help='overwrite locally changed framework files')
    a = ap.parse_args()
    repo = os.path.abspath(a.repo)
    try:
        if a.cmd == 'status':
            lock = load_lock(repo)
            if not lock:
                print(f'no {LOCK}: the framework is not installed from a release here')
                return 1
            print(f"sdlc framework {lock['version']} ({lock['commit'][:7]}) from {lock['source']}, "
                  f"installed {lock['installed']}, {len(lock['files'])} files")
        elif a.cmd == 'check':
            lock = load_lock(repo)
            if not lock:
                print(f'no {LOCK}: nothing to check')
                return 0
            found = problems(repo, lock)
            if found:
                print(f"The installed sdlc framework ({lock['version']}) differs from its lock. Framework files are "
                      'changed in the framework repository and brought in with `sdlc/framework upgrade <tag>`:')
                print('  ' + '\n  '.join(found))
                return 1
            print(f"sdlc framework {lock['version']}: {len(lock['files'])} files match the lock")
        else:
            install(repo, a.src, a.version, a.force, a.cmd == 'upgrade')
    except (RuntimeError, OSError, KeyError) as e:
        print(f'Refused: {e}', file=sys.stderr)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
