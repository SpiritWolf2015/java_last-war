import io, re
path = r'C:/Users/grubbyguo/AppData/Local/Temp/cs-common3.log'
seen = set()
with io.open(path, encoding='utf-8', errors='replace') as f:
    for line in f:
        if '[WARN]' not in line:
            continue
        m = re.match(r'\[WARN\]\s+(.*?):(\d+)(?::(\d+))?:.*\[([A-Za-z]+)\]$', line.strip())
        if not m:
            continue
        key = (m.group(4), m.group(1), m.group(2))
        if key in seen:
            continue
        seen.add(key)
        src = io.open(m.group(1), encoding='utf-8', errors='replace').read().replace('\r\n', '\n').split('\n')
        ln = int(m.group(2))
        txt = src[ln-1].rstrip()
        print('%s | %s:%s | len=%d | %s' % (m.group(4), m.group(1).split('common\\')[-1], m.group(2), len(txt), txt[:120]))
