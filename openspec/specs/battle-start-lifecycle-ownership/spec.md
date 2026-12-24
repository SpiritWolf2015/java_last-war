# battle-start-lifecycle-ownership Specification

## Purpose
把「战斗启动」这一生命周期能力固定为由本场战斗编译期图内的生命周期协调器独占，使战斗根对象只保留单行 facade 委托，并锁定 C++ 对齐的启动时序与幂等语义在迁移后等价，为跨作用域上下文收口提供可由图内组件表达的能力入口。

## Requirements

### Requirement: 战斗启动编排 SHALL 由图内生命周期协调器独占，根对象 SHALL 只做单行 facade 委托
本场战斗的启动编排（人数门槛判定、会话生命周期状态置位、战斗业务状态置位、rush timing 初始化、全体玩家入场视野注册）SHALL 由 `@BattleScope` 编译期图构造的生命周期协调器统一承接；战斗根对象的同名入口 SHALL 只保留一行委托，SHALL NOT 持有编排分支、状态写入或承载者字段的取用逻辑。协调器所需承载者 SHALL 经编译期图构造器注入，SHALL NOT 经根对象 accessor 或后置手工装配取得，SHALL NOT 引入根对象字段。

#### Scenario: S1 根对象启动入口 SHALL 为单行委托且回添编排为真红
- **WHEN** 扫描 `battle/manager/BattleSession.java` 的 `startBattle()` 方法体与 `battle/manager/BattleLifecycleCoordinator.java` 的 `startBattle()` 方法体
- **THEN** 根对象方法体 SHALL 只有一行对协调器的委托调用，协调器方法体 SHALL 含人数门槛、会话状态置位、业务状态置位、rush timing 初始化与视野注册五类动作
- **AND THEN** 把任一编排动作改回 `BattleSession.startBattle()` 或让协调器改经根对象 accessor 取承载者 SHALL 令 `BattleStartLifecycleOwnershipContractTest#s1_startOrchestrationShallLiveInCoordinator` FAIL，字节级恢复后 GREEN；`BattleStateIntegrationTest` / `BattleSessionReconnectWorldSnapshotsTest` / `BattleLifecycleCoordinatorTest` SHALL 全绿

### Requirement: 战斗启动的 C++ 对齐时序与幂等语义 SHALL 保持等价
启动编排 SHALL 保持「先判人数门槛并置会话状态，再置战斗业务状态，再初始化 rush timing，最后注册全体玩家视野」的动作顺序；仅当会话生命周期状态确已进入进行中时才执行后三处动作，重复调用 SHALL NOT 重复初始化 rush timing 或重复广播状态；状态值、时间戳口径、日志模板与协议下发 SHALL NOT 改变。

#### Scenario: S2 启动等价性 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 跑 `BattleStateIntegrationTest` / `BattleSessionReconnectWorldSnapshotsTest` / `BattleLifecycleCoordinatorTest` 与 `BattleStartLifecycleOwnershipContractTest` 的 S2 方法，并比对 `BattleSession.startBattle()` 迁出前后的调用面行为
- **THEN** 进入进行中后的战斗业务状态、rush 解锁时刻与视野注册结果 SHALL 与迁移前等价，人数不足时 SHALL 保持不启动且不写业务状态
- **AND THEN** 调换协调器内任意两处动作的先后或删除幂等守卫 SHALL 令 `BattleStartLifecycleOwnershipContractTest#s2_startOrderAndIdempotenceShallStayEquivalent` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态
本次生命周期下沉 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 新增跨线程投递点、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高基线条目；进程级注册表容器形态与线程归属基线条目数 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `cross_thread_dispatch_allowlist.txt`、`thread_ownership_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，投递基线 SHALL 为 8 条、线程归属基线 SHALL 为 85 条、J10 中 `BattleService|6|0|` SHALL 保持 6，DI 覆盖点 SHALL 保持 281
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `BattleStartLifecycleOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
