#!/usr/bin/env python3
"""三族 controller/service/dao 手写 new 构造边门禁（里程碑 B / M2-1）。

按 `implements` 识别 ProcessController/Service/Dao 与 TcpSessionController/Service/Dao
六类契约，全库词法检出 `new <Type>(` 构造边（按「源文件, 被构造类型」去重），
与只减不增基线比对：未登记构造边 / STALE 均阻断。
pojo / 值对象 / JDK / 第三方类型不在判定面；与 check_di_contract_coverage.py 的
InBattle 纯全量硬门禁并存，SHALL NOT 改动后者。

用法：
    python scripts/ci/check_di_single_track.py [--root <repo>] [--report] [--self-test]
"""
from __future__ import annotations

import argparse
import io
import re
import tempfile
from pathlib import Path

MODULES = ("common", "scene-server", "gate-server", "login-server",
           "central-server", "balance-server", "robot-client", "all-in-one")
LAYERS = ("ProcessController", "ProcessService", "ProcessDao",
          "TcpSessionController", "TcpSessionService", "TcpSessionDao")

IMPL_RE = re.compile(r"\bimplements\s+([^{;]+)")
CLASS_RE = re.compile(r"\b(?:public\s+|final\s+|abstract\s+)*(class|enum|record|interface)\s+(\w+)")
CONTRACT_RE = re.compile(r"\b(" + "|".join(LAYERS) + r")\b")
NEW_EXPR_RE = re.compile(r"\bnew\s+(\w+)\s*\(")
BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.S)
LINE_COMMENT_RE = re.compile(r"//[^\n]*")
STR_LIT_RE = re.compile(r'"(?:[^"\\]|\\.)*"|\'(?:[^\'\\]|\\.)*\'')

# M2-2 D1：按运行期 --mode 显式分支选择实现的装配工厂，编译期图无法表达，
# 以有限具名例外放行（只减不增、SHALL NOT 扩成可扩充豁免清单）。
NAMED_ASSEMBLY_FACTORIES = frozenset({
    ("common/src/main/java/com/gzc/just/play/last/war/common/config/DeploymentModeFactory.java",
     "SQLiteDataAccessService"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/config/DeploymentModeFactory.java",
     "MySQLDataAccessService"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/config/DeploymentModeFactory.java",
     "CaffeineCacheService"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/config/DeploymentModeFactory.java",
     "RedisCacheService"),
})

# M2-5 D1：运行期动态实例（框架自身线程模型骨架 / 每 TCP 连接会话 / 每模块独立 owner 通道）
# SHALL 由具名承载者按主键创建，以有限具名例外放行；集合按子批实证论证逐批增补，
# 每次增补 SHALL 同步语义锁计数锁与具名真红，封版后只减不增、SHALL NOT 扩成可扩充豁免清单。
# 与 BattleInbox / ProcessGlobalInbox 框架自身线程模型同源；每条的承载者与主键语义见
# openspec/specs/single-track-di-gate/spec.md 的 S19 Requirement。
RUNTIME_OWNER_CREATIONS = frozenset({
    ("common/src/main/java/com/gzc/just/play/last/war/common/actor/ProcessGlobalActorRuntime.java",
     "ProcessGlobalInbox"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/actor/ProcessGlobalActorRuntime.java",
     "ThreadRouteValidator"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/auth/InMemoryGateTokenService.java",
     "ProcessGlobalActorRuntime"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/connection/NacosAwareConnector.java",
     "ProcessGlobalActorRuntime"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/connection/ServerConnectionManager.java",
     "ProcessGlobalActorRuntime"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadNettyServer.java",
     "VirtualThreadServerFramework"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadPerClientHandler.java",
     "ClientSession"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java",
     "MessageHandlerManager"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java",
     "ProcessGlobalActorRuntime"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java",
     "SessionLifecycleService"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/VirtualThreadServerFramework.java",
     "SessionTable"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/handler/session/SessionTable.java",
     "ServerSession"),
    ("common/src/main/java/com/gzc/just/play/last/war/common/registry/nacos/NacosServiceDiscovery.java",
     "ProcessGlobalActorRuntime"),
    ("central-server/src/main/java/com/gzc/just/play/last/war/centralserver/global/CentralGlobalActorRuntime.java",
     "ProcessGlobalInbox"),
    ("gate-server/src/main/java/com/gzc/just/play/last/war/gateserver/global/GateGlobalActorRuntime.java",
     "ProcessGlobalInbox"),
    ("robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/global/RobotGlobalActorRuntime.java",
     "ProcessGlobalInbox"),
    ("robot-client/src/main/java/com/gzc/just/play/last/war/robotclient/NettyRobotClient.java",
     "VirtualThreadServerFramework"),
    ("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/ai/factory/BattleAiFactory.java",
     "AiBehaviorService"),
    ("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/UnitRegistry.java",
     "SkillManager"),
    ("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/world/UnitRegistry.java",
     "StatusEffectManager"),
    ("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/GridNavMapFactory.java",
     "GridNavMap"),
    ("scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/move/astar/MapFileNavMapLoader.java",
     "GridNavMap"),
})

