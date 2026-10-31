#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""把模块内 static final Logger 字段统一命名为 LOGGER（openspec change: normalize-java-code-format-*）。

用法: python scripts/format-utils-rename-logger.py <模块src路径>
安全约束（踩过坑后加固）:
1. 只处理含 static final Logger log|logger 声明的文件；
2. 若文件里同时存在"非 static 的 Logger log|logger 字段"（实例字段，按规范应保持 lowerCamelCase）
   或同名形参，则整文件跳过，交由人工处理；
3. 注释行与字符串字面量内的 log/logger 不替换（避免改动日志输出文本）。
"""
import io, os, re, sys

ROOT = sys.argv[1] if len(sys.argv) > 1 else os.path.join('scene-server', 'src')
DECL = re.compile(r'\bstatic final Logger (log|logger)\b')
CALL = re.compile(r'\b(log|logger)\.')
BARE = re.compile(r'\b(log|logger)\b')
INSTANCE_FIELD = re.compile(r'(?<!static )\bfinal Logger (log|logger)\b')
PARAM = re.compile(r'\b(?:Logger|Log) (log|logger)\s*[,)]')

skipped = []
changed = []
for dp, _, fs in os.walk(ROOT):
    for fn in fs:
        if not fn.endswith('.java'):
            continue
        p = os.path.join(dp, fn)
        with io.open(p, encoding='utf-8', newline='') as f:
            text = f.read()
        if not DECL.search(text):
            continue
        if INSTANCE_FIELD.search(text) or PARAM.search(text):
            skipped.append(p)
            continue
        crlf = '\r\n' in text
        lines = text.replace('\r\n', '\n').split('\n')
        out = []
        for line in lines:
            s = line.strip()
            if s.startswith('*') or s.startswith('//') or s.startswith('/*'):
                out.append(line)
                continue
            parts = line.split('"')
            for i in range(0, len(parts), 2):
                seg = parts[i]
                pos = seg.find('//')
                if pos >= 0:
                    head, tail = seg[:pos], seg[pos:]
                    seg = CALL.sub('LOGGER.', BARE.sub('LOGGER', head)) + tail
                else:
                    seg = CALL.sub('LOGGER.', BARE.sub('LOGGER', seg))
                parts[i] = seg
            out.append('"'.join(parts))
        new = DECL.sub('static final Logger LOGGER', '\n'.join(out))
        if crlf:
            new = new.replace('\n', '\r\n')
        with io.open(p, 'w', encoding='utf-8', newline='') as f:
            f.write(new)
        changed.append(p)

print('renamed files: %d' % len(changed))
print('skipped: %d' % len(skipped))
for p in skipped:
    print('  SKIP %s' % p)
