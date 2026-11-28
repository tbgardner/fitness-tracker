"""Add anchors to item definitions and turn item references into Markdown links.
Usage: linkify.py <file> [<parent-brief-id>]"""
import re, sys

path = sys.argv[1]
brief = sys.argv[2] if len(sys.argv) > 2 else None
text = open(path).read()
m = re.match(r'(---\n.*?\n---\n)(.*)', text, re.S)
front, body = (m.group(1), m.group(2)) if m else ('', text)

def anchor(item):  # US-4.AC-2 -> us-4-ac-2
    return item.lower().replace('.', '-')

ph = []
def keep(s):
    ph.append(s); return f'\x00{len(ph)-1}\x00'

LOCAL = r'US-\d+\.AC-\d+|US-\d+|BR-\d+|NFR-\d+|G-\d+|CAP-\d+|M-\d+|Q-\d+|COMP-\d+|AP-\d+|D-\d+'
ART = r'(?:BRF|SPEC|DES)-\d{3}'
out = []
for line in body.split('\n'):
    # 0. inline code stays plain (links don't render inside it); existing links are left alone
    line = re.sub(r'`[^`]*`', lambda m: keep(re.sub(r'\[([^\]]+)\]\([^)]*\)', r'\1', m.group(0))), line)
    # existing links are left alone (makes the script safe to re-run)
    # references into YAML artifacts (no anchors) stay plain text
    line = re.sub(r'\b(?:TST|PLAN)-\d{3}[ /](?:Q-\d+|TC-[\d.]+\d|TASK-\d+)', lambda m: keep(m.group(0)), line)
    line = re.sub(r'<a id="[^"]+"></a>(?:\*\*)?[A-Z]+-\d+(?:\.AC-\d+)?', lambda m: keep(m.group(0)), line)
    line = re.sub(r'\[[^\]]*\]\([^)]*\)', lambda m: keep(m.group(0)), line)
    # 1. definitions get an anchor and are protected
    line = re.sub(r'^(### )(US-\d+|D-\d+)(:)', lambda m: m.group(1)+keep(f'<a id="{anchor(m.group(2))}"></a>{m.group(2)}')+m.group(3), line)
    line = re.sub(r'^(- \*\*)(US-\d+\.AC-\d+|G-\d+|CAP-\d+)', lambda m: '- '+keep(f'<a id="{anchor(m.group(2))}"></a>**{m.group(2)}'), line)
    line = re.sub(r'^(\| )(BR-\d+|NFR-\d+|M-\d+|Q-\d+|COMP-\d+|AP-\d+)( \|)', lambda m: m.group(1)+keep(f'<a id="{anchor(m.group(2))}"></a>{m.group(2)}')+m.group(3), line)
    # 2. references to other artifacts
    line = re.sub(r'\b(' + ART + r')/(' + LOCAL + r')(?![\w-])', lambda m: keep(f'[{m.group(0)}]({m.group(1)}.md#{anchor(m.group(2))})'), line)
    line = re.sub(r'\b(' + ART + r') (Q-\d+)\b', lambda m: keep(f'[{m.group(1)}/{m.group(2)}]({m.group(1)}.md#{anchor(m.group(2))})'), line)
    # 3. references within this artifact (skip Brief-only ids in a Spec and vice versa is not needed: ids are local)
    line = re.sub(r'(?<![\w/#\[-])(' + LOCAL + r')(?![\w-])', lambda m: keep(f'[{m.group(1)}](#{anchor(m.group(1))})'), line)
    # restore
    while '\x00' in line:
        line = re.sub(r'\x00(\d+)\x00', lambda m: ph[int(m.group(1))], line)
    out.append(line)
open(path, 'w').write(front + '\n'.join(out))
