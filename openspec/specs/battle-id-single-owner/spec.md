# battle-id-single-owner Specification

## Purpose

定义中央服 battleId 发号器的单线程归属与进程级契约：发号器 SHALL 只由全局 actor 单线程驱动、SHALL NOT 引入并发保护 API，且 SHALL 声明进程级 service 契约并被编译期 DI 图构造点覆盖，使 A7 单点发号在装配与线程两个维度都可判定。

## Requirements

### Requirement: battleId 发号器 SHALL 由全局 actor 单线程独占并声明 ProcessService

中央服全局唯一 battleId 发号器 SHALL 实现 `ProcessService` 且 SHALL NOT 出现 `Atomic*` / `synchronized` / `volatile` / 显式锁；发号状态 SHALL 保存为普通 `long` 字段，`next()` / `raiseTo()` / `current()` SHALL 只在该字段上做前自增 / 取大值 / 读取；所有生产调用点 SHALL 收口到全局 actor 单线程，且发号器 SHALL 由编译期 DI 图的 `@Provides` 构造点覆盖而非 allowlist 放行。

#### Scenario: S1 发号器 SHALL 声明进程级契约并被 DI 图构造点覆盖

- **WHEN** 检查 `BattleIdGenerator.java` 与 `CentralSingletonModule.java` 源码，并运行 `check_di_contract_coverage.py`
- **THEN** `BattleIdGenerator` SHALL 恰好实现 `ProcessService`，`CentralSingletonModule` SHALL 提供 `BattleIdGenerator` 的 `@Provides`，覆盖率门禁 SHALL 把发号器判为 compliant（非 allowlist 条目），且三处注入 SHALL 共享同一实例

#### Scenario: S2 发号器 SHALL NOT 引入并发保护 API

- **WHEN** 检查 `BattleIdGenerator.java` 源码
- **THEN** SHALL NOT 出现 `AtomicLong` / `Atomic*` / `synchronized` / `volatile` / `ReentrantLock`，`raiseTo` SHALL NOT 含 CAS 循环，且 `next()` SHALL 返回严格递增、`raiseTo` SHALL 只升不降

#### Scenario: S3 真红拒绝契约与单线程归属回退

- **WHEN** 删除 `implements ProcessService`、恢复 `AtomicLong` 字段、或删除 `@Provides provideBattleIdGenerator`
- **THEN** `BattleIdGeneratorContractTest` 对应验收项 SHALL FAIL，恢复后 SHALL GREEN
