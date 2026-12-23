#!/usr/bin/env python3
"""跨契约族 DI 依赖门禁：跨族共享 SHALL 为发布后只读，否则经命令通道收口。

扫描 8 个模块 src/main/java，按直接声明与 extends 继承链解析 InBattle* / Process* /
TcpSession* 三套四层契约族，检出以字段或构造参数跨越契约族的引用；按被引用目标类型
统计实测引用数、裸数组字段数与发布后只读性，与 cross_scope_dependency_allowlist.txt
的只减不增基线比对。

判据是词法扫描（非完整 Java 解析器）：先去块注释 / 行注释，再逐行解析顶层类型、
字段与构造器参数，与 check_layer_hygiene.py 同口径，保守检测。

违规：
  UNDECLARED_CROSS_SCOPE_TARGET  新目标类型未登记（附 CROSS_SCOPE_MUTABLE_TARGET 若带裸数组）
  REFS_INCREASE                  实测引用数超过登记数
  ARRAY_FIELDS_INCREASE          实测裸数组字段数超过登记数
  STALE_COUNTS                   实测计数低于登记数，SHALL 同步下调
  STALE                          已无跨族引用的条目，SHALL 销项
  READONLY_TARGET_REGISTERED     已达成发布后只读仍登记，SHALL 销项
  ALLOWLIST_FORMAT               基线格式错误

用法：
    python scripts/ci/check_cross_scope_dependency.py [--root <repo>] [--report] [--self-test]
"""

from __future__ import annotations

import argparse
import io
import re
import sys
import tempfile
from collections import defaultdict
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
ALLOWLIST_NAME = "cross_scope_dependency_allowlist.txt"
CONTRACT_RE = re.compile(r"\b(Process|TcpSession|InBattle)(Controller|Service|Dao|Pojo)\b")
SCOPE_OF_FAMILY = {"Process": "process", "TcpSession": "tcpsession", "InBattle": "battle"}
DECL_RE = re.compile(
    r"^\s*(?:public\s+|protected\s+|private\s+)?\s*"
    r"((?:final\s+|abstract\s+|static\s+|sealed\s+|non-sealed\s+)*)\s*"
    r"(class|enum|record|interface)\s+(\w+)", re.M)
IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
EXT_RE = re.compile(r"\bextends\s+([\w.]+)")
# 字段类型允许泛型、数组与全限定名；修饰符部分单独取，供 final 判定。
FIELD_RE = re.compile(
    r"^(\s*(?:(?:public|protected|private|static|final|transient|volatile)\s+)+)"
    r"([\w.<>,?\[\]\s]+?)\s+(\w+)\s*(?:=\s*([^;]*))?;\s*$", re.M)
CTOR_RE = re.compile(r"^\s*(?:@\w+\s*)*(?:public|protected|private)?\s*(\w+)\s*\(([^)]*)\)", re.M)
BARE_ARRAY_RE = re.compile(r"\[\]\s*$")
COLLECTION_RE = re.compile(r"\b(?:[A-Za-z_]\w*)?(?:Map|List|Set|Collection|Deque|Queue)\s*<")
IMMUTABLE_INIT_RE = re.compile(
    r"\b(?:List|Map|Set)\.copyOf\(|\b(?:List|Map|Set)\.of\("
    r"|Immutable(?:List|Set|Map)\.(?:copyOf|of)\("
    r"|Collections\.unmodifiable\w+\(|Collections\.nCopies\(")
MUTATOR_RE = re.compile(
    r"\b(?:public|protected)\s+(?:[\w<>?,\[\]\.]+\s+)?"
    r"(set[A-Z]\w*|add\w*|put\w*|remove\w*|clear\w*|update\w*|bind\w*|attach\w*|register\w*)\s*\(")
