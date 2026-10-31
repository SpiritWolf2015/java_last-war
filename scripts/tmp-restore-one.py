import subprocess
p = 'common/src/main/java/com/gzc/just/play/last/war/common/scanner/MessageHandlerScanner.java'
orig = subprocess.run(['git', 'show', 'HEAD:' + p], capture_output=True).stdout
open(p, 'wb').write(orig)
print('restored %s' % p)
src = orig.decode('utf-8', errors='replace').replace('\r\n', '\n').split('\n')
for i, line in enumerate(src):
    if len(line) > 120:
        print('%d| len=%d | %s' % (i+1, len(line), line[:150]))
