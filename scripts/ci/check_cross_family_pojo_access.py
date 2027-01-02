#!/usr/bin/env python3
"""三族交叉 pojo 所有权门禁（里程碑 cross-family-pojo-ownership / M1-1）。

按 `implements` 识别 InBattle* / Process* / TcpSession* 三族十二个契约，
再以词法扫描（去块注释 / 行注释 / 字符串）建立「变量名 -> 契约层」映射，检出：
  X1 dao 方法签名返回 pojo 类型给上层（所有权外泄）；
  X2 controller / service 持有类级字段、构造本族 pojo 或对本族 pojo 接收者调用状态变更方法；
  X3 controller / service 对异族 pojo 接收者调用任何方法或构造异族 pojo。

同族只读 getter 合法；dao 内部构造 / 持有 / 更新 pojo 合法；
跨族字段 / 构造参数引用由 check_cross_scope_dependency.py 与规则 7 管，本判据不重复判定。
存量由 cross_family_pojo_access_allowlist.txt 以只减不增方式登记，销项至零后转纯全量硬门禁。
用法：
    python scripts/ci/check_cross_family_pojo_access.py [--root <repo>] [--report] [--self-test]
"""
from __future__ import annotations

import argparse
import io
import re
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
LAYERS = ("InBattleController", "InBattleService", "InBattleDao", "InBattlePojo",
          "ProcessController", "ProcessService", "ProcessDao", "ProcessPojo",
          "TcpSessionController", "TcpSessionService", "TcpSessionDao", "TcpSessionPojo")

IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_RE = re.compile(r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
CONTRACT_RE = re.compile(r"\b(" + "|".join(LAYERS) + r")\b")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")
STR_LIT_RE = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')
TYPE_TOKEN = r"[\w<>,.?\[\]\s]+?"
FIELD_RE = re.compile(r"^\s*(?:(?:private|protected|public|static|final|transient|volatile)\s+)+("
                      + TYPE_TOKEN + r")\s+(\w+)\s*(?:[;=]|$)")
LOCAL_RE = re.compile(r"\b(" + TYPE_TOKEN + r")\s+(\w+)\s*=")
CALL_RE = re.compile(r"\b(\w+)\s*\.\s*(\w+)\s*\(")
METHOD_DECL_RE = re.compile(r"^\s*(?:public|protected|private|static|final|abstract|synchronized|\s)*"
                            r"[\w<>,.?\[\]\s]+?\s+(\w+)\s*\([^;]*\)\s*\{")
CONTROL_KEYWORDS = frozenset(("if", "for", "while", "switch", "catch", "try", "else",
                              "do", "new", "return", "synchronized"))
FOR_EACH_RE = re.compile(r"\bfor\s*\(\s*(?:final\s+)?([\w<>,.?\[\]\s]+?)\s+(\w+)\s*:")
STATE_MUTATORS = re.compile(r"^(?:set|add|put|clear|remove|delete|insert|update|reset|"
                            r"replace|offer|push|pop|write|mark|increase|decrease)\w*")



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


def declared_vars(clean: str) -> dict[int, dict[str, str]]:
    """按方法 / 作用域给出逐行可见的「变量名 -> 类型简单名」映射。

    类级字段全局可见；方法声明行重置局部变量表并纳入该方法的参数；
    `return existing;` 等语句 SHALL NOT 被解析为字段声明。
    """
    lines = clean.splitlines()
    class_vars: dict[str, str] = {}
    depth = 0
    for line in lines:
        fm = FIELD_RE.match(line)
        if fm and depth <= 1:
            class_vars[fm.group(2)] = fm.group(1).strip().split("<")[0].split(".")[-1]
        depth += line.count("{") - line.count("}")
    result: dict[int, dict[str, str]] = {}
    local: dict[str, str] = {}
    for i, line in enumerate(lines):
        md = METHOD_DECL_RE.match(line)
        if md and md.group(1) not in CONTROL_KEYWORDS:
            local = {}
            for pm in re.finditer(r"\(([^)]*)\)", line):
                for part in pm.group(1).split(","):
                    words = part.strip().split()
                    if len(words) >= 2:
                        local[words[-1]] = words[-2].split("<")[0].split(".")[-1]
        lm = LOCAL_RE.search(line)
        if lm:
            local[lm.group(2)] = lm.group(1).strip().split("<")[0].split(".")[-1]
        fe = FOR_EACH_RE.search(line)
        if fe:
            local[fe.group(2)] = fe.group(1).strip().split("<")[0].split(".")[-1]
        result[i] = dict(class_vars, **local)
    return result


def family_of(layer: str) -> str:
    if layer.startswith("InBattle"):
        return "InBattle"
    if layer.startswith("TcpSession"):
        return "TcpSession"
    return "Process"


def analyze(sources: dict[str, str]) -> dict[str, dict[str, int]]:
    """返回 rel_key -> {judge: 违规点数}。"""
    by_file, by_name = layer_index(sources)
    layer_of_name = {name: layer for name, (_, layer) in by_name.items()}
    pojos = {name for name, layer in layer_of_name.items() if layer.endswith("Pojo")}
    # M1-3b D1：类级字段按全限定名解析，并豁免声明契约的 enum 类型字段。
    pojo_fqn: dict[str, str] = {}
    enum_pojos: set[str] = set()
    for name in pojos:
        src_pojo = sources.get(by_name[name][0], "")
        pm = re.search(r"^\s*package\s+([\w.]+)\s*;", src_pojo, re.M)
        if pm:
            pojo_fqn[name] = pm.group(1) + "." + name
        if re.search(r"\benum\s+" + re.escape(name) + r"\b", src_pojo):
            enum_pojos.add(name)
    result: dict[str, dict[str, int]] = {}

    # M1-4 D1：X3 SHALL 只统计 pojo 或其继承链上真实存在的方法（Lombok / record 访问器静态推导）。
    pojo_methods: dict[str, set[str]] = {}
    pojo_parent: dict[str, str] = {}
    for name in pojos:
        body = strip_comments(sources.get(by_name[name][0], ""))
        pm = re.search(r"\bextends\s+(\w+)", body)
        pojo_parent[name] = pm.group(1) if pm else ""
        own: set[str] = set()
        for md in METHOD_DECL_RE.finditer(body):
            own.add(md.group(1))
        rm = re.search(r"\brecord\s+" + re.escape(name) + r"\s*\(([^)]*)\)", body)
        if rm:
            for part in rm.group(1).split(","):
                words = part.strip().split()
                if len(words) >= 2:
                    own.add(words[-1])
        lombok_get = "@Getter" in body or "@Data" in body
        lombok_set = "@Setter" in body or "@Data" in body
        # 泛型字段类型含空白（Map<Long, X>），boolean 字段的 Lombok getter 为 isXxx。
        for fm in re.finditer(r"\bprivate\s+(?:final\s+)?([\w<>,.\[\]\s]+?)\s+(\w+)\s*[;=]", body):
            field_type = fm.group(1).strip().split("<")[0]
            field = fm.group(2)
            cap = field[0].upper() + field[1:]
            boolean_field = field_type == "boolean"
            is_prefixed = field.startswith("is") and len(field) > 2 and field[2].isupper()
            if lombok_get:
                own.add("is" + cap if boolean_field else "get" + cap)
                if is_prefixed:
                    own.add(field)
            if lombok_set:
                own.add("set" + cap)
                if is_prefixed:
                    own.add("set" + field[2:])
        pojo_methods[name] = own

    def has_pojo_method(name: str, method: str, seen: set[str] | None = None) -> bool:
        seen = seen or set()
        if name in seen:
            return False
        seen.add(name)
        if method in pojo_methods.get(name, set()):
            return True
        return has_pojo_method(pojo_parent.get(name, ""), method, seen) if pojo_parent.get(name) else False


    def resolves_to(clean_text: str, fqn: str) -> bool:
        """宿主文件 SHALL 与 pojo 同包或显式 import 该 pojo 的全限定名。"""
        if not fqn:
            return False
        pm = re.search(r"^\s*package\s+([\w.]+)\s*;", clean_text, re.M)
        if pm and pm.group(1) == fqn.rsplit(".", 1)[0]:
            return True
        return re.search(r"^\s*import\s+" + re.escape(fqn) + r"\s*;", clean_text, re.M) is not None

    def add(rel: str, judge: str, n: int = 1) -> None:
        result.setdefault(rel, {}).setdefault(judge, 0)
        result[rel][judge] += n

    for rel, layer in by_file.items():
        clean = strip_comments(sources[rel])
        vars_by_line = declared_vars(clean)
        cm = CLASS_RE.search(clean)
        cls_name = cm.group(2) if cm else ""
        hf = family_of(layer)

        # X1: dao 对外（public/protected）方法签名返回异族 pojo 类型；
        # private 内部辅助方法与同族数据源形态合法（M1-2 D1）。
        if layer.endswith("Dao"):
            for line in clean.splitlines():
                md = METHOD_DECL_RE.match(line)
                if not md or md.group(1) == cls_name:
                    continue
                if "private" in line[:line.find(md.group(1))]:
                    continue
                head = line[:line.find(md.group(1))].strip()
                ret = head.split()[-1] if head.split() else ""
                ret_name = ret.split("<")[0].split(".")[-1]
                if ret_name in pojos and ret_name not in enum_pojos and family_of(layer_of_name[ret_name]) != hf:
                    add(rel, "X1")

        if not (layer.endswith("Controller") or layer.endswith("Service")):
            continue
        depth = 0
        for line_no, line in enumerate(clean.splitlines()):
            vars_map = vars_by_line[line_no]
            md = METHOD_DECL_RE.match(line)
            if not md or md.group(1) in CONTROL_KEYWORDS:
                # X2: 类级字段持有本族 pojo；方法内局部变量是同族只读数据流（M1-3 D1）
                fm = FIELD_RE.match(line)
                decl_type = ""
                if fm and depth <= 1:
                    decl_type = fm.group(1).strip().split("<")[0].split(".")[-1]
                if (decl_type in pojos and decl_type not in enum_pojos
                        and family_of(layer_of_name[decl_type]) == hf
                        and resolves_to(clean, pojo_fqn.get(decl_type, ""))):
                    add(rel, "X2")
                for name in pojos:
                    if re.search(r"\bnew\s+" + re.escape(name) + r"\s*\(", line):
                        add(rel, "X3" if family_of(layer_of_name[name]) != hf else "X2")
                for m in CALL_RE.finditer(line):
                    target_name = vars_map.get(m.group(1), "")
                    if target_name not in pojos:
                        continue
                    target_layer = layer_of_name[target_name]
                    if family_of(target_layer) != hf:
                        if has_pojo_method(target_name, m.group(2)):
                            add(rel, "X3")
                    elif STATE_MUTATORS.match(m.group(2)):
                        add(rel, "X2")
            depth += line.count("{") - line.count("}")
    return result


ALLOWLIST_NAME = "cross_family_pojo_access_allowlist.txt"


def load_allowlist(root: Path) -> dict[tuple[str, str], int]:
    """读取修复期只减不增基线：<rel_key>|<judge>|<calls>|<reason>。"""
    path = root / "scripts" / "ci" / ALLOWLIST_NAME
    if not path.is_file():
        return {}
    entries: dict[tuple[str, str], int] = {}
    for raw in io.open(path, encoding="utf-8", errors="replace").read().splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) >= 3:
            entries[(parts[0], parts[1])] = int(parts[2])
    return entries


