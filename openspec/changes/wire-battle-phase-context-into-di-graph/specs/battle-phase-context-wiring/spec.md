# Spec Delta

## Purpose

把「战斗阶段推进 SHALL 由 `@BattleScope` 编译期图构造的组件在正确装配时序驱动、进程级战斗 service SHALL 由调用方传入本场上下文」固化为可判定的行为契约，并锁定门禁判据与基线只减不增形态，为把进程级注册表降级为普通集合并销掉线程归属基线条目清除最后一个前置条件。

## ADDED Requirements

### Requirement: 心跳阶段推进 SHALL 由图构造组件在已有本场根对象的时序接线

`BattleHeartbeatTickSystem` SHALL 由 `@BattleScope` 编译期图经 `@Inject` 构造器构造并持有本场上下文，`BattlePhaseHeartbeatDelegate` SHALL 在 `BattleGraphInitializer.initialize(session)` 已有本场 `BattleSession` 的时序构造并注入根对象；`BattleSeed` SHALL 只携带纯数据入参，SHALL NOT 携带依赖本场根对象的心跳委托，`BattleSessionRuntimeFactory` SHALL NOT 在图创建之前 `new` 心跳阶段推进系统。

#### Scenario: S1 装配时序 SHALL 可判定且心跳语义不变

- **WHEN** 检查 `BattleSessionRuntimeFactory.createRuntime`、`BattleSeed` 字段、`BattleGraphInitializer.applyRuntimeParameters` 与 `BattleHeartbeatTickSystem` 的构造形态，并跑 `BattleHeartbeatTickSystemTest` / `CreateBattleThreadStartOrderTest`
- **THEN** factory SHALL 零 `new BattleHeartbeatTickSystem`、`BattleSeed` SHALL 零 `heartbeatTickDelegate` 字段、图初始化器 SHALL 在 `session` 已存在时设置委托，心跳仍按 owner 线程 100ms 节拍推进，定向测试 SHALL 全绿
- **AND THEN** 把委托构造改回 `BattleSessionRuntimeFactory` 的 `BattleSeed` 阶段或让 `BattleSeed` 重新持有委托 SHALL 令 `BattlePhaseContextWiringContractTest#s1_heartbeatDelegateShallBeWiredAfterSessionExists` FAIL，字节级恢复后 GREEN

### Requirement: 进程级 BattleService SHALL 由调用方传入本场上下文且 SHALL NOT 反查进程级注册表

`BattleService` 源码 SHALL 以方法参数接收本场上下文（`@BattleScope` 的能力域窄接口 / `BattleInfo` / `BattleCapabilityBundle`），SHALL NOT 出现 `enhancedBattleSessionManager.getBattleInfo` / `getBattleSession` / `getUserBattleInfo` / `getActiveBattleCount` 等反查调用；`BattleEntryAppService` 重连快照分支 SHALL 由 battle 线程调用方传入本场上下文。

#### Scenario: S2 直接反查点 SHALL 清零且回归可验证

- **WHEN** 扫描 `process/BattleService.java` 与 `process/BattleEntryAppService.java` 对注册表读方法的生产调用，并跑 `BattleServiceSelectRunePhaseTest` / `BattleStateDurationTest` / `CreateBattleThreadStartOrderTest` 等定向测试
- **THEN** 反查点 SHALL 为零、本场上下文 SHALL 经 phase 链 / 调用方参数传入，定向测试 SHALL 全绿
- **AND THEN** 把 `BattleService` 任一方法改回 `enhancedBattleSessionManager.getBattleSession(...)` SHALL 令 `BattlePhaseContextWiringContractTest#s2_battleServiceShallReceiveBattleContext` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态且 SHALL NOT 新增投递点文件

本次收口 SHALL NOT 修改 `check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` / `check_cross_scope_dependency.py` / `check_di_contract_coverage.py` 判据、SHALL NOT 改动 `check_all.py` 步骤数、SHALL NOT 向 `cross_thread_dispatch_allowlist.txt`（8 条）或 `thread_ownership_allowlist.txt`（85 条）追加条目或抬高计数；`cross_scope_dependency_allowlist.txt` 的 `BattleService` 计数 SHALL 只减不增，`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在已登记文件内。

#### Scenario: S3 三套门禁与语义锁 SHALL 全绿且基线不变

- **WHEN** 跑 `check_cross_thread_dispatch.py`、`check_thread_ownership_no_lock.py`、`check_di_contract_coverage.py`、`check_all.py` 全 14 步与 `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`
- **THEN** 门禁 SHALL 零违规、语义锁 SHALL 全绿，两份基线 SHALL 仍为 8 / 85 条，图构造组件 SHALL 声明恰好一个层次契约
- **AND THEN** 往任一基线追加条目、抬高 `cross_scope_dependency_allowlist.txt` 计数或把 `check_cross_thread_dispatch.py` 判据改空 SHALL 令对应语义锁 FAIL，字节级恢复后 GREEN
