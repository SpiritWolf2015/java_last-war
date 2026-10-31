import io, re
raw = open(r'C:/Users/grubbyguo/AppData/Local/Temp/cc.log', 'rb').read()
txt = raw.decode('gbk', errors='replace')
seen = set()
for i, line in enumerate(txt.split('\n')):
    if re.search(r'\u7b26\u53f7', line):  # 符号
        s = line.strip()
        if s not in seen:
            seen.add(s)
            print(s[:120])
