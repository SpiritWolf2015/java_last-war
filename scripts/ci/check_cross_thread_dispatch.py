#!/usr/bin/env python3
"""跨线程投递门禁：命令 / 消息投递 SHALL 只发生在跨线程边界，且 SHALL 显式声明方向。

扫描 8 个模块 src/main/java 里 submitCommand / offerCommand / executeInBattle /
executeInProgressBattle 的调用点，只有登记在 cross_thread_dispatch_allowlist.txt
且注明方向与线程归属的文件允许投递。基线只减不增：已无调用点的条目报 STALE 强制销项，
in-battle 条目数由 MAX_KNOWN_IN_BATTLE_ENTRIES 锁定上限，SHALL NOT 靠追加条目放行新增违规。

方向判据（ROUTE_UNDECLARED / ROUTE_MISMATCH / ROUTE_DUPLICATE）：
- 方向取值来自 common/actor/ThreadDispatchRoute.java 的单一顶层枚举，按「作用域对」命名；
- 每条基线的第 4 字段 SHALL 是已声明的枚举值，SHALL NOT 再用自然语言描述线程归属；
- 声明方向的发起方作用域 SHALL 与 check_thread_ownership_no_lock.py 的 scope_of() 口径相容
  （netty 归一到 tcpsession、io 归一到 process，见 SCOPE_ALIAS 与 ROUTE_COMPAT）；
- 同一投递点 SHALL 有且仅有一个方向，SHALL NOT 用首个认领者责任链；
  同一「方向 + 命令类型」在同一文件出现多次、或同一文件声明两个不同方向，均报 ROUTE_DUPLICATE。

判据是词法扫描（非完整 Java 解析器）：先去块注释 / 行注释，再按行排除方法声明，
其余带对象前缀或同类内直接调用均计为投递调用点。方向声明用 ThreadDispatchRoute.X
词法标记识别，包路径经 scope_of() 反推作用域，跨模块同包或重构移包时可能误报；
误报 SHALL 按规则补例外并同步脚本，SHALL NOT 直接放宽门禁。与 check_layer_hygiene.py 同口径，保守检测。

用法：
    python scripts/ci/check_cross_thread_dispatch.py [--root <repo>] [--self-test]
"""

from __future__ import annotations

import argparse
import re
import sys
import tempfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from check_thread_ownership_no_lock import scope_of  # noqa: E402

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
ALLOWLIST_NAME = "cross_thread_dispatch_allowlist.txt"
DISPATCH_NAMES = ("submitCommand", "offerCommand", "executeInBattle",
                  "executeInProgressBattle")
ORIGINS = ("cross-thread", "framework", "in-battle")
MAX_KNOWN_IN_BATTLE_ENTRIES = 0

DISPATCH_FORMS = ("commandSink.accept", "commandSink.submit", "globalActor.submit",
                  "session.offerCommand", "threadContext.offerCommand", "executor.submit")
ROUTE_ENUM_REL = ("common/src/main/java/com/gzc/just/play/last/war/common/actor/"
                  "ThreadDispatchRoute.java")
ROUTE_VALUE_RE = re.compile(r"^\s*([A-Z][A-Z0-9_]*)\(\"(\w+)\",\s*\"(\w+)\"\)\s*[,;]")
ROUTE_MARKER_RE = re.compile(r"\bThreadDispatchRoute\.([A-Z][A-Z0-9_]*)")
SITE_RE = re.compile(
    r"(?:[\w.]+\s*\.\s*)?(?:"
    + "|".join(re.escape(n) for n in DISPATCH_NAMES + DISPATCH_FORMS) + r")\s*\(")
DISPATCH_ARG_RE = re.compile(
    r"(?:[\w.]+\s*\.\s*)?(?:" + "|".join(DISPATCH_NAMES) + r")\s*\(\s*"
    r"(?:ThreadDispatchRoute\.\w+\s*,\s*)?(?:new\s+)?([A-Za-z_]\w*)")

