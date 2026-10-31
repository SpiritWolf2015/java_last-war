#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""把超长行里的内联全限定类名改为 import + 简单名（等价改写）。

用法: python scripts/format-utils-shorten-fqn.py <模块src路径>
只处理长度超过 120 的行，且仅当替换能省下 20 个字符以上时才动手；
import 直接追加在最后一个 import 之后（顺序交给 Spotless 排序）。
"""
import io, os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join('scene-server', 'src')
PREFIX = r'(?:com\.gzc\.just\.play\.last\.war|com\.google\.protobuf|org\.springframework|java\.util|java\.io|java\.nio)'
FQN = re.compile(r'\b(' + PREFIX + r')((?:\.[A-Za-z0-9_]+)+)')

files = 0
replaced = 0
for dp, _, fs in os.walk(ROOT):
    for fn in fs:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dp, fn)
        with io.open(p, encoding='utf-8', newline='') as f:
            text = f.read()
        crlf = '\r\n' in text
        lines = text.replace('\r\n', '\n').split('\n')
        out = []
        pending = set()
        touched = False
        for line in lines:
            if len(line) > 120 and FQN.search(line):
                new_line = line
                for m in list(FQN.finditer(line))[::-1]:
                    pkg, rest = m.group(1), m.group(2)
                    segs = rest.split('.')[1:]
                    idx = None
                    for i, s in enumerate(segs):
                        if s and s[0].isupper():
                            idx = i
                            break
                    if idx is None:
                        continue
                    cls = segs[idx]
                    tail = '' if idx == len(segs) - 1 else '.' + '.'.join(segs[idx + 1:])
                    simple = cls + tail
                    if len(m.group(0)) - len(simple) < 20:
                        continue
                    new_line = new_line[:m.start()] + simple + new_line[m.end():]
                    pending.add(pkg + '.' + '.'.join(segs[:idx + 1]) if idx > 0 else pkg + '.' + cls)
                    replaced += 1
                if new_line != line:
                    out.append(new_line)
                    touched = True
                    continue
            out.append(line)
        if not touched:
            continue
        existing = set(l[7:].rstrip(';').strip() for l in out if l.startswith('import '))
        to_add = [x for x in sorted(pending) if x not in existing]
        if to_add:
            last = max(i for i, l in enumerate(out) if l.startswith('import '))
            out[last + 1:last + 1] = ['import %s;' % x for x in to_add]
        new = '\n'.join(out)
        if crlf:
            new = new.replace('\n', '\r\n')
        with io.open(p, 'w', encoding='utf-8', newline='') as f:
            f.write(new)
        files += 1
print('files: %d, replacements: %d' % (files, replaced))
