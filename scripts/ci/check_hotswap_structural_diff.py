#!/usr/bin/env python3
"""对比 origin/main 审查变更 Java 文件的结构性变更（对照 JVM热更友好编码规范.md P1/P5/P6）。

Arthas retransform 只能替换已有方法体，不能增删方法/字段/接口、增删枚举值、
修改 extends/implements。本脚本抽取变更文件在基线与工作区两版的
「方法签名集合 / 字段集合 / 枚举常量集合 / 类层次」并比较，检出：
  P1 方法或字段增删、签名修改
  P5 枚举常量增删
  P6 extends / implements 变更

两层口径（照搬外部项目）：日常开发跟随停服更新，不受 P1~P7 限制，
因此默认 **report 模式**（打印清单、不阻断）；patch/hotfix 发布前用
--patch-mode 或环境变量 HOTSWAP_PATCH_MODE=1 切为 **阻断模式**。
全新文件（基线不存在）不受 P1~P7 约束，跳过结构审查。

用法：
    python scripts/ci/check_hotswap_structural_diff.py
    python scripts/ci/check_hotswap_structural_diff.py --patch-mode
    python scripts/ci/check_hotswap_structural_diff.py --root <仓库根>
"""

from __future__ import annotations

import argparse
import io
import os
import re
import subprocess
import sys
from pathlib import Path

from hotswap_common import brace_depths, changed_java_files, clean_java

MODIFIERS = r"(?:public|protected|private|static|final|abstract|synchronized|native|default|strictfp|transient|volatile)"
DECL_METHOD = re.compile(
    r"^(?:" + MODIFIERS + r"\s+)*(?:<[^>]+>\s+)?([\w<>,.?\[\] ]+?)\s+(\w+)\s*\(([^)]*)\)"
)
DECL_CTOR = re.compile(r"^(?:(?:public|protected|private)\s+)?(\w+)\s*\(([^)]*)\)")
DECL_FIELD = re.compile(
    r"^(?:" + MODIFIERS + r"\s+)+([\w<>,.?\[\] ]+?)\s+(\w+)\s*(?:=[^;]*)?;\s*$"
)
ENUM_CONST = re.compile(r"\b([A-Z][A-Z0-9_]*)\s*(?:\([^)]*\))?\s*(?=[,;])")
TYPE_DECL = re.compile(r"(?<![\w$])(@interface|class|interface|enum|record)\s+(\w+)")
CONTROL = re.compile(
    r"^(?:if|for|while|switch|catch|try|do|else|return|throw|new|assert|case|super|this)\b"
)
EXTENDS = re.compile(r"\bextends\s+([\w.,<>?\s]+?)(?=\s+implements|\s*\{|$)")
IMPLEMENTS = re.compile(r"\bimplements\s+([\w.,<>?\s]+?)(?=\s*\{|$)")


def split_top_commas(text: str) -> list[str]:
    """按逗号切分，忽略泛型尖括号内的逗号。"""
    parts: list[str] = []
    current: list[str] = []
    depth = 0
    for ch in text:
        if ch == "<":
            depth += 1
        elif ch == ">":
            depth = max(0, depth - 1)
        if ch == "," and depth == 0:
            parts.append("".join(current))
            current = []
        else:
            current.append(ch)
    tail = "".join(current).strip()
    if tail:
        parts.append(tail)
    return [p.strip() for p in parts if p.strip()]


def param_types(params: str) -> tuple:
    """把形参列表规范为类型元组（去掉参数名，参数名变更不算结构变更）。"""
    result = []
    for part in split_top_commas(params):
        tokens = part.split()
        result.append("".join(tokens[:-1]) if len(tokens) >= 2 else (tokens[0] if tokens else ""))
    return tuple(result)


