#!/usr/bin/env python3
"""进程级 dao 具名入口语句式命名门禁（change semanticize-process-query-daos）。

按 `implements ProcessDao` 识别承载类，检出其 public 方法名是否以
query / update / insert / delete / create 开头。构造器、私有辅助方法与接口声明
不纳入判定面；判据 SHALL NOT 检查方法体或 InBattleDao / TcpSessionDao 的构造入口。
纯全量硬门禁：无基线文件、无基线读取、无销项分支。
用法：
    python scripts/ci/check_dao_statement_naming.py [--root <repo>] [--report] [--self-test]
"""
from __future__ import annotations

import argparse
import io
import re
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
PREFIXES = ("query", "update", "insert", "delete", "create")
# 已迁移到战斗作用域的具名入口承载者（有限具名登记，封版后只减不增）。
MIGRATED_QUERY_DAOS = frozenset(("PositionQueryDao",))
IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_RE = re.compile(r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
METHOD_RE = re.compile(r"^\s*public\s+(?:static\s+|final\s+|abstract\s+|synchronized\s+)*"
                       r"[\w<>,.?\[\]\s]+?\s+(\w+)\s*\(")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")
STR_LIT_RE = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')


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


def analyze(sources: dict[str, str]) -> dict[str, list[str]]:
    """返回 rel_key -> 违规方法名列表。"""
    result: dict[str, list[str]] = {}
    for rel, text in sources.items():
        clean = strip_comments(text)
        matched = False
        for mm in IMPL_RE.finditer(clean):
            if re.search(r"\bProcessDao\b", mm.group(1)):
                matched = True
                break
        cm = CLASS_RE.search(clean)
        cls_name = cm.group(2) if cm else ""
        in_scope = ("/process/dao/" in rel and matched) or (
            "/battle/world/" in rel and cls_name in MIGRATED_QUERY_DAOS)
        if not in_scope:
            continue
        bad = []
        for line in clean.splitlines():
            md = METHOD_RE.match(line)
            if not md or md.group(1) == cls_name:
                continue
            if not md.group(1).startswith(PREFIXES):
                bad.append(md.group(1))
        if bad:
            result[rel] = bad
    return result


def evaluate(measured: dict[str, list[str]]) -> list[str]:
    """纯全量硬门禁：任何违规直接报 VIOLATION，无基线 / 无销项分支。"""
    violations: list[str] = []
    for key, names in sorted(measured.items()):
        for name in sorted(names):
            violations.append("VIOLATION %s %s" % (key, name))
    return violations


def run(root: Path, report: bool = False) -> int:
    sources = read_sources(root)
    measured = analyze(sources)
    if report:
        for key, names in sorted(measured.items()):
            print("  %s %s" % (key, names))
    for v in evaluate(measured):
        print(v)
    print("dao-statement-naming: scanned=%d violations=%d mode=full"
          % (len(sources), len(evaluate(measured))))
    return 1 if measured else 0


def self_test() -> int:
    """具名真红：真红样本 + 绿色对照 + 形态锁。"""
    cases: list[tuple[str, bool]] = []

    def check(name: str, sources: dict[str, str], expect: bool) -> None:
        hit = len(analyze(sources)) > 0
        cases.append((name, hit == expect))

    dao = "package a;\npublic class ThingDao implements ProcessDao {\n    @Inject\n"
    dao += "    public ThingDao() {\n    }\n    public int getX(ThingPojo pojo) {\n        return pojo.getX();\n    }\n}\n"
    check("STATEMENT_NAMING_TRUE_RED", {"a/process/dao/ThingDao.java": dao}, True)
    check("STATEMENT_NAMING_GREEN", {"a/process/dao/ThingDao.java": dao.replace("getX(ThingPojo", "queryX(ThingPojo")}, False)
    check("MULTI_PREFIX_GREEN", {"a/ThingDao.java":
          "package a;\npublic class ThingDao implements ProcessDao {\n"
          "    public void updateX(Pojo p, int v) {\n    }\n"
          "    public Pojo create() {\n        return null;\n    }\n}\n"}, False)
    check("NON_PROCESS_DAO_GREEN", {"a/OtherDao.java":
          "package a;\npublic class OtherDao implements InBattleDao {\n"
          "    public int getX(Pojo p) {\n        return 0;\n    }\n}\n"}, False)
    check("MIGRATED_TRUE_RED", {"a/battle/world/PositionQueryDao.java":
          "package a.battle.world;\npublic class PositionQueryDao implements InBattleDao {\n"
          "    public double getX(Pojo p) {\n        return 0;\n    }\n}\n"}, True)
    check("MIGRATED_GREEN", {"a/battle/world/PositionQueryDao.java":
          "package a.battle.world;\npublic class PositionQueryDao implements InBattleDao {\n"
          "    public double queryX(Pojo p) {\n        return 0;\n    }\n}\n"}, False)
    check("PRIVATE_HELPER_GREEN", {"a/ThingDao.java":
          "package a;\npublic class ThingDao implements ProcessDao {\n"
          "    private int parseX(Pojo p) {\n        return 0;\n    }\n}\n"}, False)
    cases.append(("FULL_GATE_TRUE_RED", any(x.startswith("VIOLATION ")
                                            for x in evaluate({"a/A.java": ["getX"]}))))
    cases.append(("FULL_GATE_GREEN", evaluate({}) == []))
    gate_src = io.open(__file__, encoding="utf-8", errors="replace").read()
    cases.append(("FULL_GATE_NO_BASELINE_GREEN", "def load_" + "allowlist(" not in gate_src))
    cases.append(("FULL_GATE_MODE_FULL_GREEN", "mode=full" in gate_src))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-36s %s" % (name, "OK" if ok else "FAIL"))
    print("dao-statement-naming-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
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
