#!/usr/bin/env python3
"""三作用域线程归属零额外加锁门禁（change enforce-thread-ownership-no-lock）。

依据 C++ 三层线程模型：进程级（全局 actor）、TCP 会话级（每连接虚拟线程）、
战斗内（每 battle 一个 actor 虚拟线程），每个作用域内的业务运行态都由唯一 owner
线程串行访问、SHALL NOT 使用额外并发保护；跨线程 SHALL 只经并发队列投递命令消息
（框架 command 通道），不得共享可变对象。

做法：扫描 8 个模块 src/main/java 全部 .java，命中违规 API 的文件 SHALL 在
thread_ownership_allowlist.txt 基线里登记，且其命中的 API 集合 SHALL 是条目
allowed_apis 的子集、scope SHALL 与实测一致；基线条目已无违规 API 报 STALE 强制
销项。这样新增并发保护默认被拦，且基线不会变成永久后门。

另做「契约作用域交叉校验」：直接 implements 三套作用域契约（InBattle* / Process* /
TcpSession*）的实现类，其契约族作用域 SHALL 与 scope_of() 按模块 + 包路径判定的
作用域一致，堵住「声明 InBattleDao 却落在 config/ 被判 process、并发保护由
process 基线放行」这类脱节。存量错位登记在 thread_ownership_contract_scope_allowlist.txt，
条目只减不增、STALE 强制销项，且相对 origin/main 有变更的文件一律 CHANGED 阻断。

基线格式（每行，# 开头为注释）：
    <模块>/<相对 src/main/java 的路径>|battle|tcpsession|process|<allowed_apis 逗号分隔>|<reason>
契约作用域交叉校验基线格式：
    <模块>/<相对 src/main/java 的路径> # <reason>

用法：
    python scripts/ci/check_thread_ownership_no_lock.py
    python scripts/ci/check_thread_ownership_no_lock.py --root <仓库根>
    python scripts/ci/check_thread_ownership_no_lock.py --self-test
    python scripts/ci/check_thread_ownership_no_lock.py --generate-allowlist
"""
from __future__ import annotations

import argparse
import io
import os
import re
import subprocess
import sys
import tempfile
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
# os.walk 起点已是 <mod>/src/main/java，其中的 target 是业务包名
# （如 sceneserver/battle/target 仇恨目标选择），不是模块根 target/ 构建产物，
# 故不排除；构建产物根本不在遍历范围内。
EXCLUDE_DIRS = {"generated-sources", "__pycache__"}
SCOPES = {"battle", "tcpsession", "process"}
ALLOWLIST_NAME = "thread_ownership_allowlist.txt"
CONTRACT_SCOPE_ALLOWLIST_NAME = "thread_ownership_contract_scope_allowlist.txt"
CS_ALLOWLIST_HEADER = (
    "# 契约作用域交叉校验存量豁免清单（check_thread_ownership_no_lock.py 第 3 步）。\n"
    "# 每行一个 rel_key（<模块>/<相对 src/main/java 的路径>）；# 之后是理由。\n"
    "# 仅登记存量「契约族作用域与包路径判定作用域错位」；条目只减不增，STALE 强制销项。\n"
    "# 相对 origin/main 有变更的文件一律 CHANGED 阻断，SHALL 对齐契约声明后销项。\n")

