import io, re
BASE = 'common/src/main/java/com/gzc/just/play/last/war/common/'
FILES = [
 'share/cache/CacheableRepositoryImpl.java',
 'share/data/DataAccessService.java',
 'share/data/impl/SQLiteDataAccessService.java',
 'share/data/RepositoryFactory.java',
 'share/persistence/BaseRepositoryImpl.java',
]
DECL = re.compile(r'^(public |protected |private )?(abstract |final |static )*(class|interface) \w+<[^>]*\bI\b')
PARAM = ' * @param <I> 实体主键类型（原泛型名 ID，按规范收敛为单字母）'
BLOCK = ['/**', PARAM, ' */']

for rel in FILES:
    p = BASE + rel
    with io.open(p, encoding='utf-8', newline='') as f:
        text = f.read()
    crlf = '\r\n' in text
    lines = text.replace('\r\n', '\n').split('\n')
    out = []
    added = 0
    for i, line in enumerate(lines):
        if DECL.match(line):
            # 向上找紧邻的 Javadoc 结束符
            j = len(out) - 1
            while j >= 0 and out[j].strip() == '':
                j -= 1
            if j >= 0 and out[j].strip() == '*/':
                indent = line[:len(line) - len(line.lstrip())]
                out.insert(j, indent + ' ' + PARAM.strip())
                added += 1
            else:
                indent = line[:len(line) - len(line.lstrip())]
                for b in BLOCK:
                    out.append(indent + b)
                added += 1
        out.append(line)
    new = '\n'.join(out)
    if crlf:
        new = new.replace('\n', '\r\n')
    with io.open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(new)
    print('%s: %d javadoc added' % (rel.split('/')[-1], added))
