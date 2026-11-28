import io
import re
import sys
from pathlib import Path

sys.path.insert(0, 'scripts/ci')
from hotswap_common import clean_java

names = set(sys.argv[1:])
root = Path('.').resolve()
mods = ['common', 'scene-server', 'gate-server', 'login-server',
        'central-server', 'balance-server', 'robot-client', 'all-in-one']
paths = []
for mod in mods:
    base = root / mod / 'src/main/java'
    if not base.is_dir():
        continue
    for f in base.rglob('*.java'):
        if f.name in names:
            paths.append(f)
paths.sort()

SW = re.compile(r'\bswitch\s*\(')
for f in paths:
    raw = io.open(f, encoding='utf-8', newline='').read()
    cleaned = clean_java(raw)
    if not SW.search(cleaned):
        continue
    crlf = '\r\n' in raw
    lines = raw.splitlines()
    print('\n=== %s (crlf=%s lines=%d) ==='
          % (f.relative_to(root).as_posix(), crlf, len(lines)))
    for m in SW.finditer(cleaned):
        start_line = cleaned.count('\n', 0, m.start())
        brace = cleaned.find('{', m.end())
        if brace < 0:
            continue
        depth = 0
        end = brace
        for i in range(brace, len(cleaned)):
            if cleaned[i] == '{':
                depth += 1
            elif cleaned[i] == '}':
                depth -= 1
                if depth == 0:
                    end = i
                    break
        end_line = cleaned.count('\n', 0, end)
        print('--- switch @ lines %d..%d ---' % (start_line + 1, end_line + 1))
        for ln in range(start_line, min(end_line + 1, len(lines))):
            print('%4d| %s' % (ln + 1, lines[ln]))
