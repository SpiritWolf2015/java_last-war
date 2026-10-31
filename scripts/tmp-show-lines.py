import io
targets = [
 ('common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadNettyServer.java', [74, 75, 399]),
 ('common/src/main/java/com/gzc/just/play/last/war/common/connection/ServerConnectionManager.java', [160, 184, 200, 210, 958]),
 ('common/src/main/java/com/gzc/just/play/last/war/common/share/persistence/BaseEntity.java', [136, 152]),
]
for p, lns in targets:
    src = io.open(p, encoding='utf-8', errors='replace').read().replace('\r\n', '\n').split('\n')
    print('==== %s' % p.split('/')[-1])
    print('  has static final Logger: %s' % ('static final Logger' in '\n'.join(src)))
    for ln in lns:
        print('  %d| %s' % (ln, src[ln-1][:120]))
    # 打印 import 区
    for i, line in enumerate(src[:45]):
        if line.startswith('import '):
            print('  imp| %s' % line[:100])
    print()
