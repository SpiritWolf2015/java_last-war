#!/usr/bin/env python3
"""四层架构卫生门禁：J1 静态常量位置 / J2 契约声明覆盖 / J3 类名后缀一致 / J4 transient 有效性 / J5 隐性反向依赖 / J6 实体间对象引用 / J7 业务侧直接写实体 / J8 *Utils 职责边界 / J9 子域不得持有战斗根对象。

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
  J5 声明 InBattlePojo / InBattleDao（含继承链）的类 SHALL NOT 以字段引用「无契约窄接口
     且该接口的实现类声明 Service / Controller 契约」的隐性上层依赖；按实现类层次判定，
     不按接口是否带契约标记判定，SHALL NOT 提供可扩充的豁免清单。
  J6 声明 InBattleEntity（含继承链）的类 SHALL NOT 以字段持有任何实体类型；跨实体引用
     SHALL 只用基本类型主键。实体类型集合由身份契约声明推导，判据随实体接入自动生效。
  J7 controller / service 层源码 SHALL NOT 出现声明为实体类型的接收者上的 setter 调用；
     setter 名由实体字段名按 Lombok 规则推导（生成的方法在源码不可见），接收者集合由局部类型
     声明推导，静态工具调用与非实体类型的同名 setter SHALL NOT 计入 J7；状态变更 SHALL 走 dao
     具名更新入口。
  J8 *Utils SHALL 只承载与游戏业务逻辑无关的通用工具；战斗核心包树内的 *Utils 与命中耦合
    信号（领域类型 / 业务 import / 实例字段）的 *Utils 一律报违规，SHALL 归位四层类。
  J9 声明 InBattle* 契约（含继承链）的类 SHALL NOT 以字段持有 BattleSession 根对象；
     子域 service / dao 之间 SHALL 经编译期 DI 图注入实际依赖（子域服务或只读窄接口），
     SHALL NOT 经根对象 accessor 转发。存量由 layer_hygiene_j9_allowlist.txt 以 fields=N
     只减不增登记，已消除 J9 的条目报 STALE 强制销项。

存量违规已由 change enforce-layer-hygiene / consolidate-battle-state-datasource /
relocate-battle-utils-to-four-layers 逐批清零，J1~J4 / J6 / J7 / J8 均为纯全量硬门禁：
无任何基线读取、无销项分支，任何违规即直接阻断。仅 J5 保留只减不增的临时基线
layer_hygiene_allowlist.txt（存量已清零、仅剩格式说明），SHALL NOT 追加新条目；
J9 另用 layer_hygiene_j9_allowlist.txt 登记 16 条存量，随解耦批次逐批销项至 0。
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
# os.walk 起点已是 <mod>/src/main/java，其中的 target 是业务包名
# （如 sceneserver/battle/target 仇恨目标选择），不是模块根 target/ 构建产物，
# 故不排除；构建产物根本不在遍历范围内。
EXCLUDE_DIRS = {"generated-sources", ".git", "build"}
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

# 实体身份角色接口（非四层契约）：声明它的类才纳入 J6 实体类型集合与 J7 setter 名推导。
ENTITY_CONTRACT = "InBattleEntity"
# Lombok 生成的 setter 在源码不可见，J7 只按调用点与实体字段名推导的名字判定；
# 捕获接收者以排除 *Utils 静态工具调用（那不是业务侧直接写实体实例）。
SETTER_CALL_RE = re.compile(r"([A-Za-z_]\w*)\s*\.\s*set([A-Z]\w*)\s*\(")

# J8：*Utils 职责边界（见 change relocate-battle-utils-to-four-layers design D1）。
# 战斗核心包树内的 *Utils 一律视为业务 Utils；其它模块按耦合信号判定，
# 避免误伤 common/net/NetUtils 等与游戏业务逻辑无关的通用工具类。
BATTLE_UTILS_PREFIX = "scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/"
J8_BIZ_TYPE_RE = re.compile(
    r"\b(?:Hero|GameUnit|NPC|Battle\w+|Goods\w+|Skill\w+|AttributeType|AttributeModifier"
    r"|AttributeValue|AttributeUtils|Position|Vector3|Impact\w+|GameObject\w+"
    r"|Passive\w+|Damage\w+|UnitConfig\w+|HeroConsts|InBattle\w+|SHeroCfg|SNPCCfg|SGoodsCfg)\b")
J8_BIZ_IMPORT_RE = re.compile(
    r"^import\s+com\.gzc\.just\.play\.last\.war\.(?:sceneserver|protobuf)\.", re.M)
J8_INSTANCE_FIELD_RE = re.compile(
    r"^\s*(?:private|protected|public)\s+(?!static)(?:final\s+)?[\w.<>,\[\] ]+\s+\w+\s*;", re.M)

# J1 只数不可变的基本类型 / String 常量。
PRIMITIVE_TYPES = {"boolean", "byte", "short", "int", "long", "char", "float", "double",
                   "String", "Boolean", "Byte", "Short", "Integer", "Long", "Character",
                   "Float", "Double"}
J1_EXEMPT_NAMES = {"serialVersionUID", "LOGGER", "log", "logger"}
J1_EXEMPT_CLASS_SUFFIXES = ("Consts", "Constants", "Config")

# J9：战斗内四层契约族与根对象类型名。只按契约族判定，SHALL NOT 按包路径开豁免口。
INBATTLE_MARKER_RE = re.compile(r"^InBattle(?:Controller|Service|Dao|Pojo)$")
BATTLE_ROOT_TYPE = "BattleSession"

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
                 serializable: bool, constants: list, transients: list,
                 impls: list, fields: list, field_names: list):
        self.rel = rel
        self.kind = kind
        self.contracts = contracts
        self.extends = extends
        self.serializable = serializable
        self.constants = constants
        self.transients = transients
        self.impls = impls
        self.fields = fields
        self.field_names = field_names


def simple_name(text: str) -> str:
    """取全限定名 / 泛型类型的简单类名。"""
    return text.strip().split(".")[-1].split("<")[0].strip()


def suffix_of(name: str) -> str:
    """返回类名命中的业务后缀，未命中返回空串。"""
    for suffix in LAYER_SUFFIXES:
        if name.endswith(suffix):
            return suffix
    return ""


def is_business_utils(rel: str, code: str) -> bool:
    """J8 判据：*Utils 是否承载游戏业务逻辑（见 design.md D1）。"""
    if not rel.endswith("Utils.java"):
        return False
    if rel.startswith(BATTLE_UTILS_PREFIX):
        return True
    return bool(J8_BIZ_TYPE_RE.search(code) or J8_BIZ_IMPORT_RE.search(code)
                or J8_INSTANCE_FIELD_RE.search(code))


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


def resolve_battle_contract(name: str, infos: dict[str, ClassInfo],
                            seen: set | None = None) -> bool:
    """沿 extends 链判定该类是否声明 InBattle* 四层契约（含继承基类契约的子类）。

    J9 只覆盖战斗内契约族；Process* / TcpSession* 作用域不属于本判据，SHALL NOT 误报。
    """
    seen = seen or set()
    if name in seen:
        return False
    info = infos.get(name)
    if info is None:
        return False
    if any(INBATTLE_MARKER_RE.match(parent) for parent in info.impls):
        return True
    if not info.extends:
        return False
    return resolve_battle_contract(info.extends, infos, seen | {name})


MARKER_CONTRACT_RE = re.compile(
    r"^(?:InBattle|Process|TcpSession)(?:Controller|Service|Dao|Pojo)$")


def hidden_upper_interfaces(infos: dict[str, ClassInfo]) -> dict[str, set]:
    """返回「无契约窄接口 -> 其实现类的最高层次」映射，供 J5 判定隐性反向依赖。

    标记契约接口本身不是层间窄接口，SHALL 排除；接口无任何实现类时不参与判定。
    """
    iface_impls: dict[str, set] = defaultdict(set)
    for name, info in infos.items():
        for parent in info.impls:
            iface_impls[parent].add(name)
    hidden: dict[str, set] = {}
    for iface, impl_names in iface_impls.items():
        if MARKER_CONTRACT_RE.match(iface):
            continue
        info = infos.get(iface)
        if info is None or info.kind != "interface" or info.contracts:
            continue
        layers: set = set()
        for name in impl_names:
            layers |= resolve_contracts(name, infos)
        if layers & {"Service", "Controller"}:
            hidden[iface] = layers
    return hidden


def collect_infos(sources: dict[str, str]) -> dict[str, ClassInfo]:
    """解析每个顶层类型的形态摘要，供 J1~J5 与明细行共用。"""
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
        impls = [simple_name(x) for x in impl_text.split(",") if x.strip()]
        ext = EXTENDS_RE.search(code)
        extends = simple_name(ext.group(1)) if ext else ""
        serializable = bool(SERIALIZABLE_RE.search(impl_text))
        constants, transients, fields, field_names = [], [], [], []
        for line in code.splitlines():
            parsed = parse_field(line)
            if parsed is None:
                continue
            modifiers, field_type, field_name = parsed
            fields.append(simple_name(field_type))
            field_names.append(field_name)
            if ({"static", "final"}.issubset(modifiers)
                    and field_type in PRIMITIVE_TYPES
                    and field_name not in J1_EXEMPT_NAMES
                    and "Logger" not in field_type):
                constants.append(field_name)
            if "transient" in modifiers:
                transients.append(field_name)
        infos[name] = ClassInfo(rel, kind, contracts, extends, serializable,
                                constants, transients, impls, fields, field_names)
    return infos


def entity_types(infos: dict[str, ClassInfo]) -> set:
    """返回声明实体身份角色接口（含 extends 链）的类名集合，供 J6 / J7 判定。

    骨架阶段尚无实体声明该接口时集合为空，两项判据不误报存量；实体接入后自动生效。
    """

    def inherits(name: str, seen: set) -> bool:
        if name in seen:
            return False
        info = infos.get(name)
        if info is None:
            return False
        if ENTITY_CONTRACT in info.impls:
            return True
        return bool(info.extends) and inherits(info.extends, seen | {name})

    return {name for name, info in infos.items()
            if info.kind == "class" and inherits(name, set())}


def entity_variables(entities: set, code: str) -> set:
    """返回源码里声明为实体类型的变量名集合，供 J7 排除同名 setter 的非实体接收者。"""
    if not entities:
        return set()
    pattern = "|".join(re.escape(name) for name in sorted(entities))
    return {m.group(2) for m in
            re.finditer(r"\b(" + pattern + r")\s+([a-z]\w*)\b", code)}


def direct_entities(infos: dict[str, ClassInfo]) -> set:
    """返回直接声明身份契约的类；继承子类自有字段尚未接入数据源，SHALL NOT 扩大判据覆盖。"""
    return {name for name, info in infos.items()
            if info.kind == "class" and ENTITY_CONTRACT in info.impls}


def entity_setter_names(infos: dict[str, ClassInfo], declared: set) -> set:
    """由身份契约直接声明者的字段名按 Lombok 规则推导 setter 名集合。"""
    names = set()
    for name in declared:
        info = infos.get(name)
        if info is None:
            continue
        for field_name in info.field_names:
            names.add("set" + field_name[:1].upper() + field_name[1:])
    return names


def analyze(sources: dict[str, str]) -> dict[str, set]:
    """返回 rel -> 命中的判据集合。sources 为相对 POSIX 路径到源码文本的映射。"""
    infos = collect_infos(sources)
    hidden = hidden_upper_interfaces(infos)
    entities = entity_types(infos)
    declared = direct_entities(infos)
    setters = entity_setter_names(infos, declared)
    violations: dict[str, set] = defaultdict(set)
    for name, info in infos.items():
        if info.kind != "class":
            continue
        rel = info.rel
        code = strip_comments(sources.get(rel, ""))
        business_utils = is_business_utils(rel, code)
        if business_utils:
            violations[rel].add("J8")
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
        if contracts & {"Pojo", "Dao"} and any(field in hidden for field in info.fields):
            violations[rel].add("J5")
        if entities and name in entities and any(field in entities for field in info.fields):
            violations[rel].add("J6")
        if (contracts & {"Service", "Controller"} or business_utils) and setters:
            entity_vars = entity_variables(entities, code)
            if any("set" + m.group(2) in setters and m.group(1) in entity_vars
                   for m in SETTER_CALL_RE.finditer(code)):
                violations[rel].add("J7")
        if resolve_battle_contract(name, infos) and BATTLE_ROOT_TYPE in info.fields:
            violations[rel].add("J9")
    return dict(violations)


def detail_lines(sources: dict[str, str], violations: dict[str, set],
                 hidden: dict[str, set], entities: set | None = None,
                 setters: set | None = None) -> dict[str, list]:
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
            elif rule == "J4":
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and "transient" in parsed[0]:
                        names.append(parsed[2])
                lines.append("J4 transient without Serializable: " + ", ".join(names))
            elif rule == "J5":
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and simple_name(parsed[1]) in hidden:
                        names.append(parsed[2])
                lines.append("J5 hidden upper-layer dependency via unmarked interface: "
                             + ", ".join(names))
            elif rule == "J6":
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and simple_name(parsed[1]) in (entities or set()):
                        names.append(parsed[2])
                lines.append("J6 entity field holds another entity type: " + ", ".join(names))
            elif rule == "J7":
                names = []
                entity_vars = entity_variables(entities or set(), code)
                for match in SETTER_CALL_RE.finditer(code):
                    setter = "set" + match.group(2)
                    if setter in (setters or set()) and match.group(1) in entity_vars:
                        names.append(setter)
                lines.append("J7 service/controller directly writes entity: " + ", ".join(names))
            elif rule == "J8":
                lines.append("J8 business *Utils SHALL be relocated to a four-layer class: " + name)
            elif rule == "J9":
                names = []
                for line in code.splitlines():
                    parsed = parse_field(line)
                    if parsed and simple_name(parsed[1]) == BATTLE_ROOT_TYPE:
                        names.append(parsed[2])
                lines.append("J9 InBattle contract class holds BattleSession root field: "
                             + ", ".join(names))
        result[rel] = lines
    return result


ALLOWLIST_NAME = "layer_hygiene_allowlist.txt"
J9_ALLOWLIST_NAME = "layer_hygiene_j9_allowlist.txt"


def load_allowlist() -> dict:
    """读取 J5 存量临时基线：path -> 登记时的字段数（fields=N），支持分批只减不增。"""
    path = Path(__file__).with_name(ALLOWLIST_NAME)
    if not path.is_file():
        return {}
    result = {}
    for line in io.open(str(path), encoding="utf-8", errors="ignore").read().splitlines():
        item = line.split("#", 1)[0].strip()
        if not item:
            continue
        m = re.search(r"fields=(\d+)", line)
        result[item.replace("\\", "/")] = int(m.group(1)) if m else 0
    return result


def load_j9_allowlist() -> dict:
    """读取 J9 存量临时基线：path -> 登记时的 BattleSession 字段数（fields=N）。"""
    path = Path(__file__).with_name(J9_ALLOWLIST_NAME)
    if not path.is_file():
        return {}
    result = {}
    for line in io.open(str(path), encoding="utf-8", errors="ignore").read().splitlines():
        item = line.split("#", 1)[0].strip()
        if not item:
            continue
        m = re.search(r"fields=(\d+)", line)
        result[item.replace("\\", "/")] = int(m.group(1)) if m else 0
    return result


def evaluate(violations: dict[str, set], allowlist: dict | None = None,
             field_counts: dict | None = None, j9_allowlist: dict | None = None,
             j9_field_counts: dict | None = None) -> list:
    """J1~J4 / J6 / J7 / J8 纯全量硬门禁；J5 / J9 按「字段数只减不增」临时基线放行。

    J8 无基线读取、无销项分支：业务 *Utils 与其它纯全量判据一样直接报 VIOLATION。
    任何未登记基线的新违规、字段数回升或与硬判据叠加，一律直接阻断。
    """
    allowlist = allowlist or {}
    field_counts = field_counts or {}
    j9_allowlist = j9_allowlist or {}
    j9_field_counts = j9_field_counts or {}
    problems = []
    j9_rels = {rel for rel, rules in violations.items() if "J9" in rules}
    for rel, rules in sorted(violations.items()):
        current = field_counts.get(rel, 0)
        j9_current = j9_field_counts.get(rel, 0)
        soft = rules & {"J5", "J9"}
        hard = rules - soft
        j5_ok = "J5" not in soft or (rel in allowlist and current <= allowlist[rel])
        j9_ok = "J9" not in soft or (rel in j9_allowlist
                                    and j9_current <= j9_allowlist[rel])
        if not hard and soft and j5_ok and j9_ok:
            registered = []
            if "J5" in soft:
                registered.append("J5 %d -> %d fields" % (allowlist[rel], current))
            if "J9" in soft:
                registered.append("J9 %d -> %d fields" % (j9_allowlist[rel], j9_current))
            problems.append(("ALLOWLISTED", rel,
                             "rules: " + ",".join(sorted(rules))
                             + " (temporary baseline " + "; ".join(registered) + ")"))
        else:
            problems.append(("VIOLATION", rel,
                             "rules: " + ",".join(sorted(rules))))
    for rel in sorted(set(allowlist) - set(violations)):
        problems.append(("STALE", rel, "SHALL remove from " + ALLOWLIST_NAME))
    for rel in sorted(set(j9_allowlist) - j9_rels):
        problems.append(("STALE", rel, "SHALL remove from " + J9_ALLOWLIST_NAME))
    return problems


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
    """十五组真红：锁定 J1~J9 判据、继承链、豁免、J5 / J9 基线销项与纯全量违规判定不被改空。"""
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

    # CASE 6：纯全量硬门禁——任何违规即阻断、无违规即绿灯
    fake_violations = {"a/A.java": {"J1"}}
    cases.append(("VIOLATION_TRUE_RED",
                  any(p[0] == "VIOLATION" for p in evaluate(fake_violations))))
    cases.append(("NO_VIOLATION_GREEN", evaluate({}) == []))

    # CASE 7：同一文件多判据，全部规则一次报齐并阻断
    combo = {"a/A.java": "package a;\npublic class AController implements InBattlePojo {\n"
             "    public static final int FOO = 1;\n"
             "    private transient Object cache;\n}\n"}
    combo_result = analyze(combo).get("a/A.java", set())
    combo_problems = evaluate({"a/A.java": combo_result})
    cases.append(("COMBO_ALL_RULES_BLOCKED",
                  combo_result == {"J1", "J3", "J4"}
                  and len(combo_problems) == 1
                  and combo_problems[0][0] == "VIOLATION"
                  and all(r in combo_problems[0][2] for r in ("J1", "J3", "J4"))))

    # CASE 8：J5 pojo 经无契约窄接口隐性依赖 service 真红；同层 / 无实现类接口绿
    red5 = {"a/Unit.java": "package a;\npublic class Unit implements InBattlePojo {\n"
            "    private BattleCombatAccess combatAccess;\n}\n",
            "a/BattleCombatAccess.java": "package a;\npublic interface BattleCombatAccess {\n}\n",
            "a/CombatService.java": "package a;\npublic class CombatService "
            "implements InBattleService, BattleCombatAccess {\n}\n"}
    green5 = {"a/Unit.java": "package a;\npublic class Unit implements InBattlePojo {\n"
              "    private ValueAccess value;\n}\n",
              "a/ValueAccess.java": "package a;\npublic interface ValueAccess {\n}\n",
              "a/ValueState.java": "package a;\npublic class ValueState "
              "implements InBattlePojo, ValueAccess {\n}\n",
              "a/Orphan.java": "package a;\npublic class Orphan implements InBattlePojo {\n"
              "    private OrphanAccess orphan;\n}\n",
              "a/OrphanAccess.java": "package a;\npublic interface OrphanAccess {\n}\n"}
    cases.append(("J5_POJO_HIDDEN_SERVICE_TRUE_RED",
                  "J5" in analyze(red5).get("a/Unit.java", set())))
    cases.append(("J5_SAME_LAYER_INTERFACE_GREEN", analyze(green5) == {}))

    # CASE 9：J5 违规经 evaluate 阻断，且标记契约接口不被当成层间窄接口
    j5_result = analyze(red5)
    cases.append(("J5_VIOLATION_TRUE_RED",
                  any(p[0] == "VIOLATION" and "J5" in p[2]
                      for p in evaluate(j5_result))))
    marker = {"a/Unit.java": "package a;\npublic class Unit implements InBattlePojo {\n"
              "    private InBattleService service;\n}\n",
              "a/InBattleService.java": "package a;\npublic interface InBattleService {\n}\n"}
    cases.append(("J5_MARKER_CONTRACT_NOT_NARROW", analyze(marker) == {}))

    # CASE 10：J5 临时基线按字段数只减不增放行，字段数增加与 STALE 均阻断
    base = {"a/Unit.java": {"J5"}}
    cases.append(("J5_ALLOWLIST_GREEN",
                  [p[0] for p in evaluate(base, {"a/Unit.java": 1}, {"a/Unit.java": 1})] == ["ALLOWLISTED"]))
    cases.append(("J5_FIELD_COUNT_INCREASE_TRUE_RED",
                  any(p[0] == "VIOLATION"
                      for p in evaluate(base, {"a/Unit.java": 1}, {"a/Unit.java": 2}))))
    cases.append(("J5_STALE_TRUE_RED",
                  any(p[0] == "STALE" for p in evaluate({}, {"a/Gone.java": 1}))))
    cases.append(("J1_TO_J4_NOT_ALLOWLISTED",
                  any(p[0] == "VIOLATION"
                      for p in evaluate({"a/A.java": {"J1"}}, {"a/A.java": 1}))))

    # CASE 11：J6 实体间对象引用真红；改为主键后绿
    red6 = {"a/InBattleEntity.java": "package a;\npublic interface InBattleEntity {\n"
            "    long getId();\n}\n",
            "a/Unit.java": "package a;\npublic class Unit implements InBattlePojo, InBattleEntity {\n"
            "    private long id;\n    private Other other;\n}\n",
            "a/Other.java": "package a;\npublic class Other implements InBattleEntity {\n"
            "    private long id;\n}\n"}
    cases.append(("J6_ENTITY_FIELD_TRUE_RED", "J6" in analyze(red6).get("a/Unit.java", set())))
    green6 = dict(red6)
    green6["a/Unit.java"] = "package a;\npublic class Unit implements InBattlePojo, InBattleEntity {\n" \
        "    private long id;\n    private long otherId;\n}\n"
    cases.append(("J6_ID_FIELD_GREEN", "J6" not in analyze(green6).get("a/Unit.java", set())))

    # CASE 12：J7 业务侧直接写实体真红；dao 层具名更新与骨架阶段绿
    red7 = dict(red6)
    red7["a/CombatService.java"] = "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(Unit unit) { unit.setId(1L); }\n}\n"
    cases.append(("J7_SERVICE_SETTER_TRUE_RED",
                  "J7" in analyze(red7).get("a/CombatService.java", set())))
    green7 = dict(red7)
    green7["a/CombatService.java"] = "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(long id) { }\n}\n"
    cases.append(("J7_NAMED_UPDATE_GREEN",
                  "J7" not in analyze(green7).get("a/CombatService.java", set())))
    dao7 = dict(red7)
    dao7["a/UnitDao.java"] = "package a;\npublic class UnitDao implements InBattleDao {\n" \
        "    void update(long id, Unit unit) { unit.setId(id); }\n}\n"
    cases.append(("J7_DAO_WRITER_GREEN", "J7" not in analyze(dao7).get("a/UnitDao.java", set())))
    skeleton = {"a/CombatService.java": "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(Unit unit) { unit.setId(1L); }\n}\n"}
    cases.append(("J6_J7_SKELETON_GREEN", analyze(skeleton) == {}))
    static7 = dict(red7)
    static7["a/CombatService.java"] = "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(Unit unit) { GameUnitUtils.setId(unit, 1L); }\n}\n"
    cases.append(("J7_STATIC_UTILS_NOT_ENTITY_WRITE",
                  "J7" not in analyze(static7).get("a/CombatService.java", set())))
    other7 = dict(red7)
    other7["a/CombatService.java"] = "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(BattleUserInfo u) { u.setId(1L); }\n}\n"
    cases.append(("J7_NON_ENTITY_RECEIVER_GREEN",
                  "J7" not in analyze(other7).get("a/CombatService.java", set())))

    # CASE 13：判据边界——非实体 pojo 与继承子类自有字段 SHALL NOT 扩大 J6 / J7 覆盖
    boundary = dict(red6)
    boundary["a/ValuePojo.java"] = "package a;\npublic class ValuePojo implements InBattlePojo {\n" \
        "    private Unit ref;\n}\n"
    cases.append(("J6_NON_ENTITY_POJO_GREEN",
                  "J6" not in analyze(boundary).get("a/ValuePojo.java", set())))
    sub = dict(red6)
    sub["a/Hero.java"] = "package a;\npublic class Hero extends Unit {\n    private int experience;\n}\n"
    sub["a/CombatService.java"] = "package a;\npublic class CombatService implements InBattleService {\n" \
        "    void tick(Hero hero) { hero.setExperience(1); }\n}\n"
    cases.append(("J7_SUBCLASS_OWN_FIELD_GREEN",
                  "J7" not in analyze(sub).get("a/CombatService.java", set())))

    # CASE 14：J8 纯全量硬门禁——业务 Utils 真红、通用工具绿、无基线放行 / 无销项分支
    j8_rel = ("scene-server/src/main/java/com/gzc/just/play/last/war/"
              "sceneserver/battle/goods/BizUtils.java")
    j8_red = {j8_rel: "package a;\npublic class BizUtils {\n"
              "    void buy(Hero hero) { }\n}\n"}
    j8_violations = analyze(j8_red)
    cases.append(("J8_BUSINESS_UTILS_TRUE_RED", "J8" in j8_violations.get(j8_rel, set())))
    j8_green = {"a/MathUtils.java": "package a;\npublic class MathUtils {\n"
                "    static int add(int a, int b) { return a + b; }\n}\n"}
    cases.append(("J8_GENERIC_UTILS_GREEN", analyze(j8_green) == {}))
    j8_problems = evaluate(j8_violations)
    cases.append(("J8_PURE_GATE_TRUE_RED",
                  len(j8_problems) == 1 and j8_problems[0][0] == "VIOLATION"
                  and "J8" in j8_problems[0][2]))
    cases.append(("J8_J7_COMBO_TRUE_RED",
                  any(p[0] == "VIOLATION" and "J7" in p[2] and "J8" in p[2]
                      for p in evaluate({j8_rel: {"J7", "J8"}}))))
    cases.append(("J8_NO_BASELINE_GATE_GREEN", evaluate({}) == []))
    cases.append(("J8_EVALUATE_HAS_NO_BASELINE_PARAM",
                  "utils_allowlist" not in evaluate.__code__.co_varnames))
    cases.append(("J8_GATE_HAS_NO_BASELINE_LOAD", "load_utils_allowlist" not in globals()))

    # CASE 15：J9 子域不得持有战斗根对象——契约族 / 继承链 / 字段类型 / 基线只减不增 / STALE
    j9_rel = "a/GoodsService.java"
    j9_red = {j9_rel: "package a;\npublic class GoodsService implements InBattleService {\n"
              "    private final BattleSession battleSession;\n}\n"}
    j9_violations = analyze(j9_red)
    cases.append(("J9_ROOT_FIELD_TRUE_RED", "J9" in j9_violations.get(j9_rel, set())))
    j9_green = {
        "a/PlainService.java": "package a;\npublic class PlainService implements InBattleService {\n"
                               "    private final BattleGoodsRuleService rules;\n}\n",
        "a/ProcService.java": "package a;\npublic class ProcService implements ProcessService {\n"
                              "    private final BattleSession battleSession;\n}\n",
        "a/RootFieldOnly.java": "package a;\npublic class RootFieldOnly {\n"
                                "    private final BattleSession battleSession;\n}\n",
        "a/LocalService.java": "package a;\npublic class LocalService implements InBattleService {\n"
                               "    void buy() { BattleSession session = null; }\n}\n",
    }
    cases.append(("J9_SCOPE_AND_TYPE_GREEN", analyze(j9_green) == {}))
    j9_chain = {"a/BaseAppService.java": "package a;\npublic class BaseAppService "
                "implements InBattleService {\n}\n",
                "a/ChildAppService.java": "package a;\npublic class ChildAppService "
                "extends BaseAppService {\n    private final BattleSession battleSession;\n}\n"}
    cases.append(("J9_INHERITED_CONTRACT_TRUE_RED",
                  "J9" in analyze(j9_chain).get("a/ChildAppService.java", set())))
    cases.append(("J9_UNDECLARED_TRUE_RED",
                  any(p[0] == "VIOLATION" and "J9" in p[2] for p in evaluate(j9_violations))))
    cases.append(("J9_ALLOWLISTED_GREEN",
                  all(p[0] == "ALLOWLISTED" for p in
                      evaluate(j9_violations, j9_allowlist={j9_rel: 1},
                               j9_field_counts={j9_rel: 1}))))
    cases.append(("J9_FIELD_COUNT_GROWTH_TRUE_RED",
                  any(p[0] == "VIOLATION" for p in
                      evaluate(j9_violations, j9_allowlist={j9_rel: 1},
                               j9_field_counts={j9_rel: 2}))))
    cases.append(("J9_STALE_TRUE_RED",
                  any(p[0] == "STALE" and J9_ALLOWLIST_NAME in p[2]
                      for p in evaluate({}, j9_allowlist={j9_rel: 1}))))
    cases.append(("J9_HARD_COMBO_TRUE_RED",
                  any(p[0] == "VIOLATION" and "J1" in p[2] and "J9" in p[2]
                      for p in evaluate({j9_rel: {"J1", "J9"}},
                                        j9_allowlist={j9_rel: 1},
                                        j9_field_counts={j9_rel: 1}))))

    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("  %-28s %s" % (name, "OK" if ok else "FAIL"))
    print("layer-hygiene-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="四层架构卫生门禁 J1~J9（跨平台）")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    parser.add_argument("--all", action="store_true",
                        help="全量扫描（默认即为全量硬门禁，保留参数与其它门禁一致）")
    parser.add_argument("--self-test", action="store_true", help="运行真红自测后退出")
    args = parser.parse_args()

    if args.self_test:
        return run_self_test()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 1

    if run_self_test() != 0:
        return 1

    sources = java_main_sources(root)
    infos = collect_infos(sources)
    hidden = hidden_upper_interfaces(infos)
    entities = entity_types(infos)
    declared = direct_entities(infos)
    setters = entity_setter_names(infos, declared)
    violations = analyze(sources)
    allowlist = load_allowlist()
    j9_allowlist = load_j9_allowlist()
    field_counts = {}
    j9_field_counts = {}
    for rel, rules in violations.items():
        info = next((i for i in infos.values() if i.rel == rel), None)
        if info is None:
            continue
        if "J5" in rules:
            field_counts[rel] = sum(1 for f in info.fields if f in hidden)
        if "J9" in rules:
            j9_field_counts[rel] = info.fields.count(BATTLE_ROOT_TYPE)
    problems = evaluate(violations, allowlist, field_counts,
                        j9_allowlist, j9_field_counts)
    details = detail_lines(sources, violations, hidden, entities, setters)

    blocks = [p for p in problems if p[0] in ("VIOLATION", "STALE")]
    for level, rel, why in problems:
        print("%s %s %s" % (level, rel, why))
        for line in details.get(rel, []):
            print("    " + line)

    print("layer-hygiene: mode=all scanned=%d violations=%d"
          % (len(sources), len(blocks)))
    if blocks:
        print("FAILED: layer hygiene violations (pure full-scan gate)",
              file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
