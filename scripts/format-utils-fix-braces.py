#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""给单句 if 补大括号（规范 2.2 规则 11）。

用法: python scripts/format-utils-fix-braces.py <模块src路径>
只处理 `if (...)` 后紧跟 return/continue/break/throw/赋值/方法调用的常见形态；
不匹配的不动，交由人工处理。
"""
import io, os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join('scene-server', 'src')
BODY = r'(?:return|continue|break|throw)\b[^\n]*;|(?:[A-Za-z_][\w.<>\[\]]*)\s*(?:=[^=][^\n]*;|\.[^\n]*;|\([^\n]*\);)'
PAT = re.compile(r'^([ \t]*)if \(([^\n]+)\)\n([ \t]*)(' + BODY + r')$', re.M)

count = 0
for dp, _, fs in os.walk(ROOT):
    for fn in fs:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dp, fn)
        with io.open(p, encoding='utf-8', newline='') as f:
            text = f.read()
        crlf = '\r\n' in text
        t = text.replace('\r\n', '\n')
        new = PAT.sub(lambda m: '%sif (%s) {\n%s%s\n%s}' % (m.group(1), m.group(2), m.group(3), m.group(4), m.group(1)), t)
        if new == t:
            continue
        if crlf:
            new = new.replace('\n', '\r\n')
        with io.open(p, 'w', encoding='utf-8', newline='') as f:
            f.write(new)
        count += 1
print('braces fixed in %d files' % count)
