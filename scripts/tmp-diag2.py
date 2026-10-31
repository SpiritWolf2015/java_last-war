import io
p1 = 'common/src/main/java/com/gzc/just/play/last/war/common/handler/ThreadedMessageHandlerAdapter.java'
p2 = 'common/src/main/java/com/gzc/just/play/last/war/common/heartbeat/GsToSsHeartbeatHandler.java'
p3 = 'common/src/main/java/com/gzc/just/play/last/war/common/share/performance/VirtualThreadManager.java'
for p, ln in ((p1, 29), (p2, 63), (p3, 100)):
    src = io.open(p, encoding='utf-8', errors='replace').read().replace('\r\n', '\n').split('\n')
    print('==== %s:%d' % (p.split('/')[-1], ln))
    for i in range(max(0, ln-3), min(len(src), ln+2)):
        print('  %d| %s' % (i+1, src[i][:120]))
raw = open(r'C:/Users/grubbyguo/AppData/Local/Temp/cc2.log', 'rb').read().decode('gbk', errors='replace')
seen = set()
for line in raw.split('\n'):
    s = line.strip()
    if s.startswith('符号:') and s not in seen:
        seen.add(s); print(s[:110])
