# battle-phase-context-wiring Specification

## Purpose

把「战斗阶段推进 SHALL 由 `@BattleScope` 编译期图构造的组件在正确装配时序驱动、心跳委托 SHALL 在本场根对象已存在时接线」固化为可判定的行为契约，并锁定门禁判据与基线只减不增形态，为后续让进程级战斗 service 接收本场上下文并销掉线程归属基线条目清除前置障碍。

## Requirements

### Requirement: 心跳阶段推进 SHALL 由图构造组件在已有本场根对象的时序接线

`BattleHeartbeatTickSystem` SHALL 由 `@BattleScope` 编译期图经 `@Inject` 构造器构造并只依赖无层次契约的进程级窄接口，`BattlePhaseHeartbeatDelegate` SHALL 在 `BattleGraphInitializer.initialize(session)` 已有本场 `BattleSession` 的时序构造并注入根对象；`BattleSeed` SHALL 只携带纯数据入参，SHALL NOT 携带依赖本场根对象的心跳委托，`BattleSessionRuntimeFactory` SHALL NOT 在图创建之前 `new` 心跳阶段推进系统。

#### Scenario: S1 装配时序 SHALL 可判定且心跳语义不变

- **WHEN** 检查 `BattleSessionRuntimeFactory.createRuntime`、`BattleSeed` 字段、`BattleGraphInitializer.applyRuntimeParameters`、`BattleHeartbeatTickSystem` 的构造形态与 `ProcessSingletonModule` 的窄接口转发，并跑 `BattleHeartbeatTickSystemTest` / `CreateBattleThreadStartOrderTest` / `BattleActorRuntimeTest`
- **THEN** factory SHALL 零 `new BattleHeartbeatTickSystem`、`BattleSeed` SHALL 零 `heartbeatTickDelegate` 字段、图初始化器 SHALL 在 `session` 已存在时设置具名委托，心跳仍按 owner 线程 100ms 节拍推进，定向测试 SHALL 全绿
- **AND THEN** 把委托构造改回 `BattleSessionRuntimeFactory` 的 `BattleSeed` 阶段、让 `BattleSeed` 重新持有委托或去掉心跳系统的 `@BattleScope` SHALL 令 `BattlePhaseContextWiringContractTest#s1_heartbeatDelegateShallBeWiredAfterSessionExists` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态且 SHALL NOT 新增投递点文件

本次收口 SHALL NOT 修改 `check_cross_thread_dispatch.py` / `check_thread_ownership_no_lock.py` / `check_cross_scope_dependency.py` / `check_di_contract_coverage.py` 判据、SHALL NOT 改动 `check_all.py` 步骤数、SHALL NOT 向 `cross_thread_dispatch_allowlist.txt`（8 条）或 `thread_ownership_allowlist.txt`（85 条）追加条目或抬高计数；`cross_scope_dependency_allowlist.txt` 的 `BattleService|6|0|` 计数 SHALL 只减不增，`offerCommand` / `submitCommand` / `executeInBattle` 投递点 SHALL 仍落在已登记文件内。

#### Scenario: S2 四套门禁与语义锁 SHALL 全绿且基线不变

- **WHEN** 跑 `check_cross_thread_dispatch.py`、`check_thread_ownership_no_lock.py`、`check_di_contract_coverage.py`、`check_all.py` 全 14 步与 `CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest`
- **THEN** 门禁 SHALL 零违规、语义锁 SHALL 全绿，两份基线 SHALL 仍为 8 / 85 条，图构造组件 SHALL 声明恰好一个层次契约
- **AND THEN** 往任一基线追加条目、抬高 `cross_scope_dependency_allowlist.txt` 计数或把 `check_cross_thread_dispatch.py` 判据改空 SHALL 令既有语义锁或 `BattlePhaseContextWiringContractTest#s2_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN
