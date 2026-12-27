#!/usr/bin/env python3
"""Tests of check-cdk-diff.py on real outputs of `cdk diff` (fixtures/cdk-diff/): the prod template against copies in which stored data
is replaced, deleted or less protected, and the diff of a pull request that only changed code. Offline."""
import importlib.util, os, subprocess, sys, tempfile

HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, 'check-cdk-diff.py')
spec = importlib.util.spec_from_file_location('check_cdk_diff', SCRIPT)
c = importlib.util.module_from_spec(spec); spec.loader.exec_module(c)
fixture = lambda n: open(os.path.join(HERE, 'fixtures', 'cdk-diff', f'{n}.txt'), encoding='utf-8').read()
TABLE, BUCKET, POOL = 'DatabaseTableF104A135', 'MailForwarderBucketA577FB90', 'IdentityUserPool96FE3B9B'


def ids(name, approved=()):
    return sorted(f.split(':')[0].split()[-1] for f in c.check(fixture(name), approved)[0])


assert ids('real-pull-request') == [] and ids('harmless') == []
assert ids('replace') == sorted([TABLE, BUCKET]), ids('replace')
assert ids('delete') == ['OldBucket', 'OldTable'], ids('delete')
assert ids('weaken') == sorted([TABLE, BUCKET, POOL]), ids('weaken')
assert ids('replace', {('fitness-prod', TABLE)}) == [BUCKET] and ids('replace', {('fitness-dev', '*')}) == sorted([TABLE, BUCKET])

# a policy that becomes Retain is fine; one that stops being it isn't
block = 'Stack fitness-prod\nResources\n[~] AWS::S3::Bucket A/B AB1\n └─ [~] DeletionPolicy\n     ├─ [-] {}\n     └─ [+] {}\n'
of = lambda t: [f for f in c.check(t)[0] if 'not in the output' not in f]
assert not of(block.format('Delete', 'Retain')) and of(block.format('Retain', 'Delete'))
assert of('Stack fitness-dev\nResources\n[~] AWS::Cognito::UserPool I/P IP1 may be replaced\n')
assert of('\x1b[1mStack fitness-dev\x1b[22m\nResources\n\x1b[31m[-]\x1b[39m AWS::KMS::Key K K1 \x1b[31mdestroy\x1b[39m\n'), 'colours'
assert of('Stack fitness-account\nResources\n[~] AWS::Budgets::Budget B B1\n') and of('Stack fitness-account\nOutputs\n[+] Output X\n')
assert of('Stack fitness-dev\nsomething went wrong\n'), 'a difference nobody can read is no all-clear'
assert len(c.check('')[0]) == len(c.STACKS) and len(c.check('Error: no credentials')[0]) == len(c.STACKS)

# a store that only another branch has: not this change's to remove, but only in dev, and only when the base says so
gone = 'Stack fitness-{}\nResources\n[-] AWS::DynamoDB::Table T Timer1 destroy\n'
base = lambda *there: {s: set(there) for s in c.STACKS}
left = lambda stack, b: [f for f in c.check(gone.format(stack), base=b)[0] if 'not in the output' not in f]
assert left('dev', None) and left('dev', base('Timer1')) and not left('dev', base('Other')) and left('prod', base('Other'))
assert not c.check('Stack fitness-dev\nThere were no differences\n', stacks=['fitness-dev'])[0]

with tempfile.TemporaryDirectory() as d:
    diff, ok = os.path.join(d, 'diff.txt'), os.path.join(d, 'approved.txt')
    open(diff, 'w', encoding='utf-8').write(fixture('delete'))
    run = lambda: subprocess.run([sys.executable, SCRIPT, diff, '--approved', ok], capture_output=True, text=True)
    r = run()
    assert r.returncode == 1 and '::error::fitness-prod OldTable' in r.stdout, r
    open(ok, 'w', encoding='utf-8').write('# header\nfitness-prod OldTable   # Ana, 2026-01-01: moved\nfitness-prod OldBucket\n')
    r = run()
    assert r.returncode == 0 and 'fine: fitness-prod OldTable' in r.stdout, r
    open(ok, 'w', encoding='utf-8').write('OldTable\n')
    assert run().returncode == 1
print('check-cdk-diff: all cases pass')
