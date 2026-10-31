import io, re
BASE = 'common/src/main/java/com/gzc/just/play/last/war/common/'
FILES = [
 'share/cache/CacheableRepositoryImpl.java',
 'share/data/DataAccessService.java',
 'share/data/impl/SQLiteDataAccessService.java',
 'share/data/RepositoryFactory.java',
 'share/persistence/BaseRepositoryImpl.java',
]

def process_segment(seg):
    pos = seg.find('//')
    if pos >= 0:
        return re.sub(r'\bID\b', 'I', seg[:pos]) + seg[pos:]
    return re.sub(r'\bID\b', 'I', seg)

total = 0
for rel in FILES:
    p = BASE + rel
    with io.open(p, encoding='utf-8', newline='') as f:
        text = f.read()
    crlf = '\r\n' in text
    lines = text.replace('\r\n', '\n').split('\n')
    out = []
    n = 0
    for line in lines:
        s = line.strip()
        if s.startswith('*') or s.startswith('//') or s.startswith('/*'):
            out.append(line)
            continue
        parts = line.split('"')
        for i in range(0, len(parts), 2):
            parts[i] = process_segment(parts[i])
        new_line = '"'.join(parts)
        if new_line != line:
            n += 1
        out.append(new_line)
    new = '\n'.join(out)
    if crlf:
        new = new.replace('\n', '\r\n')
    with io.open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(new)
    print('%s: %d lines changed' % (rel.split('/')[-1], n))
    total += n
print('total lines: %d' % total)
