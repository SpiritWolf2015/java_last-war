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

基线格式（每行，# 开头为注释）：
    <模块>/<相对 src/main/java 的路径>|battle|tcpsession|process|<allowed_apis 逗号分隔>|<reason>

用法：
    python scripts/ci/check_thread_ownership_no_lock.py
    python scripts/ci/check_thread_ownership_no_lock.py --root <仓库根>
    python scripts/ci/check_thread_ownership_no_lock.py --self-test
"""
from __future__ import annotations

import argparse
import io
import os
import re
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


def main() -> int:
    parser = argparse.ArgumentParser(description="检查三作用域业务运行态零额外加锁")
    parser.add_argument("--root", default=None, help="扫描根目录，默认取本脚本所在仓库根")
    parser.add_argument("--self-test", action="store_true", help="跑迷你仓库六类真红")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2
    if args.self_test:
        return run_self_test()

    entries = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    if run_self_test() != 0:
        return 1
    violations, used, scanned = scan(root, entries)
    for line in violations:
        print(line, file=sys.stderr)
    print("thread-ownership: scanned=%d modules=%d allowlist=%d used=%d violations=%d stale=%d"
          % (scanned, len(MODULES), len(entries), len(used), len(violations),
             sum(1 for x in violations if x.startswith("STALE"))))
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
