# central-registry-container-demotion Specification

## Purpose

把「中心服 5 个注册表容器由全局 actor 线程独占、零并发容器、连接线程只经具名命令投递、线程归属基线只减不增销 5 条」固化为可判定的行为契约，并锁定收口后对外 API 与门禁判据等价。

## Requirements

### Requirement: 5 个中心服注册表 SHALL 零并发容器且由 owner 线程独占

`GuildManager` / `InventoryManager` / `QuestManager` / `RankingService` / `UserStatusService` 的缓存容器 SHALL 为普通 `HashMap` / `HashSet`，SHALL NOT 出现 `ConcurrentHashMap` / `newKeySet()` 或任何可见性修饰；读写 SHALL 只发生在中心服全局 actor 线程或启动期单线程，`supplyAsync` 返回契约与 `.thenAccept` 回调链 SHALL 保持不变。

#### Scenario: S1 形态与语义 SHALL 由定向测试与语义锁共同锁定

- **WHEN** 扫描 5 个文件的字段声明与 `import`、复核 central-server 定向测试与 14 个既有语义锁
- **THEN** 5 文件 SHALL 零并发容器，字段声明类型 SHALL 仍为 `Map` / `Set`，对外 API 与日志键 SHALL 逐字保留，`putIfAbsent` / `remove(key, value)` 语义 SHALL 等价
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添基线条目 SHALL 令 `CentralRegistryContainerDemotionContractTest#s1_registriesShallHoldNoConcurrentContainersAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 连接线程 SHALL 只经具名命令访问注册表且基线只减不增销 5 条

`RankingHandler` / `UserMessageHandler` / `ReportGCMsgHandler` 的 `handle()` SHALL 只做解析与投递具名 `Runnable` 命令，13 个 `rankingService` / `userService` / `userStatusService` 就地调用点与 3 处身份解析读点 SHALL 全部在 owner 线程内执行；`commandSink.accept(new XxxCommand(` 形态与 `CentralRuntimeBootstrap` 接线 SHALL 保持；`scripts/ci/thread_ownership_allowlist.txt` SHALL 由 51 条销为 46 条且 5 个条目 SHALL NOT 回添。SHALL NOT 在同 owner 线程内绕行命令通道，SHALL NOT 新增 DI 构造点。

#### Scenario: S2 命令化与销项 SHALL 可判定且回退为真红

- **WHEN** 扫描 3 个 handler 的 `handle`、新增与既有的具名命令类、窄接口与 bootstrap 接线，并复核基线文件
- **THEN** 连接线程 SHALL 零就地 service 调用，`resolveUserIdByNsid` SHALL 只出现在命令体内，`CentralActorExecutor` / `ActorCommandSink` 骨架 SHALL 零改动，线程归属基线 SHALL 为 46 条且 16 条框架合法边界 SHALL 保持登记
- **AND THEN** 恢复任一就地调用或回添销掉的基线条目 SHALL 令 `CentralRegistryContainerDemotionContractTest#s2_connectionThreadWritesShallGoThroughCommands` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态

本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态、5 个 `.proto` 与既有引导语义锁的路由/发号断言 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化

- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 46 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `CentralRegistryContainerDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