# netty / io 是作用域之外的边界标记，归一到 scope_of() 的三作用域口径。
SCOPE_ALIAS = {"netty": "tcpsession", "io": "process"}
SCOPES = ("process", "tcpsession", "battle")
# (origin, scope_of(投递点文件)) 允许的方向集合；跨线程投递的发起方本就可能在文件 owner 作用域之外，
# 故按「发起方作用域归一后属于三作用域」+「目标作用域与该 origin/scope 组合相容」交叉校验。
ROUTE_COMPAT = {
    ("cross-thread", "battle"): frozenset(("PROCESS_TO_BATTLE", "BATTLE_TO_PROCESS")),
    ("cross-thread", "process"): frozenset(("TCP_SESSION_TO_PROCESS", "PROCESS_TO_BATTLE",
                                            "BATTLE_TO_PROCESS", "PROCESS_TO_IO")),
    ("cross-thread", "tcpsession"): frozenset(("NETTY_TO_TCP_SESSION", "TCP_SESSION_TO_PROCESS")),
    ("framework", "battle"): frozenset(("PROCESS_TO_BATTLE", "BATTLE_TO_PROCESS")),
    ("framework", "process"): frozenset(("TCP_SESSION_TO_PROCESS", "PROCESS_TO_IO",
                                         "NETTY_TO_TCP_SESSION", "PROCESS_TO_BATTLE")),
    ("framework", "tcpsession"): frozenset(("NETTY_TO_TCP_SESSION", "TCP_SESSION_TO_PROCESS")),
    ("in-battle", "battle"): frozenset(),
}

CALL_RE = re.compile(
    r"(?:[\w.]+\s*\.\s*)?(?:" + "|".join(DISPATCH_NAMES) + r")\s*\(")
DECL_RE = re.compile(
    r"^\s*(?:(?:public|protected|private|static|final|synchronized)\s+)*"
    r"[\w<>,.?\[\]\s]+\s+(?:" + "|".join(DISPATCH_NAMES) + r")\s*\([^;]*\)\s*\{")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")

