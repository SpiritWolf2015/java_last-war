#!/usr/bin/env python3
"""检查 Java 源码注释与运行时输出的语言（对照 .codebuddy/rules/Java注释与日志语言规则.md）。

规则 1：Java 注释一律简体中文（规则第 4 节列明的例外可保留英文）。
规则 2：运行时输出（日志框架 / System.out|err / 异常消息）一律英文。

判据刻意保守，避免把「中文注释里合法夹杂的英文技术标识符、C++ 行号引用、
{@code}、<li>、配置项、二进制布局、公式」误判为违规（规则第 4 节逐条例外）：
  - 方向 A（日志英文）：日志 / System.out|err / 异常构造的首个字符串字面量含 CJK 即违规。
  - 方向 B（注释中文）：注释行不含 CJK、不命中规则第 4 节例外、且含 >=3 个英文单词
    并有空格时，判为「英文说明性注释」违规。

范围：8 个模块的 src/main/java 与 src/test/java 下 .java；排除 target/ 与
generated-sources/（规则第 4 节生成产物例外）。全库扫描，发现任一违规即打印清单
并以退出码 1 结束。用法：

    python scripts/ci/check_language.py
    python scripts/ci/check_language.py --root <仓库根>
"""

from __future__ import annotations

import argparse
import io
import os
import re
import sys
from pathlib import Path

MODULES = (
    "common", "scene-server", "gate-server", "login-server",
    "central-server", "balance-server", "robot-client", "all-in-one",
)
SOURCE_DIRS = ("src/main/java", "src/test/java")
EXCLUDE_DIRS = {"target", "generated-sources", "__pycache__", ".git"}

# CJK 汉字与中文全角标点（含中文即视为合规的中文注释 / 违规的运行时输出）
CJK = re.compile(r"[\u4e00-\u9fff]")
FULLWIDTH = re.compile(r"[，。：；、！？（）【】《》“”‘’]")

# 字符串字面量（含转义）
STR_LIT = re.compile(r'"((?:[^"\\]|\\.)*)"')
WORDS = re.compile(r"[A-Za-z]{2,}")

# 日志框架 / System.out|err 调用，以及异常 / 断言构造（THROW 用于 orElseThrow 的单行形态）。
# 日志接收者覆盖三种形态：具名 LOGGER/log/... 、链式 LoggerFactory.getLogger(...)、
# 以及 handler.getLogger()；System.out|err 走 print* 系。
LOG_RECEIVER = (
    r"(?:LOGGER|logger|log|System\.out|System\.err"                       # 具名字段 / 标准输出
    r"|(?:LoggerFactory|[A-Za-z_]\w*)\.getLogger\([^)]*\)"                 # 链式 getLogger(...)
    r"|[A-Za-z_]\w*\.getLogger\(\))"                                        # handler.getLogger()
)
LOG_CALL = re.compile(
    LOG_RECEIVER + r"\s*\.\s*"
    r"(?:trace|debug|info|warn|error|print|println|printf)\s*\(")
THROW = re.compile(r"\b(?:throw\s+new|new)\s+\w*(?:Exception|Error|Throwable)\s*\(")

# 规则第 4 节例外 + 技术特征：命中其一即跳过该注释行（不算英文说明性注释）。
# 每条注释标明对应的规则条款或技术形态，便于长期维护。
EXEMPT_PATTERNS = (
    # 【规则第 4 节】URL、主机名、文件路径、配置项键名
    r"https?://", r"www\.", r"[A-Za-z]:[\\/]", r"\$\{[^}]*\}",
    r"\b\w+\.(?:java|cpp|h|hpp|proto|xml|yml|yaml|md|properties|sql|json|map|cs|bat|sh)\b",
    # 【规则第 4 节】代码标识符：C++ 作用域、注解、Javadoc 标签、内联标签、反引号代码、HTML 标签
    r"::", r"@\w+", r"\{@\w+", r"</?[A-Za-z][^>]*>", r"`",
    # 【规则第 4 节】引用的 C++ / proto 原始代码片段与其行号
    r"\b(?:SSBattle|CSSBattle|CSS\w+|SS\w+|eMsg\w*|n32\w*|GSID|GCNSID|MsgID|MsgNum|"
    r"SetUnKnown|GetSS\w+|OnMsgFrom\w+|PFCSMsgHandler)\b",
    r":\d+", r"\(\d+[,)]",  # :571-587 / (0, 0, idleTime)
    # 二进制 / 线格式布局片段（[int32 mapId][byte[...]]）
    r"\[(?:int32|int64|uint\w*|byte|float|double|char)\b",
    # 【规则第 4 节】第三方 license 头
    r"\b(?:Copyright|License|Apache|GPL|MIT|All rights reserved)\b",
    # 【规则第 4 节】TODO / FIXME 标记词本身
    r"\b(?:TODO|FIXME|NOTE|HACK|XXX)\b",
    # 【规则第 4 节】约定俗成的单行标记 / 工具指令（`default no-op` 属说明性英文，
    # 不作为例外，须改成中文注释）
    r"fall\s+through", r"CHECKSTYLE", r"SuppressWarnings", r"noinspection",
    r"^\s*ignore\s*$",
    # 代码块 / 公式 / 列表 / 表格 / 编号（非自然语言说明句）
    r"\b(?:class|public|private|protected|static|final|return|new|void|import|package|"
    r"int|long|boolean|String|null|true|false|if|else|for|while|throw|throws|"
    r"implements|extends|interface|enum|record|case|switch)\b",
    r"[;={}()]", r"^\s*[-*|>]\s", r"^\s*\d+[.)]\s", r"^\s*\||\|\s*$",
    r"[A-Za-z_]\w*\.[A-Za-z_]\w*\(",  # Foo.bar( 方法调用片段
)
EXEMPT = re.compile("|".join("(?:%s)" % p for p in EXEMPT_PATTERNS), re.IGNORECASE)