PUBLIC_VOID_RE = re.compile(r"\bpublic\s+void\s+(\w+)\s*\(")
ALLOWLIST_HEADER = (
    "# 跨契约族 DI 依赖只减不增基线（按被引用目标类型登记）。\n"
    "# 格式: <目标类型>|<实测引用数>|<裸数组字段数>|<分类>|<说明>\n"
    "# 分类: readonly-snapshot=进程级只读快照（SHALL 结构上不可变）；\n"
    "#       owner-thread-writable=owner 线程独占可写运行态（不适用不可变化）；\n"
    "#       process-shared / battle-owned / tcpsession-shared=其余待收口存量。\n"
    "# 计数只减不增：实测超过登记报 REFS_INCREASE / ARRAY_FIELDS_INCREASE，\n"
    "# 实测低于登记报 STALE_COUNTS，已无引用报 STALE，只读化后报 READONLY_TARGET_REGISTERED。\n"
    "# SHALL NOT 新增条目或抬高计数放行新增违规。\n"
)
# 进程级只读快照：SHALL NOT 持有裸数组字段，SHALL 经 List.copyOf 等构造期防御性拷贝。
READONLY_SNAPSHOT_TARGETS = frozenset({"GridNavMap", "NavMapSnapshot", "AStarPathFinder", "AStarConsts"})
# owner 线程独占可写运行态：有生产写入点，SHALL NOT 改成不可变集合。
OWNER_WRITABLE_TARGETS = frozenset({"GameUnit", "Hero", "UnitMovementState"})


def strip_comments(source: str) -> str:
    """剔除块注释与行注释，避免 Javadoc 里的契约字样造成误判。"""
    source = re.sub(r"/\*[\s\S]*?\*/", "", source)
    return re.sub(r"//[^\n]*", "", source)


def simple_name(text: str) -> str:
    """取全限定名 / 泛型 / 数组类型的简单类名。"""
    return text.strip().split(".")[-1].split("<")[0].split("[")[0].strip()


TYPE_NAME_RE = re.compile("[A-Z][A-Za-z0-9_]*")


def type_names(text: str) -> set:
    """展开字段 / 构造参数类型里的全部大写类型名，含泛型参数内层类型。

    List<TriBlockDir> SHALL 同时计作对 TriBlockDir 的引用，SHALL NOT 因泛型包装漏报。
    """
    return set(TYPE_NAME_RE.findall(text))


class TypeInfo:
    """单个顶层类型的形态摘要。"""

    def __init__(self, rel, kind, final, fam, extends, fields, ctor_params, code):
        self.rel = rel
        self.kind = kind
        self.final = final
        self.fam = fam
        self.extends = extends
        self.fields = fields
        self.ctor_params = ctor_params
        self.code = code


def read(path: Path) -> str:
    return io.open(path, encoding="utf-8", errors="replace").read().replace("\r\n", "\n")


def java_files(root: Path):
    for module in MODULES:
        src = root / module / "src/main/java"
        if not src.is_dir():
            continue
        for path in sorted(src.rglob("*.java")):
            yield module + "/" + path.relative_to(src).as_posix(), path


def collect_infos(root: Path) -> dict[str, TypeInfo]:
    """解析全部顶层类型，供跨族引用与只读性判定共用。"""
    infos: dict[str, TypeInfo] = {}
    for rel, path in java_files(root):
        code = strip_comments(read(path))
        decl = DECL_RE.search(code)
        if decl is None:
            continue
        mods, kind, name = decl.group(1), decl.group(2), decl.group(3)
        impl = IMPL_RE.search(code)
        impl_text = impl.group(1) if impl else ""
        ext = EXT_RE.search(code)
        fields = []
        for fm in FIELD_RE.finditer(code):
            fields.append((fm.group(3), fm.group(2).strip(),
                           (fm.group(4) or "").strip(), fm.group(1)))
        ctor_params = []
        for cm in CTOR_RE.finditer(code):
            if cm.group(1) != name:
                continue
            for part in cm.group(2).split(","):
                words = part.strip().split()
                if len(words) >= 2:
                    ctor_params.append(words[-2])
        infos[name] = TypeInfo(rel, kind, "final" in mods,
                               {m.group(1) for m in CONTRACT_RE.finditer(impl_text)},
                               simple_name(ext.group(1)) if ext else "",
                               fields, ctor_params, code)
    return infos


def family_of(name: str, infos: dict[str, TypeInfo], seen: set | None = None) -> set:
    """沿 extends 链解析契约族；直接声明优先，无契约时回落基类。"""
    seen = seen or set()
    if name in seen or name not in infos:
        return set()
    info = infos[name]
    if info.fam:
        return info.fam
    return family_of(info.extends, infos, seen | {name})


