#!/usr/bin/env python3
"""检查战斗逻辑层运行态不使用并发保护 API（对照 .codebuddy/rules/战斗内线程安全与零额外加锁规则.md）。

依据 C++ N+1 线程模型：每场战斗固定归属一个 actor 线程，battle 逻辑层零锁、
零并发容器（详见 docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md §10 与
docs/cppToJava/battle/SceneServerAnalysis/01-C++消息与线程模型.md §6）。
Java 侧并发保护只允许留在 §10.3 论证过的跨线程边界（进程级注册表、框架
command 通道/生命周期、ID 序列、进程级配置表、static 全局、按 battleId 索引的单例服务）。

做法：扫描 scene-server 主源码全部 .java，凡命中违规 API 且文件不在
§10.3 白名单 -> 违规；白名单文件若已不再含违规 API -> stale 违规（要求销项）。
这样新增并发保护默认被拦，且白名单不会变成永久后门。

用法：

    python scripts/ci/check_battle_no_lock.py
    python scripts/ci/check_battle_no_lock.py --root <仓库根>
"""

from __future__ import annotations

import argparse
import io
import os
import re
import sys
from pathlib import Path

SCENE_REL = Path("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver")
EXCLUDE_DIRS = {"target", "generated-sources", "__pycache__"}

# 违规的并发保护 API（战斗逻辑层运行态 SHALL NOT 出现）。
# 只匹配「代码使用」，import 行与注释/字符串会被剔除，避免误报。
API_PATTERN = re.compile(
    r"\bsynchronized\b"
    r"|\bvolatile\b"
    r"|\.wait\(\)|\.notify\(\)|\.notifyAll\(\)"
    r"|Collections\.synchronized\w*\(|\bsynchronized(?:Map|List|Set|Collection)\b"
    r"|\bReentrantLock\b|\bReentrantReadWriteLock\b|\bReadWriteLock\b|\bStampedLock\b"
    r"|\.lock\(\)|\.unlock\(\)"
    r"|\bAtomic\w+\b"
    r"|\bConcurrentHashMap\b|\bConcurrentLinkedQueue\b|\bConcurrentLinkedDeque\b"
    r"|\bCopyOnWriteArrayList\b|\bCopyOnWriteArraySet\b"
    r"|\bnewKeySet\("
    r"|\bCountDownLatch\b|\bSemaphore\b|\bCyclicBarrier\b|\bPhaser\b"
)
STR_LIT = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')

# §10.3 保留清单：逐文件注明「为什么是合法跨线程边界」。
# 新增条目必须给出理由，且 SHALL NOT 用恢复并发容器的方式替代 command 通道收口（§10.4）。
ALLOWED = {
    # --- battle/manager：框架层 / 进程级注册表 / ID 序列 ---
    "battle/manager/BattleActorRuntime.java": "框架层：actor 生命周期 AtomicBoolean（§10.3 框架）",
    "battle/manager/BattleInbox.java": "框架层：command 通道 ConcurrentLinkedQueue（§10.3 框架）",
    "battle/manager/BattleRuntimeContext.java": "战斗内唯一 ID 序列 AtomicLong（§10.3 ID 序列单列）",
    "battle/manager/BattleSessionRegistry.java": "进程级注册表：多 actor + 连接线程并发读写（§10.3）",
    "battle/manager/BattleThreadContext.java": "框架层：线程边界 running/volatile（§10.3 框架）",
    "battle/manager/UserNetRegistry.java": "进程级注册表：guid 索引跨线程共享（§10.3）",
    # --- battle/system：ID 序列（缺口 2 收口前保留原子，§10.3）---
    "battle/system/SightSystem.java": "视野虚拟对象 ID 序列 AtomicLong x5（§10.3 ID 序列单列）",
    # --- 进程级配置表（多 battle 线程读、运行期刷新，§10.3）---
    "config/AltarBornNpcConfigManager.java": "进程级配置表（§10.3）",
    "config/CommonWildMonsterConfigManager.java": "进程级配置表（§10.3）",
    "config/GuideBornNpcConfigManager.java": "进程级配置表（§10.3）",
    "config/GuideHurtBuildConfigManager.java": "进程级配置表（§10.3）",
    "config/MapBaseConfigManager.java": "进程级配置表（§10.3）",
    "config/MapObjConfigManager.java": "进程级配置表（§10.3）",
    "config/SkillConfigManager.java": "进程级配置表（§10.3）",
    "config/UnitConfigManager.java": "进程级配置表（§10.3）",
    "config/UserHeroConfigManager.java": "进程级配置表（§10.3）",
    "passive/PassiveSkillConfigManager.java": "进程级配置表（§10.3）",
    "ai/robot/RobotAiConfigManager.java": "进程级配置表（§10.3）",
    # --- static 全局 / 单例 / 进程级服务（§10.3）---
    "ai/robot/RobotSkillMemory.java": "static 全局跨 battle 共享（§10.3）",
    "connection/SceneCfgSyncService.java": "进程级配置同步单例（§10.3）",
    "damage/DamageCalculator.java": "static AtomicBoolean once-flag（§10.3）",
    "gs/GateServerManager.java": "进程级注册表：gate 连接跨线程共享（§10.3）",
}


