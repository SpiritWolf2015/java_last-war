#!/usr/bin/env python3
"""定向搜索 C++ SceneServer 战斗逻辑与对应分析文档。"""

from __future__ import annotations

import argparse
import os
import re
import sys
from dataclasses import dataclass
from pathlib import Path
from typing import Iterable


def _resolve_roots() -> tuple[Path, Path]:
    """返回 (CPP_ROOT, JAVA_ROOT)。

    支持两种布局：
    - 同级（当前）：<parent>/cpp_lastwar（或 cpp_last-war） + <parent>/java_last-war
    - 旧嵌套：C++ 直接位于 <parent>，java_last-war 是其子目录

    不依赖 parents[N] 的固定层级。可用 LASTWAR_CPP_ROOT / LASTWAR_JAVA_ROOT 显式覆盖。

    定位失败时直接终止，**不回退到 parent**。历史教训：回退会让扫描命中数为 0 却
    静默返回成功，调用方（尤其是 subagent）会拿着空结果产出看似合理的错误结论。
    """
    here = Path(__file__).resolve()

    java_root = None
    if os.environ.get("LASTWAR_JAVA_ROOT"):
        java_root = Path(os.environ["LASTWAR_JAVA_ROOT"]).resolve()

    parent = None
    for candidate in here.parents:
        if (candidate / "java_last-war").is_dir():
            parent = candidate
            if java_root is None:
                java_root = candidate / "java_last-war"
            break
    if parent is None:
        parent = here.parents[4] if len(here.parents) > 4 else here
        if java_root is None:
            java_root = parent / "java_last-war"

    if os.environ.get("LASTWAR_CPP_ROOT"):
        cpp_root = Path(os.environ["LASTWAR_CPP_ROOT"]).resolve()
    else:
        cpp_root = None
        for name in ("cpp_last-war", "cpp_lastwar"):
            candidate = parent / name
            if (candidate / "SceneServer" / "SSBattleMgr").is_dir():
                cpp_root = candidate
                break
        if cpp_root is None:
            raise SystemExit(
                f"[FATAL] 未定位到 C++ 源码根：{parent} 下不存在含 SceneServer/SSBattleMgr 的 "
                f"cpp_last-war / cpp_lastwar。请用环境变量显式指定，例如 "
                f"LASTWAR_CPP_ROOT=C:/lastWar/Server_2015021/cpp_lastwar"
            )

    return cpp_root, java_root


CPP_ROOT, JAVA_ROOT = _resolve_roots()
SCENE_SERVER_DIR = CPP_ROOT / "SceneServer" / "SSBattleMgr"
ANALYSIS_DIR = JAVA_ROOT / "docs" / "cppToJava" / "battle" / "SceneServerAnalysis"
DETAILS_DIR = ANALYSIS_DIR / "details"

CPP_SUFFIXES = {".c", ".cc", ".cpp", ".cxx", ".h", ".hpp", ".inl"}
DOC_SUFFIXES = {".md"}

MODULE_PREFIXES = {
    "thread": ["SSWorkThreadMgr", "SSBattleMgr"],
    "battle": ["SSBattle"],
    "damage": ["SSGameUnit", "SSSkillEffect_Caculate"],
    "move": ["SSMove", "SSAStar", "SSSkillEffect_Move", "SSAI"],
    "skill": ["SSSkill", "SSEffectMgr", "SSSkillEffect_"],
    "passive": ["SSPassive", "SSPassitive", "SSSkillEffect_Buf", "SSSkillEffect_Purification"],
    "ai": ["SSAI", "SSBTree"],
    "sight": ["SSight", "SSBattle"],
}

MODULE_NOTES = {
    "thread": "线程/消息分发/handler 表",
    "battle": "Battle 聚合根、生命周期、玩家态、广播门面",
    "damage": "单位属性、扣血、伤害计算、击杀归因",
    "move": "移动、A*、ForceMove、ResetPos、AI 移动入口",
    "skill": "技能状态机、EffectMgr、各类效果实现",
    "passive": "被动技能、被动效果、Buff/净化耦合",
    "ai": "Hero/NPC AI、机器人行为树、节点语义",
    "sight": "AOI、Watcher、Appear/Disappear、ChildSight",
}


@dataclass
class Match:
    file_path: Path
    line_number: int
    line_text: str


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description="Search focused SceneServer battle logic and optional SceneServerAnalysis docs."
    )
    parser.add_argument("query", nargs="?", help="待搜索的关键字或正则")
    parser.add_argument("--module", default="", help="模块列表，逗号分隔；为空时搜索全部模块")
    parser.add_argument("--include-docs", action="store_true", help="同时搜索 SceneServerAnalysis 文档")
    parser.add_argument("--regex", action="store_true", help="将 query 视为正则表达式")
    parser.add_argument("--ignore-case", action="store_true", help="忽略大小写")
    parser.add_argument("--word", action="store_true", help="按 whole-word 搜索")
    parser.add_argument("--head", type=int, default=50, help="最多输出多少条匹配，默认 50")
    parser.add_argument("--summary-only", action="store_true", help="仅输出文件命中摘要")
    parser.add_argument("--list-modules", action="store_true", help="列出可用模块并退出")
    return parser.parse_args()


