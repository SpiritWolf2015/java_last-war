# unique-id-sequence-ownership Specification

## Purpose

把「6 条唯一 ID 序列由 owner 线程独占、跨线程计数查询与 Nacos 刷新经具名命令通道、线程归属基线只减不增销 9 条」固化为可判定的行为契约，并锁定收口后 C++ ID 语义、对外 API 与门禁判据等价。

## Requirements

### Requirement: 唯一 ID 序列 SHALL 由 owner 线程独占且零并发保护
`ServerIdAllocator` / `TickState` / `GateGlobalTickProbe` / `RobotGlobalTickProbe` / `BattleRuntimeContext` / `SightSystem` / `RobotSkillMemory` 的计数与容器 SHALL 为普通 `long` / `HashMap` / `ArrayList`，SHALL NOT 出现 `AtomicLong` / `CopyOnWriteArrayList` / `ConcurrentHashMap` / `volatile` 等并发保护 API；C++ ID 起点常量、递增方向与溢出归零语义 SHALL 逐字保留。

#### Scenario: S1 序列形态与 ID 语义 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 7 个文件的字段声明与 `import`、跑 `BattleRuntimeContextObjGuidTest` / `ServerIdAllocatorTest` / 3 个 `*ProcessGraphSmokeTest` 与战斗相关定向测试
- **THEN** 7 个文件 SHALL 零 `AtomicLong` / `CopyOnWriteArrayList` / `ConcurrentHashMap`，`BattleRuntimeContext.nextSummonObjGuid()` 首个返回值 SHALL 仍为 `MiniBattleObjNum + 1`，`SightSystem` 五个序列起点常量 SHALL 不变
- **AND THEN** 把任一字段改回 `AtomicLong` 或回添 `ConcurrentHashMap` SHALL 令 `UniqueIdSequenceOwnershipContractTest#s1_sequencesShallBeOwnerThreadPlainState` FAIL，字节级恢复后 GREEN

### Requirement: 跨线程计数查询与 Nacos 刷新 SHALL 经具名命令通道
`TickCountQueryCommand` / `RefreshServersCommand` SHALL 实现 `ProcessGlobalCommand` 并在 owner 线程内执行；三个 `*GlobalActorRuntime` SHALL NOT 提供跨线程直接读计数的 `getTickCount()`，`ServiceRefreshListener` SHALL NOT 就地调用 `refreshService`；SHALL NOT 提供请求-响应同步原语或 owner 线程内联执行分支。

#### Scenario: S2 命令化 SHALL 可判定且回退为真红
- **WHEN** 扫描 common 命令类、3 个 actor runtime、3 个 smoke test 与 balance 刷新链，并跑对应定向测试
- **THEN** 计数查询 SHALL 只经 `submitTickCountQuery` 投递 `TickCountQueryCommand`，Nacos 刷新 SHALL 只经 `RefreshServersCommand`，balance 图入口 SHALL 先启动全局 actor 再订阅
- **AND THEN** 恢复任一就地读计数或就地 `refreshService` SHALL 令 `UniqueIdSequenceOwnershipContractTest#s2_crossThreadReadsShallGoThroughCommands` FAIL，字节级恢复后 GREEN

### Requirement: 基线与门禁判据 SHALL 保持只减不增形态
`thread_ownership_allowlist.txt` 的 9 个条目 SHALL 销项，条目数 SHALL 由 72 降为 63；`ServerManager` 条目 `allowed_apis` SHALL 收紧为 `ConcurrentHashMap`。本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 63 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `UniqueIdSequenceOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
