#!/usr/bin/env python3
"""按 server token 为对应服务器知识库的 details/ 生成标准 Markdown 文档骨架。"""

from __future__ import annotations

import argparse
import os
from pathlib import Path


def _resolve_java_root() -> Path:
    """定位 java_last-war 工程根。

    不依赖 parents[N] 的固定层级。可用 LASTWAR_JAVA_ROOT 显式覆盖。
    """
    env_root = os.environ.get("LASTWAR_JAVA_ROOT")
    if env_root:
        return Path(env_root).resolve()

    here = Path(__file__).resolve()
    for candidate in (here, *here.parents):
        if (candidate / "java_last-war").is_dir():
            return candidate / "java_last-war"

    return here.parents[4] / "java_last-war"


JAVA_ROOT = _resolve_java_root()

# server token -> details 目录。与 docs/cppToJava/servers/00-服务器知识库索引与写作约定.md
# 及 .codebuddy/rules/移植文档沉淀规则.md 第 0 节的映射表保持一致；修改时须三处同步。
SERVER_DETAILS = {
    "ss": JAVA_ROOT / "docs" / "cppToJava" / "battle" / "SceneServerAnalysis" / "details",
    "cs": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "central" / "details",
    "ls": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "login" / "details",
    "gs": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "gate" / "details",
    "bs": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "balance" / "details",
    "robot": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "robot" / "details",
    "lg": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "log" / "details",
    "share": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "common" / "details",
    "ucore": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "common" / "details",
    "proto": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "common" / "details",
    "all": JAVA_ROOT / "docs" / "cppToJava" / "servers" / "common" / "details",
}

# 骨架「源码定位」段落的 C++ / Java 路径占位，避免别的服文档里出现 SceneServer 路径。
SERVER_CPP_ROOT = {
    "ss": "SceneServer/SSBattleMgr",
    "cs": "CentralServer",
    "ls": "LoginServer",
    "gs": "GateServer",
    "bs": "BalanceServer",
    "robot": "Robot",
    "lg": "LogServer",
    "share": "Share",
    "ucore": "UCore",
    "proto": "ThirdFunc/ProtoFile",
    "all": "cpp_lastwar",
}

SERVER_JAVA_MODULE = {
    "ss": "scene-server",
    "cs": "central-server",
    "ls": "login-server",
    "gs": "gate-server",
    "bs": "balance-server",
    "robot": "robot-client",
    "lg": "common",
    "share": "common",
    "ucore": "common",
    "proto": "common",
    "all": "common",
}

TEMPLATE = """## 背景与范围

这篇文档专门解释 **{title}** 这条语义链。

它重点覆盖：

- [待补：核心类 / 核心链路 1]
- [待补：核心类 / 核心链路 2]
- [待补：关键状态、算法或边界]

本文不展开：

- [待补：明确排除项 1]
- [待补：明确排除项 2]

---

## 结论摘要

- **待补：一句话结论 1**
- **待补：一句话结论 2**
- **待补：一句话结论 3**

---

## 关键类与职责

### 1. [待补：类 / 接口 / Manager 名称]

- [待补：职责]
- [待补：与其他对象的边界]

### 2. [待补：类 / 接口 / Manager 名称]

- [待补：职责]
- [待补：关键状态或回调]

---

## 核心函数与调用链

### 1. [待补：主入口链]

`[入口函数]`
→ `[中间函数]`
→ `[核心执行函数]`
→ `[收尾函数 / 广播 / 状态切换]`

说明：

- [待补：主链语义]
- [待补：与其他链路的关系]

### 2. [待补：边界链 / 失败链 / 恢复链]

`[入口函数]`
→ `[边界判断]`
→ `[收敛函数]`

---

## 算法语义 / 技术细节

### 1. [待补：关键语义点]

- [待补：阈值 / 判定 / 数据结构]
- [待补：时序 / 状态变化]

### 2. [待补：关键语义点]

- [待补：边界 / 保护策略]
- [待补：为什么不能简化]

---

## 为什么这样设计

### 1. [待补：设计目标]

- [待补：设计原因]
- [待补：工程取舍]

### 2. [待补：设计目标]

- [待补：设计原因]
- [待补：与相关模块的职责边界与耦合动机]

---

## 优点 / 局限 / 坑点

### 优点

- [待补]
- [待补]

### 局限

- [待补]
- [待补]

### 迁移时最容易踩的坑

- [待补]
- [待补]
- [待补]

---

## Java 迁移提示

1. **保住哪层语义**
   - [待补]
2. **允许工程化调整的点**
   - [待补]
3. **优先补哪些回归**
   - [待补]

---

## 源码定位

### C++ 主干

- `{cpp_root}/[待补文件 1]`
- `{cpp_root}/[待补文件 2]`

### Java 对应面（如有）

- `java_last-war/{java_module}/[待补文件 1]`
- `java_last-war/{java_module}/[待补文件 2]`

---

## 一句话记忆法

> **[待补：用一句话概括这条语义链的本质]**
"""


def parse_args() -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Create a standard details markdown document skeleton.")
    parser.add_argument("filename", help="输出文件名，例如 06-AI-仇恨选择与切目标.md")
    parser.add_argument("--title", help="文档标题；默认从文件名推导")
    parser.add_argument("--server", default="ss",
                        help="服务器 token，默认 ss；可选 " + ", ".join(SERVER_DETAILS))
    parser.add_argument("--overwrite", action="store_true", help="允许覆盖已有文件")
    return parser.parse_args()


def normalize_filename(filename: str) -> str:
    return filename if filename.endswith(".md") else f"{filename}.md"


def derive_title(filename: str) -> str:
    stem = Path(filename).stem
    return stem.split("-", 1)[1] if "-" in stem else stem


def main() -> int:
    args = parse_args()
    server = args.server.lower()
    if server not in SERVER_DETAILS:
        print("未知 server：%s。可用：%s" % (server, ", ".join(SERVER_DETAILS)))
        return 2
    filename = normalize_filename(args.filename)
    title = args.title or derive_title(filename)
    details_dir = SERVER_DETAILS[server]
    target = details_dir / filename

    details_dir.mkdir(parents=True, exist_ok=True)

    if target.exists() and not args.overwrite:
        print(f"文件已存在：{target}\n如需覆盖，请追加 --overwrite")
        return 1

    target.write_text(TEMPLATE.format(
        title=title,
        cpp_root=SERVER_CPP_ROOT[server],
        java_module=SERVER_JAVA_MODULE[server],
    ), encoding="utf-8")
    print(f"已生成：{target}（server={server}）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
