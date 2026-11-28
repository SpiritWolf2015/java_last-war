#!/usr/bin/env python3
"""检查 Java 源码是否符合 JVM 热更友好的静态形态（对照 JVM热更友好编码规范.md H1/H2/H3）。

依据 Arthas retransform 的限制：编译器为 lambda / 匿名内部类 / switch-on-enum
生成 lambda$xxx$N 合成方法、Outer$N 类与 $SwitchMap$ 映射内部类，源码层面的
改动会在字节码层面引入结构性变更，导致 patch 失败或静默逻辑错误。

检查项（日常常态硬约束，新增代码即合规）：
  H1 一文件一主体：单文件恰好一个顶层类型；禁止嵌套类/枚举/接口/注解/局部类/
     匿名内部类，需要多个类型时拆成独立 .java 文件。
  H2 禁止 lambda 表达式与方法引用（含 Class::new），改用具名顶层类或显式循环。
  H3 禁止任何 switch 语法（不论 enum/int/String、箭头/冒号、语句/表达式），
     改用 if-else / 等值比较 / 策略类；src/test 不进线上 JVM，保持豁免。

模式：check_all.py 第 5 步以 --all 全量扫描全部 src/main/java；不带 --all 时为
增量 ratchet，只检查相对 origin/main 变更的 .java。src/test 默认豁免（测试代码
不进线上 JVM，且 --include-test 会牵连大量 lambda/匿名类存量），可用
--include-test 主动纳入。

存量基线：hotswap_shape_allowlist.txt 在 change enforce-no-switch-syntax 中临时
登记 38 个含 switch 的文件，让门禁保持绿；脚本只豁免 H3（H1/H2 仍拦），文件
已无 switch 的条目以 STALE 报出要求销项。逐批收口后条目只减不增、最终清空为 0。

用法：
    python scripts/ci/check_hotswap_shape.py
    python scripts/ci/check_hotswap_shape.py --all
    python scripts/ci/check_hotswap_shape.py --self-test
    python scripts/ci/check_hotswap_shape.py --include-test --root <仓库根>
"""
from __future__ import annotations

import argparse
import io
import re
import sys
from pathlib import Path

from hotswap_common import (
    all_java_files,
    brace_depths,
    changed_java_files,
    clean_java,
    line_of,
)

ALLOWLIST_FILE = Path(__file__).with_name("hotswap_shape_allowlist.txt")

# 类型声明；@interface 放在 interface 前，避免被 \binterface 抢先匹配。
TYPE_DECL = re.compile(r"(?<![\w$])(@interface|class|interface|enum|record)\s+(\w+)")
# 匿名内部类：new 类型(实参) { ... }。泛型嵌套过深时保守漏报，由 hotswap-reviewer 兜底。
ANON_CLASS = re.compile(r"\bnew\s+[\w.$]+(?:\s*<[^>{};]*>)?\s*\([^()]*\)\s*\{")
ARROW = re.compile(r"->")
METHOD_REF = re.compile(r"::\s*(?:new|\w+)")
SWITCH = re.compile(r"\bswitch\s*\(")


def load_allowlist() -> set[str]:
    """读取存量豁免清单（跳过注释行与空行）。"""
    if not ALLOWLIST_FILE.is_file():
        return set()
    result: set[str] = set()
    for raw in io.open(ALLOWLIST_FILE, encoding="utf-8", errors="replace").read().splitlines():
        line = raw.strip()
        if line and not line.startswith("#"):
            result.add(line.replace("\\", "/"))
    return result