def array_fields(info: TypeInfo) -> list[str]:
    """返回裸数组字段名；SHALL NOT 因字段带 final 修饰而放行。"""
    return [fn for fn, ft, _init, _mods in info.fields if BARE_ARRAY_RE.search(ft)]


def readonly_reasons(name: str, infos: dict[str, TypeInfo]) -> list[str] | None:
    """返回发布后只读结构的缺口；空列表表示已只读，接口返回 None 表示不适用。"""
    info = infos.get(name)
    if info is None or info.kind == "interface":
        return None
    reasons = []
    if info.kind not in ("record", "enum") and not info.final:
        reasons.append("non-final-class")
    has_immutable_init = bool(IMMUTABLE_INIT_RE.search(info.code))
    for fn, ft, init, mods in info.fields:
        if "final" not in mods.split():
            reasons.append("non-final-field:" + fn)
        if BARE_ARRAY_RE.search(ft):
            reasons.append("array-field:" + fn)
        elif COLLECTION_RE.search(ft) and not (
                IMMUTABLE_INIT_RE.search(init) or has_immutable_init):
            reasons.append("mutable-collection-field:" + fn)
    for m in MUTATOR_RE.finditer(info.code):
        reasons.append("mutator:" + m.group(1))
    for m in PUBLIC_VOID_RE.finditer(info.code):
        reasons.append("public-void:" + m.group(1))
    return reasons


def category_of(name: str, infos: dict[str, TypeInfo]) -> str:
    if name in READONLY_SNAPSHOT_TARGETS:
        return "readonly-snapshot"
    if name in OWNER_WRITABLE_TARGETS:
        return "owner-thread-writable"
    fam = family_of(name, infos)
    if "TcpSession" in fam:
        return "tcpsession-shared"
    if "InBattle" in fam:
        return "battle-owned"
    return "process-shared"


def cross_refs(infos: dict[str, TypeInfo]) -> list[tuple]:
    """返回 (持有者, 持有者族, 形态, 目标, 目标族, 持有者文件, 目标文件)。"""
    result = []
    for name, info in infos.items():
        fam = family_of(name, infos)
        if not fam:
            continue
        refs = []
        for _fn, ft, _init, _mods in info.fields:
            for tn in type_names(ft):
                refs.append(("field", tn))
        for param in info.ctor_params:
            for tn in type_names(param):
                refs.append(("ctor", tn))
        for how, target in refs:
            if target == name or target not in infos:
                continue
            tfam = family_of(target, infos)
            if tfam and not (tfam & fam):
                result.append((name, tuple(sorted(fam))[0], how, target,
                               tuple(sorted(tfam))[0], info.rel, infos[target].rel))
    return result


def measure(root: Path) -> tuple[dict[str, dict], list[tuple]]:
    infos = collect_infos(root)
    refs = cross_refs(infos)
    measured: dict[str, dict] = defaultdict(lambda: {"refs": 0, "arrays": [], "readonly": None,
                                                     "category": "", "families": set()})
    for _holder, _hfam, _how, target, tfam, _hrel, _trel in refs:
        item = measured[target]
        item["refs"] += 1
        item["families"].add(tfam)
        info = infos[target]
        item["arrays"] = array_fields(info)
        item["readonly"] = readonly_reasons(target, infos)
        item["category"] = category_of(target, infos)
    return dict(measured), refs


def parse_allowlist(path: Path) -> tuple[dict[str, dict], list[str]]:
    entries: dict[str, dict] = {}
    errors = []
    if not path.is_file():
        return entries, ["VIOLATION ALLOWLIST_MISSING " + ALLOWLIST_NAME]
    for raw in read(path).splitlines():
        line = raw.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 5:
            errors.append("VIOLATION ALLOWLIST_FORMAT " + line)
            continue
        name, refs, arrays, category, reason = (p.strip() for p in parts)
        if not name or not refs.isdigit() or not arrays.isdigit() or not category or not reason:
            errors.append("VIOLATION ALLOWLIST_FIELDS " + line)
            continue
        if name in entries:
            errors.append("VIOLATION ALLOWLIST_DUPLICATE " + name)
            continue
        entries[name] = {"refs": int(refs), "arrays": int(arrays),
                         "category": category, "reason": reason}
    return entries, errors