ALLOWLIST_NAME = "di_single_track_allowlist.txt"
ALLOWLIST_HEADER = (
    "# 三族 controller/service/dao 手写 new 构造边存量基线（只减不增）。\n"
    "# 每行：<模块>/<相对 src/main/java 的路径>|<被构造类型>|<分类>|<reason>\n"
    "# 分类: assembly=装配期构造（待改图构造）；runtime-owner=运行期动态实例（待收口到具名承载者）。\n"
)


def strip_comments(text: str) -> str:
    """去掉注释与字符串字面量，避免注释里的示例代码被计入。"""
    return STR_LIT_RE.sub('""', LINE_COMMENT_RE.sub("", BLOCK_COMMENT_RE.sub("", text)))


def java_files(root: Path) -> list[Path]:
    result: list[Path] = []
    for module in MODULES:
        src = root / module / "src/main/java"
        if src.is_dir():
            result.extend(sorted(src.rglob("*.java")))
    return result


def layer_types(root: Path) -> dict[str, str]:
    """返回 简单类名 -> 契约层（六类）。"""
    result: dict[str, str] = {}
    for path in java_files(root):
        clean = strip_comments(io.open(path, encoding="utf-8", errors="replace").read())
        for m in IMPL_RE.finditer(clean):
            c = CONTRACT_RE.search(m.group(1))
            if c:
                cm = CLASS_RE.search(clean)
                if cm:
                    result[cm.group(2)] = c.group(1)
                break
    return result


def measure(root: Path) -> set[tuple[str, str]]:
    """返回 (相对仓库根的源文件, 被构造类型) 去重集合。"""
    types = layer_types(root)
    hits: set[tuple[str, str]] = set()
    for path in java_files(root):
        code = strip_comments(io.open(path, encoding="utf-8", errors="replace").read())
        rel = path.relative_to(root).as_posix()
        for m in NEW_EXPR_RE.finditer(code):
            if (m.group(1) in types
                    and (rel, m.group(1)) not in NAMED_ASSEMBLY_FACTORIES
                    and (rel, m.group(1)) not in RUNTIME_OWNER_CREATIONS):
                hits.add((rel, m.group(1)))
    return hits


def load_allowlist(path: Path) -> dict[tuple[str, str], dict[str, str]]:
    entries: dict[tuple[str, str], dict[str, str]] = {}
    if not path.is_file():
        return entries
    for line in io.open(path, encoding="utf-8", errors="replace").read().splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        parts = line.split("|")
        if len(parts) != 4:
            continue
        key, type_name, category, reason = (x.strip() for x in parts)
        entries[(key, type_name)] = {"category": category, "reason": reason}
    return entries


def evaluate(hits: set[tuple[str, str]],
             entries: dict[tuple[str, str], dict[str, str]]) -> list[str]:
    violations: list[str] = []
    for key, type_name in sorted(hits - set(entries)):
        violations.append("VIOLATION UNDECLARED_DI_NEW %s new %s；"
                          "SHALL NOT 追加新违规放行" % (key, type_name))
    for key, type_name in sorted(set(entries) - hits):
        violations.append("STALE %s new %s 已无构造边，SHALL 从 %s 销项"
                          % (key, type_name, ALLOWLIST_NAME))
    return violations


