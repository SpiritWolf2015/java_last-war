#!/usr/bin/env python3
"""检查工程内文本文件是否为 UTF-8 无 BOM。

以 `.codebuddy/rules/源码与配置文件编码规则.md` 第 5 节的检查脚本为基准，
并按其第 1 节「包括但不限于」额外纳入 .py；全库扫描，发现任一违规即
打印清单并以退出码 1 结束。

用法：

    python scripts/ci/check_encoding.py
    python scripts/ci/check_encoding.py --root <仓库根>
"""

from __future__ import annotations

import argparse
import os
import sys
from pathlib import Path

# 以规则文档第 5 节的检查脚本为基准；规则第 1 节写明适用范围是「包括但不限于」，
# 这里额外纳入 .py，让 scripts/ 下的 Python 工具（含本脚本）一并受检。
EXTS = set(
    ".java .sh .bash .ps1 .psm1 .psd1 .xml .yml .yaml .properties .json .proto "
    ".sql .md .txt .cfg .ini .conf .env .html .css .js .ts .bat .cmd .py".split()
)
# 生成产物与版本库元数据不检查（规则文档第 4 节例外）
EXCLUDE_DIRS = {".git", "target", "generated-sources", "__pycache__"}
NUL = b"\x00"
BOM_UTF8 = b"\xef\xbb\xbf"
BOM_UTF16 = (b"\xff\xfe", b"\xfe\xff")


def iter_files(root: Path):
    """遍历 root 下所有受检文本文件。"""
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for name in filenames:
            ext = os.path.splitext(name)[1].lower()
            if ext not in EXTS and name.lower() != "dockerfile":
                continue
            yield Path(dirpath) / name


def classify(path: Path):
    """返回违规类型；合规时返回 None。"""
    data = path.read_bytes()
    if not data:
        return None
    if data.startswith(BOM_UTF8):
        return "BOM(UTF-8)"
    if data.startswith(BOM_UTF16):
        return "UTF-16-BOM"
    if NUL in data[:4096]:
        return "UTF-16/BINARY"
    try:
        data.decode("utf-8")
    except UnicodeDecodeError:
        return "NON-UTF8"
    return None


def main() -> int:
    parser = argparse.ArgumentParser(description="检查工程内文本文件是否为 UTF-8 无 BOM")
    parser.add_argument("--root", default=None, help="扫描根目录，默认取本脚本所在仓库根")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2

    violations = []
    scanned = 0
    for path in iter_files(root):
        scanned += 1
        kind = classify(path)
        if kind:
            violations.append((kind, path.relative_to(root).as_posix()))

    for kind, rel in violations:
        print("VIOLATION %-14s %s" % (kind, rel), file=sys.stderr)
    print("encoding: scanned=%d violations=%d" % (scanned, len(violations)))
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