# 三套作用域契约，共 12 个空标记接口；与 check_di_contract_coverage.py 口径一致。
CONTRACT_RE = re.compile(r"\b(Process|TcpSession|InBattle)(Controller|Service|Dao|Pojo)\b")
SCOPE_OF_FAMILY = {"Process": "process", "TcpSession": "tcpsession", "InBattle": "battle"}
IMPLEMENTS_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_DECL_RE = re.compile(
    r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")

# 违规的并发保护 API（业务运行态 SHALL NOT 出现）。
# 只匹配「代码使用」，import 行与注释/字符串会被剔除，避免误报。
API_PATTERN = re.compile(
    r"\bsynchronized\b"
    r"|\bvolatile\b"
    r"|\.wait\(\)|\.notify\(\)|\.notifyAll\(\)"
    r"|Collections\.synchronized\w*\(|\bsynchronized(?:Map|List|Set|Collection)\b"
    r"|\bReentrantLock\b|\bReentrantReadWriteLock\b|\bReadWriteLock\b|\bStampedLock\b"
    r"|\.lock\(\)|\.unlock\(\)"
    r"|\bAtomic\w+\b"
    r"|\bConcurrentHashMap\b|\bConcurrentLinkedQueue\b|\bConcurrentLinkedDeque\b"
    r"|\bCopyOnWriteArrayList\b|\bCopyOnWriteArraySet\b"
    r"|\bnewKeySet\("
    r"|\bCountDownLatch\b|\bSemaphore\b|\bCyclicBarrier\b|\bPhaser\b"
)
STR_LIT = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')

BATTLE_PKGS = ("/sceneserver/battle/", "/sceneserver/system/", "/sceneserver/sight/",
               "/sceneserver/effect/", "/sceneserver/skill/", "/sceneserver/buff/",
               "/sceneserver/damage/", "/sceneserver/passive/", "/sceneserver/ai/",
               "/sceneserver/combat/", "/sceneserver/heartbeat/", "/sceneserver/processor/")
SESSION_MARKERS = ("/tcpsession/", "ServerSession.java", "ClientSession.java",
                   "VirtualThreadPerClientHandler", "/session/")


def scope_of(mod: str, rel_in_src: str) -> str:
    """按模块与包路径判定作用域；SHALL NOT 用裸 '/battle/' 子串推断。"""
    if mod == "scene-server":
        return "battle" if any(x in rel_in_src for x in BATTLE_PKGS) else "process"
    if mod == "common":
        return "tcpsession" if any(x in rel_in_src for x in SESSION_MARKERS) else "process"
    return "process"


def code_hits(path: Path):
    """返回命中的违规 API 名称集合；剔除 import / 注释 / 字符串。"""
    text = io.open(path, encoding="utf-8", errors="replace").read().replace("\r\n", "\n")
    apis = set()
    in_block = False
    for raw in text.split("\n"):
        line = raw
        if in_block:
            if "*/" in line:
                line = line.split("*/", 1)[1]
                in_block = False
            else:
                continue
        while "/*" in line:
            before, _, rest = line.partition("/*")
            if "*/" in rest:
                line = before + rest.split("*/", 1)[1]
            else:
                line = before
                in_block = True
                break
        line = line.split("//", 1)[0]
        line = STR_LIT.sub('""', line)
        if line.strip().startswith("import "):
            continue
        m = API_PATTERN.search(line)
        if m:
            apis.add(m.group(0))
    return apis


def load_allowlist(path: Path) -> dict:
    """解析基线：rel_key -> {scope, apis:set, reason}。"""
    result = {}
    if not path.is_file():
        return result
    for line in io.open(path, encoding="utf-8").read().splitlines():
        item = line.split("#", 1)[0].strip()
        if not item:
            continue
        parts = item.split("|")
        if len(parts) != 4:
            raise ValueError("bad allowlist line: %s" % line)
        rel_key, scope, apis, reason = parts
        if scope not in SCOPES:
            raise ValueError("bad scope in allowlist: %s" % line)
        result[rel_key] = {"scope": scope,
                           "apis": {a for a in apis.split(",") if a},
                           "reason": reason}
    return result


def java_files(root: Path):
    """产出 (rel_key, scope, path)。"""
    for mod in MODULES:
        src = root / mod / "src/main/java"
        if not src.is_dir():
            continue
        for dirpath, dirnames, filenames in os.walk(src):
            dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
            for name in filenames:
                if not name.endswith(".java"):
                    continue
                p = Path(dirpath) / name
                rel_in_src = p.relative_to(src).as_posix()
                yield mod + "/" + rel_in_src, scope_of(mod, rel_in_src), p


def scan(root: Path, entries: dict):
    """执行一次扫描，返回 (violations, used, scanned)。"""
    violations = []
    used = set()
    scanned = 0
    for rel_key, scope, path in java_files(root):
        scanned += 1
        apis = code_hits(path)
        if not apis:
            continue
        entry = entries.get(rel_key)
        if entry is None:
            violations.append("VIOLATION MISSING %s 未登记的并发保护 API %s；"
                              "SHALL 走 command 通道收口，SHALL NOT 扩基线"
                              % (rel_key, ",".join(sorted(apis))))
            continue
        used.add(rel_key)
        undeclared = apis - entry["apis"]
        if undeclared:
            violations.append("VIOLATION UNDECLARED_API %s 新增未登记 API %s（基线仅登记 %s）"
                              % (rel_key, ",".join(sorted(undeclared)),
                                 ",".join(sorted(entry["apis"]))))
        if entry["scope"] != scope:
            violations.append("VIOLATION SCOPE_MISMATCH %s declared=%s measured=%s"
                              % (rel_key, entry["scope"], scope))
    for rel_key in sorted(set(entries) - used):
        violations.append("STALE %s 已不含登记的并发保护 API，SHALL 从基线销项" % rel_key)
    return violations, used, scanned


def write_allowlist(path: Path, lines) -> None:
    io.open(str(path), "w", encoding="utf-8", newline="\n").write("\n".join(lines) + "\n")


def run_self_test() -> int:
    """六类真红：新增违规 / 未登记 API / scope 不符 / STALE / 命令队列合法 / 恢复 GREEN。"""
    results = []
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        ci = root / "scripts/ci"
        ci.mkdir(parents=True)
        allow_path = ci / ALLOWLIST_NAME
        src = root / "central-server/src/main/java/com/x"
        src.mkdir(parents=True)
        battle = root / "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle"
        battle.mkdir(parents=True)

        biz = src / "Biz.java"
        queue = src / "CmdQueue.java"
        bz = battle / "Biz.java"
        biz.write_text("class Biz { private final Map<Integer,Integer> m = new ConcurrentHashMap<>(); }\n",
                       encoding="utf-8")
        queue.write_text("class CmdQueue { private final ConcurrentLinkedQueue<Runnable> q = "
                         "new ConcurrentLinkedQueue<>(); }\n", encoding="utf-8")
        bz.write_text("class Biz { private long n = new AtomicLong(0).get(); }\n", encoding="utf-8")

        base = [
            "central-server/com/x/Biz.java|process|ConcurrentHashMap|business state",
            "central-server/com/x/CmdQueue.java|process|ConcurrentLinkedQueue|command queue boundary",
            "scene-server/com/gzc/just/play/last/war/sceneserver/battle/Biz.java|battle|AtomicLong|id sequence",
        ]
        write_allowlist(allow_path, base)
        entries = load_allowlist(allow_path)
        v, used, n = scan(root, entries)
        results.append(("BASELINE_GREEN", not v and n == 3, v))

        # CASE 1：新增文件不在基线
        extra = src / "Extra.java"
        extra.write_text("class Extra { volatile int x; }\n", encoding="utf-8")
        v1, _, _ = scan(root, entries)
        results.append(("MISSING", any(x.startswith("VIOLATION MISSING") for x in v1), v1))
        extra.unlink()

        # CASE 2：基线文件命中未登记 API
        biz.write_text("class Biz { volatile int x; private final Map<Integer,Integer> m = "
                       "new ConcurrentHashMap<>(); }\n", encoding="utf-8")
        v2, _, _ = scan(root, entries)
        results.append(("UNDECLARED_API", any(x.startswith("VIOLATION UNDECLARED_API") for x in v2), v2))
        biz.write_text("class Biz { private final Map<Integer,Integer> m = new ConcurrentHashMap<>(); }\n",
                       encoding="utf-8")

        # CASE 3：scope 不符
        write_allowlist(allow_path, [
            "central-server/com/x/Biz.java|tcpsession|ConcurrentHashMap|business state",
            "central-server/com/x/CmdQueue.java|process|ConcurrentLinkedQueue|command queue boundary",
            "scene-server/com/gzc/just/play/last/war/sceneserver/battle/Biz.java|battle|AtomicLong|id sequence",
        ])
        v3, _, _ = scan(root, load_allowlist(allow_path))
        results.append(("SCOPE_MISMATCH", any(x.startswith("VIOLATION SCOPE_MISMATCH") for x in v3), v3))

        # CASE 4：STALE 销项
        write_allowlist(allow_path, base + ["central-server/com/x/Gone.java|process|AtomicLong|stale"])
        v4, _, _ = scan(root, load_allowlist(allow_path))
        results.append(("STALE", any(x.startswith("STALE") for x in v4), v4))

        # CASE 5：命令队列合法（基线登记）
        write_allowlist(allow_path, base)
        v5, used5, _ = scan(root, load_allowlist(allow_path))
        results.append(("COMMAND_QUEUE_LEGAL", not v5 and "central-server/com/x/CmdQueue.java" in used5, v5))

        # CASE 6：恢复 GREEN
        v6, used6, n6 = scan(root, load_allowlist(allow_path))
        results.append(("RESTORED_GREEN", not v6 and len(used6) == 3 and n6 == 3, v6))

    failed = 0
    for name, ok, detail in results:
        print("SELFTEST %-24s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
            for line in detail[:5]:
                print("    " + line, file=sys.stderr)
    print("thread-ownership-self-test: cases=%d failed=%d" % (len(results), failed))
    return 1 if failed else 0


# ==================== 契约作用域交叉校验 ====================

def strip_comments(source: str) -> str:
    """剔除块注释与行注释，避免 Javadoc 里的契约字样造成误判。"""
    source = re.sub(r"/\*[\s\S]*?\*/", "", source)
    return re.sub(r"//[^\n]*", "", source)


def contract_scope_declarations(root: Path):
    """产出 (rel_key, scope, families)：直接 implements 三套契约的实现类。

    契约族作用域按「声明即纳入」判定；继承基类契约的子类不直接声明，
    由 check_di_contract_coverage.py 的 inherited_contract 覆盖，此处不纳入。
    """
    for rel_key, scope, path in java_files(root):
        code = strip_comments(io.open(path, encoding="utf-8", errors="replace").read())
        decl = CLASS_DECL_RE.search(code)
        if decl and decl.group(1) == "interface":
            continue
        match = IMPLEMENTS_RE.search(code)
        if not match:
            continue
        families = {SCOPE_OF_FAMILY[m.group(1)] for m in CONTRACT_RE.finditer(match.group(1))}
        if families:
            yield rel_key, scope, families


def load_cs_allowlist(path: Path) -> dict:
    """解析交叉校验基线：rel_key -> reason。"""
    result = {}
    if not path.is_file():
        return result
    for line in io.open(path, encoding="utf-8").read().splitlines():
        item = line.split("#", 1)[0].strip()
        if item:
            result[item] = line.partition("#")[2].strip()
    return result


def write_cs_allowlist(path: Path, violating: dict) -> None:
    """只写可登记基线的错位；多族互斥是硬违规，SHALL NOT 进基线。"""
    lines = [CS_ALLOWLIST_HEADER]
    for rel_key in sorted(violating):
        lines.append("%s # %s\n" % (rel_key, violating[rel_key]))
    io.open(str(path), "w", encoding="utf-8", newline="\n").write("".join(lines))


def changed_java_rel_keys(root: Path) -> set:
    """相对 origin/main 变更的 Java 文件，转成与 java_files() 一致的 rel_key。"""
    try:
        result = subprocess.run(
            ["git", "diff", "--name-only", "origin/main", "--", "*.java"],
            cwd=str(root), capture_output=True, text=True, check=False)
    except OSError:
        return set()
    if result.returncode != 0:
        return set()
    keys = set()
    for line in result.stdout.splitlines():
        line = line.strip()
        for mod in MODULES:
            prefix = mod + "/src/main/java/"
            if line.startswith(prefix):
                keys.add(mod + "/" + line[len(prefix):])
                break
    return keys


def contract_scope_check(root: Path, allowlist: dict, changed: set):
    """返回 (violations, violating, declared)；violating 仅含可登记基线的错位。"""
    violations = []
    violating = {}
    declared = 0
    for rel_key, scope, families in contract_scope_declarations(root):
        declared += 1
        if len(families) > 1:
            reason = "declared=%s measured=%s" % (",".join(sorted(families)), scope)
            violations.append("VIOLATION CONTRACT_SCOPE_MULTI_FAMILY %s %s；"
                              "三套契约族作用域互斥，SHALL NOT 登记基线放行"
                              % (rel_key, reason))
            continue
        declared_scope = next(iter(families))
        if declared_scope == scope:
            continue
        reason = "declared=%s measured=%s" % (declared_scope, scope)
        violating[rel_key] = reason
        if rel_key not in allowlist:
            violations.append("VIOLATION CONTRACT_SCOPE_MISMATCH %s %s；"
                              "SHALL 对齐契约声明与包路径作用域，SHALL NOT 扩基线"
                              % (rel_key, reason))
        elif rel_key in changed and "adapter" not in allowlist.get(rel_key, ""):
            # 调用方适配期条目（reason 含 adapter）允许仅适配性改动，SHALL NOT 借此销项。
            violations.append("VIOLATION CONTRACT_SCOPE_CHANGED %s %s；"
                              "文件相对 origin/main 有变更，SHALL 对齐契约声明并销项"
                              % (rel_key, reason))
    for rel_key in sorted(set(allowlist) - set(violating)):
        violations.append("STALE %s 契约作用域已合规或文件不存在，SHALL 从 %s 销项"
                          % (rel_key, CONTRACT_SCOPE_ALLOWLIST_NAME))
    return violations, violating, declared


def run_contract_scope_self_test() -> int:
    """八类真红：一致合规 / 错位被抓 / 多族硬违规 / 基线放行 / CHANGED 阻断 /
    STALE 销项 / 契约声明驱动真红 / 恢复 GREEN。"""
    results = []
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        battle = root / "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle"
        cfg = root / "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/config"
        battle.mkdir(parents=True)
        cfg.mkdir(parents=True)
        good = battle / "GoodDao.java"
        bad = cfg / "BadDao.java"
        good.write_text("public class GoodDao implements InBattleDao { }\n", encoding="utf-8")
        bad.write_text("public class BadDao implements InBattleDao { }\n", encoding="utf-8")
        (cfg / "MultiDao.java").write_text(
            "public class MultiDao implements InBattleDao, ProcessService { }\n", encoding="utf-8")
        (cfg / "SomeContract.java").write_text("public interface SomeContract { }\n", encoding="utf-8")
        ci = root / "scripts/ci"
        ci.mkdir(parents=True)
        allow_path = ci / CONTRACT_SCOPE_ALLOWLIST_NAME
        good_key = "scene-server/com/gzc/just/play/last/war/sceneserver/battle/GoodDao.java"
        bad_key = "scene-server/com/gzc/just/play/last/war/sceneserver/config/BadDao.java"
        multi_key = "scene-server/com/gzc/just/play/last/war/sceneserver/config/MultiDao.java"

        v1, violating1, declared1 = contract_scope_check(root, {}, set())
        results.append(("CS_DECLARATIONS", declared1 == 3,
                        "interface 与未声明契约的类 SHALL NOT 纳入，直接声明数 SHALL 为 3"))
        results.append(("CS_COMPLIANT", good_key not in violating1 and
                        not any(good_key in x for x in v1),
                        "battle/ 下声明 InBattleDao SHALL 合规"))
        results.append(("CS_MISMATCH", any("CONTRACT_SCOPE_MISMATCH" in x and bad_key in x
                                           for x in v1),
                        "config/ 下声明 InBattleDao SHALL 报错位（真红：去掉判据即 FAIL）"))
        results.append(("CS_MULTI_FAMILY_HARD",
                        any("CONTRACT_SCOPE_MULTI_FAMILY" in x and multi_key in x for x in v1)
                        and multi_key not in violating1,
                        "声明两个契约族 SHALL 硬违规且 SHALL NOT 进可登记集合"))

        write_cs_allowlist(allow_path, violating1)
        v2, _, _ = contract_scope_check(root, load_cs_allowlist(allow_path), set())
        results.append(("CS_ALLOWLISTED",
                        not any(bad_key in x for x in v2)
                        and any("CONTRACT_SCOPE_MULTI_FAMILY" in x for x in v2),
                        "基线放行存量错位，但多族硬违规仍 SHALL 报出"))
        v3, _, _ = contract_scope_check(root, load_cs_allowlist(allow_path), {bad_key})
        results.append(("CS_CHANGED_BLOCKED",
                        any("CONTRACT_SCOPE_CHANGED" in x and bad_key in x for x in v3),
                        "改动过的存量错位 SHALL 阻断销项进度"))
        allow_path.write_text(CS_ALLOWLIST_HEADER + bad_key
                              + " # declared=battle measured=process | adapter: 3.1\n", encoding="utf-8")
        v_adapter, _, _ = contract_scope_check(root, load_cs_allowlist(allow_path), {bad_key})
        results.append(("CS_ADAPTER_CHANGED_GREEN",
                        not any("CONTRACT_SCOPE_CHANGED" in x for x in v_adapter),
                        "调用方适配期标记 SHALL 允许仅适配性改动，SHALL NOT 借此销项"))
        allow_path.write_text(CS_ALLOWLIST_HEADER + bad_key + " # declared=battle measured=process\n"
                              + "scene-server/Gone.java # stale\n", encoding="utf-8")
        v4, _, _ = contract_scope_check(root, load_cs_allowlist(allow_path), set())
        results.append(("CS_STALE", any(x.startswith("STALE scene-server/Gone.java") for x in v4),
                        "已合规 / 不存在的基线条目 SHALL 报 STALE"))

        good.write_text("public class GoodDao implements ProcessDao { }\n", encoding="utf-8")
        v5, violating5, _ = contract_scope_check(root, load_cs_allowlist(allow_path), set())
        results.append(("CS_DECLARATION_DRIVEN", good_key in violating5 and
                        any("CONTRACT_SCOPE_MISMATCH" in x and good_key in x for x in v5),
                        "改契约族 SHALL 立刻由合规变错位（判据由契约声明驱动）"))
        good.write_text("public class GoodDao implements InBattleDao { }\n", encoding="utf-8")
        allow_path.write_text(CS_ALLOWLIST_HEADER + bad_key + " # declared=battle measured=process\n",
                              encoding="utf-8")
        v6, _, _ = contract_scope_check(root, load_cs_allowlist(allow_path), set())
        results.append(("CS_RESTORED_GREEN",
                        not any(x.startswith("VIOLATION CONTRACT_SCOPE_MISMATCH") or
                                x.startswith("STALE") for x in v6),
                        "恢复契约声明与基线后 SHALL 回到 GREEN"))

    failed = 0
    for name, ok, hint in results:
        print("SELFTEST %-24s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
            print("    " + hint, file=sys.stderr)
    print("contract-scope-self-test: cases=%d failed=%d" % (len(results), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="检查三作用域业务运行态零额外加锁")
    parser.add_argument("--root", default=None, help="扫描根目录，默认取本脚本所在仓库根")
    parser.add_argument("--self-test", action="store_true", help="跑两组迷你仓库真红")
    parser.add_argument("--generate-allowlist", action="store_true",
                        help="把当前可登记的契约作用域错位写进基线")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2
    cs_allow_path = root / "scripts/ci" / CONTRACT_SCOPE_ALLOWLIST_NAME
    if args.generate_allowlist:
        _, violating, declared = contract_scope_check(root, {}, set())
        write_cs_allowlist(cs_allow_path, violating)
        print("contract-scope: declared=%d allowlist written with %d entries"
              % (declared, len(violating)))
        return 0
    if args.self_test:
        return 1 if (run_self_test() != 0 or run_contract_scope_self_test() != 0) else 0

    entries = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    if run_self_test() != 0 or run_contract_scope_self_test() != 0:
        return 1
    violations, used, scanned = scan(root, entries)
    cs_allowlist = load_cs_allowlist(cs_allow_path)
    cs_violations, _, cs_declared = contract_scope_check(
        root, cs_allowlist, changed_java_rel_keys(root))
    violations.extend(cs_violations)
    for line in violations:
        print(line, file=sys.stderr)
    print("thread-ownership: scanned=%d modules=%d allowlist=%d used=%d violations=%d stale=%d"
          % (scanned, len(MODULES), len(entries), len(used), len(violations),
             sum(1 for x in violations if x.startswith("STALE"))))
    print("contract-scope: declared=%d allowlist=%d violations=%d"
          % (cs_declared, len(cs_allowlist), len(cs_violations)))
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
