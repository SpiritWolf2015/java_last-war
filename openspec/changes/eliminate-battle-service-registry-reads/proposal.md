# Proposal

## Why

已归档的批 A（`2026-12-24-confine-battle-session-registry-to-global-actor`）与批 B 簇 A+B（`2026-12-24-eliminate-scene-registry-lookups`）分别收口了入站编排与 battle 内间接反查；`BattleSessionRegistry` 三张表仍是 `ConcurrentHashMap`、`thread_ownership_allowlist.txt` 仍是 85 条。归档产物把簇 C 钉为销项的最后一个前置条件。本轮全库实测：`BattleService.java`（1460 行、`ProcessService`）有 16 处对 `BattleSessionRegistry` 的直接反查（`getBattleInfo` 3 / `getUserBattleInfo` 2 / `getBattleSession` 10 / `getActiveBattleCount` 1），另 2 处 `getUserNetInfo` 属 `UserNetRegistry`（归批 D）；`BattleMessageParser` 的 `extractBattleIdFromMessage` 全库仅 4 处测试调用、生产零调用点，其 `battleIdResolvers` / `UserBattleIdResolver` / `CreateBattleBattleIdResolver` / `resolveBattleIdByUser` 连带的 `getUserBattleInfo` 读点是仅测试存活的死代码；`BattleEntryAppService` 重连快照另有 1 处 `getBattleSession`。这些与 `process-global-actor` 的「战斗线程不反查全局注册表」、`battle-state-datasource` 的「每场战斗唯一数据源」冲突，也是三表降为 `HashMap` 后并发读-写风险的最后来源。

## What Changes

- **C1 解析链死代码退场**：`extractBattleIdFromMessage` 生产零调用点，SHALL 删除 `battleIdResolvers` 表、`UserBattleIdResolver` / `CreateBattleBattleIdResolver`、`resolveBattleIdByUser` 与 `BattleMessageParser` 的 `EnhancedBattleSessionManager` 字段 / 构造参数；`BattleMessageParserTest` 4 个用例与 `SceneRuntimeConfiguration` 构造点同步调整，`BattleMessageParser` SHALL NOT 再持有进程级管理器。
- **C2 `BattleService` 上下文参数化**：16 处直接反查 SHALL 改为由调用方传入本场 `@BattleScope` 上下文（`BattleCapabilityBundle` / `BattleInfo` / `BattleSession` 或能力域窄接口），复用簇 B 已建立的 `capabilityBundle.getBattleInfo()` / `runtimeState.getBattleInfo()` 形态；`BattleService` 方法签名与十余个调用点、一批定向测试桩同步调整，SHALL NOT 保留「按 battleId / userId 反查本场上下文」的形态。
- **C3 重连快照读点**：`BattleEntryAppService` 重连分支的 `getBattleSession(battleId)` SHALL 由 `BattleEntryMessageService`（`@BattleScope` `InBattleService`）在 battle 线程传入的本场上下文替代，SHALL NOT 在进程级 service 内反查。
- **不做**：不动 `getUserNetInfo` 2 处（属 `UserNetRegistry`，归批 D）、不降级 `BattleSessionRegistry` 三字段、不销 `thread_ownership_allowlist.txt` 条目（85 条不变）、不动 `UserNetRegistry` / `GateServerManager`。
- **不改门禁判据**：`check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` 判据、`cross-thread-dispatch-only` 等既有 spec Requirement、`check_all.py` 步骤数 SHALL 逐字不变；SHALL NOT 新增 `offerCommand` / `submitCommand` / `executeInBattle` 投递调用点文件，`cross_thread_dispatch_allowlist.txt` 仍 8 条；`cross_scope_dependency_allowlist.txt` 只经只减不增下调（若实测计数下降）。
- **BREAKING**：无外部 API / 协议变化；`BattleService` 内部方法签名与调用面变化，协议线格式、消息 ID 与战斗数值逐字不变。

## Capabilities

### New Capabilities

- `battle-service-context-ownership`：定义进程级 `BattleService` SHALL 由调用方传入本场战斗上下文、SHALL NOT 反查进程级注册表，仅测试存活的解析链死代码 SHALL 删除，以及门禁判据与基线只减不增形态 SHALL 保持的可判定行为契约（S1/S2/S3）。

### Modified Capabilities

无。`process-global-actor`、`battle-state-datasource`、`battle-context-lookup-elimination`、`cross-thread-dispatch-only`、`scene-inbound-global-actor-dispatch` 的 Requirement 已描述目标行为，本 change 对齐实现、不修改其 Requirement。

## Impact

- 代码：`scene-server` 的 `process/BattleService.java`（1460 行）、`process/BattleEntryAppService.java`、`util/BattleMessageParser.java` / `UserBattleIdResolver.java` / `CreateBattleBattleIdResolver.java`、`config/SceneRuntimeConfiguration.java`、`battle/entry/BattleEntryMessageService.java`，以及 `battle/phase/BattlePhaseAppService.java`、`battle/service/BattlePlayerStateMessageService.java`、`battle/system/AiHeroSelectTickSystem.java`、`battle/service/BattleServiceFinishSink.java` 等调用面；测试桩 `BattleServiceSelectRunePhaseTest`、`BattleStateDurationTest`、`BattleMessageParserTest` 等；新增语义锁测试。
- 门禁与基线：`check_all.py` 14 步全绿；`cross_thread_dispatch_allowlist.txt` 仍 8 条、`thread_ownership_allowlist.txt` 仍 85 条；`cross_scope_dependency_allowlist.txt` 的 `BattleService` 计数若下降 SHALL 同步下调（当前 6），SHALL NOT 追加条目或抬高计数。
- 结构变更与发布：方法签名 / 字段 / `implements` 变更属 `JVM热更友好编码规范` 的 P1/P6，SHALL 走停服更新，SHALL NOT 走热更 patch。
- 架构原则与项目约束：触及 **A1**（线程边界与职责边界）、**A2**（编译期 DI 图持有业务单例，无 Spring 注解 / `getInstance()`）、**A6**（完整复刻 C++ 语义，不照抄无调用点死代码）、**A10**（一文件一主体、J1~J10、源文件规模）。不触及 A3/A4/A5/A7/A8/A9。刻意偏离：无。
- 文档：本 change 是纯 Java 线程归属与上下文注入收口，不改变 C++ 语义结论、不引用 `cpp_lastwar` 源码行号，按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写，归档说明注明「无 C++ 语义变更，不同步对应服务器知识库」。
