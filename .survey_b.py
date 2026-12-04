import collections
import io
import os
import re

ROOT = 'c:/lastWar/Server_2015021/java_last-war/'
SS = ROOT + 'scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/'
BS = SS + 'battle/manager/BattleSession.java'
CS = SS + 'battle/world/BattleUnitCapabilitySource.java'


def read(p):
    return io.open(p, encoding='utf-8', newline='').read()


# ---- 1. BattleSession 方法形态 ----
s = read(BS)
lines = s.split('\n')
pure = 0
complex_methods = []
cur = None
body = []
for l in lines:
    m = re.match(r'^    public [\w<>\[\],.?\s]+?\s+(\w+)\s*\(', l)
    if m:
        cur = m.group(1)
        body = []
        continue
    if cur and l.startswith('    }'):
        stmts = [x.strip() for x in body
                 if x.strip() and not x.strip().startswith(('//', '*', '/*'))]
        if stmts and all(re.match(r'^(return )?\w+\.\w+\(.*\);$', x) for x in stmts):
            pure += 1
        else:
            complex_methods.append((cur, len(stmts)))
        cur = None
        continue
    if cur:
        body.append(l)

print('=== 1. BattleSession ===')
print('public methods:', len(re.findall(r'^    public [\w<>\[\],.?\s]+?\s+\w+\s*\(', s, re.M)))
print('pure-delegation methods:', pure)
print('complex-body methods:', len(complex_methods))
print('gateHelper. occurrences:', s.count('gateHelper.'))
print('guardVoid occurrences:', s.count('gateHelper.guardVoid('))
prefixes = collections.Counter(re.findall(r'\b([a-z]\w*)\.\w+\(', s))
print('delegate prefixes (top 18):', prefixes.most_common(18))
print('complex methods (first 25):', complex_methods[:25])

# ---- 2. BattleUnitCapabilitySource ----
c = read(CS)
print()
print('=== 2. BattleUnitCapabilitySource ===')
print('lines:', len(c.split('\n')))
print('@Override methods:', c.count('    @Override'))
print('delegates to session:', len(re.findall(r'session\.\w+\(', c)))
print('effective lines (approx):',
      sum(1 for l in c.split('\n') if l.strip() and not l.strip().startswith(('//', '*', '/*', 'import', 'package'))))

# ---- 3. GameUnit 对象图 ----
print()
print('=== 3. GameUnit object graph ===')
for rel in ['gameobject/unit/GameUnit.java', 'gameobject/unit/Hero.java',
            'gameobject/unit/NPC.java', 'gameobject/factory/BattleNpc.java',
            'gameobject/factory/BattleUnitFactory.java', 'gameobject/unit/GameUnitUtils.java']:
    t = read(SS + rel)
    hits = [l.strip() for l in t.split('\n') if 'BattleUnitContext' in l]
    print(' ', rel.split('/')[-1], '->', len(hits), 'BattleUnitContext refs;', hits[:2])

# ---- 4. typed getter 调用面（全库） ----
print()
print('=== 4. GameUnitUtils typed getter usage (whole repo) ===')
getter_use = collections.Counter()
files_with = set()
for dp, dn, fn in os.walk(ROOT + 'scene-server/src'):
    for f in fn:
        if not f.endswith('.java'):
            continue
        p = os.path.join(dp, f)
        t = read(p)
        for g in re.findall(r'GameUnitUtils\.(\w+)\(', t):
            getter_use[g] += 1
            files_with.add(p)
print('total call sites:', sum(getter_use.values()), 'in', len(files_with), 'files')
print('by getter:', getter_use.most_common())
# 生产 vs 测试
prod = 0
test = 0
for dp, dn, fn in os.walk(ROOT + 'scene-server/src'):
    for f in fn:
        if not f.endswith('.java'):
            continue
        p = os.path.join(dp, f)
        n = len(re.findall(r'GameUnitUtils\.\w+\(', read(p)))
        if '/src/test/' in p.replace(chr(92), '/'):
            test += n
        else:
            prod += n
print('production:', prod, ' test:', test)

# ---- 5. GuideBattleSession 覆写 ----
print()
print('=== 5. GuideBattleSession overrides ===')
g = read(SS + 'battle/manager/GuideBattleSession.java')
ov = []
ls = g.split('\n')
for i, l in enumerate(ls):
    if l.strip() == '@Override' and i + 1 < len(ls):
        m = re.search(r'\b(\w+)\s*\(', ls[i + 1])
        if m:
            ov.append(m.group(1))
print('overrides:', ov)

# ---- 6. 生产代码 BattleSession 具体类型契约方法调用（近似） ----
print()
print('=== 6. production refs to BattleSession as concrete type ===')
prod_files = []
for dp, dn, fn in os.walk(SS):
    for f in fn:
        if f.endswith('.java'):
            prod_files.append(os.path.join(dp, f))
concrete = collections.Counter()
for p in prod_files:
    t = read(p)
    if 'BattleSession' not in t:
        continue
    for m in re.findall(r'\b(?:session|battleSession|root|bs)\.(\w+)\(', t):
        concrete[m] += 1
print('distinct method names called on session-ish vars:', len(concrete))
print('top 25:', concrete.most_common(25))