def list_modules() -> None:
    print("可用模块：")
    for name, note in MODULE_NOTES.items():
        print(f"- {name:<8} {note}")


def parse_modules(raw: str) -> list[str]:
    if not raw.strip():
        return list(MODULE_PREFIXES.keys())
    modules = [item.strip() for item in raw.split(",") if item.strip()]
    invalid = [item for item in modules if item not in MODULE_PREFIXES]
    if invalid:
        raise SystemExit(f"未知模块: {', '.join(invalid)}。先运行 --list-modules 查看可用值。")
    return modules


def iter_scene_server_files(modules: list[str]) -> Iterable[Path]:
    prefixes: list[str] = []
    for module in modules:
        prefixes.extend(MODULE_PREFIXES[module])

    seen: set[Path] = set()
    for path in SCENE_SERVER_DIR.rglob("*"):
        if not path.is_file() or path.suffix.lower() not in CPP_SUFFIXES:
            continue
        if any(path.name.startswith(prefix) for prefix in prefixes):
            if path not in seen:
                seen.add(path)
                yield path


def iter_doc_files() -> Iterable[Path]:
    for base in (ANALYSIS_DIR, DETAILS_DIR):
        for path in base.rglob("*"):
            if path.is_file() and path.suffix.lower() in DOC_SUFFIXES:
                yield path


def build_pattern(query: str, regex: bool, ignore_case: bool, whole_word: bool) -> re.Pattern[str]:
    source = query if regex else re.escape(query)
    if whole_word:
        source = rf"\b(?:{source})\b"
    flags = re.MULTILINE
    if ignore_case:
        flags |= re.IGNORECASE
    return re.compile(source, flags)


def read_text(path: Path) -> str:
    for encoding in ("utf-8", "gb18030", "latin-1"):
        try:
            return path.read_text(encoding=encoding)
        except UnicodeDecodeError:
            continue
    return path.read_text(encoding="utf-8", errors="ignore")


def search_file(path: Path, pattern: re.Pattern[str]) -> list[Match]:
    matches: list[Match] = []
    text = read_text(path)
    for index, line in enumerate(text.splitlines(), start=1):
        if pattern.search(line):
            matches.append(Match(path, index, line.rstrip()))
    return matches


def shorten_root(path: Path) -> str:
    for root in (CPP_ROOT, JAVA_ROOT):
        try:
            return path.relative_to(root).as_posix()
        except ValueError:
            continue
    return path.as_posix()


def print_summary(results: list[Match]) -> None:
    grouped: dict[str, int] = {}
    for item in results:
        key = shorten_root(item.file_path)
        grouped[key] = grouped.get(key, 0) + 1

    for file_path, count in sorted(grouped.items(), key=lambda pair: (-pair[1], pair[0])):
        print(f"- {file_path} ({count})")


def main() -> int:
    args = parse_args()
    if args.list_modules:
        list_modules()
        return 0

    if not args.query:
        print("缺少 query。可先运行 --list-modules，或传入关键字再搜索。", file=sys.stderr)
        return 2

    modules = parse_modules(args.module)
    pattern = build_pattern(args.query, args.regex, args.ignore_case, args.word)

    files = list(iter_scene_server_files(modules))
    if args.include_docs:
        files.extend(iter_doc_files())

    results: list[Match] = []
    scanned = 0
    for file_path in files:
        scanned += 1
        file_matches = search_file(file_path, pattern)
        if not file_matches:
            continue
        remaining = max(args.head - len(results), 0)
        if remaining == 0:
            break
        results.extend(file_matches[:remaining])
        if len(results) >= args.head:
            break

    print(f"CPP_ROOT: {CPP_ROOT.as_posix()}")
    print(f"JAVA_ROOT: {JAVA_ROOT.as_posix()}")
    print(f"MODULES: {', '.join(modules)}")
    print(f"QUERY: {args.query}")
    print(f"SCANNED FILES: {scanned}")
    if not results:
        print("未找到匹配结果。")
        return 1

    print(f"MATCHES: {len(results)}")
    if args.summary_only:
        print_summary(results)
        return 0

    current_file = None
    for item in results:
        display_path = shorten_root(item.file_path)
        if display_path != current_file:
            if current_file is not None:
                print()
            print(f"== {display_path} ==")
            current_file = display_path
        print(f"{item.line_number}: {item.line_text}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