def iter_java_files(root: Path):
    """遍历 8 个模块 src/main|test/java 下的 .java，排除生成产物。"""
    for mod in MODULES:
        for sub in SOURCE_DIRS:
            base = root / mod / sub
            if not base.is_dir():
                continue
            for dirpath, dirnames, filenames in os.walk(base):
                dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
                for name in filenames:
                    if name.endswith(".java"):
                        yield Path(dirpath) / name


def first_literal_with_cjk(segment: str):
    """返回 segment 里首个含 CJK 的字符串字面量内容；没有则 None。"""
    for m in STR_LIT.finditer(segment):
        if CJK.search(m.group(1)):
            return m.group(1)
    return None


def comment_text(stripped: str, in_block: bool):
    """从一行源码提取注释文本；返回 (文本, 新的 in_block 状态)。无注释返回 (None, state)。"""
    if in_block:
        if "*/" in stripped:
            return stripped.replace("*/", "").lstrip("* ").strip(), False
        return stripped.lstrip("* ").strip(), True
    if stripped.startswith("//"):
        return stripped[2:].strip(), False
    if stripped.startswith("/*"):
        rest = stripped[2:]
        if "*/" in rest:
            return rest.replace("*/", "").strip(), False
        return rest.lstrip("* ").strip(), True
    if stripped.startswith("*"):
        return stripped.lstrip("* ").strip(), False
    return None, False


def scan_file(path: Path, root: Path):
    """返回该文件的违规清单 [(行号, 类型, 内容)]。"""
    text = io.open(path, encoding="utf-8", errors="replace").read().replace("\r\n", "\n")
    lines = text.split("\n")
    rel = path.relative_to(root).as_posix()
    violations = []
    in_block = False
    for i, raw in enumerate(lines):
        line = raw
        stripped = line.strip()

        # --- 方向 A：日志 / System.out|err / 异常消息里的中文 ---
        # 取调用后到分号（或最多跨 2 行）的窗口，检查首个含 CJK 的字符串字面量。
        for marker in (LOG_CALL, THROW):
            for m in marker.finditer(line):
                window = line[m.end():]
                semi = window.find(";")
                window = window[:semi] if semi >= 0 else window
                # 跨行参数：窗口内没有字符串时，向后补 2 行
                if not STR_LIT.search(window) and i + 2 < len(lines):
                    window = window + " " + lines[i + 1] + " " + lines[i + 2]
                    semi = window.find(";")
                    window = window[:semi] if semi >= 0 else window
                lit = first_literal_with_cjk(window)
                if lit:
                    violations.append((i + 1, "中文日志/异常消息(规则2)", lit[:70]))

        # --- 方向 B：英文说明性注释 ---
        ctext, in_block = comment_text(stripped, in_block)
        if not ctext:
            continue
        if CJK.search(ctext) or FULLWIDTH.search(ctext):
            continue  # 含中文 = 合规的中文注释
        if EXEMPT.search(ctext):
            continue  # 规则第 4 节例外 / 技术内容
        if " " in ctext and len(WORDS.findall(ctext)) >= 3:
            violations.append((i + 1, "英文说明性注释(规则1)", ctext[:80]))
    return rel, violations


def main() -> int:
    parser = argparse.ArgumentParser(description="检查 Java 注释与运行时输出的语言")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2

    total_files = 0
    total_violations = 0
    for path in iter_java_files(root):
        total_files += 1
        rel, violations = scan_file(path, root)
        for ln, kind, snippet in violations:
            total_violations += 1
            print("VIOLATION %s:%d [%s] %s" % (rel, ln, kind, snippet), file=sys.stderr)
    print("language: scanned=%d violations=%d" % (total_files, total_violations))
    return 1 if total_violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
