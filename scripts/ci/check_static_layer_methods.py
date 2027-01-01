#!/usr/bin/env python3
"""三族 controller/service/dao 禁止 static 方法门禁（里程碑 eliminate-static-layer-methods）。

按 `implements` 识别 InBattle*/Process*/TcpSession* 的 controller/service/dao 九类契约，
全库词法检出 `static` 方法声明（不含 static 字段 / 常量 / 嵌套类型），任何命中直接报
VIOLATION 并以非零码阻断（纯全量硬门禁，无基线 / 无销项分支）。四层作用域内的实例
SHALL 由编译期 DI 图构造并注入，SHALL NOT 用 static 方法跳过 DI。

用法：
    python scripts/ci/check_static_layer_methods.py [--root <repo>] [--report] [--self-test]
"""
from __future__ import annotations

import argparse
import io
import re
import tempfile
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
LAYERS = ("InBattleController", "InBattleService", "InBattleDao",
          "ProcessController", "ProcessService", "ProcessDao",
          "TcpSessionController", "TcpSessionService", "TcpSessionDao")

IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CONTRACT_RE = re.compile(r"\b(" + "|".join(LAYERS) + r")\b")
STATIC_METHOD_RE = re.compile(
    r"^\s*(?:public|protected|private)\s+static\s+(?:final\s+)?[\w<>,.?\[\]\s]+?\s+(\w+)\s*\(",
    re.M)
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")
STR_LIT_RE = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')

def strip_comments(text: str) -> str:
    """去掉注释与字符串字面量，避免注释里的示例代码被计入。"""
    return STR_LIT_RE.sub('""', LINE_COMMENT_RE.sub("", BLOCK_COMMENT_RE.sub("", text)))


def java_files(root: Path) -> list[Path]:
    result: list[Path] = []
    for module in MODULES:
        src = root / module / "src/main/java"
        if src.is_dir():
            result.extend(sorted(src.rglob("*.java")))
    return result


def measure(root: Path) -> dict[str, list[str]]:
    """返回 rel_key -> static 方法名列表（按声明顺序，含重载重复名）。"""
    result: dict[str, list[str]] = {}
    for path in java_files(root):
        clean = strip_comments(io.open(path, encoding="utf-8", errors="replace").read())
        m = IMPL_RE.search(clean)
        if not m or not CONTRACT_RE.search(m.group(1)):
            continue
        names = STATIC_METHOD_RE.findall(clean)
        if names:
            result[path.relative_to(root).as_posix()] = names
    return result


def evaluate(hits: dict[str, list[str]]) -> list[str]:
    """纯全量硬门禁：任何违规直接报 VIOLATION，无基线 / 无销项分支。"""
    violations: list[str] = []
    for key in sorted(hits):
        violations.append("VIOLATION STATIC_LAYER_METHODS %s count=%d SHALL 改为 DI 实例方法"
                          % (key, len(hits[key])))
    return violations


def run(root: Path, report: bool = False) -> int:
    hits = measure(root)
    violations = evaluate(hits)
    if report:
        for key in sorted(hits):
            print("  %s count=%d %s" % (key, len(hits[key]), ",".join(hits[key])))
    for v in violations:
        print(v)
    print("static-layer-methods: scanned=%d files=%d methods=%d violations=%d mode=full"
          % (len(java_files(root)), len(hits), sum(len(v) for v in hits.values()),
             len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：检出、非契约排除、纯全量阻断与无基线形态。"""
    cases: list[tuple[str, bool]] = []
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        src = root / "common/src/main/java/a"
        src.mkdir(parents=True)
        rel = "common/src/main/java/a/BizService.java"
        (src / "BizService.java").write_text(
            "package a;\npublic class BizService implements ProcessService {\n"
            "    public static int calc() { return 1; }\n}\n", encoding="utf-8")
        hits = measure(root)
        cases.append(("STATIC_CAPTURED", hits.get(rel) == ["calc"]))
        (src / "PlainService.java").write_text(
            "package a;\npublic class PlainService {\n"
            "    public static int calc() { return 1; }\n}\n", encoding="utf-8")
        cases.append(("NON_LAYER_EXCLUDED", measure(root) == {rel: ["calc"]}))
        cases.append(("PURE_GATE_TRUE_RED",
                      len(evaluate({rel: ["calc"]})) == 1
                      and evaluate({rel: ["calc"]})[0].startswith("VIOLATION STATIC_LAYER_METHODS")))
        cases.append(("PURE_GATE_GREEN", evaluate({}) == []))
        cases.append(("POJO_OUT_OF_SCOPE",
                      "ProcessPojo" not in LAYERS and "InBattlePojo" not in LAYERS))
    cases.append(("NINE_LAYERS", len(LAYERS) == 9))
    cases.append(("EVALUATE_HAS_NO_BASELINE_PARAM", "entries" not in evaluate.__code__.co_varnames))
    cases.append(("GATE_HAS_NO_BASELINE_LOAD", "load_allowlist" not in globals()))
    cases.append(("ALLOWLIST_FILE_GONE",
                  not (Path(__file__).with_name("static_layer_methods_allowlist.txt")).is_file()))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-30s %s" % (name, "OK" if ok else "FAIL"))
    print("static-layer-methods-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".")
    parser.add_argument("--report", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    root = Path(args.root).resolve()
    return run(root, args.report)


if __name__ == "__main__":
    raise SystemExit(main())