def code_hits(path: Path):
    """返回 [(行号, 命中的 API)]：剔除 import / 注释 / 字符串后的代码命中。"""
    text = io.open(path, encoding="utf-8", errors="replace").read().replace("\r\n", "\n")
    hits = []
    in_block = False
    for i, raw in enumerate(text.split("\n"), 1):
        line = raw
        # 剔除块注释
        if in_block:
            if "*/" in line:
                line = line.split("*/", 1)[1]
                in_block = False
            else:
                continue
        while "/*" in line:
            before, _, rest = line.partition("/*")
            if "*/" in rest:
                line = before + rest.split("*/", 1)[1]
            else:
                line = before
                in_block = True
                break
        # 剔除行注释与字符串字面量
        line = line.split("//", 1)[0]
        line = STR_LIT.sub('""', line)
        if line.strip().startswith("import "):
            continue
        m = API_PATTERN.search(line)
        if m:
            hits.append((i, m.group(0)))
    return hits


def main() -> int:
    parser = argparse.ArgumentParser(description="检查战斗逻辑层运行态零并发保护 API")
    parser.add_argument("--root", default=None, help="仓库根目录，默认取本脚本所在仓库根")
    args = parser.parse_args()

    root = Path(args.root).resolve() if args.root else Path(__file__).resolve().parents[2]
    scene = root / SCENE_REL
    if not scene.is_dir():
        print("ERROR: scene sources not found: %s" % scene, file=sys.stderr)
        return 2

    scanned = 0
    used_files = set()
    violations = []
    for dirpath, dirnames, filenames in os.walk(scene):
        dirnames[:] = [d for d in dirnames if d not in EXCLUDE_DIRS]
        for name in filenames:
            if not name.endswith(".java"):
                continue
            path = Path(dirpath) / name
            rel = path.relative_to(scene).as_posix()
            scanned += 1
            hits = code_hits(path)
            if hits:
                used_files.add(rel)
                if rel not in ALLOWED:
                    ln, api = hits[0]
                    violations.append(
                        "VIOLATION %s:%d 未登记的并发保护 API %s（共 %d 处）；"
                        "新增并发保护须走 command 通道收口，SHALL NOT 扩白名单"
                        % (rel, ln, api, len(hits)))

    # stale 白名单：登记了但已无违规 API 的文件应销项
    for rel in sorted(ALLOWED):
        if rel not in used_files:
            violations.append(
                "STALE %s 已不含并发保护 API，SHALL 从 §10.3 白名单销项" % rel)

    for line in violations:
        print(line, file=sys.stderr)
    print("battle-no-lock: scanned=%d allowlist=%d used=%d violations=%d"
          % (scanned, len(ALLOWED), len(used_files), len(violations)))
    return 1 if violations else 0


if __name__ == "__main__":
    raise SystemExit(main())
