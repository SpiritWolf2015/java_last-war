#!/usr/bin/env python3
"""跨线程投递门禁：命令 / 消息投递 SHALL 只发生在跨线程边界。

扫描 8 个模块 src/main/java 里 submitCommand / offerCommand / executeInBattle /
executeInProgressBattle 的调用点，只有登记在 cross_thread_dispatch_allowlist.txt
且注明线程归属的文件允许投递。基线只减不增：已无调用点的条目报 STALE 强制销项，
in-battle 条目数由 MAX_KNOWN_IN_BATTLE_ENTRIES 锁定上限，SHALL NOT 靠追加条目放行新增违规。

判据是词法扫描（非完整 Java 解析器）：先去块注释 / 行注释，再按行排除方法声明，
其余带对象前缀或同类内直接调用均计为投递调用点。与 check_layer_hygiene.py 同口径，保守检测。

用法：
    python scripts/ci/check_cross_thread_dispatch.py [--root <repo>] [--self-test]
"""

from __future__ import annotations

import argparse
import re
import sys
import tempfile
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
ALLOWLIST_NAME = "cross_thread_dispatch_allowlist.txt"
DISPATCH_NAMES = ("submitCommand", "offerCommand", "executeInBattle",
                  "executeInProgressBattle")
ORIGINS = ("cross-thread", "framework", "in-battle")
MAX_KNOWN_IN_BATTLE_ENTRIES = 0

CALL_RE = re.compile(
    r"(?:[\w.]+\s*\.\s*)?(?:" + "|".join(DISPATCH_NAMES) + r")\s*\(")
DECL_RE = re.compile(
    r"^\s*(?:(?:public|protected|private|static|final|synchronized)\s+)*"
    r"[\w<>,.?\[\]\s]+\s+(?:" + "|".join(DISPATCH_NAMES) + r")\s*\([^;]*\)\s*\{")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")

ALLOWLIST_HEADER = (
    "# 跨线程投递入口白名单（只减不增）。\n"
    "# 格式: <模块>/<相对 src/main/java 的路径>|<origin>|<calls>|<线程归属说明>|<reason>\n"
    "# origin: cross-thread=确属跨线程入口；framework=命令通道基础设施自身；\n"
    "#         in-battle=同线程投递存量缺口，由批 2 逐批销项，SHALL NOT 新增登记。\n"
    "# calls=该文件实测投递调用点数，只减不增；减少时 SHALL 同步下调并销项。\n"
)


def strip_comments(text: str) -> str:
    """去掉块注释与行注释，避免注释里的调用点被误计。"""
    return LINE_COMMENT_RE.sub("", BLOCK_COMMENT_RE.sub("", text))


def dispatch_calls(path: Path) -> int:
    """统计单个 Java 文件里的投递调用点数（排除方法声明）。"""
    clean = strip_comments(path.read_text(encoding="utf-8"))
    count = 0
    for line in clean.splitlines():
        if DECL_RE.search(line):
            continue
        count += len(CALL_RE.findall(line))
    return count


def scan(root: Path) -> dict[str, int]:
    """扫描 8 个模块 src/main/java，返回 key -> 调用点数。"""
    result: dict[str, int] = {}
    for module in MODULES:
        src = root / module / "src/main/java"
        if not src.is_dir():
            continue
        for path in sorted(src.rglob("*.java")):
            n = dispatch_calls(path)
            if n:
                rel = path.relative_to(root / module / "src/main/java").as_posix()
                result[module + "/" + rel] = n
    return result


def parse_allowlist(path: Path) -> tuple[dict[str, dict], list[str]]:
    """解析基线，返回 (key -> 条目, 错误列表)。"""
    entries: dict[str, dict] = {}
    errors: list[str] = []
    if not path.is_file():
        return entries, ["VIOLATION ALLOWLIST_MISSING " + ALLOWLIST_NAME]
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 5:
            errors.append("VIOLATION ALLOWLIST_FORMAT " + line)
            continue
        key, origin, calls, thread_origin, reason = (p.strip() for p in parts)
        if origin not in ORIGINS:
            errors.append("VIOLATION ORIGIN_INVALID " + key + " origin=" + origin)
            continue
        if not calls.isdigit() or not thread_origin or not reason:
            errors.append("VIOLATION ALLOWLIST_FIELDS " + key)
            continue
        if key in entries:
            errors.append("VIOLATION ALLOWLIST_DUPLICATE " + key)
            continue
        entries[key] = {"origin": origin, "calls": int(calls),
                        "thread_origin": thread_origin, "reason": reason}
    return entries, errors


