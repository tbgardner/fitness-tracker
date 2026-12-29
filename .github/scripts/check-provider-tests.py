"""The tests that share the stand-in's fixed provider accounts are the ones deploy.yml runs in the job of their own.
Usage: check-provider-tests.py [tests/acceptance folder]
deploy.yml runs the dev tests in three jobs at once. The provider accounts are one set for every level (TST-004 test_data), so only one
of the jobs may use them: it runs the classes of provider-tests.txt and the module acceptance-android-blackbox. This check fails when
  - a JVM test file that names a provider account or the stand-in has a test class that isn't listed, or a listed class doesn't exist;
  - a file of src/e2eAndroid, which runs in another job, names a provider account or the stand-in.
A file counts when its code (imports included, comments not) holds a word with `Provider` or `StandIn` in it."""
import os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'tests', 'acceptance')
WORD = re.compile(r'Provider(?!Exception\b)|StandIn')
COMMENT = re.compile(r'/\*.*?\*/|//[^\n]*', re.S)
CLASS = re.compile(r'^(?:@\w+(?:\([^\n]*\))?\s+)*(?:internal )?class (\w+)', re.M)
# Listed before the task that writes the class is merged (PLAN-007/TASK-8, FLC-150). Any other listed class must exist.
EXPECTED = {'NoticeStepRefusedTest'}


def tests(level):
    """(path, code without comments) of the files of a level that hold tests."""
    for d, _, files in sorted(os.walk(os.path.join(root, 'src', level))):
        for f in sorted(files):
            if f.endswith('.kt'):
                path = os.path.join(d, f)
                code = COMMENT.sub('', open(path, encoding='utf-8').read())
                if re.search(r'@Test\b', code):
                    yield os.path.relpath(path, root), code


def test_classes(code):
    """The classes of a file whose body, up to the next top-level class, holds a test."""
    starts = [(m.start(), m.group(1)) for m in CLASS.finditer(code)] + [(len(code), None)]
    return [name for (at, name), (end, _) in zip(starts, starts[1:]) if re.search(r'@Test\b', code[at:end])]


lines = open(os.path.join(root, 'provider-tests.txt'), encoding='utf-8').read().splitlines()
listed = {l.strip() for l in lines if l.strip() and not l.startswith('#')}
errors, known = [], set()
for level in ('integration', 'e2eBrowser'):
    for path, code in tests(level):
        names = test_classes(code)
        known |= set(names)
        # Cognito's own SDK package is called cognitoidentityprovider: lower case, so it doesn't count
        missing = [n for n in names if n not in listed] if WORD.search(code) else []
        errors += [f'{path}: {n} uses the provider accounts but is not in provider-tests.txt' for n in missing]
errors += [f'provider-tests.txt: there is no test class {n}' for n in sorted(listed - known - EXPECTED)]
errors += [f'{path}: uses the provider accounts; that belongs in src/e2eAndroidBlackbox, which runs with the other provider tests'
           for path, code in tests('e2eAndroid') if WORD.search(code)]
waiting = sorted((listed & EXPECTED) - known)
found = f'not written yet: {", ".join(waiting)}' if waiting else 'all found'
print('\n'.join(errors) if errors else f'provider tests: {len(listed)} classes listed, {found}, none missing')
sys.exit(1 if errors else 0)
