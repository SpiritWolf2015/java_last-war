import io
bad = []
with io.open(r'C:/Users/grubbyguo/AppData/Local/Temp/dd.txt', encoding='utf-8', errors='replace') as f:
    for line in f:
        if not line.startswith('+') or line.startswith('+++'):
            continue
        parts = line.split('"')
        for i in range(1, len(parts), 2):
            if 'LOGGER' in parts[i]:
                bad.append(line.rstrip()[:130])
print('字符串字面量内出现 LOGGER 的行数: %d' % len(bad))
for b in bad[:5]:
    print('  ' + b)