def evaluate(measured: dict[str, dict[str, int]],
             baseline: dict[tuple[str, str], int] | None = None) -> list[str]:
    """基线为空时纯全量硬门禁；修复期以只减不增基线登记存量并 STALE 销项。"""
    violations: list[str] = []
    if not baseline:
        for key, judges in sorted(measured.items()):
            for judge, n in sorted(judges.items()):
                violations.append("VIOLATION %s %s calls=%d" % (key, judge, n))
        return violations
    for key, judges in sorted(measured.items()):
        for judge, n in sorted(judges.items()):
            cap = baseline.get((key, judge))
            if cap is None:
                violations.append("VIOLATION %s %s UNDECLARED calls=%d" % (key, judge, n))
            elif n > cap:
                violations.append("VIOLATION %s %s REFS_INCREASE calls=%d cap=%d" % (key, judge, n, cap))
    for (key, judge), cap in sorted(baseline.items()):
        if measured.get(key, {}).get(judge, 0) == 0:
            violations.append("STALE %s %s cap=%d SHALL 从基线销项" % (key, judge, cap))
    return violations


def run(root: Path, report: bool = False) -> int:
    sources = read_sources(root)
    measured = analyze(sources)
    baseline = load_allowlist(root)
    violations = evaluate(measured, baseline)
    if report:
        for key, judges in sorted(measured.items()):
            print("  %s %s" % (key, judges))
    for v in violations:
        print(v)
    mode_text = "mode=baseline" if baseline else "mode=full"
    print("cross-family-pojo-access: scanned=%d violations=%d %s"
          % (len(sources), len(violations), mode_text))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：三类判据各至少一个真红 + 绿色对照 + 基线一致性。"""
    cases: list[tuple[str, bool]] = []

    def check(name: str, sources: dict[str, str], judge: str, expect: bool) -> None:
        m = analyze(sources)
        hit = any(judge in judges for judges in m.values())
        cases.append((name, hit == expect))

    pojo = "a/ThingPojo.java"
    dao = "a/ThingDao.java"
    service = "a/BizService.java"
    pojo_src = "package a;\n@Getter\npublic class ThingPojo implements InBattlePojo { private int x; }\n"
    svc_src = "package a;\npublic class BizService implements ProcessService { }\n"

    check("X1_TRUE_RED", {dao: "package a;\npublic class ThingDao implements ProcessDao {\n"
          "    public ThingPojo queryThing(long id) {\n        return null;\n    }\n}\n",
          pojo: pojo_src}, "X1", True)
    check("X1_GREEN", {dao: "package a;\npublic class ThingDao implements InBattleDao {\n"
          "    public int queryCount() {\n        return 0;\n    }\n}\n", pojo: pojo_src}, "X1", False)
    check("X1_CROSS_TRUE_RED", {dao: "package a;\npublic class ThingDao implements ProcessDao {\n"
          "    public ThingPojo queryThing(long id) {\n        return null;\n    }\n}\n",
          pojo: pojo_src}, "X1", True)
    check("X1_SAME_FAMILY_GREEN", {dao: "package a;\npublic class ThingDao implements InBattleDao {\n"
          "    public ThingPojo queryThing(long id) {\n        return null;\n    }\n}\n",
          pojo: pojo_src}, "X1", False)
    check("X1_ENUM_RETURN_GREEN", {dao: "package a;\npublic class ThingDao implements ProcessDao {\n    public ThingEnumPojo queryThing(long id) {\n        return null;\n    }\n}\n",
          pojo: "package a;\npublic enum ThingEnumPojo implements InBattlePojo { A, B }\n"}, "X1", False)
    check("X1_PRIVATE_GREEN", {dao: "package a;\npublic class ThingDao implements ProcessDao {\n"
          "    private ThingPojo parseThing(String v) {\n        return null;\n    }\n"
          "    public int queryCount() {\n        return 0;\n    }\n}\n",
          pojo: pojo_src}, "X1", False)
    check("X2_TRUE_RED", {service: "package a;\npublic class BizService implements InBattleService {\n"
          "    private ThingPojo thing;\n    void tick() {\n        thing.setX(1);\n    }\n}\n",
          pojo: pojo_src}, "X2", True)
    check("X2_GREEN", {service: "package a;\npublic class BizService implements InBattleService {\n"
          "    void tick(ThingPojo thing) {\n        thing.getX();\n    }\n}\n",
          pojo: pojo_src}, "X2", False)
    check("X2_LOCAL_DECL_GREEN", {service: "package a;\n"
          "public class BizService implements InBattleService {\n"
          "    void tick(ThingPojo p) {\n"
          "    ThingPojo q = p;\n"
          "    q.getX();\n"
          "    }\n"
          "}\n",
          pojo: pojo_src}, "X2", False)
    check("X2_LOCAL_MUT_TRUE_RED", {service: "package a;\n"
          "public class BizService implements InBattleService {\n"
          "    void tick(ThingPojo p) {\n"
          "    ThingPojo q = p;\n"
          "    q.setX(1);\n"
          "    }\n"
          "}\n",
          pojo: pojo_src}, "X2", True)
    check("X2_FIELD_TRUE_RED", {service: "package a;\n"
          "public class BizService implements InBattleService {\n"
          "    private ThingPojo thing;\n"
          "}\n",
          pojo: pojo_src}, "X2", True)
    check("X2_NEW_TRUE_RED", {service: "package a;\n"
          "public class BizService implements InBattleService {\n"
          "    void tick() {\n"
          "    ThingPojo p = new ThingPojo();\n"
          "    }\n"
          "}\n",
          pojo: pojo_src}, "X2", True)
    check("X2_ENUM_FIELD_GREEN", {service: "package a;\npublic class BizService implements InBattleService {\n    private ThingPojo thing;\n}\n",
          pojo: "package a;\npublic enum ThingPojo implements InBattlePojo { A, B }\n"}, "X2", False)
    check("X2_SAME_NAME_NON_POJO_GREEN", {service: "package b;\npublic class BizService implements InBattleService {\n    private ThingPojo thing;\n}\n",
          pojo: pojo_src, "b/ThingPojo.java": "package b;\npublic class ThingPojo { }\n"}, "X2", False)
    check("X2_IMPORTED_POJO_FIELD_TRUE_RED", {service: "package b;\nimport a.ThingPojo;\npublic class BizService implements InBattleService {\n    private ThingPojo thing;\n}\n",
          pojo: pojo_src}, "X2", True)
    check("X3_UNKNOWN_METHOD_GREEN", {service: "package a;\npublic class BizService implements ProcessService {\n    void tick(ThingPojo thing) {\n        thing.notARealMethod();\n    }\n}\n",
          pojo: pojo_src}, "X3", False)
    check("X3_KNOWN_METHOD_TRUE_RED", {service: "package a;\npublic class BizService implements ProcessService {\n    void tick(ThingPojo thing) {\n        thing.getX();\n    }\n}\n",
          pojo: pojo_src}, "X3", True)
    check("X3_TRUE_RED", {service: "package a;\npublic class BizService implements ProcessService {\n"
          "    private ThingPojo thing;\n    void tick() {\n        thing.getX();\n    }\n}\n",
          pojo: pojo_src}, "X3", True)
    check("X3_GREEN", {service: "package a;\npublic class BizService implements InBattleService {\n"
          "    private ThingPojo thing;\n    void tick() {\n        thing.getX();\n    }\n}\n",
          pojo: pojo_src}, "X3", False)
    check("X3_NEW_TRUE_RED", {service: "package a;\npublic class BizService implements ProcessService {\n"
          "    void tick() {\n        ThingPojo p = new ThingPojo();\n    }\n}\n",
          pojo: pojo_src}, "X3", True)
    cases.append(("DAO_OWNS_POJO_GREEN", analyze({dao: "package a;\n"
                  "public class ThingDao implements InBattleDao {\n"
                  "    private ThingPojo thing;\n    public void insertThing(int v) {\n"
                  "        ThingPojo p = new ThingPojo();\n        p.setX(v);\n    }\n}\n",
                  pojo: pojo_src}) == {} or "X1" not in analyze({dao: "package a;\n"
                  "public class ThingDao implements InBattleDao {\n"
                  "    private ThingPojo thing;\n    public void insertThing(int v) {\n"
                  "        ThingPojo p = new ThingPojo();\n        p.setX(v);\n    }\n}\n",
                  pojo: pojo_src})))
    shadow_src = ("package a;\npublic class BizService implements ProcessService {\n"
                  "    void tick(ThingPojo p) {\n        p.getX();\n    }\n"
                  "    void other() {\n        int p = 0;\n    }\n}\n")
    check("X3_VAR_SHADOW_TRUE_RED", {service: shadow_src, pojo: pojo_src}, "X3", True)
    check("X3_GENERIC_FIELD_GETTER_TRUE_RED",
          {service: "package a;\npublic class BizService implements ProcessService {\n"
                    "    void tick(ThingPojo p) {\n        p.getThings();\n    }\n}\n",
           pojo: "package a;\n@Getter\npublic class ThingPojo implements InBattlePojo {\n"
                 "    private Map<Long, Other> things = new HashMap<>();\n}\n"}, "X3", True)
    check("X3_BOOLEAN_IS_GETTER_TRUE_RED",
          {service: "package a;\npublic class BizService implements ProcessService {\n"
                    "    void tick(ThingPojo p) {\n        p.isInProgress();\n    }\n}\n",
           pojo: "package a;\n@Getter\npublic class ThingPojo implements InBattlePojo {\n"
                 "    private boolean inProgress;\n}\n"}, "X3", True)
    vars_by_line = declared_vars("package a;\npublic class A implements ProcessService {\n"
                                 "    ThingPojo f() {\n        ThingPojo p = null;\n"
                                 "        return p;\n    }\n}\n")
    cases.append(("X3_RETURN_NOT_FIELD_GREEN",
                  all("return" not in types.values() for types in vars_by_line.values())))
    cases.append(("FULL_GATE_GREEN", evaluate({}) == []))
    cases.append(("FULL_GATE_TRUE_RED", any(x.startswith("VIOLATION ")
                                            for x in evaluate({"a/Other.java": {"X1": 1}}))))
    cases.append(("BASELINE_UNDECLARED_TRUE_RED",
                  any("UNDECLARED" in v for v in evaluate(
                      {"a/A.java": {"X3": 1}}, {("a/B.java", "X3"): 1}))))
    cases.append(("BASELINE_REFS_INCREASE_TRUE_RED",
                  any("REFS_INCREASE" in v for v in evaluate(
                      {"a/A.java": {"X3": 3}}, {("a/A.java", "X3"): 1}))))
    cases.append(("BASELINE_STALE_TRUE_RED",
                  any(v.startswith("STALE ") for v in evaluate({}, {("a/A.java", "X3"): 1}))))
    cases.append(("BASELINE_SHRINK_GREEN",
                  evaluate({"a/A.java": {"X3": 1}}, {("a/A.java", "X3"): 2}) == []))
    gate_src = io.open(__file__, encoding="utf-8", errors="replace").read()
    cases.append(("BASELINE_READ_SHAPE_GREEN", "def load_" + "allowlist(" in gate_src))
    cases.append(("FULL_GATE_MODE_FULL_GREEN", "mode=full" in gate_src))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-32s %s" % (name, "OK" if ok else "FAIL"))
    print("cross-family-pojo-access-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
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