def scan(cleaned: str):
    """返回 [(行号, 规则, 说明)]。"""
    depths = brace_depths(cleaned)
    issues: list[tuple[int, str, str]] = []
    tops: list[str] = []
    nested: list[tuple[int, str]] = []

    for match in TYPE_DECL.finditer(cleaned):
        name = match.group(2)
        if depths[match.start()] == 0:
            tops.append(name)
        else:
            # @Component.Builder / @Subcomponent.Factory 是 Dagger 编译期契约：builder/factory
            # 必须是所属 @Component / @Subcomponent 的嵌套类型，无法外移为顶层接口；
            # 按规范 §3.3 误报补例外精确跳过该形态，其余一切嵌套类型仍按 H1 拦截。
            # 注解在 clean_java 后保留，不进注释清理。
            prefix = cleaned[max(0, match.start() - 160):match.start()]
            if "@Component.Builder" in prefix or "@Subcomponent.Factory" in prefix:
                continue
            nested.append((line_of(cleaned, match.start()), name))

    # H1a：package-info.java 等无顶层类型的文件不报；多个顶层类型才违规。
    if len(tops) > 1:
        issues.append((1, "H1a", "文件声明了 %d 个顶层类型 (%s)，SHALL 拆成各自独立的 .java 文件"
                       % (len(tops), ", ".join(tops))))
    for line, name in nested:
        issues.append((line, "H1b", "嵌套类型声明 '%s' 生成 Outer$%s 类，SHALL 拆到独立 .java 文件"
                       % (name, name)))

    for match in ANON_CLASS.finditer(cleaned):
        issues.append((line_of(cleaned, match.start()), "H1c",
                       "匿名内部类生成 Outer$N 且按序号编号（P7），SHALL 改为独立具名顶层类"))

    # 精确化：箭头 switch 的 case/default 标签（含跨行的多常量续行）中的 -> 不是 lambda，
    # 编译后是 tableswitch/lookupswitch，不生成 lambda$xxx$N 合成方法（规范 §3.3 误报补例外）。
    # 收集每个 switch 块内「case/default 标签到其后第一个 ->」的箭头位置，H2 检测时跳过；
    # case 分支体内真正的 lambda 箭头不在集合内，仍按 H2 拦截。
    switch_label_arrows: set[int] = set()
    for sw in SWITCH.finditer(cleaned):
        brace = cleaned.find("{", sw.end())
        if brace < 0:
            continue
        depth = 0
        end = brace
        for i in range(brace, len(cleaned)):
            if cleaned[i] == "{":
                depth += 1
            elif cleaned[i] == "}":
                depth -= 1
                if depth == 0:
                    end = i
                    break
        block = cleaned[brace:end]
        if "->" not in block:
            continue
        for lab in re.finditer(r"\b(case|default)\b", block):
            tail = block[lab.end():]
            arr = tail.find("->")
            if arr < 0:
                continue
            between = tail[:arr]
            # 标签与箭头之间不得出现语句边界（; { }），否则说明已离开标签区。
            if re.search(r"[;{}]", between):
                continue
            switch_label_arrows.add(brace + lab.end() + arr)

    for match in ARROW.finditer(cleaned):
        if match.start() in switch_label_arrows:
            continue
        line_start = cleaned.rfind("\n", 0, match.start()) + 1
        # Java 14+ 的 case X -> / default -> 不是 lambda，属于 switch 语法，不按 H2 处理
        # （箭头 switch 本身由 H3 无条件拦截）。
        if re.search(r"\b(case|default)\b", cleaned[line_start:match.start()]):
            continue
        issues.append((line_of(cleaned, match.start()), "H2",
                       "lambda 表达式生成 lambda$xxx$N 合成方法（P2/P3），SHALL 改为具名顶层类或显式循环"))

    for match in METHOD_REF.finditer(cleaned):
        issues.append((line_of(cleaned, match.start()), "H2",
                       "方法引用同样改变合成方法存在性（P2），SHALL 改为具名方法调用"))

    # H3（2026-11-28 整改）：不再做枚举类型推断。旧判据用「case 标签全大写且全部命中
    # 本仓库枚举常量集合」识别 enum-switch，但 C++ 移植的驼峰枚举（EBattleMatchType）
    # 与带构造器/方法体的 enum 让集合残缺，实测全库 38 文件 / 59 switch 的 H3 报出 0 个。
    # 现统一禁止任何 switch 语法：不论 enum/int/String、箭头/冒号、语句/表达式，一律拦截。
    for sw in SWITCH.finditer(cleaned):
        issues.append((line_of(cleaned, sw.start()), "H3",
                       "switch 语法 SHALL NOT 使用（不论 enum/int/String、箭头/冒号、语句/表达式），"
                       "SHALL 改为 if-else / 等值比较 / 策略类（A10）"))

    return sorted(set(issues))


