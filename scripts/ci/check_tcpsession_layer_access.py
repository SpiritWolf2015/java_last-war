#!/usr/bin/env python3
"""TCP 会话级四层契约调用级单向 / dao 完全拥有 pojo / 类 DB 语句式访问门禁。

按 `implements` 声明识别 TcpSessionController / TcpSessionService / TcpSessionDao /
TcpSessionPojo，再以词法扫描（去块注释 / 行注释 / 字符串）建立「变量名 -> 层次」映射，检出：
  T1 调用级单向（controller 运行期不调 dao / pojo、service 不反向依赖 controller、
     dao 不依赖上层；service 调 dao SHALL 只经语句式入口；装配期构造/注入按 ASSEMBLY_CALLS 排除）；
  T2 pojo 所有权（controller / service SHALL NOT new / 持有 / 调用 pojo；dao 方法签名
     SHALL NOT 返回 pojo 类型给上层）；
  T3 pojo 贫血（Lombok 生成访问器、源码只保留字段 / 构造器 / 注解）；
  T4 语句式入口（dao 方法签名不带函数式参数；dao 层 SHALL 具备 insert/update/delete/query 入口）。

跨族引用由 check_cross_scope_dependency.py 与 check_thread_ownership_no_lock.py 规则 7 管，
本判据 SHALL NOT 重复判定（design D4）。
存量由 tcpsession_layer_access_allowlist.txt 以只减不增方式登记，销项至零后转纯全量硬门禁。
用法：
    python scripts/ci/check_tcpsession_layer_access.py [--root <repo>] [--report] [--self-test]
"""
from __future__ import annotations

import argparse
import io
import re
import sys
import tempfile
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
LAYERS = ("TcpSessionController", "TcpSessionService", "TcpSessionDao", "TcpSessionPojo")
RANK = {"TcpSessionController": 0, "TcpSessionService": 1,
        "TcpSessionDao": 2, "TcpSessionPojo": 3}

IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_RE = re.compile(r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
CONTRACT_RE = re.compile(r"\b(TcpSessionController|TcpSessionService|TcpSessionDao|TcpSessionPojo)\b")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")
STR_LIT_RE = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')
TYPE_TOKEN = r"[\w<>,.?\[\]\s]+?"
FIELD_RE = re.compile(r"^\s*(?:private|protected|public|static|final|transient|volatile|\s)*("
                      + TYPE_TOKEN + r")\s+(\w+)\s*(?:[;=]|$)")
LOCAL_RE = re.compile(r"\b(" + TYPE_TOKEN + r")\s+(\w+)\s*=")
CALL_RE = re.compile(r"\b(\w+)\s*\.\s*(\w+)\s*\(")
METHOD_DECL_RE = re.compile(r"^\s*(?:public|protected|private|static|final|abstract|synchronized|\s)*"
                            r"[\w<>,.?\[\]\s]+?\s+(\w+)\s*\([^;]*\)\s*\{")
LOMBOK_RE = re.compile(r"@(?:Getter|Setter|Data|ToString|EqualsAndHashCode|Builder|AllArgsConstructor|"
                       r"NoArgsConstructor|RequiredArgsConstructor)\b")
FUNCTIONAL_TYPES = ("Consumer<", "BiConsumer<", "Function<", "BiFunction<", "Supplier<",
                    "Runnable", "Predicate<", "UnaryOperator<", "BinaryOperator<")
STATEMENT_PREFIXES = ("insert", "update", "delete", "query")
ASSEMBLY_CALLS = frozenset(("configure", "init", "start", "close", "shutdown", "destroy",
                            "setGlobalActor", "configureStateChannel", "register", "registerHandler"))
LAYER_LEVEL_KEY = "__tcpsession_dao_layer__"

ALLOWLIST_NAME = "tcpsession_layer_access_allowlist.txt"
ALLOWLIST_HEADER = (
    "# TCP 会话级四层调用级门禁存量基线（只减不增）。\n"
    "# 每行：<模块>/<相对 src/main/java 的路径>|<judge>|<calls>|<reason>\n"
    "# judge: T1 / T2 / T3 / T4；calls 为该判据实测违规点数，只减不增。\n"
)


def strip_comments(text: str) -> str:
    """去掉注释与字符串字面量，避免注释里的示例代码被计入。"""
    return STR_LIT_RE.sub('""', LINE_COMMENT_RE.sub("", BLOCK_COMMENT_RE.sub("", text)))


def read_sources(root: Path) -> dict[str, str]:
    sources: dict[str, str] = {}
    for module in MODULES:
        src = root / module / "src/main/java"
        if not src.is_dir():
            continue
        for path in sorted(src.rglob("*.java")):
            rel = path.relative_to(root).as_posix()
            sources[rel] = io.open(path, encoding="utf-8", errors="replace").read().replace("\r\n", "\n")
    return sources


def layer_index(sources: dict[str, str]) -> tuple[dict[str, str], dict[str, tuple[str, str]]]:
    """返回 (rel_key -> layer, 简单类名 -> (rel_key, layer))。"""
    by_file: dict[str, str] = {}
    by_name: dict[str, tuple[str, str]] = {}
    for rel, text in sources.items():
        clean = strip_comments(text)
        found = None
        for m in IMPL_RE.finditer(clean):
            c = CONTRACT_RE.search(m.group(1))
            if c:
                found = c.group(1)
                break
        if found:
            by_file[rel] = found
            cm = CLASS_RE.search(clean)
            if cm:
                by_name[cm.group(2)] = (rel, found)
    return by_file, by_name


def declared_vars(clean: str) -> dict[str, str]:
    """保守收集字段名 / 局部变量名 / 方法参数名到类型简单名的映射。"""
    result: dict[str, str] = {}
    for line in clean.splitlines():
        m = FIELD_RE.match(line)
        if m:
            result[m.group(2)] = m.group(1).strip().split("<")[0].split(".")[-1]
        m = LOCAL_RE.search(line)
        if m:
            result[m.group(2)] = m.group(1).strip().split("<")[0].split(".")[-1]
    for m in re.finditer(r"\(([^)]*)\)", clean):
        for part in m.group(1).split(","):
            words = part.strip().split()
            if len(words) >= 2:
                result[words[-1]] = words[-2].split("<")[0].split(".")[-1]
    return result


def is_statement_method(name: str) -> bool:
    return name.startswith(STATEMENT_PREFIXES)


def analyze(sources: dict[str, str]) -> dict[str, dict[str, int]]:
    """返回 rel_key -> {judge: 违规点数}。"""
    by_file, by_name = layer_index(sources)
    layer_of_name = {name: layer for name, (_, layer) in by_name.items()}
    pojo_names = {name for name, layer in layer_of_name.items() if layer == "TcpSessionPojo"}
    result: dict[str, dict[str, int]] = {}

    def add(rel: str, judge: str, n: int = 1) -> None:
        result.setdefault(rel, {}).setdefault(judge, 0)
        result[rel][judge] += n

    statement_methods: set[str] = set()
    for rel, layer in by_file.items():
        clean = strip_comments(sources[rel])
        vars_map = declared_vars(clean)
        cm = CLASS_RE.search(clean)
        cls_name = cm.group(2) if cm else ""

        # T3: pojo 贫血（非 enum）
        if layer == "TcpSessionPojo":
            is_enum = cm is not None and cm.group(1) == "enum"
            if not is_enum:
                handwritten = [m.group(1) for m in METHOD_DECL_RE.finditer(clean)
                               if m.group(1) != cls_name]
                if not LOMBOK_RE.search(sources[rel]) or handwritten:
                    add(rel, "T3", max(1, len(handwritten)))

        # T4: dao 函数式参数 + 收集语句式入口 + 返回值不得外泄 pojo
        if layer == "TcpSessionDao":
            for m in re.finditer(r"\(([^)]*)\)", clean):
                if any(ft in m.group(1) for ft in FUNCTIONAL_TYPES):
                    add(rel, "T4")
            for line in clean.splitlines():
                md = METHOD_DECL_RE.match(line)
                if md:
                    name = md.group(1)
                    if is_statement_method(name):
                        statement_methods.add(name)
                    head = line[:line.find(name)].strip()
                    ret = head.split()[-1] if head.split() else ""
                    if ret.split("<")[0].split(".")[-1] in pojo_names:
                        add(rel, "T2")

        # T1 / T2: 调用级判据
        if layer in ("TcpSessionController", "TcpSessionService", "TcpSessionDao"):
            for line in clean.splitlines():
                md = METHOD_DECL_RE.match(line)
                # 持有 pojo 的字段 / 局部变量声明（controller / service 禁止）
                if layer in ("TcpSessionController", "TcpSessionService"):
                    fm = FIELD_RE.match(line)
                    lm = LOCAL_RE.search(line)
                    decl_type = ""
                    if fm:
                        decl_type = fm.group(1).strip().split("<")[0].split(".")[-1]
                    elif lm:
                        decl_type = lm.group(1).strip().split("<")[0].split(".")[-1]
                    if decl_type in pojo_names:
                        add(rel, "T2")
                    for pname in pojo_names:
                        if re.search(r"\bnew\s+" + re.escape(pname) + r"\s*\(", line):
                            add(rel, "T2")
                if md:
                    continue
                for m in CALL_RE.finditer(line):
                    var, method = m.group(1), m.group(2)
                    target_name = vars_map.get(var, "")
                    target = layer_of_name.get(target_name)
                    if target is None:
                        continue
                    # T2: controller / service 对 pojo 类型接收者的任何方法调用
                    if target == "TcpSessionPojo" and layer in ("TcpSessionController", "TcpSessionService"):
                        add(rel, "T2")
                        continue
                    # T1: 下层不得调用上层
                    if RANK[target] < RANK[layer]:
                        add(rel, "T1")
                        continue
                    # T1: controller 运行期不得调用 dao / pojo 业务方法（装配期构造/注入除外）
                    if (layer == "TcpSessionController" and target == "TcpSessionDao"
                            and method not in ASSEMBLY_CALLS):
                        add(rel, "T1")
                        continue
                    # T1: service 调 dao SHALL 只经语句式入口
                    if layer == "TcpSessionService" and target == "TcpSessionDao":
                        if not is_statement_method(method):
                            add(rel, "T1")
    if by_file and not all(any(name.startswith(p) for name in statement_methods)
                           for p in STATEMENT_PREFIXES):
        missing = [p for p in STATEMENT_PREFIXES
                   if not any(name.startswith(p) for name in statement_methods)]
        add(LAYER_LEVEL_KEY, "T4", len(missing))
    return result


def load_allowlist(path: Path) -> dict[str, dict[str, object]]:
    entries: dict[str, dict[str, object]] = {}
    if not path.is_file():
        return entries
    for line in io.open(path, encoding="utf-8", errors="replace").read().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 4:
            continue
        key, judge, calls, reason = (x.strip() for x in parts)
        entries[key] = {"judge": judge, "calls": int(calls) if calls.isdigit() else -1,
                        "reason": reason}
    return entries


def evaluate(measured: dict[str, dict[str, int]],
             entries: dict[str, dict[str, object]]) -> list[str]:
    violations: list[str] = []
    for key, judges in sorted(measured.items()):
        for judge, n in sorted(judges.items()):
            entry = entries.get(key)
            if entry is None or entry["judge"] != judge:
                violations.append("VIOLATION UNDECLARED %s %s calls=%d；"
                                  "SHALL NOT 追加新违规文件放行" % (key, judge, n))
            elif n > entry["calls"]:
                violations.append("VIOLATION CALLS_INCREASE %s %s measured=%d declared=%d"
                                  % (key, judge, n, entry["calls"]))
    for key in sorted(set(entries) - set(measured)):
        violations.append("STALE %s 已无违规，SHALL 从 %s 销项" % (key, ALLOWLIST_NAME))
    for key, entry in sorted(entries.items()):
        if key in measured and entry["judge"] not in measured[key]:
            violations.append("STALE %s judge=%s 已无违规，SHALL 销项" % (key, entry["judge"]))
    return violations


def run(root: Path, report: bool = False) -> int:
    sources = read_sources(root)
    measured = analyze(sources)
    entries = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(measured, entries)
    if report:
        for key, judges in sorted(measured.items()):
            print("  %s %s" % (key, judges))
    for v in violations:
        print(v)
    print("tcpsession-layer-access: scanned=%d allowlist=%d violations=%d"
          % (len(sources), len(entries), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：四类判据各至少一个真红 + 绿色对照 + 基线一致性 + 语句式形态。"""
    cases: list[tuple[str, bool]] = []

    def check(name: str, sources: dict[str, str], judge: str, expect: bool) -> None:
        m = analyze(sources)
        hit = any(judge in judges for judges in m.values())
        cases.append((name, hit == expect))

    dao = "a/SessionTable.java"
    pojo = "a/SessionRecord.java"
    service = "a/SessionLifecycleService.java"
    controller = "a/Framework.java"
    dao_src = ("package a;\npublic class SessionTable implements TcpSessionDao {\n"
               "    public long insertSession(Object ctx) { return 1L; }\n"
               "    public void updateConnection(long id, Object ctx) { }\n"
               "    public void deleteSession(long id) { }\n"
               "    public int querySessionCount() { return 0; }\n}\n")
    pojo_src = ("package a;\n@Getter\npublic class SessionRecord implements TcpSessionPojo {\n"
                "    private final long sessionId;\n}\n")

    check("T1_CONTROLLER_DAO_TRUE_RED", {controller: "package a;\npublic class Framework implements TcpSessionController {\n"
           "    private SessionTable dao;\n    void tick() {\n        dao.querySessionCount();\n    }\n}\n",
           dao: dao_src}, "T1", True)
    check("T1_ASSEMBLY_GREEN", {controller: "package a;\npublic class Framework implements TcpSessionController {\n"
           "    private SessionTable dao;\n    void start() {\n        dao = new SessionTable();\n        configure(dao);\n    }\n"
           "    void configure(SessionTable d) { }\n}\n", dao: dao_src}, "T1", False)
    check("T1_SERVICE_NONSTATEMENT_TRUE_RED", {service: "package a;\npublic class SessionLifecycleService implements TcpSessionService {\n"
           "    private SessionTable dao;\n    void tick() {\n        dao.stop();\n    }\n}\n",
           dao: dao_src}, "T1", True)
    check("T1_SERVICE_STATEMENT_GREEN", {service: "package a;\npublic class SessionLifecycleService implements TcpSessionService {\n"
           "    private SessionTable dao;\n    void tick() {\n        dao.insertSession(null);\n    }\n}\n",
           dao: dao_src}, "T1", False)
    check("T2_SERVICE_HOLDS_POJO_TRUE_RED", {service: "package a;\npublic class SessionLifecycleService implements TcpSessionService {\n"
           "    private SessionRecord record;\n    void tick() {\n        record.getSessionId();\n    }\n}\n",
           pojo: pojo_src}, "T2", True)
    check("T2_CONTROLLER_CONSTRUCTS_POJO_TRUE_RED", {controller: "package a;\npublic class Framework implements TcpSessionController {\n"
           "    void tick() {\n        SessionRecord r = new SessionRecord();\n    }\n}\n",
           pojo: pojo_src}, "T2", True)
    check("T2_DAO_OWNS_POJO_GREEN", {dao: "package a;\npublic class SessionTable implements TcpSessionDao {\n"
           "    private SessionRecord record;\n    public long insertSession(Object ctx) {\n"
           "        return new SessionRecord().getSessionId();\n    }\n"
           "    public void updateConnection(long id, Object ctx) { }\n"
           "    public void deleteSession(long id) { }\n"
           "    public int querySessionCount() { return 0; }\n}\n",
           pojo: pojo_src}, "T2", False)
    check("T3_POJO_HANDWRITTEN_TRUE_RED", {pojo: "package a;\npublic class SessionRecord implements TcpSessionPojo {\n"
           "    private long sessionId;\n    public long getSessionId() { return sessionId; }\n}\n"}, "T3", True)
    check("T3_POJO_LOMBOK_GREEN", {pojo: pojo_src}, "T3", False)
    check("T4_FUNCTIONAL_PARAM_TRUE_RED", {dao: "package a;\npublic class SessionTable implements TcpSessionDao {\n"
           "    public void update(long id, java.util.function.Consumer<Object> body) { }\n}\n"},
          "T4", True)
    check("T4_NAMED_ENTRIES_GREEN", {dao: dao_src}, "T4", False)
    check("T4_STATEMENT_MISSING_TRUE_RED", {"a/SoloDao.java": "package a;\npublic class SoloDao implements TcpSessionDao { }\n"},
          "T4", True)

    cases.append(("STATEMENT_METHOD_TRUE_RED", is_statement_method("stop") is False))
    cases.append(("STATEMENT_METHOD_GREEN", is_statement_method("insertSession") is True))
    good = {"a/BizService.java": {"T2": 1}}
    entry = {"a/BizService.java": {"judge": "T2", "calls": 1, "reason": "stock"}}
    cases.append(("ALLOWLIST_GREEN", evaluate(good, entry) == []))
    cases.append(("UNDECLARED_TRUE_RED", any(x.startswith("VIOLATION UNDECLARED")
                                            for x in evaluate({"a/Other.java": {"T1": 1}}, entry))))
    cases.append(("CALLS_INCREASE_TRUE_RED", any(x.startswith("VIOLATION CALLS_INCREASE")
                                                for x in evaluate({"a/BizService.java": {"T2": 2}}, entry))))
    cases.append(("STALE_TRUE_RED", any(x.startswith("STALE ")
                                       for x in evaluate({}, entry))))
    bad = dict(entry)
    bad["a/BizService.java"] = {"judge": "T3", "calls": 1, "reason": "stock"}
    cases.append(("JUDGE_MISMATCH_TRUE_RED", any(x.startswith("VIOLATION UNDECLARED")
                                                for x in evaluate(good, bad))))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-34s %s" % (name, "OK" if ok else "FAIL"))
    print("tcpsession-layer-access-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".")
    parser.add_argument("--report", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    return run(Path(args.root).resolve(), args.report)


if __name__ == "__main__":
    raise SystemExit(main())
