"""Check that every Markdown link to an anchor resolves. Usage: checklinks.py <files...>
A link to another file is checked against that file wherever it is (another feature's folder too, L-033): the file must
exist and define the anchor. Links with a scheme (https://…) are not checked."""
import re, sys, os
cache, bad = {}, []


def anchors(path):
    if path not in cache:
        cache[path] = set(re.findall(r'<a id="([^"]+)"></a>', open(path).read())) if os.path.isfile(path) else None
    return cache[path]


for f in sys.argv[1:]:
    text = re.sub(r'`[^`]*`', '', open(f).read())   # examples inside inline code are not links
    for target, frag in re.findall(r'\]\(([^)#]*)#([^)]+)\)', text):
        if '://' in target or target.startswith('mailto:'):
            continue
        doc = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(f)), target)) if target else os.path.abspath(f)
        have = anchors(doc)
        if have is None:
            bad.append(f'{os.path.basename(f)}: {target}#{frag} (no such file)')
        elif frag not in have:
            bad.append(f'{os.path.basename(f)}: {target}#{frag}')
print('\n'.join(bad) if bad else 'all links resolve')
