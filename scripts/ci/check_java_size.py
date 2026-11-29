#!/usr/bin/env python3
"""Java 源文件规模门禁：单类 <=2000 有效行、单方法 <=200 有效行。

口径：
  - 只统计「有效代码行」：剔除行注释、块注释 / Javadoc 与空行；字符串、
    字符字面量与文本块内容按代码保留，import / package 计入类行数。
  - 类行数 = 整个 .java 文件的有效行数（H1 一文件一主体，故文件即类）。
  - 方法行数 = 方法签名所在行到配对右括号所在行之间的有效行数，
    含签名行、方法体与右括号行。
  - 阈值是「严格大于」：2000 / 200 本身合规，2001 / 201 起报违规。

范围：只扫本项目手写的业务源码，即各模块 src/main/java。
  src/test（单元测试）、target/ 与 generated-sources/（protobuf / Dagger 等
  自动生成代码）由 hotswap_common 的 _in_scope / EXCLUDE_DIRS 排除，
  脚本不提供纳入测试的开关。

模式：check_all.py 以 --all 全量硬门禁；不带 --all 时按 origin/main 增量
  ratchet（新写 / 改动过的文件一定被检查到）。

存量基线：java_size_allowlist.txt 登记已知违规，条目只减不增——
  对应违规消失或文件删除后以 STALE 报出，要求销项。

用法：
    python scripts/ci/check_java_size.py --all
    python scripts/ci/check_java_size.py --self-test
    python scripts/ci/check_java_size.py --root <仓库根> --all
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

CLASS_LIMIT = 2000
METHOD_LIMIT = 200
ALLOWLIST_FILE = Path(__file__).with_name("java_size_allowlist.txt")

# 方法声明起点：4 空格缩进，以字母或注解开头。包级私有方法（无可见性修饰符）
# 同样要计入，故不要求 public/private；控制语句与字段由后续判据排除。
METHOD_SIG = re.compile(r"^    [A-Za-z@]")
CONTROL_KEYWORDS = frozenset((
    "if", "for", "while", "switch", "catch", "try", "else", "do",
    "synchronized", "return", "throw", "case", "default", "new", "assert",
))


def strip_comments(text: str) -> str:
    """把注释替换为等长空格并保留换行；字符串 / 文本块内容按代码保留。

    与 hotswap_common.clean_java 的区别：后者把字符串内容一并抹平以便做大括号
    配对；本函数只抹注释，用于按「不算注释和空行」口径统计有效行数。
    """
    text = text.replace("\r\n", "\n")
    out = list(text)
    i = 0
    n = len(text)
    state = "code"
    while i < n:
        ch = text[i]
        nxt = text[i + 1] if i + 1 < n else ""
        if state == "code":
            if ch == '"' and text[i:i + 3] == '"""':
                state = "textblock"
                i += 3
                continue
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
                state = "string"
            elif ch == "'":
                state = "char"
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
        if state == "textblock":
            if ch == '"' and text[i:i + 3] == '"""':
                state = "code"
                i += 3
                continue
            i += 1
            continue
        # string / char：内容保留，只处理转义与闭合引号
        quote = '"' if state == "string" else "'"
        if ch == "\\":
            i += 2
            continue
        if ch == quote:
            state = "code"
        i += 1
    return "".join(out)