def evaluate(measured: dict[str, int], entries: dict[str, dict],
             parse_errors: list[str]) -> list[str]:
    """按六条判据产出违规清单。"""
    violations = list(parse_errors)
    for key, n in sorted(measured.items()):
        if key not in entries:
            violations.append("VIOLATION UNDECLARED_DISPATCH %s calls=%d" % (key, n))
            continue
        declared = entries[key]["calls"]
        if n > declared:
            violations.append("VIOLATION CALLS_INCREASE %s declared=%d measured=%d"
                              % (key, declared, n))
        elif n < declared:
            violations.append("STALE_CALLS %s declared=%d measured=%d SHALL 同步下调"
                              % (key, declared, n))
    for key in sorted(entries):
        if key not in measured:
            violations.append("STALE %s SHALL 从基线销项" % key)
    known = sum(1 for e in entries.values() if e["origin"] == "in-battle")
    if known > MAX_KNOWN_IN_BATTLE_ENTRIES:
        violations.append("VIOLATION NEW_IN_BATTLE_ENTRY known=%d max=%d"
                          % (known, MAX_KNOWN_IN_BATTLE_ENTRIES))
    return violations


def run(root: Path) -> int:
    measured = scan(root)
    entries, parse_errors = parse_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(measured, entries, parse_errors)
    for v in violations:
        print(v)
    print("cross-thread-dispatch: mode=all scanned=%d allowlist=%d violations=%d"
          % (sum(measured.values()), len(entries), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """四类具名真红：未登记调用点 / CALLS_INCREASE / STALE / NEW_IN_BATTLE_ENTRY。"""
    cases: list[tuple[str, bool]] = []
    good = {"scene-server/com/x/Handler.java": {"origin": "cross-thread", "calls": 1,
                                                "thread_origin": "gate session thread",
                                                "reason": "network entry"}}
    measured = {"scene-server/com/x/Handler.java": 1}
    cases.append(("CROSS_THREAD_GREEN", not evaluate(measured, good, [])))
    cases.append(("UNDECLARED_TRUE_RED",
                  any(x.startswith("VIOLATION UNDECLARED_DISPATCH")
                      for x in evaluate({"scene-server/com/x/Biz.java": 1}, good, []))))
    cases.append(("CALLS_INCREASE_TRUE_RED",
                  any(x.startswith("VIOLATION CALLS_INCREASE")
                      for x in evaluate({"scene-server/com/x/Handler.java": 2}, good, []))))
    cases.append(("STALE_TRUE_RED",
                  any(x.startswith("STALE ") for x in evaluate({}, good, []))))
    cases.append(("STALE_CALLS_TRUE_RED",
                  any(x.startswith("STALE_CALLS")
                      for x in evaluate({"scene-server/com/x/Handler.java": 0},
                                        {"scene-server/com/x/Handler.java": {
                                            "origin": "framework", "calls": 2,
                                            "thread_origin": "framework", "reason": "gate"}}, []))))
    inflated = {("scene-server/com/x/InBattle%d.java" % i):
                {"origin": "in-battle", "calls": 1, "thread_origin": "battle actor",
                 "reason": "legacy"} for i in range(MAX_KNOWN_IN_BATTLE_ENTRIES + 1)}
    inflated_measured = {k: 1 for k in inflated}
    cases.append(("NEW_IN_BATTLE_ENTRY_TRUE_RED",
                  any(x.startswith("VIOLATION NEW_IN_BATTLE_ENTRY")
                      for x in evaluate(inflated_measured, inflated, []))))

    with tempfile.TemporaryDirectory() as tmp:
        root = Path(tmp)
        src = root / "scene-server/src/main/java/com/x"
        src.mkdir(parents=True)
        java = src / "Biz.java"
        java.write_text("class Biz {\n    void go() { session.submitCommand(cmd); }\n}\n",
                        encoding="utf-8")
        cases.append(("SCAN_COUNTS_CALL", dispatch_calls(java) == 1))
        java.write_text("class Biz {\n    // session.submitCommand(cmd);\n"
                        "    public boolean submitCommand(Object cmd) { return true; }\n}\n",
                        encoding="utf-8")
        cases.append(("SCAN_SKIPS_COMMENT_AND_DECL", dispatch_calls(java) == 0))
        cases.append(("SCAN_KEYS", scan(root) == {}))
        java.write_text("class Biz {\n    void go() { offerCommand(cmd); }\n}\n",
                        encoding="utf-8")
        cases.append(("SCAN_BARE_CALL", scan(root) == {"scene-server/com/x/Biz.java": 1}))

    failed = 0
    for name, ok in cases:
        print("  %-34s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
    print("cross-thread-dispatch-self-test: cases=%d failed=%d" % (len(cases), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="跨线程投递门禁")
    parser.add_argument("--root", default=None, help="仓库根目录")
    parser.add_argument("--self-test", action="store_true", help="跑具名真红自测")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    root = Path(args.root) if args.root else Path(__file__).resolve().parents[2]
    return run(root)


if __name__ == "__main__":
    raise SystemExit(main())
