import subprocess
p = 'common/src/main/java/com/gzc/just/play/last/war/common/serializer/MessageDeserializerRegistry.java'
orig = subprocess.run(['git', 'show', 'HEAD:' + p], capture_output=True).stdout
open(p, 'wb').write(orig)
src = orig.decode('utf-8', errors='replace').replace('\r\n', '\n').split('\n')
print('restored, 超长行:')
for i, line in enumerate(src):
    if len(line) > 120:
        print('%d| %s' % (i+1, line[:160]))
