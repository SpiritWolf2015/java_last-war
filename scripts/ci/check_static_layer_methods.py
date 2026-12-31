#!/usr/bin/env python3
"""三族 controller/service/dao 禁止 static 方法门禁（里程碑 eliminate-static-layer-methods）。

按 `implements` 识别 InBattle*/Process*/TcpSession* 的 controller/service/dao 九类契约，
全库词法检出 `static` 方法声明（不含 static 字段 / 常量 / 嵌套类型），与只减不增基线
比对：未登记文件 / 方法数增加 / STALE 均阻断。四层作用域内的实例 SHALL 由编译期 DI 图
构造并注入，SHALL NOT 用 static 方法跳过 DI。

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
ALLOWLIST_NAME = "static_layer_methods_allowlist.txt"
ALLOWLIST_HEADER = (
    "# 三族 controller/service/dao 的 static 方法存量基线（只减不增）。\n"
    "# 每行：<模块>/<相对 src/main/java 的路径>|<static 方法数>|<reason>\n"
    "# 计数只减不增：实测超过登记报 STATIC_METHODS_INCREASE，实测低于登记报\n"
    "# STALE_COUNTS，已无 static 方法报 STALE 强制销项，未登记文件报 UNDECLARED_STATIC_METHODS。\n"
    "# SHALL NOT 追加新文件或抬高计数放行新增违规。\n"
)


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


def load_allowlist(path: Path) -> dict[str, tuple[int, str]]:
    entries: dict[str, tuple[int, str]] = {}
    if not path.is_file():
        return entries
    for line in io.open(path, encoding="utf-8", errors="replace").read().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 3 or not parts[1].strip().isdigit():
            continue
        entries[parts[0].strip()] = (int(parts[1].strip()), parts[2].strip())
    return entries


def evaluate(hits: dict[str, list[str]],
             entries: dict[str, tuple[int, str]]) -> list[str]:
    violations: list[str] = []
    for key in sorted(set(hits) - set(entries)):
        violations.append("VIOLATION UNDECLARED_STATIC_METHODS %s count=%d；"
                          "SHALL NOT 追加新文件放行" % (key, len(hits[key])))
    for key in sorted(set(hits) & set(entries)):
        measured = len(hits[key])
        declared = entries[key][0]
        if measured > declared:
            violations.append("VIOLATION STATIC_METHODS_INCREASE %s declared=%d measured=%d"
                              % (key, declared, measured))
        elif measured < declared:
            violations.append("STALE_COUNTS %s declared=%d measured=%d SHALL 同步下调"
                              % (key, declared, measured))
    for key in sorted(set(entries) - set(hits)):
        violations.append("STALE %s 已无 static 方法，SHALL 从 %s 销项" % (key, ALLOWLIST_NAME))
    return violations


def run(root: Path, report: bool = False) -> int:
    hits = measure(root)
    entries = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(hits, entries)
    if report:
        for key in sorted(hits):
            print("  %s count=%d %s" % (key, len(hits[key]), ",".join(hits[key])))
    for v in violations:
        print(v)
    print("static-layer-methods: scanned=%d files=%d methods=%d allowlist=%d violations=%d"
          % (len(java_files(root)), len(hits), sum(len(v) for v in hits.values()),
             len(entries), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：检出、未登记阻断、计数增加、STALE 销项、绿色对照。"""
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
        cases.append(("UNDECLARED_TRUE_RED",
                      any(v.startswith("VIOLATION UNDECLARED_STATIC_METHODS")
                          for v in evaluate(hits, {}))))
        entry = {rel: (1, "stock")}
        cases.append(("ALLOWLIST_GREEN", evaluate(hits, entry) == []))
        more = dict(hits)
        more[rel] = ["calc", "calc2"]
        cases.append(("INCREASE_TRUE_RED",
                      any(v.startswith("VIOLATION STATIC_METHODS_INCREASE")
                          for v in evaluate(more, entry))))
        cases.append(("STALE_COUNTS_TRUE_RED",
                      any(v.startswith("STALE_COUNTS") for v in evaluate(hits, {rel: (2, "stock")}))))
        cases.append(("STALE_TRUE_RED",
                      any(v.startswith("STALE ") for v in evaluate({}, entry))))
        cases.append(("POJO_OUT_OF_SCOPE",
                      "ProcessPojo" not in LAYERS and "InBattlePojo" not in LAYERS))
    cases.append(("NINE_LAYERS", len(LAYERS) == 9))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-28s %s" % (name, "OK" if ok else "FAIL"))
    print("static-layer-methods-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".")
    parser.add_argument("--report", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    parser.add_argument("--generate-allowlist", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    root = Path(args.root).resolve()
    if args.generate_allowlist:
        hits = measure(root)
        lines = [ALLOWLIST_HEADER]
        for key in sorted(hits):
            lines.append("%s|%d|里程碑存量，待逐批改 DI 实例方法后销项\n" % (key, len(hits[key])))
        io.open(str(Path(__file__).with_name(ALLOWLIST_NAME)), "w", encoding="utf-8",
                newline="\n").write("".join(lines))
        print("generated %d entries" % len(hits))
        return 0
    return run(root, args.report)


if __name__ == "__main__":
    raise SystemExit(main())
