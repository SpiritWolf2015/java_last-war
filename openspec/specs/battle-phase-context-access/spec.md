# battle-phase-context-access Specification

## Purpose
把「本场战斗阶段能力由战斗级承载者以窄接口暴露、经方法参数传给进程级编排」固化为可判定的行为契约，使进程级战斗编排不再反查进程级会话注册表，并锁定 C++ 对齐逻辑与门禁基线在调用面收口后等价。

## Requirements

### Requirement: 本场战斗阶段能力 SHALL 由战斗级承载者以窄接口暴露并经方法参数传给进程级编排
本场战斗的启动、结束判定、结束出口绑定、地图 NPC 加载、视野断线通知、OB 广播、单位与能力包查询 SHALL 由 `@BattleScope` 编译期图构造的承载者以具名窄接口方法提供；进程级战斗编排 SHALL 只经方法参数接收该窄接口，SHALL NOT 持有任何 per-battle 字段，SHALL NOT 经根对象 accessor 或进程级会话管理器反查本场根对象。承载者 SHALL 由编译期图构造器注入同族承载者，SHALL NOT 持有 `BattleSession` 根对象字段。

#### Scenario: S1 反查点退场且本场能力可达为真红
- **WHEN** 扫描 `process/BattleService.java` 与 `process/BattleEntryAppService.java` 的 `getBattleSession` 调用面、`battle/world/BattlePhaseContextAccess.java` 与承载者的方法集，以及 `BattleHeartbeatTickSystem` / `BattleEntryMessageService` 的构造注入
- **THEN** 两处进程级编排 SHALL 零 `getBattleSession`，承载者 SHALL 由 `@BattleScope` 图构造并声明恰好一个 `InBattleService` 契约，窄接口 SHALL 覆盖全部迁出的具名能力
- **AND THEN** 把任一反查点恢复为 `enhancedBattleSessionManager.getBattleSession(...)` 或让承载者经根对象 accessor 取依赖 SHALL 令 `BattlePhaseContextAccessOwnershipContractTest#s1_registryLookupsShallBeGone` FAIL，字节级恢复后 GREEN；`BattleServiceFinishRulesTest` / `BattleServiceSelectRunePhaseTest` / `BattleHeartbeatTickSystemTest` / `BattleServiceEnterBattleMissingTest` SHALL 全绿

### Requirement: 调用面收口 SHALL 保持 C++ 对齐逻辑与时序等价
方法内原有业务逻辑、参数校验、日志键、状态值、时间戳口径与协议下发 SHALL 逐字保留，只替换本场能力的取数来源；心跳阶段推进 SHALL 仍由本场 owner 线程 100ms 节拍驱动，阶段分派顺序与超时判定 SHALL 不变，重连分支 SHALL 仍在 `isReconnect` 时下发英雄私有快照。

#### Scenario: S2 等价性 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 跑 `BattleServiceFinishRulesTest` / `BattleServiceSelectRunePhaseTest` / `BattleHeartbeatTickSystemTest` / `BattleServiceEnterBattleMissingTest` 与 `BattlePhaseContextAccessOwnershipContractTest` 的 S2 方法，并比对收口前后的调用面行为
- **THEN** 阶段推进、结束广播、战报组装、开局世界装配与重连快照下发 SHALL 与收口前等价，`session == null` 的既有空值兜底语义 SHALL 保持
- **AND THEN** 删除承载者的启动能力方法或改空心跳链的上下文传参 SHALL 令 `BattlePhaseContextAccessOwnershipContractTest#s2_phaseBehaviorShallStayEquivalent` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与基线 SHALL 保持只减不增形态
本次调用面收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 新增跨线程投递点、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高基线条目；进程级注册表容器形态与线程归属基线条目数 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `cross_thread_dispatch_allowlist.txt`、`thread_ownership_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，投递基线 SHALL 为 8 条、线程归属基线 SHALL 为 85 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 为 283（281 + 新增图内构造点 2）、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `BattlePhaseContextAccessOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
