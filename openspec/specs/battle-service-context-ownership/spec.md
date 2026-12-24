# battle-service-context-ownership Specification

## Purpose

把「仅测试存活的入站解析链死代码 SHALL 删除、解析器 SHALL NOT 持有进程级会话管理器」固化为可判定的行为契约，并锁定门禁判据与基线只减不增形态，为后续消除 `BattleService` 直接反查并销掉线程归属基线条目提供前置条件。

## Requirements

### Requirement: 仅测试存活的解析链死代码 SHALL 删除且解析器 SHALL NOT 持有进程级管理器

`extractBattleIdFromMessage` 及其 `battleIdResolvers` 策略表、`UserBattleIdResolver` / `CreateBattleBattleIdResolver`、`resolveBattleIdByUser` 在生产侧零调用点，SHALL 删除；`BattleMessageParser` SHALL 只保留 `userIdResolvers` 表驱动解析，SHALL NOT 持有 `EnhancedBattleSessionManager` 字段或构造参数，其装配点与定向测试 SHALL 同步调整。

#### Scenario: S1 死代码与装配点 SHALL 同步退场

- **WHEN** 全库 grep `extractBattleIdFromMessage` / `battleIdResolvers` / `resolveBattleIdByUser`，检查 `BattleMessageParser.java`、`SceneRuntimeConfiguration.java`、`SceneRuntimeBootstrap.java` 与 `BattleMessageParserTest.java`
- **THEN** 生产源码 SHALL 无上述标识符、`BattleMessageParser` 构造 SHALL 不再接收管理器、装配点 SHALL 同步，`BattleMessageParserTest` 剩余用例 SHALL 全绿
- **AND THEN** 恢复 `resolveBattleIdByUser` 或把管理器重新注入 `BattleMessageParser` SHALL 令 `BattleServiceContextOwnershipContractTest#s1_deadParserChainShallBeRemoved` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态且 SHALL NOT 新增投递点文件

本次收口 SHALL NOT 修改 `check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` 判据、SHALL NOT 改动 `check_all.py` 步骤数、SHALL NOT 向 `cross_thread_dispatch_allowlist.txt`（8 条）或 `thread_ownership_allowlist.txt`（85 条）追加条目或抬高计数；`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在已登记文件内。

#### Scenario: S2 三套门禁与语义锁 SHALL 全绿且基线不变

- **WHEN** 跑 `check_cross_thread_dispatch.py`、`check_thread_ownership_no_lock.py`、`check_all.py` 全 14 步与 `CrossThreadDispatchContractTest`
- **THEN** 门禁 SHALL 零违规、`CrossThreadDispatchContractTest` 与 `CrossScopeDependencyContractTest` SHALL 全绿，两份基线 SHALL 仍为 8 / 85 条
- **AND THEN** 往任一基线追加条目或把 `check_cross_thread_dispatch.py` 判据改空 SHALL 令 `CrossThreadDispatchContractTest` 或 `BattleServiceContextOwnershipContractTest#s2_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN
