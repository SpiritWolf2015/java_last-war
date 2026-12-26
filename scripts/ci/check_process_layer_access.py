#!/usr/bin/env python3
"""进程级四层契约调用级单向与类 DB 访问模式门禁（change enforce-process-layer-crud-access）。

按 `implements` 声明识别 ProcessController / ProcessService / ProcessDao / ProcessPojo，
再以词法扫描（去块注释 / 行注释 / 字符串）建立「变量名 -> 层次」映射，检出：
  P1 controller 运行期调用 dao 业务方法 / service 反向调用 controller / dao 调用上层
     （装配期 `new XxxDao(...)` 与把 dao 作为参数注入 SHALL 视为合法，design D1）；
  P2 controller / service 对 ProcessPojo 类型接收者调用状态变更方法；
  P3 ProcessPojo（非 enum）SHALL 用 Lombok 生成访问器且源码只保留字段 / 构造器 / 注解；
  P4 dao 层方法签名 SHALL NOT 出现函数式接口参数。

存量由 process_layer_access_allowlist.txt 以只减不增方式登记
（<rel_key>|<judge>|<calls>|<reason>）：未登记违规 / 调用数增加 / STALE 均阻断。
用法：
    python scripts/ci/check_process_layer_access.py [--root <repo>] [--report] [--self-test]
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
ALLOWLIST_NAME = "process_layer_access_allowlist.txt"
LAYERS = ("ProcessController", "ProcessService", "ProcessDao", "ProcessPojo")
RANK = {"ProcessController": 0, "ProcessService": 1, "ProcessDao": 2, "ProcessPojo": 3}

IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_RE = re.compile(r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
CONTRACT_RE = re.compile(r"\b(ProcessController|ProcessService|ProcessDao|ProcessPojo)\b")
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
STATE_MUTATORS = re.compile(r"^(?:set|add|put|clear|remove|delete|insert|update|reset|"
                            r"replace|offer|push|pop|write|mark|increase|decrease)\w*")
ASSEMBLY_CALLS = frozenset(("configure", "init", "start", "close", "shutdown", "destroy",
                            "setGlobalActor", "configureStateChannel", "register", "registerHandler"))
# 规则 3 第 1 类框架 command 通道骨架：ProcessGlobalActorRuntime 消费 ProcessGlobalInbox，
# 与 InBattle 的 BattleInbox 同构，SHALL NOT 记为越层业务调用（design Non-Goals）。
FRAMEWORK_INBOX_OWNER = "ProcessGlobalActorRuntime"
FRAMEWORK_INBOX = "ProcessGlobalInbox"
FRAMEWORK_INBOX_METHODS = frozenset(("offer", "poll", "size"))

ALLOWLIST_HEADER = (
    "# 进程级四层调用级门禁存量基线（只减不增）。\n"
    "# 每行：<模块>/<相对 src/main/java 的路径>|<judge>|<calls>|<reason>\n"
    "# judge: P1 / P2 / P3 / P4；calls 为该判据实测违规点数，只减不增。\n"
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
    # 方法参数（只取简单类型 + 名字）
    for m in re.finditer(r"\(([^)]*)\)", clean):
        for part in m.group(1).split(","):
            words = part.strip().split()
            if len(words) >= 2:
                result[words[-1]] = words[-2].split("<")[0].split(".")[-1]
    return result


def analyze(sources: dict[str, str]) -> dict[str, dict[str, int]]:
    """返回 rel_key -> {judge: 违规点数}。"""
    by_file, by_name = layer_index(sources)
    layer_of_name = {name: layer for name, (_, layer) in by_name.items()}
    result: dict[str, dict[str, int]] = {}

    def add(rel: str, judge: str, n: int = 1) -> None:
        result.setdefault(rel, {}).setdefault(judge, 0)
        result[rel][judge] += n

    owners_by_file = {r: n for n, (r, _) in by_name.items()}
    for rel, layer in by_file.items():
        clean = strip_comments(sources[rel])
        vars_map = declared_vars(clean)
        owner_name = owners_by_file.get(rel, "")

        # P3: pojo 贫血（非 enum）
        if layer == "ProcessPojo":
            cm = CLASS_RE.search(clean)
            is_enum = cm is not None and cm.group(1) == "enum"
            if not is_enum:
                methods = []
                for m in METHOD_DECL_RE.finditer(clean):
                    methods.append(m.group(1))
                cls_name = cm.group(2) if cm else ""
                handwritten = [x for x in methods if x != cls_name]
                if not LOMBOK_RE.search(sources[rel]) or handwritten:
                    add(rel, "P3", max(1, len(handwritten)))

        # P4: dao 函数式参数
        if layer == "ProcessDao":
            for m in re.finditer(r"\(([^)]*)\)", clean):
                params = m.group(1)
                if any(ft in params for ft in FUNCTIONAL_TYPES):
                    add(rel, "P4")

        # P1 / P2: 调用级判据
        if layer in ("ProcessController", "ProcessService", "ProcessDao"):
            for line in clean.splitlines():
                if METHOD_DECL_RE.match(line):
                    continue
                for m in CALL_RE.finditer(line):
                    var, method = m.group(1), m.group(2)
                    target = layer_of_name.get(vars_map.get(var, ""))
                    if target is None:
                        continue
                    # 框架命令通道骨架例外：唯一具名边界，SHALL NOT 扩成可扩充豁免清单
                    target_name = vars_map.get(var, "")
                    if (owner_name == FRAMEWORK_INBOX_OWNER and target_name == FRAMEWORK_INBOX
                            and method in FRAMEWORK_INBOX_METHODS):
                        continue
                    # P1 单向：下层不得调用上层；controller 不得运行期调用 dao 业务方法
                    if target == "ProcessController" and layer != "ProcessController":
                        add(rel, "P1")
                    elif target == "ProcessService" and RANK[layer] > RANK[target]:
                        add(rel, "P1")
                    elif (layer == "ProcessController" and target == "ProcessDao"
                          and method not in ASSEMBLY_CALLS):
                        add(rel, "P1")
                    # P2 pojo 状态变更只允许 dao
                    if (target == "ProcessPojo" and layer in ("ProcessController", "ProcessService")
                            and STATE_MUTATORS.match(method)):
                        add(rel, "P2")
    return result


def load_allowlist(path: Path) -> tuple[dict[str, dict], list[str]]:
    entries: dict[str, dict] = {}
    errors: list[str] = []
    if not path.is_file():
        return entries, []
    for raw in io.open(path, encoding="utf-8", errors="replace").read().splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 4:
            errors.append("VIOLATION ALLOWLIST_FORMAT " + line)
            continue
        key, judge, calls, reason = (p.strip() for p in parts)
        if judge not in ("P1", "P2", "P3", "P4") or not calls.isdigit() or not reason:
            errors.append("VIOLATION ALLOWLIST_FIELDS " + key)
            continue
        if key in entries:
            errors.append("VIOLATION ALLOWLIST_DUPLICATE " + key)
            continue
        entries[key] = {"judge": judge, "calls": int(calls), "reason": reason}
    return entries, errors


def evaluate(measured: dict[str, dict[str, int]], entries: dict[str, dict],
             parse_errors: list[str] | None = None) -> list[str]:
    violations = list(parse_errors or [])
    for key, judges in sorted(measured.items()):
        for judge, n in sorted(judges.items()):
            entry = entries.get(key)
            if entry is None or entry["judge"] != judge:
                violations.append("VIOLATION UNDECLARED %s %s calls=%d" % (key, judge, n))
            elif n > entry["calls"]:
                violations.append("VIOLATION CALLS_INCREASE %s %s declared=%d measured=%d"
                                  % (key, judge, entry["calls"], n))
            elif n < entry["calls"]:
                violations.append("STALE_CALLS %s %s declared=%d measured=%d"
                                  % (key, judge, entry["calls"], n))
    for key in sorted(entries):
        if key not in measured or entries[key]["judge"] not in measured[key]:
            violations.append("STALE %s SHALL 从基线销项" % key)
    return violations


def run(root: Path, report: bool = False) -> int:
    sources = read_sources(root)
    measured = analyze(sources)
    entries, parse_errors = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(measured, entries, parse_errors)
    if report:
        for key, judges in sorted(measured.items()):
            print("  %s %s" % (key, judges))
    for v in violations:
        print(v)
    print("process-layer-access: scanned=%d violations=%d allowlist=%d"
          % (len(sources), len(violations), len(entries)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：四类判据各至少一个真红 + 绿色对照 + 基线一致性。"""
    cases: list[tuple[str, bool]] = []

    def check(sources: dict[str, str], judge: str, expect: bool) -> None:
        m = analyze(sources)
        hit = any(judge in judges for judges in m.values())
        cases.append((judge + ("_TRUE_RED" if expect else "_GREEN"), hit == expect))

    dao = "a/ConfigDao.java"
    pojo = "a/ConfigPojo.java"
    check({"a/Startup.java": "package a;\npublic class Startup implements ProcessController {\n"
           "    private ConfigDao dao;\n    void tick() {\n        dao.findById(1L);\n    }\n}\n",
           dao: "package a;\npublic class ConfigDao implements ProcessDao {\n"
           "    public Object findById(long id) { return null; }\n}\n"}, "P1", True)
    check({"a/Startup.java": "package a;\npublic class Startup implements ProcessController {\n"
           "    private ConfigDao dao;\n    void start() { dao = new ConfigDao(); configure(dao); }\n"
           "    void configure(ConfigDao d) { }\n}\n",
           dao: "package a;\npublic class ConfigDao implements ProcessDao { }\n"}, "P1", False)
    check({"a/BizService.java": "package a;\npublic class BizService implements ProcessService {\n"
           "    private ConfigPojo pojo;\n    void tick() {\n        pojo.setName(\"x\");\n    }\n}\n",
           pojo: "package a;\n@Getter\npublic class ConfigPojo implements ProcessPojo {\n"
           "    private String name;\n}\n"}, "P2", True)
    check({"a/BizService.java": "package a;\npublic class BizService implements ProcessService {\n"
           "    private ConfigPojo pojo;\n    void tick() {\n        pojo.getName();\n    }\n}\n",
           pojo: "package a;\n@Getter\npublic class ConfigPojo implements ProcessPojo {\n"
           "    private String name;\n}\n"}, "P2", False)
    check({pojo: "package a;\npublic class ConfigPojo implements ProcessPojo {\n"
           "    private String name;\n    public String getName() { return name; }\n}\n"}, "P3", True)
    check({pojo: "package a;\n@Getter\npublic class ConfigPojo implements ProcessPojo {\n"
           "    private String name;\n}\n"}, "P3", False)
    check({dao: "package a;\npublic class ConfigDao implements ProcessDao {\n"
           "    public void update(long id, java.util.function.Consumer<Object> body) { }\n}\n"}, "P4", True)
    check({dao: "package a;\npublic class ConfigDao implements ProcessDao {\n"
           "    public void update(long id, Object value) { }\n}\n"}, "P4", False)
    good = {"a/BizService.java": {"P2": 1}}
    entry = {"a/BizService.java": {"judge": "P2", "calls": 1, "reason": "stock"}}
    cases.append(("ALLOWLIST_GREEN", evaluate(good, entry) == []))
    cases.append(("UNDECLARED_TRUE_RED", any(x.startswith("VIOLATION UNDECLARED")
                                            for x in evaluate({"a/Other.java": {"P1": 1}}, entry))))
    cases.append(("CALLS_INCREASE_TRUE_RED", any(x.startswith("VIOLATION CALLS_INCREASE")
                                                for x in evaluate({"a/BizService.java": {"P2": 2}}, entry))))
    cases.append(("STALE_TRUE_RED", any(x.startswith("STALE ")
                                       for x in evaluate({}, entry))))
    bad = dict(entry)
    bad["a/BizService.java"] = {"judge": "P3", "calls": 1, "reason": "stock"}
    cases.append(("JUDGE_MISMATCH_TRUE_RED", any(x.startswith("VIOLATION UNDECLARED")
                                                for x in evaluate(good, bad))))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-30s %s" % (name, "OK" if ok else "FAIL"))
    print("process-layer-access-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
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
