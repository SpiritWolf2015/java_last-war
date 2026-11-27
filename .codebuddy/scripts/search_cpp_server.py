#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""跨 C++ 服务器检索工具（通用版，覆盖 SceneServer 以外的服务器）。

用法：
  python .codebuddy/scripts/search_cpp_server.py 匹配超时 --server cs
  python .codebuddy/scripts/search_cpp_server.py AddNPC --server ss --include-docs
  python .codebuddy/scripts/search_cpp_server.py --list-servers

与 scene-server-details-archivist 的 search_scene_server.py 的区别：
- 后者只搜 SceneServer/SSBattleMgr 且按模块前缀过滤，专供战斗逻辑深挖；
- 本脚本按服务器切换搜索根，搜该服务器下全部第一方源码，适合 CS/GS/LS/BS 等其它服务器。

ss 知识库的导航入口是 java_last-war/docs/cppToJava/servers/ss/00-索引.md；
73 篇事实来源仍原地保留在 docs/cppToJava/battle/SceneServerAnalysis/（不物理搬迁，
见该目录 MIGRATION.md）。本脚本 --include-docs 搜的是全库 docs，入口页无需硬编码路径。
"""
import argparse
import os
import re
from pathlib import Path

# server token -> 相对 CPP_ROOT 的搜索根（可多个）
SERVER_ROOTS = {
    "ss":    ["SceneServer"],
    "cs":    ["CentralServer"],
    "gs":    ["GateServer"],
    "ls":    ["LoginServer"],
    "bs":    ["BalanceServer"],
    "lg":    ["LogServer"],
    "robot": ["Robot"],
    "share": ["Share"],
    "ucore": ["UCore"],
    "proto": ["ThirdFunc/ProtoFile"],   # 协议契约（服务端 .proto 是唯一真相），特例不排除
    "all":   ["SceneServer", "CentralServer", "GateServer", "LoginServer", "BalanceServer",
              "LogServer", "Robot", "Share", "UCore"],
}

SERVER_NOTES = {
    "ss": "SceneServer 战斗核心（SSBattleMgr）",
    "cs": "CentralServer 中央服：匹配/持久化/排行榜/战报（CSBattleMgr）",
    "gs": "GateServer 网关：转发与会话（GSKernel）",
    "ls": "LoginServer 登录与令牌",
    "bs": "BalanceServer 服务器列表下发",
    "lg": "LogServer 日志服",
    "robot": "Robot 压测机器人",
    "share": "Share 共享库（Net/DbgLib）",
    "ucore": "UCore 自研基础库",
    "proto": "协议契约 .proto（唯一真相，C# 侧由它生成）",
    "all": "全部第一方服务器（排除 CommonCPlus/ThirdFunc）",
}

CPP_SUFFIXES = {".c", ".cc", ".cpp", ".cxx", ".h", ".hpp", ".inl", ".proto"}
DOC_SUFFIXES = {".md"}
EXCLUDE_DIRS = {"CommonCPlus", "ThirdFunc", "cmake-build-debug", ".git"}


def _resolve_roots():
    here = Path(__file__).resolve()
    java_root = os.environ.get("LASTWAR_JAVA_ROOT")
    java_root = Path(java_root).resolve() if java_root else None

    parent = None
    for cand in here.parents:
        if (cand / "java_last-war").is_dir():
            parent = cand
            if java_root is None:
                java_root = cand / "java_last-war"
            break
    if java_root is None:
        raise SystemExit("[FATAL] 未定位到 java_last-war，请用 LASTWAR_JAVA_ROOT 显式指定")

    env_cpp = os.environ.get("LASTWAR_CPP_ROOT")
    if env_cpp:
        return Path(env_cpp).resolve(), java_root

    for name in ("cpp_last-war", "cpp_lastwar"):
        cand = parent / name
        if (cand / "SceneServer").is_dir():
            return cand, java_root
    raise SystemExit(
        f"[FATAL] 未定位到 C++ 源码根：{parent} 下不存在含 SceneServer 的 "
        f"cpp_last-war / cpp_lastwar。请用 LASTWAR_CPP_ROOT 显式指定"
    )


def iter_files(roots, include_docs, docs_root, exclude):
    seen = set()
    for root in roots:
        if not root.is_dir():
            continue
        for path in root.rglob("*"):
            if not path.is_file():
                continue
            parts = set(path.parts)
            if parts & exclude:
                continue
            if path.suffix.lower() in CPP_SUFFIXES and path not in seen:
                seen.add(path)
                yield path
    if include_docs and docs_root.is_dir():
        for path in docs_root.rglob("*"):
            if path.is_file() and path.suffix.lower() in DOC_SUFFIXES and path not in seen:
                seen.add(path)
                yield path


def read_text(path):
    for encoding in ("utf-8", "gb18030", "latin-1"):
        try:
            return path.read_text(encoding=encoding)
        except UnicodeDecodeError:
            continue
    return path.read_text(encoding="utf-8", errors="ignore")


def main():
    ap = argparse.ArgumentParser(description="跨 C++ 服务器检索（ss/cs/gs/ls/bs/lg/robot/share/ucore/proto/all）")
    ap.add_argument("query", nargs="?", help="关键字或正则")
    ap.add_argument("--server", default="ss", help="服务器 token，默认 ss；--list-servers 查看全部")
    ap.add_argument("--include-docs", action="store_true", help="同时搜索 java_last-war/docs 下的 .md")
    ap.add_argument("--regex", action="store_true")
    ap.add_argument("--ignore-case", action="store_true")
    ap.add_argument("--word", action="store_true")
    ap.add_argument("--head", type=int, default=50)
    ap.add_argument("--summary-only", action="store_true")
    ap.add_argument("--list-servers", action="store_true")
    args = ap.parse_args()

    if args.list_servers:
        print("可用 server token：")
        for k, v in SERVER_NOTES.items():
            print(f"  {k:<6} {v}")
        return
    if not args.query:
        raise SystemExit("缺少 query；或用 --list-servers 查看可用服务器")

    token = args.server.lower()
    if token not in SERVER_ROOTS:
        raise SystemExit(f"未知 server: {args.server}。可用：{', '.join(SERVER_ROOTS)}")

    cpp_root, java_root = _resolve_roots()
    roots = [cpp_root / rel for rel in SERVER_ROOTS[token]]
    docs_root = java_root / "docs"

    src = args.query if args.regex else re.escape(args.query)
    if args.word:
        src = rf"\b(?:{src})\b"
    flags = re.MULTILINE | (re.IGNORECASE if args.ignore_case else 0)
    pattern = re.compile(src, flags)

    print(f"CPP_ROOT: {cpp_root.as_posix()}")
    print(f"JAVA_ROOT: {java_root.as_posix()}")
    print(f"SERVER: {token}  ({SERVER_NOTES[token]})")
    print(f"QUERY: {args.query}")

    exclude = EXCLUDE_DIRS if token != "proto" else {"CommonCPlus", "cmake-build-debug", ".git"}
    scanned = 0
    hits = []
    # proto 的搜索根就在 ThirdFunc 下，此时不能按常规排除 ThirdFunc，否则必然 0 命中
    for path in iter_files(roots, args.include_docs, docs_root, exclude):
        scanned += 1
        try:
            text = read_text(path)
        except OSError:
            continue
        for i, line in enumerate(text.splitlines(), 1):
            if pattern.search(line):
                hits.append((path, i, line.rstrip()))
    print(f"SCANNED FILES: {scanned}")
    print(f"MATCHES: {len(hits)}")
    if scanned == 0:
        print("[FATAL] 扫描到 0 个文件：server token 或路径映射可能有误，不要基于此结果下任何结论")

    if args.summary_only:
        from collections import Counter
        for p, c in Counter(str(h[0]) for h in hits).most_common(20):
            print(f"  {c:>4}  {p}")
        return

    cur = None
    shown = 0
    for path, lineno, line in hits:
        if shown >= args.head:
            print(f"... 其余 {len(hits) - shown} 条已省略（--head 调整上限）")
            break
        try:
            rel = path.relative_to(cpp_root).as_posix()
        except ValueError:
            rel = path.as_posix()
        if rel != cur:
            print(f"== {rel} ==")
            cur = rel
        print(f"{lineno}:{line[:300]}")
        shown += 1


if __name__ == "__main__":
    main()