def analyze(text: str):
    """返回 (类有效行数, [(方法名, 起始行号, 方法有效行数), ...])。

    计数用 strip_comments（保留字符串内容），结构判定用 clean_java
    （抹平字符串，避免字符串里的花括号干扰方法体配对），两者等长且行号对齐。
    """
    code = strip_comments(text)
    struct = clean_java(text)
    code_lines = code.split("\n")
    struct_lines = struct.split("\n")
    class_lines = sum(1 for line in code_lines if line.strip())

    depths = brace_depths(struct)
    line_offsets = []
    offset = 0
    for line in struct_lines:
        line_offsets.append(offset)
        offset += len(line) + 1

    methods = []
    for idx, line in enumerate(struct_lines):
        if not METHOD_SIG.match(line):
            continue
        first_token = line.strip().split(None, 1)[0] if line.strip() else ""
        if first_token.split("(")[0] in CONTROL_KEYWORDS:
            continue
        sig = line
        j = idx
        while "{" not in sig and j + 1 < len(struct_lines) and j - idx < 12:
            j += 1
            sig += " " + struct_lines[j].strip()
        if "{" not in sig or "(" not in sig:
            continue
        head = sig.split("(", 1)[0]
        if "=" in head or ";" in head:
            # 字段初始化 / 前序字段声明被拼接进来，不是方法声明
            continue
        names = re.findall(r"(\w+)\s*\(", sig)
        if not names:
            continue
        name = names[-1]
        brace = struct.find("{", line_offsets[idx])
        if brace < 0 or depths[brace] != 1:
            # 不是类体层的方法体开始（嵌套块 / 静态初始化块）
            continue
        depth = 0
        end = brace
        for k in range(brace, len(struct)):
            if struct[k] == "{":
                depth += 1
            elif struct[k] == "}":
                depth -= 1
                if depth == 0:
                    end = k
                    break
        start_line = line_of(struct, brace)
        end_line = line_of(struct, end)
        method_lines = sum(
            1 for item in code_lines[start_line - 1:end_line] if item.strip()
        )
        methods.append((name, start_line, method_lines))
    return class_lines, methods


def violations_of(text: str):
    """返回 [(kind, 方法名, 行号, 有效行数)]，kind 为 CLASS / METHOD。"""
    class_lines, methods = analyze(text)
    result = []
    if class_lines > CLASS_LIMIT:
        result.append(("CLASS", "", 1, class_lines))
    for name, line, method_lines in methods:
        if method_lines > METHOD_LIMIT:
            result.append(("METHOD", name, line, method_lines))
    return result


def violation_key(rel: str, violation) -> str:
    kind, name, _, _ = violation
    if kind == "CLASS":
        return "class:" + rel
    return "method:%s:%s" % (rel, name)


def load_allowlist():
    """读取存量基线；跳过注释行与空行。"""
    if not ALLOWLIST_FILE.is_file():
        return set()
    result = set()
    for raw in io.open(ALLOWLIST_FILE, encoding="utf-8", errors="replace").read().splitlines():
        line = raw.strip()
        if line and not line.startswith("#"):
            result.add(line)
    return result


