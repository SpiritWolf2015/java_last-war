#!/usr/bin/env python3
"""四层架构卫生门禁：J1 静态常量位置 / J2 契约声明覆盖 / J3 类名后缀一致 / J4 transient 有效性。

规范见 .codebuddy/rules/BattleSession拆分开发规则.md 4.1.2，接入 check_all.py 第 11 步。
两套既有门禁都按「声明 / 构造点即纳入」：BattleLayerContractTest 只纳入已声明契约的类，
check_di_contract_coverage.py 只按 DI 构造点 + BUSINESS_SUFFIXES 后缀纳入。本脚本补的是
「按职责应声明却未声明」「常量 / 命名 / transient 形态」这四类独立判据。

用法：
    python scripts/ci/check_layer_hygiene.py --root <仓库根> [--all]
    python scripts/ci/check_layer_hygiene.py --self-test

判据：
  J1 声明契约的类 SHALL NOT 承载 static final 基本类型 / String 常量（Logger、
     serialVersionUID、数组 / 集合 / 容器、类名以 Consts / Constants / Config 结尾者豁免）。
  J2 类名带 Controller/Service/Dao/Pojo/Facade/Registry/Manager/Repository 后缀却
     未声明任何契约（含继承链）SHALL 报违规；装配类 / 框架 / *Utils / BattleSession 豁免。
  J3 类名后缀与契约层次不一致 SHALL 报违规（Controller -> *Controller，Service -> *Service，
     Dao -> *Dao，Pojo -> *Pojo）。
  J4 未实现 Serializable / Externalizable（含继承链）的类上 SHALL NOT 出现 transient 字段。

基线 layer_hygiene_allowlist.txt 每行 rel_key|J1,J2,J3,J4|reason：
按「文件 + 判据子集」精确登记，多报（STALE）/ 少报（VIOLATION）均阻断，条目只减不增。
"""

from __future__ import annotations

import argparse
import io
import os
import re
import sys
from collections import defaultdict
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server", "central-server",
           "balance-server", "robot-client", "all-in-one")
EXCLUDE_DIRS = {"target", "generated-sources", ".git", "build"}
RULES = ("J1", "J2", "J3", "J4")

