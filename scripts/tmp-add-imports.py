import io
BASE = 'common/src/main/java/com/gzc/just/play/last/war/common/'
ADD = {
 'handler/VirtualThreadNettyServer.java': ['io.netty.channel.EventLoopGroup', 'io.netty.channel.SimpleChannelInboundHandler'],
 'connection/ServerConnectionManager.java': ['java.util.concurrent.ScheduledFuture', 'io.netty.channel.EventLoopGroup', 'io.netty.channel.SimpleChannelInboundHandler'],
 'share/persistence/BaseEntity.java': ['jakarta.persistence.PrePersist', 'jakarta.persistence.PreUpdate'],
}
for rel, imps in ADD.items():
    p = BASE + rel
    with io.open(p, encoding='utf-8', newline='') as f:
        text = f.read()
    crlf = '\r\n' in text
    lines = text.replace('\r\n', '\n').split('\n')
    existing = set(l[7:].rstrip(';').strip() for l in lines if l.startswith('import '))
    to_add = [i for i in imps if i not in existing]
    last = -1
    for i, l in enumerate(lines):
        if l.startswith('import '):
            last = i
    lines[last+1:last+1] = ['import %s;' % i for i in to_add]
    new = '\n'.join(lines)
    if crlf:
        new = new.replace('\n', '\r\n')
    with io.open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(new)
    print('%s: +%d' % (rel.split('/')[-1], len(to_add)))