def extract(text: str) -> dict:
    """抽取一个 Java 文件的结构指纹。"""
    cleaned = clean_java(text)
    depths = brace_depths(cleaned)
    methods: set = set()
    fields: set = set()
    constants: set = set()
    hierarchy = ("", ())
    is_enum = False
    lines = cleaned.split("\n")
    offset = 0
    for raw in lines:
        start = offset
        offset = start + len(raw) + 1
        depth = depths[start] if start < len(depths) else 0
        stripped = raw.strip()
        if not stripped:
            continue

        if depth == 0:
            type_match = TYPE_DECL.search(raw)
            if type_match:
                if type_match.group(1) == "enum":
                    is_enum = True
                ext = EXTENDS.search(raw)
                impl = IMPLEMENTS.search(raw)
                hierarchy = (
                    re.sub(r"\s+", "", ext.group(1)) if ext else "",
                    tuple(sorted(re.sub(r"\s+", "", p) for p in split_top_commas(impl.group(1)))) if impl else (),
                )
            continue

        if depth != 1 or CONTROL.match(stripped):
            continue

        # 先判构造器（无返回类型），否则 DECL_METHOD 会把 public 误当返回类型。
        ctor = DECL_CTOR.match(stripped)
        if ctor:
            methods.add(("<init>", ctor.group(1), param_types(ctor.group(2))))
        else:
            method = DECL_METHOD.match(stripped)
            if method:
                methods.add((re.sub(r"\s+", "", method.group(1)), method.group(2),
                             param_types(method.group(3))))
        field = DECL_FIELD.match(stripped)
        if field:
            fields.add((re.sub(r"\s+", "", field.group(1)), field.group(2)))

    # 枚举常量统一全文抽取，兼容单行（IDLE, RUNNING;）与多行声明。
    if is_enum:
        for match in ENUM_CONST.finditer(cleaned):
            constants.add(match.group(1))

    return {"methods": methods, "fields": fields, "constants": constants, "hierarchy": hierarchy}


def baseline(root: Path, rel: str) -> str | None:
    """取 origin/main 上的旧文件内容；新文件返回 None。"""
    result = subprocess.run(
        ["git", "show", "origin/main:" + rel], cwd=str(root),
        capture_output=True, text=True, check=False,
    )
    return result.stdout if result.returncode == 0 else None


def fmt(item) -> str:
    """把集合元素格式化为可读签名。"""
    if isinstance(item, tuple) and len(item) == 3 and isinstance(item[2], tuple):
        return "%s %s(%s)" % (item[0], item[1], ",".join(item[2]))
    if isinstance(item, tuple) and len(item) == 2:
        return "%s %s" % (item[0], item[1])
    return str(item)


def main() -> int:
    parser = argparse.ArgumentParser(description="JVM 热更结构变更 diff 审查")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    parser.add_argument("--include-test", action="store_true", help="把 src/test/java 一并纳入")
    parser.add_argument("--patch-mode", action="store_true",
                        help="patch/hotfix 发布模式：检出的结构变更以退出码 1 阻断")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2

    files = changed_java_files(root, args.include_test)
    if files is None:
        print("hotswap-structural: origin/main baseline missing, diff gate skipped", file=sys.stderr)
        return 0

    patch_mode = args.patch_mode or os.environ.get("HOTSWAP_PATCH_MODE") == "1"
    changes: list[str] = []
    compared = 0
    for rel, path in files:
        old_text = baseline(root, rel)
        if old_text is None:
            continue  # 全新文件不受 P1~P7 约束
        compared += 1
        old = extract(old_text)
        new = extract(io.open(path, encoding="utf-8", errors="replace").read())

        for label, key, rule in (
            ("method", "methods", "P1"), ("field", "fields", "P1"),
            ("enum-const", "constants", "P5"),
        ):
            added = sorted(new[key] - old[key])
            removed = sorted(old[key] - new[key])
            if added or removed:
                detail = ", ".join(
                    ["+" + label + " " + fmt(x) for x in added]
                    + ["-" + label + " " + fmt(x) for x in removed]
                )
                changes.append("STRUCT %s %s %s" % (rule, rel, detail))
        if old["hierarchy"] != new["hierarchy"]:
            changes.append("STRUCT P6 %s extends/implements changed: %s -> %s"
                           % (rel, old["hierarchy"], new["hierarchy"]))

    for line in changes:
        print(line, file=sys.stderr)
    mode = "patch" if patch_mode else "report"
    print("hotswap-structural: mode=%s files=%d compared=%d changes=%d"
          % (mode, len(files), compared, len(changes)))
    return 1 if (changes and patch_mode) else 0


if __name__ == "__main__":
    raise SystemExit(main())
