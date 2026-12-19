"""Add anchors to item definitions and turn item references into Markdown links.
Usage: linkify.py <file> [<parent-brief-id>]
A reference to another artifact links to its file wherever it is under sdlc/artifacts/ (another feature's folder too,
L-033); a bare ID links only when this file defines it (a foreign one, such as another Change proposal's BR-5, stays plain)."""
import os, re, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from sdlc_lib import find_root, find_artifact

path = sys.argv[1]
brief = sys.argv[2] if len(sys.argv) > 2 else None
text = open(path).read()
m = re.match(r'(---\n.*?\n---\n)(.*)', text, re.S)
front, body = (m.group(1), m.group(2)) if m else ('', text)

def anchor(item):  # US-4.AC-2 -> us-4-ac-2
    return item.lower().replace('.', '-')


try:
    ROOT = find_root(os.path.dirname(os.path.abspath(path)))
except Exception:
    ROOT = None


def art_href(art):
    """Relative path from this file to artifact `art` (<ID>.md), in this folder or any other under sdlc/artifacts/."""
    if ROOT:
        try:
            return os.path.relpath(find_artifact(ROOT, art), os.path.dirname(os.path.abspath(path)))
        except LookupError:
            pass
    return f'{art}.md'

ph = []
def keep(s):
    ph.append(s); return f'\x00{len(ph)-1}\x00'

LOCAL = r'US-\d+\.AC-\d+|US-\d+|BR-\d+|NFR-\d+|G-\d+|CAP-\d+|M-\d+|Q-\d+|COMP-\d+|AP-\d+|D-\d+'
ART = r'(?:BRF|CP|ARCH)-\d{3}'
out = []
for line in body.split('\n'):
    # 0. inline code stays plain (links don't render inside it); existing links are left alone
    line = re.sub(r'`[^`]*`', lambda m: keep(re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', m.group(0))), line)
    # existing links are left alone (makes the script safe to re-run), except a link to another artifact's file that
    # isn't where the link says: it gets the file's real path (another feature's folder)
    line = re.sub(r'\]\((' + ART + r')\.md#', lambda m: f']({art_href(m.group(1))}#', line)
    # references into YAML artifacts (no anchors) stay plain text
    line = re.sub(r'\b(?:TST|PLAN)-\d{3}[ /](?:Q-\d+|TC-[\d.]+\d|TASK-\d+)', lambda m: keep(m.group(0)), line)
    line = re.sub(r'<a id="[^"]+"></a>(?:\*\*)?[A-Z]+-\d+(?:\.AC-\d+)?', lambda m: keep(m.group(0)), line)
    line = re.sub(r'\[[^\]]*\]\([^)]*\)', lambda m: keep(m.group(0)), line)
    # 1. definitions get an anchor and are protected
    line = re.sub(r'^(### )(US-\d+|D-\d+)(:)', lambda m: m.group(1)+keep(f'<a id="{anchor(m.group(2))}"></a>{m.group(2)}')+m.group(3), line)
    line = re.sub(r'^(- \*\*)(US-\d+\.AC-\d+|G-\d+|CAP-\d+)', lambda m: '- '+keep(f'<a id="{anchor(m.group(2))}"></a>**{m.group(2)}'), line)
    line = re.sub(r'^(\| )(BR-\d+|NFR-\d+|M-\d+|Q-\d+|COMP-\d+|AP-\d+)( \|)', lambda m: m.group(1)+keep(f'<a id="{anchor(m.group(2))}"></a>{m.group(2)}')+m.group(3), line)
    # 2. references to other artifacts
    line = re.sub(r'\b(' + ART + r')/(' + LOCAL + r')(?![\w-])', lambda m: keep(f'[{m.group(0)}]({art_href(m.group(1))}#{anchor(m.group(2))})'), line)
    line = re.sub(r'\b(' + ART + r') (Q-\d+)\b', lambda m: keep(f'[{m.group(1)}/{m.group(2)}]({art_href(m.group(1))}#{anchor(m.group(2))})'), line)
    # 3. references within this artifact (skip Brief-only ids in a Change proposal and vice versa is not needed: ids are local)
    line = re.sub(r'(?<![\w/#\[-])(' + LOCAL + r')(?![\w-])', lambda m: keep(f'[{m.group(1)}](#{anchor(m.group(1))})'), line)
    # restore
    while '\x00' in line:
        line = re.sub(r'\x00(\d+)\x00', lambda m: ph[int(m.group(1))], line)
    out.append(line)
result = '\n'.join(out)
# a bare ID links only to an anchor this file defines: one of another artifact's IDs stays plain text
defined = set(re.findall(r'<a id="([^"]+)"></a>', result))
result = re.sub(r'\[(' + LOCAL + r')\]\(#([^)]+)\)', lambda m: m.group(0) if m.group(2) in defined else m.group(1), result)
open(path, 'w').write(front + result)
