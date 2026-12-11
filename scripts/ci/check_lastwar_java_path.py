#!/usr/bin/env python3
"""检查统一运维入口用已校验 JDK 25 的 java 绝对路径启动，而非裸 java。

Windows 下 CreateProcess 的可执行文件搜索用调用进程 PATH，不读子进程 env，
裸 java 会解析到 PATH 里的 JDK 11 并报 UnsupportedClassVersionError。
用法：
    python scripts/ci/check_lastwar_java_path.py
    python scripts/ci/check_lastwar_java_path.py --self-test
"""
from __future__ import annotations

import argparse
import sys
from pathlib import Path

SCRIPT_REL = "scripts/lastwar.py"


def repo_root() -> Path:
    """从脚本位置向上定位仓库根。"""
    current = Path(__file__).resolve().parent
    while current != current.parent:
        if (current / "common" / "pom.xml").is_file():
            return current
        current = current.parent
    raise RuntimeError("Cannot locate repo root")


def violations(source: str) -> list[str]:
    """返回源码中违反 java 绝对路径约束的清单。"""
    result = []
    if "def java_executable(" not in source:
        result.append("MISSING_JAVA_EXECUTABLE_HELPER")
    if 'Path(env["JAVA_HOME"])' not in source:
        result.append("MISSING_JAVA_HOME_PATH")
    if '("java.exe" if os.name == "nt" else "java")' not in source:
        result.append("MISSING_PLATFORM_BRANCH")
    count = source.count('java_executable(env), "-jar"')
    if count != 2:
        result.append("JAVA_LAUNCH_SITES_EXPECTED_2_GOT_%d" % count)
    if '["java", "-jar"' in source:
        result.append("BARE_JAVA_LAUNCH")
    if 'shutil.which("java")' in source:
        result.append("PATH_DEPENDENT_JAVA")
    return result


def self_test() -> int:
    """用构造源码验证判据真红。"""
    good = (
        'def java_executable(env: dict) -> str:\n'
        '    return str(Path(env["JAVA_HOME"]) / "bin" / ("java.exe" if os.name == "nt" else "java"))\n'
        'argv = [java_executable(env), "-jar", str(jar), "--mode=ALL_IN_ONE"]\n'
        'return run_command([java_executable(env), "-jar", str(jar), "--mode=" + mode], env)\n'
    )
    cases = [
        ("GREEN", good, []),
        ("NO_HELPER", good.replace("def java_executable(env: dict) -> str:", "def other(env: dict) -> str:"),
         ["MISSING_JAVA_EXECUTABLE_HELPER"]),
        ("BARE_JAVA", good.replace('java_executable(env), "-jar"', '"java", "-jar"'),
         ["BARE_JAVA_LAUNCH", "JAVA_LAUNCH_SITES_EXPECTED_2_GOT_0"]),
        ("ONE_SITE_ONLY", good.replace('return run_command([java_executable(env), "-jar", str(jar),',
                                      'return run_command([java_executable(env),'),
         ["JAVA_LAUNCH_SITES_EXPECTED_2_GOT_1"]),
        ("NO_JAVA_HOME", good.replace('Path(env["JAVA_HOME"])', 'Path("D:/jdk")'),
         ["MISSING_JAVA_HOME_PATH"]),
        ("NO_PLATFORM_BRANCH", good.replace('("java.exe" if os.name == "nt" else "java")', '"java"'),
         ["MISSING_PLATFORM_BRANCH"]),
        ("WHICH_JAVA", good + 'shutil.which("java")\n', ["PATH_DEPENDENT_JAVA"]),
    ]
    failed = 0
    for name, source, expected in cases:
        actual = violations(source)
        ok = all(item in actual for item in expected) and (not expected or actual)
        if name == "GREEN":
            ok = not actual
        print("SELFTEST %-20s %s" % (name, "OK" if ok else "FAIL actual=%s" % actual))
        if not ok:
            failed += 1
    print("java-path-self-test: cases=%d failed=%d" % (len(cases), failed))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser(description="Check lastwar.py uses an absolute java path")
    parser.add_argument("--self-test", action="store_true", help="run true-red self tests")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    path = repo_root() / SCRIPT_REL
    source = path.read_text(encoding="utf-8")
    found = violations(source)
    for item in found:
        print("VIOLATION %s" % item, file=sys.stderr)
    print("java-path: violations=%d" % len(found))
    return 1 if found else 0


if __name__ == "__main__":
    raise SystemExit(main())
