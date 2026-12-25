# auth-service-container-ownership Specification

## Purpose

把「`AuthService` 的 4 个缓存容器与 1 个用户 ID 序列由登录服全局 actor 线程独占、零并发容器与原子类、ID 起点与递增方向等价、线程归属基线只减不增销 1 条」固化为可判定的行为契约，并锁定收口后对外 API 与门禁判据等价。

## Requirements

### Requirement: AuthService 运行态 SHALL 零并发容器与原子类且由 owner 线程独占

`AuthService` 的 `userCache` / `emailToUsername` / `loginSessions` / `resetRequests` SHALL 为普通 `HashMap`，`userIdGenerator` SHALL 为普通 `long` 且起点为 100000、经前置递增产生首个 100001；SHALL NOT 出现 `ConcurrentHashMap` / `AtomicLong` / `AtomicInteger` 或任何可见性修饰；读写 SHALL 只发生在登录服全局 actor 线程或启动期单线程。

#### Scenario: S1 形态与语义 SHALL 由定向测试与语义锁共同锁定

- **WHEN** 扫描 `AuthService.java` 的字段声明与 `import`、复核 `AuthServiceTest` / `AuthServiceResetFlowTest` 与登录服定向测试
- **THEN** 4 字段 SHALL 初始化为 `new HashMap<>()`、`userIdGenerator` SHALL 为 `long` 且 2 处前置递增在位，对外 API 与日志键 SHALL 逐字保留，示例用户数与 ID 序列 SHALL 与降级前一致
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添基线条目 SHALL 令 `AuthServiceContainerDemotionContractTest#s1_authServiceShallHoldNoConcurrentContainersAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: AuthService 调用点 SHALL 保持在 owner 线程且基线只减不增销 1 条

7 个 `authService.*` 调用点 SHALL 只出现在 5 个 handler 的 `handleInOwnerThread`，`authService.init()` SHALL 只在 `LoginRuntimeBootstrap.start()` 启动期调用；5 个 `handle()` SHALL 只投递 `LoginAuthCommand`；`scripts/ci/thread_ownership_allowlist.txt` SHALL 由 52 条销为 51 条且 `AuthService.java` 条目 SHALL NOT 回添。SHALL NOT 新增命令类、窄接口或 DI 构造点。

#### Scenario: S2 单 owner 形态与销项 SHALL 可判定且回退为真红

- **WHEN** 扫描登录服 5 个 handler 的 `handle` 与 `handleInOwnerThread`、`LoginRuntimeBootstrap` 启动期接线，并复核基线文件
- **THEN** 连接线程 SHALL 零就地 `authService` 调用，每个 handler SHALL 投递 `LoginAuthCommand`，`LoginGlobalActorRuntime` SHALL 保持图内单例，线程归属基线 SHALL 为 51 条且 16 条框架合法边界 SHALL 保持登记
- **AND THEN** 恢复任一就地调用或回添销掉的基线条目 SHALL 令 `AuthServiceContainerDemotionContractTest#s2_writesShallStayInOwnerThread` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态

本次降级 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化

- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 51 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `AuthServiceContainerDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