def run_self_test() -> int:
    """八组真红：阈值边界、注释不计、字符串花括号、字段不误判、import 计入。"""
    def mk_class(field_lines: int) -> str:
        return "class A {\n" + "\n".join("    int x;" for _ in range(field_lines)) + "\n}\n"

    def mk_method(body_lines: int) -> str:
        return ("class A {\n    void big() {\n"
                + "\n".join("        int x;" for _ in range(body_lines))
                + "\n    }\n}\n")

    def has_class(src: str) -> bool:
        return any(v[0] == "CLASS" for v in violations_of(src))

    def has_method(src: str, name: str) -> bool:
        return any(v[0] == "METHOD" and v[1] == name for v in violations_of(src))

    comments = "// c\n" * 200 + "\n" * 50
    block_comment = "/** doc\n" + " * line\n" * 60 + " */\n"
    string_braces = ('class A {\n    void big() {\n'
                     '        String s = "{ } not a brace";\n'
                     '        if (true) { int y; }\n'
                     '    }\n}\n')
    text_block = ('class A {\n    void big() {\n'
                  '        String s = """\n'
                  '{ not a brace }\n'
                  '""";\n'
                  '    }\n}\n')
    field_init = "class A {\n    private final Foo x = new Foo(1);\n}\n"
    imports = "\n".join("import a.B%d;" % i for i in range(10)) + "\n"

    cases = [
        ("CLASS_OVER_2001", has_class(mk_class(1999))),
        ("CLASS_2000_GREEN", not has_class(mk_class(1998))),
        ("LINE_COMMENTS_NOT_COUNTED", not has_class(comments + mk_class(1998))),
        ("BLOCK_COMMENTS_NOT_COUNTED", not has_class(block_comment + mk_class(1998))),
        ("METHOD_OVER_201", has_method(mk_method(199), "big")),
        ("METHOD_200_GREEN", not has_method(mk_method(198), "big")),
        ("STRING_BRACES_NO_TRUNCATE",
         any(name == "big" and n == 4 for name, _, n in analyze(string_braces)[1])),
        ("TEXT_BLOCK_NO_TRUNCATE",
         any(name == "big" and n == 5 for name, _, n in analyze(text_block)[1])),
        ("FIELD_INIT_NOT_METHOD", analyze(field_init)[1] == []),
        ("IMPORT_COUNTS_TOWARD_CLASS", has_class(imports + mk_class(1990))),
    ]
    failed = 0
    for name, ok in cases:
        print("SELFTEST %-32s %s" % (name, "OK" if ok else "FAIL"))
        if not ok:
            failed += 1
    print("java-size-self-test: cases=%d failed=%d" % (len(cases), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Java 源文件规模门禁（类/方法有效行数）")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    parser.add_argument("--all", action="store_true", help="全量扫描（check_all.py 默认启用）")
    parser.add_argument("--self-test", action="store_true", help="跑八组口径真红自测")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    if not root.is_dir():
        print("ERROR: root not found: %s" % root, file=sys.stderr)
        return 2
    if args.self_test:
        return run_self_test()
    if run_self_test() != 0:
        return 1

    files = (all_java_files(root) if args.all else changed_java_files(root))
    if files is None:
        print("java-size: origin/main baseline missing, incremental gate skipped "
              "(CI 由 actions/checkout fetch-depth: 0 保证)", file=sys.stderr)
        return 0

    allowlist = load_allowlist()
    violations = []
    stale = []
    skipped = 0
    seen_keys = set()
    for rel, path in files:
        text = io.open(path, encoding="utf-8", errors="replace").read()
        for violation in violations_of(text):
            key = violation_key(rel, violation)
            if key in allowlist:
                skipped += 1
                seen_keys.add(key)
                continue
            kind, name, line, count = violation
            if kind == "CLASS":
                violations.append(
                    "VIOLATION %s:1 CLASS_SIZE %d > %d effective lines, SHALL split the class"
                    % (rel, count, CLASS_LIMIT))
            else:
                violations.append(
                    "VIOLATION %s:%d METHOD_SIZE %s() %d > %d effective lines, SHALL split the method"
                    % (rel, line, name, count, METHOD_LIMIT))

    # 每个基线条目单独复核，保证增量模式下也不会把未扫描到的条目误判为 STALE。
    for key in sorted(allowlist):
        if key in seen_keys:
            continue
        kind, _, rest = key.partition(":")
        rel, _, name = rest.partition(":") if kind == "method" else (rest, "", "")
        path = root / rel
        if not path.is_file():
            stale.append("STALE %s 文件已不存在，SHALL 从 java_size_allowlist.txt 销项" % key)
            continue
        text = io.open(path, encoding="utf-8", errors="replace").read()
        keys_now = {violation_key(rel, v) for v in violations_of(text)}
        if key not in keys_now:
            stale.append("STALE %s 已不再超标，SHALL 从 java_size_allowlist.txt 销项" % key)

    for line in violations + stale:
        print(line, file=sys.stderr)
    mode = "all" if args.all else "incremental"
    print("java-size: mode=%s scanned=%d allowlist=%d skipped=%d violations=%d stale=%d"
          % (mode, len(files), len(allowlist), skipped, len(violations), len(stale)))
    return 1 if (violations or stale) else 0


if __name__ == "__main__":
    raise SystemExit(main())
