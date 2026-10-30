#!/usr/bin/env python
# -*- coding: utf-8 -*-
import io, os, re

ROOT = os.path.join('scene-server', 'src')
DECL = re.compile(r'\bstatic final Logger (log|logger)\b')
CALL = re.compile(r'\b(log|logger)\.')

count = 0
for dirpath, _, files in os.walk(ROOT):
    for fn in files:
        if not fn.endswith('.java'):
            continue
        path = os.path.join(dirpath, fn)
        with io.open(path, encoding='utf-8', newline='') as f:
            text = f.read()
        new = CALL.sub('LOGGER.', DECL.sub('static final Logger LOGGER', text))
        if new == text:
            continue
        with io.open(path, 'w', encoding='utf-8', newline='') as f:
            f.write(new)
        count += 1
print('rewritten files: %d' % count)
