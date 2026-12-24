# battle-session-registry-container-demotion Specification

## Purpose
把「进程级战斗会话注册表的三张索引表由普通 HashMap 持有、线程归属基线只减不增销项」固化为可判定的行为契约，并锁定降级后注册、解绑、查找、遍历与统计语义及门禁判据等价。

## Requirements

### Requirement: 进程级注册表三字段 SHALL 为普通 HashMap 且基线条目 SHALL 销项
`BattleSessionRegistry` 的战斗会话表、战斗元数据表与用户到战斗映射 SHALL 为普通 `HashMap`，SHALL NOT 出现并发容器、锁、`volatile` / `Atomic*` 等并发保护 API；`thread_ownership_allowlist.txt` 中该文件的登记条目 SHALL 销项，条目数 SHALL 由 85 降为 84 且 SHALL NOT 追加或抬高其它条目。

#### Scenario: S1 降级与销项 SHALL 可判定且回添为真红
- **WHEN** 扫描 `process/BattleSessionRegistry.java` 的三字段声明与 `import`，并复核 `scripts/ci/thread_ownership_allowlist.txt` 的条目数与该文件条目
- **THEN** 三字段 SHALL 为 `HashMap`、文件 SHALL 零 `ConcurrentHashMap`，基线 SHALL 为 84 条且 SHALL NOT 含 `BattleSessionRegistry.java|`
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添该基线条目 SHALL 令 `BattleSessionRegistryDemotionContractTest#s1_containersShallBePlainHashMapsAndBaselineShrunk` FAIL，字节级恢复后 GREEN；`BattleSessionRegistryTest` / `BattleConcurrentLifecycleTest` / `CreateBattleThreadStartOrderTest` SHALL 全绿

### Requirement: 注册表读写语义 SHALL 在降级后保持等价
注册、解绑、按 ID 查找、用户绑定与解绑、集合遍历、计数与清空 SHALL 逐字保持既有方法体与对外 API；写路径 SHALL 仍由全局 actor 命令体独占，SHALL NOT 因容器降级新增就地执行分支或请求-响应同步原语。

#### Scenario: S2 注册表行为 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 跑 `BattleSessionRegistryTest` / `BattleConcurrentLifecycleTest` / `CreateBattleThreadStartOrderTest` / `EnhancedBattleSessionManagerDuplicateBattleTest` 与 `BattleSessionRegistryDemotionContractTest` 的 S2 方法
- **THEN** 索引不残留悬垂引用、并发创建多场战斗的每场对象图隔离、建战线程启动顺序与重复建战拒绝 SHALL 与降级前等价
- **AND THEN** 删除注册表任一具名更新入口或改空方法体 SHALL 令 `BattleSessionRegistryDemotionContractTest#s2_registryApiShallStayEquivalent` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次降级 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 新增跨线程投递点、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；`UserNetRegistry` / `GateServerManager` 等其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 84 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `BattleSessionRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