def run_self_test() -> int:
    """六类形态真红：所有 switch 一律报 H3、无 switch 绿、字符串不误报、lambda 仍报 H2。"""
    def hit(src: str, rule: str) -> bool:
        return any(x[1] == rule for x in scan(clean_java(src)))

    cases = [
        ("COLON_ENUM_SWITCH", hit(
            "class A { void f(E e) { switch (e) { case X: break; default: break; } } }", "H3")),
        ("CAMEL_ENUM_SWITCH", hit(
            "class A { void f(E e) { switch (e) { case VsAI: break; case Nomal: break; "
            "default: break; } } }", "H3")),
        ("INT_CONST_SWITCH", hit(
            "class A { void f(int x) { switch (x) { case 1: break; default: break; } } }", "H3")),
        ("ARROW_SWITCH_EXPR", hit(
            "class A { int f(int x) { return switch (x) { case 1 -> 2; default -> 3; }; } }", "H3")),
        ("NO_SWITCH_GREEN", not hit(
            "class A { int f(int x) { if (x == 1) { return 2; } return 3; } }", "H3")),
        ("STRING_NOT_FALSE_POSITIVE", not hit(
            'class A { String f() { return "switch (x) { case 1: }"; } }', "H3")),
        ("LAMBDA_STILL_H2", hit(
            "class A { Runnable f() { return () -> { }; } }", "H2")),
    ]
    failed = 0
    for name, ok in cases:
        print("SELFTEST %-26s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
    print("hotswap-shape-self-test: cases=%d failed=%d" % (len(cases), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="JVM 热更友好静态形态门禁")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    parser.add_argument("--all", action="store_true", help="全量扫描（check_all.py 第 5 步默认启用）")
    parser.add_argument("--include-test", action="store_true", help="把 src/test/java 一并纳入")
    parser.add_argument("--self-test", action="store_true", help="跑七类形态真红")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2
    if args.self_test:
        return run_self_test()
    if run_self_test() != 0:
        return 1

    files = (all_java_files(root, args.include_test) if args.all
             else changed_java_files(root, args.include_test))
    if files is None:
        print("hotswap-shape: origin/main baseline missing, incremental gate skipped "
              "(CI 由 actions/checkout fetch-depth: 0 保证)", file=sys.stderr)
        return 0

    allowlist = load_allowlist()
    violations: list[str] = []
    stale: list[str] = []
    skipped = 0
    for rel, path in files:
        cleaned = clean_java(io.open(path, encoding="utf-8", errors="replace").read())
        issues = scan(cleaned)
        h3_issues = [x for x in issues if x[1] == "H3"]
        other_issues = [x for x in issues if x[1] != "H3"]
        if rel in allowlist:
            # 临时基线只豁免 switch（H3）；H1/H2 形态违规仍照常拦截，避免基线变成后门。
            if not h3_issues:
                stale.append("STALE %s 已不含 switch，SHALL 从 hotswap_shape_allowlist.txt 销项" % rel)
            else:
                skipped += 1
            for line, rule, message in other_issues:
                violations.append("VIOLATION %s:%d %s %s" % (rel, line, rule, message))
            continue
        for line, rule, message in issues:
            violations.append("VIOLATION %s:%d %s %s" % (rel, line, rule, message))

    # 清单里指向已改名/删除文件的条目也要销项，保证清单只会逐批收缩。
    for rel in sorted(allowlist):
        if not (root / rel).is_file():
            stale.append("STALE %s 文件已不存在（改名/删除），SHALL 从 hotswap_shape_allowlist.txt 销项" % rel)

    for line in violations + stale:
        print(line, file=sys.stderr)
    mode = "all" if args.all else "incremental"
    print("hotswap-shape: mode=%s scanned=%d allowlist=%d skipped=%d violations=%d stale=%d"
          % (mode, len(files), len(allowlist), skipped, len(violations), len(stale)))
    return 1 if (violations or stale) else 0


if __name__ == "__main__":
    raise SystemExit(main())
