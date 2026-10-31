import io, re
han = re.compile(r'[\u4e00-\u9fff]')
minus = plus = 0
with io.open(r'C:/Users/grubbyguo/AppData/Local/Temp/fmt-common.diff', encoding='utf-8', errors='replace') as f:
    for line in f:
        if line.startswith('-') and not line.startswith('---'):
            minus += len(han.findall(line))
        elif line.startswith('+') and not line.startswith('+++'):
            plus += len(han.findall(line))
print('中文字符数  删除行: %d  新增行: %d  差: %d' % (minus, plus, minus - plus))
