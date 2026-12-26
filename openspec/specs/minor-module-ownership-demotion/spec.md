# minor-module-ownership-demotion Specification

## Purpose

把「6 个小模块文件由唯一 owner 线程独占、零并发保护、配置握手的两个跨线程入口只经具名命令投递、线程归属基线只减不增销 6 条」固化为可判定的行为契约，并锁定收口后对外 API 与门禁判据等价。

## Requirements

### Requirement: 6 个小模块文件 SHALL 零并发保护且由 owner 线程独占

6 个基线文件的运行态 SHALL 由唯一 owner 线程独占，SHALL 零并发保护 API，字段声明类型与对外 API SHALL 保持不变。

#### Scenario: S1 形态与语义 SHALL 由定向测试与语义锁共同锁定

- **WHEN** 扫描 6 个文件的字段声明、`import` 与方法体，复核相关模块定向测试与 16 个既有语义锁
- **THEN** `ServerHealthChecker` / `ServerStateManager` / `SceneCfgSyncService` / `DamageService` / `GateNettyServer` / `SDKConnector` SHALL 零 `ConcurrentHashMap` / `AtomicBoolean` / `AtomicInteger` / `volatile`，容器 SHALL 为普通 `HashMap`，ID 序列 SHALL 为 `int` + `++field`，once-flag SHALL 为普通 `boolean`
- **AND THEN** `GateNettyServer.getActiveConnections()` SHALL 返回 `Map`，`++requestIdGenerator` 首次取值 SHALL 与原 `incrementAndGet()` 等价，字段声明类型与日志键 SHALL 逐字保留，装配期单线程与运行期单 owner 的时序 SHALL NOT 被打破
- **AND THEN** 把任一字段改回并发容器 / 原子类或回添基线条目 SHALL 令 `MinorModuleOwnershipDemotionContractTest#s1_sixFilesShallHoldNoConcurrentProtectionAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 配置握手 SHALL 只经具名命令访问且基线只减不增销 6 条

`TryRegisterTask` 与 `SceneCfgSyncMessageHandler` 的入口 SHALL 只投递具名 `ProcessGlobalCommand`，2 个 `tryRegister` / `onServerMessage` 就地读写点 SHALL 全部移到进程全局 actor 线程的命令体；`SceneRuntimeBootstrap` 的 `setGlobalActor` 接线与 3s 调度周期 SHALL 保持；`scripts/ci/thread_ownership_allowlist.txt` SHALL 由 38 条销为 32 条且 6 个条目 SHALL NOT 回添，16 条框架合法边界 SHALL 保持登记。SHALL NOT 在同 owner 线程内绕行命令通道，SHALL NOT 新增 DI 构造点。

#### Scenario: S2 命令化与销项 SHALL 可判定且回退为真红

- **WHEN** 扫描 2 个入口、新增的 2 个具名命令类与 bootstrap 接线，并复核基线文件
- **THEN** 调度线程与连接线程 SHALL 零就地 flag 读写，`SceneGlobalActorRuntime` / `GlobalActorCommandSink` / `ProcessGlobalCommand` 骨架 SHALL 零改动，线程归属基线 SHALL 为 32 条
- **AND THEN** 恢复任一就地读写或回添销掉的基线条目 SHALL 令 `MinorModuleOwnershipDemotionContractTest#s2_configHandshakeShallGoThroughCommands` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态

本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态、5 个 `.proto` 与既有引导语义锁的路由/发号断言 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化

- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 32 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `MinorModuleOwnershipDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
