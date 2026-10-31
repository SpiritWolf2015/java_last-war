import io
raw = open(r'C:/Users/grubbyguo/AppData/Local/Temp/cc.log', 'rb').read()
try:
    txt = raw.decode('gbk', errors='replace')
except Exception:
    txt = raw.decode('utf-8', errors='replace')
for line in txt.split('\n'):
    if '[ERROR]' in line and '.java' in line:
        print(line.strip()[:160])
