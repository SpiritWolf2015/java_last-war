# Spec Delta

## Purpose

把「进程级战斗 service SHALL 由调用方传入本场战斗上下文、SHALL NOT 反查进程级注册表」固化为可判定的行为契约，并锁定仅测试存活的解析链死代码退场与门禁只减不增形态，为把进程级注册表降级为普通集合并销掉线程归属基线条目清除最后一个前置条件。

## ADDED Requirements

### Requirement: 进程级 BattleService SHALL 由调用方传入本场上下文且 SHALL NOT 反查进程级注册表

`BattleService` 源码 SHALL 以方法参数接收本场 `@BattleScope` 上下文（`BattleCapabilityBundle` / `BattleInfo` / `BattleSession` 或能力域窄接口），SHALL NOT 出现 `enhancedBattleSessionManager.getBattleInfo` / `getBattleSession` / `getUserBattleInfo` / `getActiveBattleCount` 等按 battleId / userId 反查本场上下文的调用；`BattleEntryAppService` 重连快照分支 SHALL 由 battle 线程调用方传入本场上下文。

#### Scenario: S1 直接反查点 SHALL 清零且定向回归可验证

- **WHEN** 扫描 `process/BattleService.java` 与 `process/BattleEntryAppService.java` 对注册表读方法的生产调用，并跑 `BattleServiceSelectRunePhaseTest` / `BattleStateDurationTest` / `CreateBattleThreadStartOrderTest` 等定向测试
- **THEN** 反查点 SHALL 为零、本场上下文 SHALL 由调用方参数传入，定向测试 SHALL 全绿
- **AND THEN** 把 `BattleService` 任一方法改回 `enhancedBattleSessionManager.getBattleSession(...)` SHALL 令 `BattleServiceContextOwnershipContractTest#s1_battleServiceShallReceiveBattleContext` FAIL，字节级恢复后 GREEN

### Requirement: 仅测试存活的解析链死代码 SHALL 删除且解析器 SHALL NOT 持有进程级管理器

`extractBattleIdFromMessage` 及其 `battleIdResolvers` 策略表、`UserBattleIdResolver` / `CreateBattleBattleIdResolver`、`resolveBattleIdByUser` 在生产侧零调用点，SHALL 删除；`BattleMessageParser` SHALL 只保留 `userIdResolvers` 表驱动解析，SHALL NOT 持有 `EnhancedBattleSessionManager` 字段或构造参数，其装配点与定向测试 SHALL 同步调整。

#### Scenario: S2 死代码与装配点 SHALL 同步退场

- **WHEN** 全库 grep `extractBattleIdFromMessage` / `battleIdResolvers` / `resolveBattleIdByUser`，检查 `BattleMessageParser.java`、`SceneRuntimeConfiguration.java` 与 `BattleMessageParserTest.java`
- **THEN** 生产源码 SHALL 无上述标识符、`BattleMessageParser` 构造 SHALL 不再接收管理器、装配点 SHALL 同步，`BattleMessageParserTest` 剩余用例 SHALL 全绿
- **AND THEN** 恢复 `resolveBattleIdByUser` 或把管理器重新注入 `BattleMessageParser` SHALL 令 `BattleServiceContextOwnershipContractTest#s2_deadParserChainShallBeRemoved` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态且 SHALL NOT 新增投递点文件

本次收口 SHALL NOT 修改 `check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` 判据、SHALL NOT 改动 `check_all.py` 步骤数、SHALL NOT 向 `cross_thread_dispatch_allowlist.txt`（8 条）或 `thread_ownership_allowlist.txt`（85 条）追加条目或抬高计数；`cross_scope_dependency_allowlist.txt` 的 `BattleService` 计数若实测下降 SHALL 同步下调，`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在已登记文件内。

#### Scenario: S3 三套门禁与语义锁 SHALL 全绿且基线不变

- **WHEN** 跑 `check_cross_thread_dispatch.py`、`check_thread_ownership_no_lock.py`、`check_all.py` 全 14 步与 `CrossThreadDispatchContractTest`
- **THEN** 门禁 SHALL 零违规、语义锁 S1/S2/S3 与 `CrossScopeDependencyContractTest` SHALL 全绿，两份基线 SHALL 仍为 8 / 85 条
- **AND THEN** 往任一基线追加条目或把 `check_cross_thread_dispatch.py` 判据改空 SHALL 令对应语义锁 FAIL，字节级恢复后 GREEN
