import io, re
BASE = 'common/src/main/java/com/gzc/just/play/last/war/common/'
EDITS = [
 ('auth/InMemoryGateTokenService.java', 'tokensByUser', 'TOKENS_BY_USER'),
 ('auth/InMemoryGateTokenService.java', 'usernamesBySession', 'USERNAMES_BY_SESSION'),
 ('message/MessageDeserializerFactory.java', 'deserializers', 'DESERIALIZERS'),
 ('message/SerializerFactory.java', 'serializers', 'SERIALIZERS'),
 ('serializer/MessageDeserializerFactory.java', 'factories', 'FACTORIES'),
 ('share/communication/GameEventHandlerRegistry.java', 'handlers', 'HANDLERS'),
 ('share/communication/MessageHandlerRegistry.java', 'handlers', 'HANDLERS'),
]
for rel, old, new in EDITS:
    p = BASE + rel
    with io.open(p, encoding='utf-8', newline='') as f:
        text = f.read()
    crlf = '\r\n' in text
    t = text.replace('\r\n', '\n')
    new_text = re.sub(r'\b%s\b' % old, new, t)
    if crlf:
        new_text = new_text.replace('\n', '\r\n')
    with io.open(p, 'w', encoding='utf-8', newline='') as f:
        f.write(new_text)
    print('%s: %s -> %s' % (rel.split('/')[-1], old, new))