# 三套作用域契约的四个层次名；group(2) 即层次。
CONTRACT_RE = re.compile(r"\b(?:InBattle|Process|TcpSession)(Controller|Service|Dao|Pojo)\b")
IMPLEMENTS_RE = re.compile(r"\bimplements\s+([^{;]+)")
EXTENDS_RE = re.compile(r"\bextends\s+([\w.]+)")
CLASS_DECL_RE = re.compile(
    r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
SERIALIZABLE_RE = re.compile(r"\b(?:java\.io\.)?(?:Serializable|Externalizable)\b")

# J2 关注的业务后缀；J3 额外要求后缀与层次一致。
LAYER_SUFFIXES = ("Controller", "Service", "Dao", "Pojo", "Facade", "Registry",
                  "Manager", "Repository")
SUFFIX_LAYER = {"Controller": "Controller", "Service": "Service",
                "Dao": "Dao", "Pojo": "Pojo"}

# 按既有落点豁免 J2：装配类、框架类、静态工具、战斗状态中心 facade。
J2_EXEMPT_SUFFIXES = (
    "Seed", "Module", "RootComponent", "Configuration", "GraphEntry", "Factory",
    "Component", "Assembler", "Wiring", "Bootstrap", "Runtime", "Context", "Handler",
    "Listener", "Adapter", "Event", "Result", "Enum", "Exception", "Generator",
    "Comparator", "Utils", "Helper", "View", "Access", "Gateway", "Parser", "Encoder",
    "Decoder", "Codec", "Server", "Client", "Connector", "Test")
J2_EXEMPT_NAMES = {"BattleSession"}

# J1 只数不可变的基本类型 / String 常量。
PRIMITIVE_TYPES = {"boolean", "byte", "short", "int", "long", "char", "float", "double",
                   "String", "Boolean", "Byte", "Short", "Integer", "Long", "Character",
                   "Float", "Double"}
J1_EXEMPT_NAMES = {"serialVersionUID", "LOGGER", "log", "logger"}
J1_EXEMPT_CLASS_SUFFIXES = ("Consts", "Constants", "Config")

ALLOWLIST_HEADER = (
    "# 四层架构卫生存量基线。\n"
    "# 每行：相对路径(POSIX)|判据子集(逗号分隔)|理由；首个 # 之后为注释。\n"
    "# 子集须与文件实际命中的判据精确一致：少报按 VIOLATION 阻断，多报按 STALE 阻断。\n"
    "# 条目只减不增，逐批销项到 0；新写代码即被 --all 全量硬门禁拦住。\n")


def strip_comments(source: str) -> str:
    """剔除块注释与行注释，避免 Javadoc 里的注解 / 契约字样误判。"""
    source = re.sub(r"/\*[\s\S]*?\*/", "", source)
    return re.sub(r"//[^\n]*", "", source)


def parse_field(line: str):
    """解析字段声明行，返回 (修饰符集合, 类型, 字段名)；非字段或复杂类型返回 None。"""
    text = line.strip()
    if not text or text.startswith("@"):
        return None
    head_part = text.split("=", 1)[0]
    # 只在等号前判方法调用；`private transient HeroAiState heroAi = new HeroAiState(this);`
    # 这类字段初始化带构造器调用，SHALL 仍被 J4 捕获。
    if "(" in head_part:
        return None
    head = head_part.rstrip().rstrip(";").strip()
    if not head:
        return None
    parts = head.split()
    if len(parts) < 3:
        return None
    modifiers = set(parts[:-2])
    allowed_mods = {"public", "protected", "private", "static", "final",
                    "transient", "volatile"}
    if not modifiers or not modifiers.issubset(allowed_mods):
        return None
    field_type = parts[-2]
    field_name = parts[-1]
    # 数组 / 全限定类名允许（J1 靠 PRIMITIVE_TYPES 精确过滤，J4 只看 transient）；
    # 泛型尖括号与逗号折行会切开类型名，直接跳过。
    if any(c in field_type for c in "<>?,"):
        return None
    if not re.match(r"^[A-Za-z_]\w*$", field_name):
        return None
    return modifiers, field_type, field_name


class ClassInfo:
    """单个顶层类型的形态摘要。"""

    def __init__(self, rel: str, kind: str, contracts: set, extends: str,
                 serializable: bool, constants: list, transients: list):
        self.rel = rel
        self.kind = kind
        self.contracts = contracts
        self.extends = extends
        self.serializable = serializable
        self.constants = constants
        self.transients = transients


def simple_name(text: str) -> str:
    """取全限定名 / 泛型类型的简单类名。"""
    return text.strip().split(".")[-1].split("<")[0].strip()


def suffix_of(name: str) -> str:
    """返回类名命中的业务后缀，未命中返回空串。"""
    for suffix in LAYER_SUFFIXES:
        if name.endswith(suffix):
            return suffix
    return ""


def is_j2_exempt(name: str) -> bool:
    """J2 豁免：装配类 / 框架类 / Utils / 指定名字。"""
    if name in J2_EXEMPT_NAMES:
        return True
    return any(name.endswith(s) for s in J2_EXEMPT_SUFFIXES)


def resolve_contracts(name: str, infos: dict[str, ClassInfo], seen: set | None = None) -> set:
    """沿 extends 链解析契约层次集合；继承基类契约的子类视为已声明。"""
    seen = seen or set()
    if name in seen:
        return set()
    info = infos.get(name)
    if info is None:
        return set()
    if info.contracts:
        return info.contracts
    if not info.extends:
        return set()
    return resolve_contracts(info.extends, infos, seen | {name})


def resolve_serializable(name: str, infos: dict[str, ClassInfo], seen: set | None = None) -> bool:
    """沿 extends 链判断是否具备 Java 原生序列化语义。"""
    seen = seen or set()
    if name in seen:
        return False
    info = infos.get(name)
    if info is None:
        return False
    if info.serializable:
        return True
    if not info.extends:
        return False
    return resolve_serializable(info.extends, infos, seen | {name})


def analyze(sources: dict[str, str]) -> dict[str, set]:
    """返回 rel -> 命中的判据集合。sources 为相对 POSIX 路径到源码文本的映射。"""
    infos: dict[str, ClassInfo] = {}
    for rel, text in sorted(sources.items()):
        code = strip_comments(text)
        decl = CLASS_DECL_RE.search(code)
        if decl is None:
            continue
        kind, name = decl.group(1), decl.group(2)
        impl = IMPLEMENTS_RE.search(code)
        impl_text = impl.group(1) if impl else ""
        contracts = {m.group(1) for m in CONTRACT_RE.finditer(impl_text)}
        ext = EXTENDS_RE.search(code)
        extends = simple_name(ext.group(1)) if ext else ""
        serializable = bool(SERIALIZABLE_RE.search(impl_text))
        constants, transients = [], []
        for line in code.splitlines():
            parsed = parse_field(line)
            if parsed is None:
                continue
            modifiers, field_type, field_name = parsed
            if ({"static", "final"}.issubset(modifiers)
                    and field_type in PRIMITIVE_TYPES
                    and field_name not in J1_EXEMPT_NAMES
                    and "Logger" not in field_type):
                constants.append(field_name)
            if "transient" in modifiers:
                transients.append(field_name)
        infos[name] = ClassInfo(rel, kind, contracts, extends, serializable,
                                constants, transients)

    violations: dict[str, set] = defaultdict(set)
    for name, info in infos.items():
        if info.kind != "class":
            continue
        rel = info.rel
        contracts = resolve_contracts(name, infos)
        suffix = suffix_of(name)
        exempt_j1 = any(name.endswith(s) for s in J1_EXEMPT_CLASS_SUFFIXES)
        if info.constants and contracts and not exempt_j1:
            violations[rel].add("J1")
        if suffix and not contracts and not is_j2_exempt(name):
            violations[rel].add("J2")
        if contracts and suffix in SUFFIX_LAYER and suffix not in contracts:
            violations[rel].add("J3")
        if info.transients and not resolve_serializable(name, infos):
            violations[rel].add("J4")
    return dict(violations)


def detail_lines(sources: dict[str, str], violations: dict[str, set]) -> dict[str, list]:
    """为每个违规文件生成可读的判据明细。"""
    result: dict[str, list] = {}
    for rel, rules in violations.items():
        code = strip_comments(sources.get(rel, ""))
        decl = CLASS_DECL_RE.search(code)
        name = decl.group(2) if decl else "?"
        lines = []
        for rule in sorted(rules):
            if rule == "J1":
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and {"static", "final"}.issubset(parsed[0]):
                        names.append(parsed[2])
                lines.append("J1 static final constants in contract class: "
                             + ", ".join(names))
            elif rule == "J2":
                lines.append("J2 business-suffixed class declares no layer contract: " + name)
            elif rule == "J3":
                lines.append("J3 class-name suffix mismatches declared contract layer: " + name)
            else:
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and "transient" in parsed[0]:
                        names.append(parsed[2])
                lines.append("J4 transient without Serializable: " + ", ".join(names))
        result[rel] = lines
    return result


def evaluate(violations: dict[str, set], allowlist: dict[str, set]) -> list:
    """对比违规与基线，返回 (级别, rel, 说明)；VIOLATION 与 STALE 都须阻断。"""
    problems = []
    for rel, rules in sorted(violations.items()):
        declared = allowlist.get(rel)
        if declared is None:
            problems.append(("VIOLATION", rel,
                             "unregistered: " + ",".join(sorted(rules))))
            continue
        missing = rules - declared
        if missing:
            problems.append(("VIOLATION", rel,
                             "undeclared rules: " + ",".join(sorted(missing))))
    for rel, declared in sorted(allowlist.items()):
        actual = violations.get(rel, set())
        stale = declared - actual
        if stale:
            tail = " (no violations left)" if not actual else ""
            problems.append(("STALE", rel,
                             "retire rules: " + ",".join(sorted(stale)) + tail))
    return problems


def load_allowlist(path: Path) -> dict[str, set]:
    """读取基线；返回 rel -> 判据集合。格式错误直接抛错。"""
    result: dict[str, set] = {}
    if not path.is_file():
        return result
    for raw in io.open(str(path), encoding="utf-8").read().splitlines():
        line = raw.split("#", 1)[0].strip()
        if not line:
            continue
        parts = line.split("|")
        if len(parts) < 2:
            raise ValueError("bad allowlist line: " + raw)
        rel = parts[0].strip()
        rules = {x.strip() for x in parts[1].split(",") if x.strip()}
        unknown = rules - set(RULES)
        if unknown:
            raise ValueError("unknown rules in allowlist: " + ",".join(sorted(unknown)))
        if rel in result:
            raise ValueError("duplicate allowlist entry: " + rel)
        result[rel] = rules
    return result


def read(path: Path) -> str:
    """按 UTF-8 读取源码，忽略不可解码字节。"""
    return io.open(str(path), encoding="utf-8", errors="ignore").read()


def java_main_sources(root: Path) -> dict[str, str]:
    """收集 8 个模块 src/main/java 下的全部 .java，返回 POSIX 相对路径到文本。"""
    sources: dict[str, str] = {}
    for mod in MODULES:
        base = root / mod / "src" / "main" / "java"
        if not base.is_dir():
            continue
        for dirpath, dirnames, filenames in os.walk(str(base)):
            dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
            for filename in filenames:
                if not filename.endswith(".java"):
                    continue
                path = Path(dirpath) / filename
                rel = path.relative_to(root).as_posix()
                sources[rel] = read(path)
    return sources


def run_self_test() -> int:
    """七组十二断言真红：锁定 J1~J4 判据、继承链、豁免、STALE 子集校验不被改空。"""
    cases = []

    # CASE 1：J1 静态常量真红 + Logger / 非契约类 / 常量类豁免绿
    red = {"a/A.java": "package a;\npublic class A implements InBattlePojo {\n"
           "    public static final int FOO = 1;\n}\n"}
    green = {"a/A.java": "package a;\npublic class A implements InBattlePojo {\n"
             "    private static final Logger LOGGER = null;\n"
             "    private static final long serialVersionUID = 1L;\n}\n",
             "a/B.java": "package a;\npublic class B {\n"
             "    public static final int FOO = 1;\n}\n",
             "a/CConsts.java": "package a;\npublic class CConsts implements InBattlePojo {\n"
             "    public static final int FOO = 1;\n}\n"}
    cases.append(("J1_TRUE_RED", "J1" in analyze(red).get("a/A.java", set())))
    cases.append(("J1_EXEMPT_GREEN", analyze(green) == {}))

    # CASE 2：J2 Controller 无契约真红 + 已声明 / Utils / Configuration 绿
    red2 = {"a/HeroAiController.java": "package a;\npublic class HeroAiController {\n"
            "    private int state;\n}\n"}
    green2 = {"a/HeroAiState.java": "package a;\npublic class HeroAiState "
              "implements InBattlePojo {\n    private int state;\n}\n",
              "a/HeroUtils.java": "package a;\npublic class HeroUtils {\n}\n",
              "a/SceneHandlerConfiguration.java": "package a;\n"
              "public class SceneHandlerConfiguration {\n}\n"}
    cases.append(("J2_TRUE_RED", "J2" in analyze(red2).get("a/HeroAiController.java", set())))
    cases.append(("J2_DECLARED_GREEN", analyze(green2) == {}))

    # CASE 3：J3 后缀不符真红 + 一致绿
    red3 = {"a/RobotController.java": "package a;\npublic class RobotController "
            "implements InBattleService {\n}\n"}
    green3 = {"a/BattleService.java": "package a;\npublic class BattleService "
              "implements InBattleService {\n}\n",
              "a/HeroAiState.java": "package a;\npublic class HeroAiState "
              "implements InBattlePojo {\n}\n"}
    cases.append(("J3_TRUE_RED", "J3" in analyze(red3).get("a/RobotController.java", set())))
    cases.append(("J3_MATCH_GREEN", analyze(green3) == {}))

    # CASE 4：J4 无 Serializable transient 真红 + 有 Serializable 绿
    red4 = {"a/Hero.java": "package a;\npublic class Hero implements InBattlePojo {\n"
            "    private transient HeroAiState heroAi;\n}\n"}
    green4 = {"a/BaseEntity.java": "package a;\npublic abstract class BaseEntity "
              "implements Serializable {\n}\n",
              "a/ChildEntity.java": "package a;\npublic class ChildEntity "
              "extends BaseEntity {\n    private transient Object cache;\n}\n"}
    cases.append(("J4_TRUE_RED", "J4" in analyze(red4).get("a/Hero.java", set())))
    cases.append(("J4_SERIALIZABLE_GREEN", analyze(green4) == {}))

    # CASE 5：继承链——子类继承基类契约不报 J2/J3，继承 Serializable 不报 J4
    chain = {"a/BaseState.java": "package a;\npublic class BaseState "
             "implements InBattlePojo {\n}\n",
             "a/RobotState.java": "package a;\npublic class RobotState "
             "extends BaseState {\n}\n"}
    cases.append(("INHERITED_CONTRACT_GREEN", analyze(chain) == {}))

    # CASE 6：STALE 与未登记判据的子集校验
    fake_violations = {"a/A.java": {"J1"}}
    cases.append(("STALE_TRUE_RED",
                  any(p[0] == "STALE" for p in evaluate(fake_violations,
                                                        {"a/A.java": {"J1", "J4"}}))))
    cases.append(("MISSING_RULE_TRUE_RED",
                  any(p[0] == "VIOLATION" for p in evaluate(fake_violations,
                                                            {"a/A.java": set()}))))

    # CASE 7：同一文件多判据，基线子集精确匹配时绿灯
    combo = {"a/A.java": "package a;\npublic class AController implements InBattlePojo {\n"
             "    public static final int FOO = 1;\n"
             "    private transient Object cache;\n}\n"}
    combo_result = analyze(combo).get("a/A.java", set())
    cases.append(("COMBO_SUBSET_GREEN",
                  combo_result == {"J1", "J3", "J4"}
                  and evaluate({"a/A.java": combo_result},
                               {"a/A.java": {"J1", "J3", "J4"}}) == []))

    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("  %-28s %s" % (name, "OK" if ok else "FAIL"))
    print("layer-hygiene-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="四层架构卫生门禁 J1~J4（跨平台）")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    parser.add_argument("--all", action="store_true",
                        help="全量扫描（默认即为全量硬门禁，保留参数与其它门禁一致）")
    parser.add_argument("--self-test", action="store_true", help="运行七组十二断言真红自测后退出")
    args = parser.parse_args()

    if args.self_test:
        return run_self_test()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 1

    allowlist_path = Path(__file__).with_name("layer_hygiene_allowlist.txt")
    if run_self_test() != 0:
        return 1
    try:
        allowlist = load_allowlist(allowlist_path)
    except ValueError as exc:
        print("ERROR: %s" % exc, file=sys.stderr)
        return 1

    sources = java_main_sources(root)
    violations = analyze(sources)
    problems = evaluate(violations, allowlist)
    details = detail_lines(sources, violations)

    blocks = [p for p in problems if p[0] == "VIOLATION"]
    stales = [p for p in problems if p[0] == "STALE"]
    for level, rel, why in problems:
        print("%s %s %s" % (level, rel, why))
        for line in details.get(rel, []):
            print("    " + line)

    print("layer-hygiene: mode=all scanned=%d allowlist=%d violations=%d stale=%d"
          % (len(sources), len(allowlist), len(blocks), len(stales)))
    if blocks or stales:
        print("FAILED: layer hygiene violations or stale allowlist entries",
              file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
