"""Check that every Markdown link to an anchor resolves. Usage: checklinks.py <files...>"""
import re, sys, os
anchors, bad = {}, []
for f in sys.argv[1:]:
    anchors[os.path.basename(f)] = set(re.findall(r'<a id="([^"]+)"></a>', open(f).read()))
for f in sys.argv[1:]:
    text = re.sub(r'`[^`]*`', '', open(f).read())   # examples inside inline code are not links
    for target, frag in re.findall(r'\]\(([^)#]*)#([^)]+)\)', text):
        doc = os.path.basename(target) if target else os.path.basename(f)
        if doc in anchors and frag not in anchors[doc]:
            bad.append(f'{os.path.basename(f)}: {target}#{frag}')
print('\n'.join(bad) if bad else 'all links resolve')
