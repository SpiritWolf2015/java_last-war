# common-startup-registry-demotion Specification

## Purpose

把「3 张装配期注册表由普通 HashMap 持有、写只发生在启动装配期、线程归属基线只减不增销 3 条」固化为可判定的行为契约，并锁定收口后对外 API、注册表分表语义与门禁判据等价。

## Requirements

### Requirement: 3 张装配期注册表 SHALL 由普通 HashMap 持有且零并发保护
`ThreadedMessageRouter` / `MessageDeserializerRegistry` / `ServiceInstance` 的注册表与嵌套表 SHALL 为普通 `HashMap`，SHALL NOT 出现 `ConcurrentHashMap` 或 `putIfAbsent`；对外 API 与日志键 SHALL 逐字保留。

#### Scenario: S1 容器形态与注册语义 SHALL 由定向测试与语义锁共同锁定
- **WHEN** 扫描 3 个文件的字段 / 局部变量声明与 `import`、复核 `register` 与 `addMetadata` 的装配期写路径，并跑 `MessageDeserializerScannerTest` 等定向测试
- **THEN** 3 个文件 SHALL 零 `ConcurrentHashMap` / `putIfAbsent`，静态注册表的模块表 SHALL 以 `get` + `put` 建表
- **AND THEN** 把任一字段改回 `ConcurrentHashMap` 或回添基线条目 SHALL 令 `CommonStartupRegistryDemotionContractTest#s1_registriesShallBePlainHashMapsAndBaselineShrunk` FAIL，字节级恢复后 GREEN

### Requirement: 注册表写入 SHALL 只发生在启动装配期
3 张表的写方法（`register` / `addMetadata` / `setMetadata`）SHALL 只在启动扫描、注册或实例发布前被调用；运行期 SHALL 只读，SHALL NOT 新增运行期写入口、SHALL NOT 改动扫描顺序或 DI 构造点。

#### Scenario: S2 写路径与发布时序 SHALL 可判定且回退为真红
- **WHEN** 复核 `VirtualThreadNettyServer` 的 Nacos 注册时序与 `ServiceInstance.getMetadata()` 的读侧调用，并跑 common 全量测试
- **THEN** 写入均在对应实例发布 / 网络监听之前完成，`MessageDeserializerRegistry.register` 生产零调用，DI 覆盖点 SHALL 保持 283
- **AND THEN** 恢复任一 `putIfAbsent` 或在发布后新增写入口 SHALL 令 `CommonStartupRegistryDemotionContractTest#s2_writesShallStayInStartupAssembly` FAIL，字节级恢复后 GREEN

### Requirement: 门禁判据与其余基线 SHALL 保持只减不增形态
本次收口 SHALL NOT 改动任何 CI 门禁判据，SHALL NOT 抬高跨线程投递调用点计数、SHALL NOT 抬高跨契约族依赖计数、SHALL NOT 追加或抬高除销项外的基线条目；其余登记文件容器形态 SHALL 保持不变。

#### Scenario: S3 门禁与基线 SHALL 逐项复核为零变化
- **WHEN** 跑 `python scripts/ci/check_all.py` 全 14 步并复核 `check_thread_ownership_no_lock.py` 判据字符串、`cross_thread_dispatch_allowlist.txt`、`cross_scope_dependency_allowlist.txt`
- **THEN** 第 3 / 4 / 5 / 11 / 12 / 13 / 14 步 SHALL 全绿，线程归属基线 SHALL 为 59 条、投递基线 SHALL 为 8 条、J10 中 `BattleService|6|0|` SHALL 保持 6、DI 覆盖点 SHALL 保持 283、`refs` SHALL 保持 155
- **AND THEN** 往任一基线追加条目或改空判据字符串 SHALL 令 `CommonStartupRegistryDemotionContractTest#s3_gatesAndBaselinesShallStayIntact` FAIL，字节级恢复后 GREEN；`CrossThreadDispatchContractTest` / `CrossScopeDependencyContractTest` SHALL 保持全绿