def evaluate(measured: dict[str, dict], entries: dict[str, dict],
             parse_errors: list[str]) -> list[str]:
    """按七类判据产出违规清单。"""
    violations = list(parse_errors)
    for name in sorted(measured):
        item = measured[name]
        if name not in entries:
            # 已达成发布后只读的目标是合规形态，SHALL NOT 登记基线。
            if item["readonly"] == []:
                continue
            extra = ""
            if item["arrays"]:
                extra = " CROSS_SCOPE_MUTABLE_TARGET arrays=" + ",".join(item["arrays"])
            violations.append("VIOLATION UNDECLARED_CROSS_SCOPE_TARGET %s refs=%d%s"
                              % (name, item["refs"], extra))
            continue
        declared = entries[name]
        if item["refs"] > declared["refs"]:
            violations.append("VIOLATION REFS_INCREASE %s declared=%d measured=%d"
                              % (name, declared["refs"], item["refs"]))
        if len(item["arrays"]) > declared["arrays"]:
            violations.append("VIOLATION ARRAY_FIELDS_INCREASE %s declared=%d measured=%d"
                              % (name, declared["arrays"], len(item["arrays"])))
        if item["refs"] < declared["refs"] or len(item["arrays"]) < declared["arrays"]:
            violations.append("STALE_COUNTS %s declared=%d/%d measured=%d/%d SHALL 同步下调"
                              % (name, declared["refs"], declared["arrays"],
                                 item["refs"], len(item["arrays"])))
        if item["readonly"] == []:
            violations.append("VIOLATION READONLY_TARGET_REGISTERED %s 已发布后只读，SHALL 从 %s 销项"
                              % (name, ALLOWLIST_NAME))
    for name in sorted(set(entries) - set(measured)):
        violations.append("STALE %s 已无跨族引用，SHALL 从 %s 销项" % (name, ALLOWLIST_NAME))
    return violations


def print_report(measured: dict[str, dict], refs: list[tuple]) -> None:
    """输出逐条清单与按方向 / 目标 / 持有者的统计 [S1][S2]。"""
    from collections import Counter
    by_how = Counter(r[2] for r in refs)
    by_dir = Counter((r[1], r[4]) for r in refs)
    by_target = Counter(r[3] for r in refs)
    by_holder = Counter(r[0] for r in refs)
    print("cross-scope-dependency report: refs=%d (field=%d ctor=%d) unique_targets=%d"
          % (len(refs), by_how["field"], by_how["ctor"], len(measured)))
    print("--- by direction (holder family -> target family) ---")
    for (h, t), n in sorted(by_dir.items()):
        print("  %-12s -> %-12s %d" % (h, t, n))
    print("--- by target (refs/arrays/readonly/category) ---")
    for name in sorted(measured):
        item = measured[name]
        ro = "READONLY" if item["readonly"] == [] else "MUTABLE"
        print("  %-38s refs=%-3d arrays=%-2d %-8s %-22s %s"
              % (name, item["refs"], len(item["arrays"]), ro, item["category"],
                 ",".join(item["arrays"])))
    print("--- by holder (top 20) ---")
    for name, n in by_holder.most_common(20):
        print("  %-40s %d" % (name, n))
    print("--- refs detail ---")
    for holder, hfam, how, target, tfam, hrel, trel in refs:
        print("  %s|%s|%s|%s|%s|%s" % (holder, hfam, how, target, tfam, hrel))
    print("--- category legend ---")
    print("  owner-thread-writable: owner 线程独占可写运行态、不适用不可变化")
    print("  readonly-snapshot: 进程级只读快照，SHALL 结构上不可变")
    print("  process-shared / battle-owned / tcpsession-shared: 待收口存量")
    print("--- by target count --- %d, by dir count --- %d" % (len(by_target), len(by_dir)))


