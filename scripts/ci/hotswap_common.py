#!/usr/bin/env python3
"""JVM 热更友好门禁的共用工具：增量变更定位与 Java 词法清理。

对照 .codebuddy/rules/JVM热更友好编码规范.md。两个检查脚本共用这里的
「相对 origin/main 增量取变更 .java」与「剔除注释/字符串后保留等长文本」
能力；增量策略与 spotless 的 ratchetFrom=origin/main 一致，存量全整理
完成后由 --all 切到全量。
"""

from __future__ import annotations

import os
import re
import subprocess
from pathlib import Path

EXCLUDE_DIRS = {"generated-sources", "__pycache__", ".git"}
# target 只在源码树之外按构建产物排除；业务包恰好命名为 target 时不能误排
# （如 sceneserver/battle/target 仇恨目标选择，是手写业务源码而非 Maven 产物）。
BUILD_OUTPUT_DIR = "target"
TEXT_BLOCK = re.compile(r'"""[\s\S]*?"""')


def _git(root: Path, args: list[str]) -> tuple[int, str]:
    """执行只读 git 命令，返回 (退出码, stdout)。"""
    result = subprocess.run(
        ["git", *args], cwd=str(root), capture_output=True, text=True, check=False,
    )
    return result.returncode, result.stdout


def _in_scope(posix: str, include_test: bool) -> bool:
    """只纳业务源码；默认排除 src/test（测试代码不进线上 JVM，暂豁免）。

    target 只按「构建产物目录」排除：模块根的 target/ 位于源码树之外，
    而业务包恰好命名为 target（如 sceneserver/battle/target 仇恨目标选择）
    位于 src/main/java 之内，SHALL NOT 被当成构建产物误排除。
    """
    if any(part in EXCLUDE_DIRS for part in posix.split("/")):
        return False
    marker = None
    if "/src/main/java/" in posix:
        marker = "/src/main/java/"
    elif "/src/test/java/" in posix:
        marker = "/src/test/java/"
    prefix = posix.split(marker, 1)[0] if marker else posix
    if BUILD_OUTPUT_DIR in prefix.split("/"):
        return False
    if "/src/main/java/" in posix:
        return True
    return include_test and "/src/test/java/" in posix


def changed_java_files(root: Path, include_test: bool = False):
    """返回 [(posix 相对路径, 绝对路径)]；基线缺失时返回 None。

    变更 = 相对 origin/main 的工作树差异（含未提交改动）+ 未跟踪新文件。
    新写的代码因此一定被检查到，存量文件不动则不触发门禁。
    """
    code, _ = _git(root, ["rev-parse", "--verify", "origin/main"])
    if code != 0:
        return None
    rels: set[str] = set()
    code, out = _git(
        root, ["diff", "--name-only", "--diff-filter=ACMR", "origin/main", "--", "*.java"]
    )
    if code == 0:
        rels.update(line.strip() for line in out.splitlines() if line.strip())
    code, out = _git(root, ["ls-files", "--others", "--exclude-standard", "--", "*.java"])
    if code == 0:
        rels.update(line.strip() for line in out.splitlines() if line.strip())
    result = []
    for rel in sorted(rels):
        posix = rel.replace("\\", "/")
        if not _in_scope(posix, include_test):
            continue
        path = root / rel
        if path.is_file():
            result.append((posix, path))
    return result


def all_java_files(root: Path, include_test: bool = False):
    """全量扫描：返回 [(posix, path)]。"""
    result = []
    for dirpath, dirnames, filenames in os.walk(root):
        rel_dir = Path(dirpath).relative_to(root).as_posix()
        probe = rel_dir + "/"
        in_source_tree = ("/src/main/java/" in probe or "/src/test/java/" in probe)
        kept = []
        for name_dir in dirnames:
            if name_dir in EXCLUDE_DIRS:
                continue
            if name_dir == BUILD_OUTPUT_DIR and not in_source_tree:
                continue
            kept.append(name_dir)
        dirnames[:] = kept
        for name in filenames:
            if not name.endswith(".java"):
                continue
            path = Path(dirpath) / name
            rel = path.relative_to(root).as_posix()
            if not _in_scope(rel, include_test):
                continue
            result.append((rel, path))
    return sorted(result)


def _blank(match: re.Match) -> str:
    """把文本块内容替换为等长空格，保留换行以维持行号。"""
    return "".join("\n" if ch == "\n" else " " for ch in match.group(0))


def clean_java(text: str) -> str:
    """把注释、字符串与字符字面量替换为等长空格，保留换行与全部代码字符。

    返回值与输入等长，便于用下标计算大括号深度与按行报号；Java 文本块
    先整体抹平，避免三个引号被误判成字符串起止。
    """
    text = text.replace("\r\n", "\n")
    text = TEXT_BLOCK.sub(_blank, text)
    out = list(text)
    n = len(text)
    i = 0
    state = "code"
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if state == "code":
            if ch == "/" and nxt == "/":
                out[i] = out[i + 1] = " "
                state = "line"
                i += 2
                continue
            if ch == "/" and nxt == "*":
                out[i] = out[i + 1] = " "
                state = "block"
                i += 2
                continue
            if ch == '"':
                out[i] = " "
                state = "string"
                i += 1
                continue
            if ch == "'":
                out[i] = " "
                state = "char"
                i += 1
                continue
            i += 1
            continue
        if state == "line":
            if ch == "\n":
                state = "code"
            else:
                out[i] = " "
            i += 1
            continue
        if state == "block":
            if ch == "*" and nxt == "/":
                out[i] = out[i + 1] = " "
                state = "code"
                i += 2
                continue
            if ch != "\n":
                out[i] = " "
            i += 1
            continue
        if state in ("string", "char"):
            quote = '"' if state == "string" else "'"
            if ch == "\\":
                out[i] = " "
                if i + 1 < n and text[i + 1] != "\n":
                    out[i + 1] = " "
                i += 2
                continue
            if ch == quote:
                out[i] = " "
                state = "code"
                i += 1
                continue
            if ch != "\n":
                out[i] = " "
            i += 1
            continue
    return "".join(out)


def brace_depths(cleaned: str) -> list[int]:
    """前缀大括号深度数组：depths[i] = 位置 i 之前（不含 i）的深度。"""
    depths = [0] * (len(cleaned) + 1)
    depth = 0
    for i, ch in enumerate(cleaned):
        depths[i] = depth
        if ch == "{":
            depth += 1
        elif ch == "}":
            depth = max(0, depth - 1)
    depths[len(cleaned)] = depth
    return depths


def line_of(cleaned: str, pos: int) -> int:
    """返回下标 pos 所在的 1-based 行号。"""
    return cleaned.count("\n", 0, pos) + 1
