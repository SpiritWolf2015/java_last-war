# Tasks

本 change 是「战斗会话注册表分批销项」路线图簇 C 的 **C1 交付批次**：删除仅测试存活的入站解析链死代码并去掉 `BattleMessageParser` 的进程级管理器依赖。apply 阶段实证后用户裁定收敛归档，C2 / C3（`BattleService` 16 处直接反查与重连快照读点）另开 change。不改门禁判据、不降级容器、不销 `thread_ownership_allowlist.txt`（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。实施前先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`；每子阶段独立验证、独立本地 commit（不 push）。

### Scenario → 命名验收项 / 测试映射

| Scenario | 验收项 | 测试类 / 方法（名称含该引用） |
|---|---|---|
| S1 解析链死代码退场 | 1.1 / 2.1 | `BattleServiceContextOwnershipContractTest#s1_deadParserChainShallBeRemoved` |
| S2 门禁与基线保持 | 2.1 / 3.1 | `CrossThreadDispatchContractTest`（既有）+ `BattleServiceContextOwnershipContractTest#s2_gatesAndBaselinesShallStayIntact` |

## 0. 实施前实证复核

- [x] 0.1 全库实测 `BattleService.java` 16 处对 `BattleSessionRegistry` 的直接反查（1460 行、`ProcessService`、由 `SceneServiceConfiguration` 显式装配），另 2 处 `getUserNetInfo` 属 `UserNetRegistry`（归批 D）。
- [x] 0.2 实证 `BattleMessageParser.extractBattleIdFromMessage` 生产零调用点、仅 `BattleMessageParserTest` 4 处测试调用；`battleIdResolvers` / `UserBattleIdResolver` / `CreateBattleBattleIdResolver` / `resolveBattleIdByUser` 为仅测试存活死代码；装配点在 `SceneRuntimeConfiguration:63` 与 `SceneRuntimeBootstrap:180`。
- [x] 0.3 实证 `BattleEntryAppService:109` 重连快照读点、簇 B 已验证的 battle 组件上下文入口；`cross_thread_dispatch_allowlist.txt` 8 条、`thread_ownership_allowlist.txt` 85 条、`cross_scope_dependency_allowlist.txt` 中 `BattleService|6|0|`。
- [x] 0.4 复核 `process-global-actor` / `battle-state-datasource` / `battle-context-lookup-elimination` / `cross-thread-dispatch-only` spec 已描述目标行为，本 change 不修改其 Requirement。
- [x] 0.5 C2 实证：`BattleService.advanceBattlePhase` 的心跳入口 `BattleHeartbeatTickSystem` 由 `BattleSessionRuntimeFactory:94` 在 `BattleSeed` 构造、早于 `@BattleScope` 图创建 `BattleSession`，需改 `BattleSeed` / `BattleGraphInitializer` / `BattlePhaseHeartbeatDelegate` 装配链；用户裁定收敛为 C1 归档、C2/C3 另开 change。

## 1. 子阶段 C1：解析链死代码（S1）

落地目录 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/util/` 与 `.../config/`、`.../bootstrap/`、`src/test/.../util/`。

- [x] 1.1 改 `util/BattleMessageParser.java`（单一顶层类型 `BattleMessageParser`、`ProcessService`，A10 无嵌套 / 匿名 / lambda / 方法引用 / switch；改动未抬高有效行数）：删除 `battleIdResolvers` 字段、`extractBattleIdFromMessage`、`extractBattleIdFromCreateBattle`、`resolveBattleIdByUser` 与 `EnhancedBattleSessionManager` 字段 / 构造参数，保留 `userIdResolvers` 表驱动的 `CreateBattleUserIdResolver` / `NullUserIdResolver`，类级 Javadoc 同步；删除 `util/UserBattleIdResolver.java`、`util/CreateBattleBattleIdResolver.java`；改 `config/SceneRuntimeConfiguration.java` 的 `battleMessageParser(...)` 与 `bootstrap/SceneRuntimeBootstrap.java` 的调用点；验证 `check_hotswap_shape.py`、`check_java_size.py --all`、`check_cross_thread_dispatch.py`、`check_di_contract_coverage.py`、`check_layer_hygiene.py --all` 通过。
- [x] 1.2 改 `scene-server/src/test/java/.../util/BattleMessageParserTest.java`：移除 4 个 `extractBattleIdFromMessage` 相关断言 / 用例与 `getUserBattleInfo` 桩，`parser()` 辅助改无参构造，保留 `extractUserIdFromMessage` 用例；新增 `BattleServiceContextOwnershipContractTest` 的 S1 语义锁；验证 `mvn -q -pl scene-server -Dtest=BattleMessageParserTest,BattleServiceContextOwnershipContractTest test` exit=0。
- [x] 1.3 子阶段 C1 验收：`python scripts/ci/check_all.py` 全 14 步 exit=0（修复 `BattleMessageParser` 连续空行触发的 checkstyle warning 后通过）；本地 commit `0650490a`（未 push）。

## 2. 语义锁与最终验证

- [x] 2.1 补齐 `BattleServiceContextOwnershipContractTest` 的 S1 `#s1_deadParserChainShallBeRemoved` 与 S2 `#s2_gatesAndBaselinesShallStayIntact`（断言 `check_cross_thread_dispatch.py` 判据字符串、投递基线 8 条、线程归属基线 85 条）。
- [x] 2.2 真红验证：`BASELINE_GREEN exit=0`；恢复 `resolveBattleIdByUser` → `S1_TRUE_RED exit=1`；往 `cross_thread_dispatch_allowlist.txt` 追加条目 → `S2_TRUE_RED exit=1`；字节级恢复后 `RESTORED_GREEN exit=0`。`check_cross_thread_dispatch.py` 判据改空另由既有 `CrossThreadDispatchContractTest#scenarioS2_gateKeepsFullJudgement` 锁定。
- [x] 2.3 最终回归：`python scripts/ci/check_all.py` 全 14 步 exit=0、`openspec validate eliminate-battle-service-registry-reads --strict` exit=0；`git status --short` 确认未触碰 `BattleService.java` / `BattleEntryAppService.java`、`BattleSessionRegistry` 三字段、`thread_ownership_allowlist.txt` 85 条与任何门禁脚本判据。

## Workflow follow-up

- 归档后由用户手动 push（Git 操作边界规则：AI 只做本地 commit）。
- 簇 C 子阶段 C2/C3（另开 change）：先按心跳入口装配时序重新设计，再收口 `BattleService` 16 处直接反查、`BattleEntryAppService` 重连快照读点及 `BattleSeed` / `BattleGraphInitializer` / `BattlePhaseHeartbeatDelegate` 装配链。
- 批 C：`BattleSessionRegistry` 三字段降为 `HashMap` 并从 `thread_ownership_allowlist.txt` 销 1 条（85 → 84），另开 change。
- 批 D `UserNetRegistry`（含 `getUserNetInfo` 2 处）、批 E `GateServerManager`、批 F+ 其它模块基线；`BattleEntryAppService` 契约作用域错位另开批次；「基线到期 / 批次判据」门禁增强另开 change。
- 归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
