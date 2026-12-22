#!/usr/bin/env python3
"""DI 构造对象三层契约覆盖率门禁。

编译期 Dagger 图构造出来的业务对象，SHALL 恰好实现且只实现三套作用域契约之一：
进程级 Process* / TCP 会话级 TcpSession* / 单场战斗内级 InBattle*。
门禁以「DI 构造点」为锚点静态解析源码，弥补 *LayerContractTest 只做
「声明即纳入」形态校验、检不出漏声明的缺口。

增量口径与 spotless 的 ratchetFrom=origin/main 一致：相对基线无变更的文件里
存量构造点由 allowlist 放行；一旦文件被改动，其中未合规的构造点一律阻断，
不给「改到这个文件却仍靠 allowlist 蒙混」留后门。allowlist 支持 STALE 销项。

用法：
    python scripts/ci/check_di_contract_coverage.py --root <仓库根>
    python scripts/ci/check_di_contract_coverage.py --root <仓库根> --report
    python scripts/ci/check_di_contract_coverage.py --root <仓库根> --generate-allowlist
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

EXCLUDE_DIRS = {".git", "target", "generated-sources", "__pycache__", "build"}

# 三套作用域契约，共 12 个空标记接口。
CONTRACT_RE = re.compile(r"\b(Process|TcpSession|InBattle)(Controller|Service|Dao|Pojo)\b")
SCOPE_OF_FAMILY = {"Process": "process", "TcpSession": "tcpsession", "InBattle": "battle"}

# @Provides 方法：允许注解与方法签名之间夹 @Singleton / @Named 等注解。
PROVIDES_RE = re.compile(
    r"@Provides\s*(?:\n\s*@\w+(?:\([^)]*\))?\s*)*\s*"
    r"(?:(?:public|static|protected|private|final)\s+)*"
    r"([\w.]+(?:<[^>]*>)?)\s+\w+\s*\(")
BINDS_INSTANCE_RE = re.compile(
    r"@BindsInstance[\s\S]{0,200}?\(\s*([\w.]+(?:<[^>]*>)?)\s+\w+\s*\)")
SEED_FIELD_RE = re.compile(r"private\s+final\s+([\w.]+(?:<[^>]*>)?)\s+\w+\s*;")
INJECT_CTOR_RE = re.compile(
    r"@Inject\s*(?:\n\s*@\w+(?:\([^)]*\))?\s*)*\s*"
    r"(?:(?:public|protected|private)\s+)?(\w+)\s*\(")
CLASS_DECL_RE = re.compile(
    r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
IMPLEMENTS_RE = re.compile(r"\bimplements\s+([^{;]+)")

# 图装配类豁免：它们是图的构造点而非业务对象（见 禁止手写进程级单例.md 第 5 节）。
ASSEMBLY_NAME_MARKERS = (
    "Seed", "Module", "RootComponent", "Configuration", "GraphEntry", "Factory",
    "Component", "Assembler", "Wiring", "Bootstrap")
ASSEMBLY_ANNOTATIONS = ("@Module", "@Component", "@Subcomponent", "@Component.Builder",
    "@Subcomponent.Factory")

# 手写 new 构造点判据（2.1，可枚举、可回归）：
# 只纳入进程级 / 战斗内的 service / dao / registry / manager 业务对象，排除
# handler / Runnable task / POJO / 配置值对象 / 第三方 / JDK / 集合 / 生成类 /
# 纯接口 / 装配类自身。判据基于被构造类型的名字与其在项目内的源文件。
NEW_EXPR_RE = re.compile(r"\bnew\s+([A-Z]\w*)\s*\(")
BUSINESS_SUFFIXES = (
    "Service", "Dao", "Registry", "Manager", "Facade", "Repository", "Coordinator",
    "Table")
NON_DI_SUFFIXES = (
    "Handler", "Task", "Command", "Listener", "Config", "Properties", "Pojo",
    "Dto", "DTO", "Info", "Snapshot", "Request", "Response", "Server", "Connector",
    "Client", "Encoder", "Decoder", "Codec", "Utils", "Helper", "Factory",
    "Builder", "Holder", "Context", "Event", "Result", "State", "Enum", "Exception",
    "Generator", "Adapter", "Wrapper", "Proxy", "Callback", "Runner", "Thread")
# 显式装配类文件名标记：只在这些文件里提取手写 new。
ASSEMBLY_FILE_MARKERS = (
    "Bootstrap", "Configuration", "GraphEntry", "Factory", "Module", "Assembler", "Wiring")
# 继承契约基类的子类：契约已由基类承载，SHALL NOT 重复声明（恰好一个契约）。
EXTENDS_RE = re.compile(r"\bextends\s+([\w.]+)")
# 战斗状态中心 facade 与图初始化阶段承载者：按 BattleSession拆分开发规则.md 职责白名单，
# BattleSession 只做线程边界 / 系统装配 / 对外 facade，不属于四层任一层，
# 补任一 InBattle* 契约都会破坏既有分层约束，SHALL 显式豁免。
BATTLE_FACADE_EXEMPT = {"BattleSession", "BattleGraphInitializer"}

# 单轨目标态：这三层契约实例 SHALL 由 @BattleScope 图构造，SHALL NOT 由 new 产生。
# 判据按「被构造类型」的契约族（含 extends 继承链）判定，与 new 所在文件、源类层次无关；
# 值对象 / POJO / JDK / 第三方类型不声明四层契约，天然落在判定面之外。
NO_NEW_LAYER_CONTRACTS = {"InBattleController", "InBattleService", "InBattleDao"}

# 需要登记 allowlist 的构造点理由前缀，写入清单便于追溯。
ALLOWLIST_HEADER = (
    "# DI 构造对象契约覆盖率存量豁免清单。\n"
    "# 每行一个相对路径（POSIX 分隔符）；首个 # 之后是理由。\n"
    "# 仅对相对 origin/main 无变更的文件生效；改动过的文件里未合规构造点一律阻断。\n"
    "# 条目对应对象已实现契约或已从 DI 图移除时，脚本报 STALE 并失败，SHALL 销项。\n")


def strip_comments(source: str) -> str:
    """剔除块注释与行注释，避免 Javadoc 里的注解字样造成误判。"""
    source = re.sub(r"/\*[\s\S]*?\*/", "", source)
    return re.sub(r"//[^\n]*", "", source)


def simple_name(type_text: str) -> str:
    return type_text.strip().split("<")[0].split("[")[0].split(".")[-1]


def scope_of(rel: str) -> str:
    """按模块 + 包路径反推作用域，SHALL NOT 用裸 ``/battle/`` 子串。

    仅 ``scene-server`` 模块的 ``sceneserver/battle/`` 业务包判战斗内；
    其余模块（含 ``central-server/.../battle/`` 业务域包）一律进程级。
    Dagger 锚点传锚点文件路径，手写 new 传被构造类型的源文件路径。
    """
    if rel.startswith("scene-server/") and "/sceneserver/battle/" in "/" + rel:
        return "battle"
    return "process"


def scope_for_constructed_type(root: Path, type_path: Path) -> str:
    """装配类手写 new 的构造点作用域：契约族优先，包路径兜底。

    战斗内运行时对象由工厂在运行时 new（如 sceneserver/ai/AiBehaviorService），
    其作用域由声明的 InBattle* / Process* / TcpSession* 契约族确定；包路径判据
    会把 ai/ 一律判 process，与契约声明冲突。契约族缺失时回落 scope_of。
    """
    families = contract_families(type_path)
    for scope in ("battle", "tcpsession", "process"):
        if scope in families:
            return scope
    return scope_of(to_posix(root, type_path))


def is_di_business_type(name: str, path: Path | None) -> bool:
    """手写 new 是否算 DI 构造点：可枚举、可回归的判据（2.1）。"""
    if path is None:
        return False
    if any(name.endswith(suffix) for suffix in NON_DI_SUFFIXES):
        return False
    if not any(name.endswith(suffix) for suffix in BUSINESS_SUFFIXES):
        return False
    if is_interface(path) or is_assembly(path):
        return False
    return True


def read(path: Path) -> str:
    return io.open(str(path), encoding="utf-8", errors="ignore").read()


def java_main_files(root: Path) -> list[Path]:
    result = []
    for dirpath, dirnames, filenames in os.walk(str(root)):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        rel = os.path.relpath(dirpath, str(root)).replace(os.sep, "/")
        parts = rel.split("/")
        if not (len(parts) > 3 and parts[1] == "src" and parts[2] == "main"):
            continue
        for name in filenames:
            if name.endswith(".java"):
                result.append(Path(dirpath) / name)
    # 按相对 POSIX 路径排序，消除 os.walk 的文件系统顺序依赖与
    # Windows \ / Linux / 分隔符差异，保证本地与 CI 的 by_type 选择一致。
    return sorted(result, key=lambda p: os.path.relpath(str(p), str(root)).replace(os.sep, "/"))


def to_posix(root: Path, path: Path) -> str:
    return path.relative_to(root).as_posix()


def collect_points(root: Path) -> dict[str, dict]:
    """返回 类型名 -> {files, sources, scope} 的 DI 构造点并集。"""
    files = java_main_files(root)
    by_type: dict[str, Path] = {}
    by_type_all: dict[str, list[Path]] = {}
    for path in files:
        by_type.setdefault(path.stem, path)
        by_type_all.setdefault(path.stem, []).append(path)

    points: dict[str, dict] = {}

    def add(type_name: str, origin: str, scope: str) -> None:
        if not type_name or type_name in ("void", "Set", "List", "Map", "String", "Object"):
            return
        entry = points.setdefault(type_name, {"sources": set(), "scope": scope, "scopes": set()})
        entry["sources"].add(origin)
        entry["scopes"].add(scope)
        # 战斗级优先：同一个类若既被进程图又被战斗图构造，按更严格的战斗级判定。
        # 混合构造点在 classify() 里改按被构造类型的文件业务包反推，避免装配类包路径误判。
        if scope == "battle":
            entry["scope"] = "battle"

    for path in files:
        raw = read(path)
        code = strip_comments(raw)
        rel = to_posix(root, path)
        name = path.stem
        scope = scope_of(rel)

        for match in PROVIDES_RE.finditer(code):
            add(simple_name(match.group(1)), "provides@" + rel, scope)
        for match in BINDS_INSTANCE_RE.finditer(code):
            add(simple_name(match.group(1)), "binds@" + rel, "process")
        if name.endswith("Seed") or name.endswith("SingletonSeed"):
            for match in SEED_FIELD_RE.finditer(code):
                # 与其它锚点一致按 seed 文件所在模块 / 包反推作用域；
                # BattleSeed 在 scene-server/.../battle/di/ 属战斗级。
                add(simple_name(match.group(1)), "seed@" + rel, scope)
        for match in INJECT_CTOR_RE.finditer(code):
            ctor = match.group(1)
            if ctor == name:
                # @Inject 锚点文件即被构造类型自身；契约族是 DI 作用域的权威，
                # 按包路径（scope_of）会把 ai/robot/ 等 InBattle* 契约类误判 process。
                add(ctor, "inject@" + rel, scope_for_constructed_type(root, path))
        # 2.1：显式装配类里的手写 new 也是 DI 构造点，按可枚举判据纳入；
        # 作用域由被构造类型的业务包反推（装配类自身多在 bootstrap/，不反映作用域）。
        # 战斗内运行时对象（如 sceneserver/ai/AiBehaviorService）由工厂在运行时 new，
        # 其作用域以声明的契约族为权威（规则 4.2 三套契约族作用域互斥）：纯包路径
        # 判据会把 ai/ 一律判 process，与 InBattle* 声明冲突。契约族缺失才回落到路径。
        if any(marker in name for marker in ASSEMBLY_FILE_MARKERS):
            for match in NEW_EXPR_RE.finditer(code):
                type_name = match.group(1)
                type_path = by_type.get(type_name)
                if is_di_business_type(type_name, type_path):
                    add(type_name, "new@" + rel,
                        scope_for_constructed_type(root, type_path))

    # 补齐每个构造点类型对应的源文件（可能不存在，即外部/生成类）。
    # candidates 保留全部同名源文件，供 classify 做防漏检（短名归并会掩盖同名类）。
    for type_name, entry in points.items():
        entry["file"] = by_type.get(type_name)
        entry["candidates"] = by_type_all.get(type_name, [])
    return points


def contract_families(path: Path) -> set[str]:
    # 与 collect_points 同口径先剥注释：Javadoc 里的 "implements" 字样会让
    # IMPLEMENTS_RE 误匹配到注释文本，把真正声明的契约漏掉。
    match = IMPLEMENTS_RE.search(strip_comments(read(path)))
    if not match:
        return set()
    return {SCOPE_OF_FAMILY[m.group(1)] for m in CONTRACT_RE.finditer(match.group(1))}


def declared_layer_families(name: str, by_type: dict[str, Path],
                            seen: set | None = None) -> set[str]:
    """解析类型的直接声明契约族，缺失时沿 extends 链继承（与 resolve_contracts 同构）。"""
    seen = seen or set()
    if name in seen or name not in by_type:
        return set()
    seen.add(name)
    path = by_type[name]
    source = read(path)
    match = IMPLEMENTS_RE.search(source)
    if match:
        families = {m.group(0) for m in CONTRACT_RE.finditer(match.group(1))}
        if families:
            return families
    extends = EXTENDS_RE.search(source)
    if extends:
        return declared_layer_families(simple_name(extends.group(1)), by_type, seen)
    return set()


def no_new_layer_violations(root: Path) -> list[tuple[str, str]]:
    """全量检出 new 了 InBattleController / InBattleService / InBattleDao 实例的构造边。

    纯全量硬门禁形态：无基线读取、无豁免清单、无销项分支；返回 (源文件, 被构造类型) 去重列表。
    """
    files = java_main_files(root)
    by_type: dict[str, Path] = {}
    for path in files:
        by_type.setdefault(path.stem, path)
    hits: set[tuple[str, str]] = set()
    for path in files:
        code = strip_comments(read(path))
        for match in NEW_EXPR_RE.finditer(code):
            type_name = match.group(1)
            if type_name not in by_type:
                continue
            if declared_layer_families(type_name, by_type) & NO_NEW_LAYER_CONTRACTS:
                hits.add((to_posix(root, path), type_name))
    return sorted(hits)


def is_interface(path: Path) -> bool:
    match = CLASS_DECL_RE.search(read(path))
    return bool(match and match.group(1) == "interface")


def is_assembly(path: Path) -> bool:
    name = path.stem
    if any(marker in name for marker in ASSEMBLY_NAME_MARKERS):
        return True
    return any(annotation in read(path) for annotation in ASSEMBLY_ANNOTATIONS)


def inherited_contract(path: Path, by_type: dict[str, Path]) -> bool:
    """子类通过 extends 契约基类获得层次契约时，SHALL NOT 重复 implements。"""
    match = EXTENDS_RE.search(read(path))
    if not match:
        return False
    base_path = by_type.get(simple_name(match.group(1)))
    if base_path is None:
        return False
    return bool(contract_families(base_path))


def classify(root: Path, points: dict[str, dict],
             by_type: dict[str, Path] | None = None) -> dict[str, list[dict]]:
    """把构造点分成 compliant / exempt / violating 三类。"""
    if by_type is None:
        by_type = {}
        for path in java_main_files(root):
            by_type.setdefault(path.stem, path)
    buckets: dict[str, list[dict]] = {"compliant": [], "exempt": [], "violating": []}
    for type_name, entry in sorted(points.items()):
        path = entry["file"]
        item = {"type": type_name, "scope": entry["scope"],
            "sources": sorted(entry["sources"]),
            "file": to_posix(root, path) if path else None}
        if path is None:
            item["reason"] = "external-or-generated"
            buckets["exempt"].append(item)
            continue
        # 同名类防静默漏检：构造点按短名归并，任一候选未声明契约且非豁免，
        # SHALL 显式报违规，避免 os.walk 顺序差异让本地 / CI 判定分叉。
        for candidate in entry.get("candidates", []):
            if candidate == path or candidate.stem in BATTLE_FACADE_EXEMPT:
                continue
            if contract_families(candidate) or is_interface(candidate) or is_assembly(candidate):
                continue
            if inherited_contract(candidate, by_type):
                continue
            extra = dict(item)
            extra["file"] = to_posix(root, candidate)
            extra["reason"] = "ambiguous-same-name-no-layer-contract"
            buckets["violating"].append(extra)
        if type_name in BATTLE_FACADE_EXEMPT and not contract_families(path):
            item["reason"] = "battle-state-facade"
            buckets["exempt"].append(item)
            continue
        # 同名类分属不同模块 / 作用域，或同一类型被多作用域构造点归并时，
        # 主判定的作用域 SHALL 按选中文件的业务包反推，避免短名归并或
        # 装配类包路径（如 battle/di/ProcessSingletonModule）造成误判。
        expected_scope = entry["scope"]
        if len(entry.get("candidates", [])) > 1 or len(entry.get("scopes", set())) > 1:
            expected_scope = scope_of(to_posix(root, path))
        families = contract_families(path)
        # 装配类锚点包路径（如 battle/di/ProcessSingletonModule）不反映被构造类型的
        # 真实作用域；契约族与类型文件业务包一致时按文件反推，避免误报 scope-mismatch。
        if families and families != {expected_scope} and families == {scope_of(to_posix(root, path))}:
            expected_scope = scope_of(to_posix(root, path))
        if families:
            if families == {expected_scope}:
                buckets["compliant"].append(item)
            else:
                item["reason"] = "scope-mismatch: declared %s, expected %s" % (
                    sorted(families), expected_scope)
                buckets["violating"].append(item)
            continue
        if is_interface(path):
            item["reason"] = "interface"
            buckets["exempt"].append(item)
            continue
        if inherited_contract(path, by_type):
            item["reason"] = "inherited-layer-contract"
            buckets["exempt"].append(item)
            continue
        if is_assembly(path):
            item["reason"] = "di-assembly"
            buckets["exempt"].append(item)
            continue
        item["reason"] = "no-layer-contract"
        buckets["violating"].append(item)
    return buckets


def changed_java_files(root: Path) -> set[str]:
    try:
        result = subprocess.run(
            ["git", "diff", "--name-only", "origin/main", "--", "*.java"],
            cwd=str(root), capture_output=True, text=True, check=False)
    except OSError:
        return set()
    if result.returncode != 0:
        return set()
    return {line.strip() for line in result.stdout.splitlines() if line.strip()}


def load_allowlist(path: Path) -> dict[str, str]:
    result = {}
    if not path.is_file():
        return result
    for line in read(path).splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        key, _, comment = line.partition("#")
        result[key.strip()] = comment.strip()
    return result


def write_allowlist(path: Path, items: list[dict]) -> None:
    lines = [ALLOWLIST_HEADER]
    for item in sorted(items, key=lambda x: x["file"] or ""):
        lines.append("%s # %s: %s\n" % (item["file"], item["type"], item["reason"]))
    io.open(str(path), "w", encoding="utf-8", newline="\n").write("".join(lines))


def evaluate(root: Path, allowlist_path: Path):
    """单次全量判定，供 main 与 --self-test 复用，避免两套口径。"""
    points = collect_points(root)
    buckets = classify(root, points)
    violators = buckets["violating"]
    allowlist = load_allowlist(allowlist_path)
    changed = changed_java_files(root)
    violations = []
    for item in violators:
        rel = item["file"]
        if rel is None:
            continue
        if rel in changed:
            violations.append("CHANGED %s (%s): %s" % (rel, item["type"], item["reason"]))
        elif rel not in allowlist:
            violations.append("MISSING %s (%s): %s" % (rel, item["type"], item["reason"]))
    stale = []
    compliant_or_exempt = {i["file"] for i in buckets["compliant"] + buckets["exempt"]
        if i["file"]}
    all_violating = {i["file"] for i in violators if i["file"]}
    for rel in allowlist:
        if rel not in all_violating:
            stale.append("STALE %s (no longer a violating DI point)" % rel)
        elif rel in compliant_or_exempt:
            stale.append("STALE %s (already compliant)" % rel)
    return points, buckets, allowlist, changed, violations, stale


def build_fixture(root: Path) -> None:
    """迷你仓库：装配类手写 new 一个业务 Service 与一个 Handler。"""
    base = root / "central-server" / "src" / "main" / "java" / "com" / "example" / "battle"
    base.mkdir(parents=True, exist_ok=True)
    (base / "BizService.java").write_text(
        "package com.example.battle;\npublic class BizService { }\n", encoding="utf-8")
    (base / "BizHandler.java").write_text(
        "package com.example.battle;\npublic class BizHandler { }\n", encoding="utf-8")
    (base / "BaseService.java").write_text(
        "package com.example.battle;\npublic class BaseService implements ProcessService { }\n",
        encoding="utf-8")
    (base / "ChildService.java").write_text(
        "package com.example.battle;\npublic class ChildService extends BaseService { }\n",
        encoding="utf-8")
    (base / "InjectedService.java").write_text(
        "package com.example.battle;\npublic class InjectedService {\n"
        "    @Inject public InjectedService(ProcessDao dao) { }\n}\n", encoding="utf-8")
    (base / "BattleSession.java").write_text(
        "package com.example.battle;\npublic class BattleSession { }\n", encoding="utf-8")
    (base / "LayeredService.java").write_text(
        "package com.example.battle;\npublic class LayeredService implements InBattleService { }\n",
        encoding="utf-8")
    (base / "InheritingService.java").write_text(
        "package com.example.battle;\npublic class InheritingService extends LayeredService { }\n",
        encoding="utf-8")
    (base / "PlainValueObject.java").write_text(
        "package com.example.battle;\npublic class PlainValueObject { }\n", encoding="utf-8")
    (base / "DupType.java").write_text(
        "package com.example.battle;\npublic class DupType implements ProcessPojo { }\n",
        encoding="utf-8")
    other = root / "central-server" / "src" / "main" / "java" / "com" / "example" / "other"
    other.mkdir(parents=True, exist_ok=True)
    (other / "DupType.java").write_text(
        "package com.example.other;\npublic class DupType implements ProcessPojo { }\n",
        encoding="utf-8")
    assembly = root / "central-server" / "src" / "main" / "java" / "com" / "example" / "di"
    assembly.mkdir(parents=True, exist_ok=True)
    (assembly / "CentralBootstrap.java").write_text(
        "package com.example.di;\npublic class CentralBootstrap {\n"
        "    void wire() { new BizService(); new BizHandler(); new ChildService(); "
        "new LayeredService(); new InheritingService(); new PlainValueObject(); }\n"
        "    @Provides BattleSession provideSession() { return null; }\n"
        "    @Provides DupType provideDup() { return null; }\n}\n",
        encoding="utf-8")
    # S11：战斗装配类手写 new 一个 *Table，作用域 SHALL 判 battle 且未声明契约报 MISSING
    sb = (root / "scene-server" / "src" / "main" / "java" / "com" / "gzc" / "just"
          / "play" / "last" / "war" / "sceneserver" / "battle")
    sb.mkdir(parents=True, exist_ok=True)
    (sb / "UnitTable.java").write_text(
        "package com.gzc.just.play.last.war.sceneserver.battle;\npublic class UnitTable { }\n",
        encoding="utf-8")
    (sb / "BattleModule.java").write_text(
        "package com.gzc.just.play.last.war.sceneserver.battle;\npublic class BattleModule {\n"
        "    void wire() { new UnitTable(); }\n"
        "    @Provides MixedScopeService provideMixed() { return null; }\n}\n", encoding="utf-8")
    # 混合作用域构造点：config/ 下的 ProcessDao 既被 battle/ 装配类 @Provides（battle），
    # 又被 config/ 装配类手写 new（process，按契约族），SHALL 按文件业务包判 process。
    cfg = (root / "scene-server" / "src" / "main" / "java" / "com" / "gzc" / "just"
           / "play" / "last" / "war" / "sceneserver" / "config")
    cfg.mkdir(parents=True, exist_ok=True)
    (cfg / "MixedScopeService.java").write_text(
        "package com.gzc.just.play.last.war.sceneserver.config;\n"
        "public class MixedScopeService implements ProcessDao { }\n", encoding="utf-8")
    (cfg / "SceneConfiguration.java").write_text(
        "package com.gzc.just.play.last.war.sceneserver.config;\n"
        "public class SceneConfiguration { void wire() { new MixedScopeService(); } }\n",
        encoding="utf-8")
    ci = root / "scripts" / "ci"
    ci.mkdir(parents=True, exist_ok=True)
    (ci / "di_contract_allowlist.txt").write_text(ALLOWLIST_HEADER, encoding="utf-8")


def run_self_test() -> int:
    """2.3：手写 new 被捕获 / scope 不误判 / 非 DI 对象排除 / 声明契约后合规 /
    allowlist STALE 销项，五个 CASE 各自可回归。"""
    results: list[tuple[str, bool, str]] = []
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        build_fixture(root)
        allowlist_path = root / "scripts" / "ci" / "di_contract_allowlist.txt"
        points, buckets, _, _, violations, stale = evaluate(root, allowlist_path)

        results.append(("NEW_CAPTURED",
            "BizService" in points and any(s.startswith("new@") for s in points["BizService"]["sources"])
            if "BizService" in points else False,
            "BizService 应由手写 new 进入构造点"))
        results.append(("SCOPE_NOT_MISJUDGED",
            points.get("BizService", {}).get("scope") == "process",
            "central-server/.../battle/ 业务域包 SHALL 判 process 而非 battle"))
        results.append(("NON_DI_EXCLUDED", "BizHandler" not in points,
            "*Handler SHALL NOT 进入构造点"))
        results.append(("INJECT_CTOR_CAPTURED",
            "InjectedService" in points
            and any(s.startswith("inject@") for s in points["InjectedService"]["sources"]),
            "@Inject 构造器 SHALL 进入构造点（单轨化后 82 个类型入图的识别锁定）"))
        results.append(("INHERITED_EXEMPT",
            any(i["type"] == "ChildService" and i["reason"] == "inherited-layer-contract"
                for i in buckets["exempt"]),
            "继承契约基类的子类 SHALL 豁免，不重复声明契约"))
        results.append(("BATTLE_FACADE_EXEMPT",
            any(i["type"] == "BattleSession" and i["reason"] == "battle-state-facade"
                for i in buckets["exempt"]),
            "战斗状态中心 facade SHALL 豁免四层契约（v3 终态不声明契约）"))
        results.append(("MISSING_REPORTED",
            any("MISSING" in line and "BizService" in line for line in violations),
            "未声明契约 SHALL 报 MISSING"))
        results.append(("S11_TABLE_CAPTURED",
            "UnitTable" in points and points["UnitTable"]["scope"] == "battle",
            "*Table 手写 new 构造点 SHALL 被捕获且作用域判 battle（真红：删 Table 后缀 SHALL FAIL）"))
        results.append(("S11_TABLE_MISSING",
            any("MISSING" in line and "UnitTable" in line for line in violations),
            "未声明契约的表类构造点 SHALL 报 MISSING"))
        results.append(("MIXED_SCOPE_BY_FILE",
            "MixedScopeService" in points
            and points["MixedScopeService"]["scopes"] == {"battle", "process"}
            and any(i["type"] == "MixedScopeService" for i in buckets["compliant"]),
            "混合构造点 SHALL 按文件业务包反推（真红：去掉混合兜底 SHALL FAIL）"))
        table = (root / "scene-server" / "src" / "main" / "java" / "com" / "gzc" / "just"
                 / "play" / "last" / "war" / "sceneserver" / "battle" / "UnitTable.java")
        table.write_text("package com.gzc.just.play.last.war.sceneserver.battle;\n"
            "public class UnitTable implements InBattleDao { }\n", encoding="utf-8")
        _, buckets_table, _, _, violations_table, _ = evaluate(root, allowlist_path)
        results.append(("S11_TABLE_COMPLIANT",
            any(i["type"] == "UnitTable" for i in buckets_table["compliant"])
            and not any("UnitTable" in line for line in violations_table),
            "补齐 InBattleDao 后表类 SHALL 合规"))

        biz = root / "central-server" / "src" / "main" / "java" / "com" / "example" / "battle" / "BizService.java"
        biz.write_text("package com.example.battle;\n"
            "public class BizService implements ProcessService { }\n", encoding="utf-8")
        _, buckets2, _, _, violations2, _ = evaluate(root, allowlist_path)
        results.append(("DECLARED_COMPLIANT",
            any(i["type"] == "BizService" for i in buckets2["compliant"])
            and not any("BizService" in line for line in violations2),
            "补 ProcessService 后 SHALL 合规"))
        results.append(("SAME_NAME_BOTH_COMPLIANT",
            not any(i["reason"] == "ambiguous-same-name-no-layer-contract"
                    for i in buckets2["violating"]),
            "两个同名类都声明契约时 SHALL NOT 报歧义违规"))
        mod = sys.modules[__name__]
        original_files_fn = mod.java_main_files
        try:
            mod.java_main_files = lambda r: list(reversed(original_files_fn(r)))
            _, buckets_rev, _, _, _, _ = evaluate(root, allowlist_path)
        finally:
            mod.java_main_files = original_files_fn

        def signature(bucket_set) -> list:
            return sorted((i["type"], i["file"] or "", i["reason"])
                for i in bucket_set["violating"])

        results.append(("ORDER_INDEPENDENT",
            signature(buckets2) == signature(buckets_rev),
            "文件遍历顺序反转 SHALL NOT 改变分类结果"))
        dup = root / "central-server" / "src" / "main" / "java" / "com" / "example" / "other" / "DupType.java"
        dup.write_text("package com.example.other;\npublic class DupType { }\n", encoding="utf-8")
        _, buckets3, _, _, _, _ = evaluate(root, allowlist_path)
        results.append(("SAME_NAME_GAP_DETECTED",
            any(i["reason"] == "ambiguous-same-name-no-layer-contract"
                for i in buckets3["violating"]),
            "同名候选缺契约 SHALL 报歧义违规"))

        allowlist_path.write_text(ALLOWLIST_HEADER + "bogus/Missing.java # self-test\n",
            encoding="utf-8")
        _, _, _, _, _, stale3 = evaluate(root, allowlist_path)
        results.append(("STALE_DETECTED",
            any(line.startswith("STALE bogus/Missing.java") for line in stale3),
            "不存在的 allowlist 条目 SHALL 报 STALE"))

        no_new = no_new_layer_violations(root)
        no_new_types = {t for _, t in no_new}
        results.append(("NEW_OF_INBATTLE_SERVICE_TRUE_RED",
            "LayeredService" in no_new_types,
            "new 声明 InBattleService 的类型 SHALL 报违规"))
        results.append(("NEW_OF_POJO_GREEN",
            "PlainValueObject" not in no_new_types and "BizHandler" not in no_new_types
            and "ChildService" not in no_new_types,
            "值对象 / 无契约类 / Process 契约子类 SHALL NOT 报违规"))
        results.append(("INHERITED_CONTRACT_TRUE_RED",
            "InheritingService" in no_new_types,
            "继承契约基类的子类被 new SHALL 同样报违规"))

    failed = 0
    for name, ok, hint in results:
        print("SELFTEST %-22s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
            print("    " + hint, file=sys.stderr)
    print("di-contract-self-test: cases=%d failed=%d" % (len(results), failed))
    return 1 if failed else 0


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(
        description="Check DI-constructed objects declare one layer contract.")
    parser.add_argument("--root", default=".", help="Repository root.")
    parser.add_argument("--report", action="store_true", help="Print classification only.")
    parser.add_argument("--generate-allowlist", action="store_true",
        help="Write the current violating set into the allowlist file.")
    parser.add_argument("--self-test", action="store_true",
        help="Run the mini-repository fixture regression cases.")
    parser.add_argument("--no-new-report", action="store_true",
        help="Report no-new-of-in-battle-layer findings without blocking (transition batches).")
    parser.add_argument("--enforce-no-new", action="store_true",
        help="Block when three-layer contract instances are constructed with new (final shape, wired in check_all.py step 4).")
    args = parser.parse_args(argv)

    if args.self_test:
        return run_self_test()

    root = Path(args.root).resolve()
    # allowlist 是仓库内容，随 --root 定位：迷你仓库（测试用）不带存量清单，
    # 其未合规构造点直接判 MISSING，不会被真实仓库的条目误判为 STALE。
    allowlist_path = root / "scripts" / "ci" / "di_contract_allowlist.txt"
    points = collect_points(root)
    buckets = classify(root, points)

    if args.generate_allowlist:
        write_allowlist(allowlist_path, buckets["violating"])
        print("di-contract: allowlist written with %d entries" % len(buckets["violating"]))
        return 0

    if args.report:
        violators = buckets["violating"]
        print("di-contract REPORT: points=%d compliant=%d exempt=%d violating=%d" % (
            len(points), len(buckets["compliant"]), len(buckets["exempt"]), len(violators)))
        for item in violators:
            print("  VIOLATING %-40s %s" % (item["type"], item["file"]))
        return 0

    if args.no_new_report:
        hits = no_new_layer_violations(root)
        print("no-new-of-in-battle-layer REPORT: violations=%d" % len(hits))
        for rel, type_name in hits:
            print("  VIOLATING %-40s %s" % (type_name, rel))
        return 0

    # 真实运行先跑自测，保证门禁自身没被放松（与 check_docs.py 一致）。
    if run_self_test() != 0:
        return 1
    points, buckets, allowlist, changed, violations, stale = evaluate(root, allowlist_path)

    for line in violations:
        print("VIOLATION " + line, file=sys.stderr)
    for line in stale:
        print(line, file=sys.stderr)
    print("di-contract: points=%d compliant=%d exempt=%d allowlisted=%d "
        "changed=%d violations=%d stale=%d" % (
            len(points), len(buckets["compliant"]), len(buckets["exempt"]),
            len(allowlist), len(changed), len(violations), len(stale)))
    # 过渡期报告、末批转纯全量硬门禁：无基线 / 无豁免清单 / 无销项分支。
    no_new_hits = no_new_layer_violations(root)
    print("no-new-of-in-battle-layer: %s violations=%d" % (
        "enforced" if args.enforce_no_new else "report-only", len(no_new_hits)))
    if args.enforce_no_new:
        for rel, type_name in no_new_hits:
            print("VIOLATION NO_NEW_LAYER %s (%s): three-layer contract instance SHALL be "
                  "constructed by the @BattleScope graph" % (rel, type_name), file=sys.stderr)
    return 1 if (violations or stale or (args.enforce_no_new and no_new_hits)) else 0


if __name__ == "__main__":
    raise SystemExit(main())