def run(root: Path, report: bool) -> int:
    measured, refs = measure(root)
    entries, parse_errors = parse_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(measured, entries, parse_errors)
    if report:
        print_report(measured, refs)
    for v in violations:
        print(v)
    for name in sorted(measured):
        if measured[name]["arrays"] and name in entries:
            print("PENDING_ARRAY_FIELDS %s %s" % (name, ",".join(measured[name]["arrays"])))
    print("cross-scope-dependency: refs=%d targets=%d allowlist=%d violations=%d"
          % (len(refs), len(measured), len(entries), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：解析判据、七类违规、同族放行、只读化恢复绿灯 [S8]。"""
    cases: list[tuple[str, bool]] = []
    good = {"Foo": {"refs": 2, "arrays": 0, "category": "process-shared", "reason": "r"}}
    measured = {"Foo": {"refs": 2, "arrays": [], "readonly": ["non-final-class"],
                        "category": "process-shared", "families": {"Process"}}}
    cases.append(("EVALUATE_GREEN", not evaluate(measured, good, [])))
    cases.append(("UNDECLARED_TRUE_RED",
                  any(v.startswith("VIOLATION UNDECLARED_CROSS_SCOPE_TARGET")
                      for v in evaluate({"Bar": dict(measured["Foo"], arrays=[], refs=1)}, good, []))))
    cases.append(("CROSS_SCOPE_MUTABLE_TARGET_TRUE_RED",
                  any("CROSS_SCOPE_MUTABLE_TARGET" in v for v in evaluate(
                      {"Bar": dict(measured["Foo"], arrays=["buf"], refs=1)}, good, []))))
    cases.append(("REFS_INCREASE_TRUE_RED",
                  any(v.startswith("VIOLATION REFS_INCREASE")
                      for v in evaluate({"Foo": dict(measured["Foo"], refs=3)}, good, []))))
    cases.append(("ARRAY_FIELDS_INCREASE_TRUE_RED",
                  any(v.startswith("VIOLATION ARRAY_FIELDS_INCREASE")
                      for v in evaluate({"Foo": dict(measured["Foo"], arrays=["a", "b"])}, good, []))))
    cases.append(("STALE_COUNTS_TRUE_RED",
                  any(v.startswith("STALE_COUNTS")
                      for v in evaluate({"Foo": dict(measured["Foo"], refs=1)}, good, []))))
    cases.append(("STALE_TRUE_RED",
                  any(v.startswith("STALE ") for v in evaluate({}, good, []))))
    cases.append(("READONLY_TARGET_REGISTERED_TRUE_RED",
                  any(v.startswith("VIOLATION READONLY_TARGET_REGISTERED")
                      for v in evaluate({"Foo": dict(measured["Foo"], readonly=[])}, good, []))))
    cases.append(("UNDECLARED_READONLY_GREEN",
                  not any(v.startswith("VIOLATION UNDECLARED_CROSS_SCOPE_TARGET")
                          for v in evaluate(
                              {"Bar": dict(measured["Foo"], arrays=[], refs=1, readonly=[])},
                              good, []))))
    cases.append(("ALLOWLIST_FORMAT_TRUE_RED",
                  any(v.startswith("VIOLATION ALLOWLIST_FORMAT")
                      for v in evaluate({}, *parse_allowlist_text("BROKEN|LINE\n")))))

    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        battle = root / "scene-server/src/main/java/com/x/battle"
        proc = root / "scene-server/src/main/java/com/x/process"
        battle.mkdir(parents=True)
        proc.mkdir(parents=True)
        holder = battle / "Holder.java"
        target = proc / "Snapshot.java"
        holder.write_text(
            "package com.x.battle;\n"
            "public class Holder implements InBattleService {\n"
            "    private final Snapshot snap;\n"
            "    @Inject\n"
            "    public Holder(Snapshot snap) { this.snap = snap; }\n"
            "}\n", encoding="utf-8")
        target.write_text(
            "package com.x.process;\n"
            "public final class Snapshot implements ProcessDao {\n"
            "    private final boolean[] blocked;\n"
            "    public Snapshot(boolean[] blocked) { this.blocked = blocked; }\n"
            "}\n", encoding="utf-8")
        infos = collect_infos(root)
        cases.append(("SCAN_GENERIC_FIELD_TRUE_RED", "Holder" in infos))
        cases.append(("SCAN_CTOR_PARAM_TRUE_RED", "Snapshot" in infos["Holder"].ctor_params))
        cases.append(("SCAN_ARRAY_FIELD_TRUE_RED", array_fields(infos["Snapshot"]) == ["blocked"]))
        cases.append(("SCAN_CROSS_FAMILY_TRUE_RED", len(cross_refs(infos)) == 2))
        cases.append(("SCAN_SAME_FAMILY_GREEN",
                      all(not (family_of(r[3], infos) & family_of(r[0], infos))
                          for r in cross_refs(infos))))
        cases.append(("NOT_READONLY_TRUE_RED", readonly_reasons("Snapshot", infos) != []))
        # 改成不可变集合后 SHALL 判定发布后只读、无裸数组 [S4]。
        target.write_text(
            "package com.x.process;\n"
            "import java.util.List;\n"
            "public final class Snapshot implements ProcessDao {\n"
            "    private final List<Boolean> blocked;\n"
            "    public Snapshot(List<Boolean> blocked) { this.blocked = List.copyOf(blocked); }\n"
            "}\n", encoding="utf-8")
        infos2 = collect_infos(root)
        cases.append(("SCAN_IMMUTABLE_LIST_NOT_ARRAY_TRUE_RED", array_fields(infos2["Snapshot"]) == []))
        cases.append(("READONLY_AFTER_IMMUTABLE_GREEN", readonly_reasons("Snapshot", infos2) == []))
        # Guava 不可变集合 SHALL 被识别为集合字段且判为发布后只读 [S11]。
        target.write_text(
            "package com.x.process;\n"
            "import com.google.common.collect.ImmutableList;\n"
            "public final class Snapshot implements ProcessDao {\n"
            "    private final ImmutableList<Boolean> blocked;\n"
            "    public Snapshot(List<Boolean> blocked) { this.blocked = ImmutableList.copyOf(blocked); }\n"
            "}\n", encoding="utf-8")
        infos3 = collect_infos(root)
        cases.append(("IMMUTABLE_LIST_RECOGNIZED_TRUE_RED",
                      COLLECTION_RE.search("ImmutableList<Boolean>") is not None
                      and readonly_reasons("Snapshot", infos3) == []))
        # 可变集合实现 SHALL 报 mutable-collection-field [S12]。
        target.write_text(
            "package com.x.process;\n"
            "import java.util.ArrayList;\n"
            "public final class Snapshot implements ProcessDao {\n"
            "    private final ArrayList<Boolean> blocked;\n"
            "    public Snapshot(ArrayList<Boolean> blocked) { this.blocked = blocked; }\n"
            "}\n", encoding="utf-8")
        infos4 = collect_infos(root)
        cases.append(("MUTABLE_ARRAYLIST_TRUE_RED",
                      any(r.startswith("mutable-collection-field:blocked")
                          for r in readonly_reasons("Snapshot", infos4))))
        # 旧正则 SHALL NOT 识别带前缀的集合类型，判据退化 SHALL 被真红锁定 [S12]。
        old_re = re.compile(r"\b(?:Map|List|Set|Collection|Deque|Queue)\s*<")
        cases.append(("OLD_PREFIX_REGEX_TRUE_RED",
                      old_re.search("ImmutableList<Boolean>") is None
                      and old_re.search("ArrayList<Boolean>") is None
                      and COLLECTION_RE.search("ImmutableList<Boolean>") is not None))
        cases.append(("STRIP_COMMENTS_GREEN",
                      "implements" not in strip_comments("// implements InBattleService\nclass X {}\n")))
    failed = 0
    for name, ok in cases:
        print("  %-40s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
    print("cross-scope-dependency-self-test: cases=%d failed=%d" % (len(cases), failed))
    return 1 if failed else 0


def parse_allowlist_text(text: str):
    with tempfile.TemporaryDirectory() as td:
        p = Path(td) / ALLOWLIST_NAME
        p.write_text(text, encoding="utf-8")
        return parse_allowlist(p)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="跨契约族 DI 依赖门禁")
    parser.add_argument("--root", default=None, help="仓库根目录")
    parser.add_argument("--report", action="store_true", help="输出全量跨族依赖清单")
    parser.add_argument("--self-test", action="store_true", help="跑具名真红自测")
    args = parser.parse_args(argv)
    if args.self_test:
        return self_test()
    root = Path(args.root) if args.root else Path(__file__).resolve().parents[2]
    return run(root, args.report)


if __name__ == "__main__":
    raise SystemExit(main())
