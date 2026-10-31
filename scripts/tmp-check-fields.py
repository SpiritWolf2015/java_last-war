import io, re
BASE = 'common/src/main/java/com/gzc/just/play/last/war/common/'
TARGETS = [
 ('auth/InMemoryGateTokenService.java', 'tokensByUser'),
 ('auth/InMemoryGateTokenService.java', 'usernamesBySession'),
 ('message/MessageDeserializerFactory.java', 'deserializers'),
 ('message/SerializerFactory.java', 'serializers'),
 ('serializer/MessageDeserializerFactory.java', 'factories'),
 ('share/communication/GameEventHandlerRegistry.java', 'handlers'),
 ('share/communication/MessageHandlerRegistry.java', 'handlers'),
]
for rel, name in TARGETS:
    p = BASE + rel
    src = io.open(p, encoding='utf-8', errors='replace').read().replace('\r\n', '\n').split('\n')
    print('==== %s :: %s' % (rel.split('/')[-1], name))
    for i, line in enumerate(src):
        if re.search(r'\b%s\b' % name, line):
            print('  %d| %s' % (i+1, line.strip()[:110]))
