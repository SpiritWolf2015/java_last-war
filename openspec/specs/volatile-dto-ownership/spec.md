# volatile-dto-ownership Specification

## Purpose

把「6 个值对象的 volatile 字段由唯一 owner 线程独占、跨线程写经具名命令或中断信号收口、线程归属基线只减不增销 6 条」固化为可判定的行为契约，并锁定收口后对外 API 与门禁判据等价。

## Requirements

### Requirement: 6 个值对象 SHALL 零 volatile 且字段由 owner 线程独占
`ServerInfo` / `LoginSession` / `UserInfo` / `RobotStateMachine` / `AsyncPersistenceManager` / `RedisCacheService` SHALL NOT 出现 `volatile` 字段；读写 SHALL 只发生在唯一 owner 线程，`RedisCacheService.pool` SHALL 为构造期 `final`，`AsyncPersistenceManager` 的停止 SHALL 经 `shutdownNow()` 中断信号而非共享标志。

#### Scenario: S1 形态与语义 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 6 个文件的字段声明与 `import`、复核 `ServerInfoTest` / `LoginValueObjectTest` / 登录服与 balance 定向测试
- **THEN** 6 文件 SHALL 零 `volatile`，`JedisPool` SHALL 为 `final` 且 `jedisPool()` 懒初始化分支退场，`processQueue()` SHALL 以 `isInterrupted()` 为循环条件，对外 API 与日志键 SHALL 逐字保留
- **AND THEN** 把任一字段改回 `volatile` 或回添基线条目 SHALL 令 `VolatileDtoOwnershipContractTest#s1_dtosShallHaveNoVolatileAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 登录服跨线程写 SHALL 经具名命令收口
5 个登录服 handler（7 个 `AuthService` 调用点）的 `handle()` SHALL 只做解析与投递具名 `ProcessGlobalCommand`，`AuthService` 调用、组包与日志键 SHALL 在 owner 线程内执行；`RobotStateMachine` 的 `battleSubState` SHALL 只在机器人消息链 owner 线程读写。SHALL NOT 提供请求-响应同步原语或 owner 线程内联执行分支。

#### Scenario: S2 命令化 SHALL 可判定且回退为真红
- **WHEN** 扫描登录服 5 个 handler 的 `handle`、新增命令类与 `LoginProcessGraphEntry` 接线，并跑登录服与 robot 定向测试
- **THEN** 连接线程 SHALL 零就地 `authService` 调用、每个 handler SHALL 投递 `LoginAuthCommand`，`LoginGlobalActorRuntime` SHALL 保持图内单例
- **AND THEN** 恢复任一就地调用 SHALL 令 `VolatileDtoOwnershipContractTest#s2_crossThreadWritesShallGoThroughCommands` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 52 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `VolatileDtoOwnershipContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
