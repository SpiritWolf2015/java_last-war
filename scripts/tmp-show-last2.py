import io, re
path = r'C:/Users/grubbyguo/AppData/Local/Temp/cs-common4.log'
with io.open(path, encoding='utf-8', errors='replace') as f:
    for line in f:
        if '[WARN]' not in line:
            continue
        m = re.match(r'\[WARN\]\s+(.*?):(\d+):', line.strip())
        if not m:
            continue
        src = io.open(m.group(1), encoding='utf-8', errors='replace').read().replace('\r\n', '\n').split('\n')
        ln = int(m.group(2))
        print('%s:%d len=%d' % (m.group(1).split('common\\')[-1], ln, len(src[ln-1].rstrip())))
        for i in range(max(0, ln-2), min(len(src), ln+2)):
            print('   %d| %s' % (i+1, src[i][:140]))
        print()