def run(root: Path, report: bool = False) -> int:
    hits = measure(root)
    entries = load_allowlist(Path(__file__).with_name(ALLOWLIST_NAME))
    violations = evaluate(hits, entries)
    if report:
        for key, type_name in sorted(hits):
            print("  %s new %s" % (key, type_name))
    for v in violations:
        print(v)
    print("di-single-track: scanned=%d hits=%d allowlist=%d violations=%d"
          % (len(java_files(root)), len(hits), len(entries), len(violations)))
    return 1 if violations else 0


def self_test() -> int:
    """具名真红：构造边检出、族判定、未登记阻断、STALE 销项、绿色对照。"""
    cases: list[tuple[str, bool]] = []
    with tempfile.TemporaryDirectory() as td:
        root = Path(td)
        common = root / "common/src/main/java/a"
        common.mkdir(parents=True)
        (common / "BizService.java").write_text(
            "package a;\npublic class BizService implements ProcessService { }\n", encoding="utf-8")
        (common / "Startup.java").write_text(
            "package a;\npublic class Startup {\n    void start() {\n"
            "        BizService s = new BizService();\n    }\n}\n", encoding="utf-8")
        hits = measure(root)
        rel = "common/src/main/java/a/Startup.java"
        cases.append(("NEW_CAPTURED", (rel, "BizService") in hits))
        cases.append(("SIX_FAMILIES", len(LAYERS) == 6))
        entry = {(rel, "BizService"): {"category": "assembly", "reason": "stock"}}
        cases.append(("ALLOWLIST_GREEN", evaluate(hits, entry) == []))
        cases.append(("UNDECLARED_TRUE_RED",
                      any(x.startswith("VIOLATION UNDECLARED_DI_NEW")
                          for x in evaluate(hits, {}))))
        cases.append(("STALE_TRUE_RED", any(x.startswith("STALE ") for x in evaluate(set(), entry))))
        (common / "ThingPojo.java").write_text(
            "package a;\npublic class ThingPojo implements ProcessPojo { }\n", encoding="utf-8")
        (common / "Startup.java").write_text(
            "package a;\npublic class Startup {\n    void start() {\n"
            "        ThingPojo p = new ThingPojo();\n    }\n}\n", encoding="utf-8")
        cases.append(("POJO_OUT_OF_SCOPE", measure(root) == set()))
        # S19 具名真红：只排除登记路径上具名承载者的构造边，未登记路径仍检出。
        owner = root / "common/src/main/java/com/gzc/just/play/last/war/common/handler/session"
        owner.mkdir(parents=True)
        (owner / "SessionTable.java").write_text(
            "package a;\npublic class SessionTable {\n    void create(long id) {\n"
            "        ServerSession s = new ServerSession(id);\n    }\n}\n", encoding="utf-8")
        (owner / "ServerSession.java").write_text(
            "package a;\npublic class ServerSession implements TcpSessionDao { }\n", encoding="utf-8")
        cases.append(("RUNTIME_OWNER_EXCLUDED_GREEN", measure(root) == set()))
        (common / "OtherCarrier.java").write_text(
            "package a;\npublic class OtherCarrier {\n    void create(long id) {\n"
            "        ServerSession s = new ServerSession(id);\n    }\n}\n", encoding="utf-8")
        cases.append(("RUNTIME_OWNER_UNDECLARED_TRUE_RED",
                      ("common/src/main/java/a/OtherCarrier.java", "ServerSession") in measure(root)))
    cases.append(("NAMED_ASSEMBLY_FACTORY_GREEN", len(NAMED_ASSEMBLY_FACTORIES) == 4))
    cases.append(("RUNTIME_OWNER_LIMITED_GREEN", len(RUNTIME_OWNER_CREATIONS) == 22))
    cases.append(("NAMED_ASSEMBLY_FACTORY_LIMITED_GREEN",
                  "frozenset" in io.open(__file__, encoding="utf-8", errors="replace").read()))
    failed = [name for name, ok in cases if not ok]
    for name, ok in cases:
        print("SELFTEST %-28s %s" % (name, "OK" if ok else "FAIL"))
    print("di-single-track-self-test: cases=%d failed=%d" % (len(cases), len(failed)))
    return 1 if failed else 0


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--root", default=".")
    parser.add_argument("--report", action="store_true")
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    if args.self_test:
        return self_test()
    return run(Path(args.root).resolve(), args.report)


if __name__ == "__main__":
    raise SystemExit(main())