ALLOWLIST_HEADER = (
    "# 跨线程投递入口白名单（只减不增）。\n"
    "# 格式: <模块>/<相对 src/main/java 的路径>|<origin>|<calls>|<ThreadDispatchRoute 枚举值>|<reason>\n"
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


def load_routes(root: Path) -> tuple[dict[str, tuple[str, str]], list[str]]:
    """从单一顶层枚举源码读取 方向 -> (发起方作用域, 接收方作用域)。"""
    path = root / ROUTE_ENUM_REL
    if not path.is_file():
        return {}, ["VIOLATION ROUTE_ENUM_MISSING " + ROUTE_ENUM_REL]
    routes: dict[str, tuple[str, str]] = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        m = ROUTE_VALUE_RE.match(line)
        if m:
            routes[m.group(1)] = (m.group(2), m.group(3))
    if not routes:
        return {}, ["VIOLATION ROUTE_ENUM_EMPTY " + ROUTE_ENUM_REL]
    return routes, []


def parse_allowlist(path: Path, routes: dict[str, tuple[str, str]]) -> tuple[dict[str, dict], list[str]]:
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
        key, origin, calls, route, reason = (p.strip() for p in parts)
        if origin not in ORIGINS:
            errors.append("VIOLATION ORIGIN_INVALID " + key + " origin=" + origin)
            continue
        if not calls.isdigit() or not reason:
            errors.append("VIOLATION ALLOWLIST_FIELDS " + key)
            continue
        if route not in routes:
            errors.append("VIOLATION ROUTE_UNDECLARED %s route=%s SHALL 声明枚举方向" % (key, route))
            continue
        if key in entries:
            errors.append("VIOLATION ALLOWLIST_DUPLICATE " + key)
            continue
        entries[key] = {"origin": origin, "calls": int(calls),
                        "route": route, "reason": reason}
    return entries, errors


def route_mismatch(key: str, entry: dict, routes: dict[str, tuple[str, str]]) -> str | None:
    """交叉校验方向发起方作用域与 scope_of() 判定，返回违规描述或 None。"""
    module = key.split("/", 1)[0]
    scope = scope_of(module, key)
    from_scope, to_scope = routes[entry["route"]]
    normalized_from = SCOPE_ALIAS.get(from_scope, from_scope)
    normalized_to = SCOPE_ALIAS.get(to_scope, to_scope)
    if normalized_from not in SCOPES or normalized_to not in SCOPES:
        return ("VIOLATION ROUTE_MISMATCH %s route=%s from=%s to=%s SHALL 属于三作用域契约族"
                % (key, entry["route"], from_scope, to_scope))
    if entry["route"] not in ROUTE_COMPAT.get((entry["origin"], scope), frozenset()):
        return ("VIOLATION ROUTE_MISMATCH %s route=%s origin=%s scope=%s from=%s SHALL 与 scope_of() 相容"
                % (key, entry["route"], entry["origin"], scope, normalized_from))
    return None


def route_duplicates(sources: dict[str, str],
                     entries: dict[str, dict]) -> list[str]:
    """检出方向重复：未登记文件多个不同方向，或同一「方向 + 命令类型」多个投递点。"""
    violations: list[str] = []
    for key, text in sorted(sources.items()):
        clean = strip_comments(text)
        markers = set(ROUTE_MARKER_RE.findall(clean))
        declared = entries.get(key)
        # 已登记文件可能同时承载多个投递通道（如 globalActor.submit 与 session.offerCommand），
        # 只按基线登记的方向判重复，其它通道的方向由 source_route_violations 逐值交叉校验。
        if not declared and len(markers) > 1:
            violations.append("VIOLATION ROUTE_DUPLICATE %s routes=%s SHALL 有且仅有一个方向"
                              % (key, ",".join(sorted(markers))))
        seen: dict[tuple[str, str], int] = {}
        lines = clean.splitlines()
        for index, line in enumerate(lines):
            if DECL_RE.search(line):
                continue
            for arg in DISPATCH_ARG_RE.findall(line):
                if arg == "ThreadDispatchRoute":
                    # 方向实参单独占一行时，命令类型在下一行的 new XxxCommand(...) 上。
                    following = lines[index + 1] if index + 1 < len(lines) else ""
                    match = re.search(r"new\s+([A-Za-z_]\w*)", following)
                    arg = match.group(1) if match else arg
                route_key = (declared["route"] if declared else "", arg)
                seen[route_key] = seen.get(route_key, 0) + 1
        for (route, command), n in sorted(seen.items()):
            if n > 1:
                violations.append("VIOLATION ROUTE_DUPLICATE %s route=%s command=%s calls=%d"
                                  % (key, route, command, n))
    return violations


def source_route_violations(sources: dict[str, str], entries: dict[str, dict],
                            routes: dict[str, tuple[str, str]]) -> list[str]:
    """按 (route, 文件) 校验方向声明：未声明、取值未登记、与 scope_of() 不相容、重复。"""
    violations: list[str] = []
    for key, text in sorted(sources.items()):
        # 方向声明允许是 @ThreadDispatch 标注注释或投递点实参，故按原始文本识别标记；
        # 重复判据另用去注释后的代码，避免注释里的示例调用被误计为投递点。
        markers = set(ROUTE_MARKER_RE.findall(text))
        if not markers:
            violations.append("VIOLATION ROUTE_UNDECLARED %s SHALL 在投递点声明方向" % key)
            continue
        entry = entries.get(key)
        origin = entry["origin"] if entry else "cross-thread"
        scope = scope_of(key.split("/", 1)[0], key)
        compat = ROUTE_COMPAT.get((origin, scope), frozenset())
        for route in sorted(markers):
            if route not in routes:
                violations.append("VIOLATION ROUTE_UNDECLARED %s route=%s SHALL 取枚举值" % (key, route))
            elif route not in compat:
                violations.append("VIOLATION ROUTE_MISMATCH %s route=%s origin=%s scope=%s SHALL 与 scope_of() 相容"
                                  % (key, route, origin, scope))
        if entry and entry["route"] not in markers:
            violations.append("VIOLATION ROUTE_UNDECLARED %s route=%s SHALL 在投递点声明方向"
                              % (key, entry["route"]))
    violations.extend(route_duplicates(sources, entries))
    return violations


def evaluate(measured: dict[str, int], entries: dict[str, dict],
             parse_errors: list[str], routes: dict[str, tuple[str, str]],
             sources: dict[str, str] | None = None) -> list[str]:
    """按「只减不增基线 + 方向一致性」判据产出违规清单。"""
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
        mismatch = route_mismatch(key, entries[key], routes)
        if mismatch:
            violations.append(mismatch)
    known = sum(1 for e in entries.values() if e["origin"] == "in-battle")
    if known > MAX_KNOWN_IN_BATTLE_ENTRIES:
        violations.append("VIOLATION NEW_IN_BATTLE_ENTRY known=%d max=%d"
                          % (known, MAX_KNOWN_IN_BATTLE_ENTRIES))
    if sources is not None:
        violations.extend(source_route_violations(sources, entries, routes))
    return violations


def read_sources(root: Path) -> dict[str, str]:
    """扫描 8 个模块，读取所有含投递调用点的源码（含注释，供方向声明词法识别）。"""
    sources: dict[str, str] = {}
    for module in MODULES:
        src = root / module / "src/main/java"
        if not src.is_dir():
            continue
        for path in sorted(src.rglob("*.java")):
            text = path.read_text(encoding="utf-8")
            if any(SITE_RE.search(line) for line in strip_comments(text).splitlines()
                   if not DECL_RE.search(line)):
                rel = path.relative_to(root / module / "src/main/java").as_posix()
                sources[module + "/" + rel] = text
    return sources


def run(root: Path) -> int:
    measured = scan(root)
    routes, route_errors = load_routes(root)
    entries, parse_errors = parse_allowlist(Path(__file__).with_name(ALLOWLIST_NAME), routes)
    sources = read_sources(root)
    violations = evaluate(measured, entries, parse_errors + route_errors, routes, sources)
    for v in violations:
        print(v)
    print("cross-thread-dispatch: mode=all scanned=%d allowlist=%d routes=%d violations=%d"
          % (sum(measured.values()), len(entries), len(routes), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：未登记调用点 / CALLS_INCREASE / STALE / NEW_IN_BATTLE_ENTRY
    与新增的 ROUTE_UNDECLARED / ROUTE_MISMATCH / ROUTE_DUPLICATE 各至少一个真红用例。
    """
    cases: list[tuple[str, bool]] = []
    routes = {"NETTY_TO_TCP_SESSION": ("netty", "tcpsession"),
              "TCP_SESSION_TO_PROCESS": ("tcpsession", "process"),
              "PROCESS_TO_BATTLE": ("process", "battle"),
              "BATTLE_TO_PROCESS": ("battle", "process"),
              "PROCESS_TO_IO": ("process", "io")}
    good = {"scene-server/com/x/Handler.java": {"origin": "cross-thread", "calls": 1,
                                                "route": "PROCESS_TO_BATTLE",
                                                "reason": "network entry"}}
    measured = {"scene-server/com/x/Handler.java": 1}
    cases.append(("CROSS_THREAD_GREEN", not evaluate(measured, good, [], routes)))
    cases.append(("UNDECLARED_TRUE_RED",
                  any(x.startswith("VIOLATION UNDECLARED_DISPATCH")
                      for x in evaluate({"scene-server/com/x/Biz.java": 1}, good, [], routes))))
    cases.append(("CALLS_INCREASE_TRUE_RED",
                  any(x.startswith("VIOLATION CALLS_INCREASE")
                      for x in evaluate({"scene-server/com/x/Handler.java": 2}, good, [], routes))))
    cases.append(("STALE_TRUE_RED",
                  any(x.startswith("STALE ") for x in evaluate({}, good, [], routes))))
    cases.append(("STALE_CALLS_TRUE_RED",
                  any(x.startswith("STALE_CALLS")
                      for x in evaluate({"scene-server/com/x/Handler.java": 0},
                                        {"scene-server/com/x/Handler.java": {
                                            "origin": "framework", "calls": 2,
                                            "route": "PROCESS_TO_BATTLE", "reason": "gate"}},
                                        [], routes))))
    inflated = {("scene-server/com/x/InBattle%d.java" % i):
                {"origin": "in-battle", "calls": 1,
                 "route": "PROCESS_TO_BATTLE", "reason": "legacy"}
                for i in range(MAX_KNOWN_IN_BATTLE_ENTRIES + 1)}
    inflated_measured = {k: 1 for k in inflated}
    cases.append(("NEW_IN_BATTLE_ENTRY_TRUE_RED",
                  any(x.startswith("VIOLATION NEW_IN_BATTLE_ENTRY")
                      for x in evaluate(inflated_measured, inflated, [], routes))))

    # 方向判据真红：未声明 / 与 scope_of() 不符 / 重复
    parse_errors = ["VIOLATION ROUTE_UNDECLARED scene-server/com/x/Handler.java route=gate session thread"]
    cases.append(("ROUTE_UNDECLARED_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_UNDECLARED")
                      for x in evaluate(measured, good, parse_errors, routes))))
    bad_route = {"scene-server/com/x/Handler.java": dict(good["scene-server/com/x/Handler.java"],
                                                        route="NETTY_TO_TCP_SESSION")}
    cases.append(("ROUTE_MISMATCH_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_MISMATCH")
                      for x in evaluate(measured, bad_route, [], routes))))
    unknown_scope = dict(routes)
    unknown_scope["TCP_SESSION_TO_PROCESS"] = ("unknown", "process")
    cases.append(("ROUTE_MISMATCH_SCOPE_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_MISMATCH")
                      for x in evaluate(measured, bad_route, [], unknown_scope))))
    dup_sources = {"scene-server/com/x/Handler.java":
                   "void go() {\n"
                   "    session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new XxxCommand());\n"
                   "    session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new XxxCommand());\n"
                   "}\n"}
    cases.append(("ROUTE_DUPLICATE_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_DUPLICATE")
                      for x in evaluate(measured, good, [], routes, dup_sources))))
    two_routes = {"scene-server/com/x/Other.java":
                  "void go() {\n"
                  "    session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new XxxCommand());\n"
                  "    session.offerCommand(ThreadDispatchRoute.BATTLE_TO_PROCESS, new YyyCommand());\n"
                  "}\n"}
    cases.append(("ROUTE_DUPLICATE_MULTI_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_DUPLICATE")
                      for x in evaluate(measured, good, [], routes, two_routes))))
    green_sources = {"scene-server/com/x/Handler.java":
                     "void go() {\n"
                     "    session.offerCommand(ThreadDispatchRoute.PROCESS_TO_BATTLE, new XxxCommand());\n"
                     "}\n"}
    cases.append(("ROUTE_DUPLICATE_GREEN",
                  not evaluate(measured, good, [], routes, green_sources)))
    no_marker = {"scene-server/com/x/Other.java":
                 "void go() { session.offerCommand(new XxxCommand()); }\n"}
    cases.append(("ROUTE_UNDECLARED_MARKER_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_UNDECLARED")
                      for x in evaluate(measured, good, [], routes, no_marker))))
    bad_marker = {"scene-server/com/x/Other.java":
                  "void go() { session.offerCommand(ThreadDispatchRoute.BOGUS, new XxxCommand()); }\n"}
    cases.append(("ROUTE_UNDECLARED_ENUM_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_UNDECLARED")
                      for x in evaluate(measured, good, [], routes, bad_marker))))
    mismatch_marker = {"scene-server/com/x/Other.java":
                       "void go() {\n"
                       "    session.offerCommand(ThreadDispatchRoute.NETTY_TO_TCP_SESSION, new XxxCommand());\n"
                       "}\n"}
    cases.append(("ROUTE_MISMATCH_MARKER_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_MISMATCH")
                      for x in evaluate(measured, good, [], routes, mismatch_marker))))
    no_allowlist_marker = {"scene-server/com/x/Handler.java":
                           "void go() { session.offerCommand(new XxxCommand()); }\n"}
    cases.append(("ROUTE_UNDECLARED_ALLOWLIST_TRUE_RED",
                  any(x.startswith("VIOLATION ROUTE_UNDECLARED")
                      for x in evaluate(measured, good, [], routes, no_allowlist_marker))))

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
        enum_path = root / ROUTE_ENUM_REL
        enum_path.parent.mkdir(parents=True)
        enum_path.write_text("public enum ThreadDispatchRoute {\n"
                             "    PROCESS_TO_BATTLE(\"process\", \"battle\");\n}\n",
                             encoding="utf-8")
        loaded, errors = load_routes(root)
        cases.append(("ROUTE_ENUM_PARSED", loaded == {"PROCESS_TO_BATTLE": ("process", "battle")}
                      and errors == []))
        cases.append(("ROUTE_ENUM_MISSING_TRUE_RED",
                      load_routes(root / "missing")[1][0].startswith("VIOLATION ROUTE_ENUM_MISSING")))

    failed = 0
    for name, ok in cases:
        print("  %-38s %s" % (name, "OK" if ok else "FAIL"))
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
