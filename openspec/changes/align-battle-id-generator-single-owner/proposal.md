# Proposal：收敛 battleId 发号器的进程级契约与单线程归属

## Why

`central-server/.../battle/BattleIdGenerator.java` 是 A7 全局唯一 battleId 发号点：
`CentralRuntimeBootstrap.java:219` 只 `new` 一次并注入 `MatchmakingService` /
`BattleManager` / `BattleReconciliationService` 三处。2026-11-27 只读核查发现两个偏差：

1. **未声明作用域契约**：该类 `implements` 为空，按 `BattleSession拆分开发规则.md` §4.2
   与 `禁止手写进程级单例.md` §6，进程级业务单例 SHALL 恰好实现三套作用域契约之一。
   它没被 `check_di_contract_coverage.py` 拦住，不是因为合规，而是门禁漏检：
   脚本只识别 `@Provides` / `@BindsInstance` / `*Seed` 字段 / `@Inject` 构造器四类
   Dagger 锚点，而本类是手写 `new` 装配 → 实测 `NOT_A_POINT`（88 个构造点里没有它）。
   同类手写 `new` 的 `SceneServerRegistry` / `HeroOwnershipService` /
   `BattleReconciliationService` 也是 `NOT_A_POINT`。
2. **`AtomicLong` 没有真实并发来源**：`BattleIdGenerator.java:19` 的原子字段与 `:36-43`
   的 CAS 循环，实证所有生产写都收口到同一条全局 actor 虚拟线程（`next()` 在
   `UpdateMatchMgrTask` 的 100ms 周期任务，`raiseTo()` 经 `SyncAllBattleInfoCommand`
   → `ActorCommandSink` → `globalActor.submit`）。C++ 原件是 `++m_un64MaxBattleID`
   （`CSBattleMgr.h:41`）无锁、CS 主线程串行，Java 全局 actor 正是等价物。按 A6
   完整复刻，这层原子保护属于 Java 自造的额外并发兜底。

## What Changes

- `BattleIdGenerator` 实现 `ProcessService`（用户 2026-11-27 裁定），并把 `AtomicLong`
  降级为普通 `long`：`next()` 前自增、`raiseTo()` 取大值、`current()` 直读。
- 在 `CentralSingletonModule` 增加 `@Provides` 转发**同一实例**（经既有
  `provideBattleManager(seed)` 取得 bootstrap 构造的 `BattleManager`，再取其发号器），
  使覆盖率门禁能静态捕获该类为 compliant；SHALL NOT 新增第二套发号器，SHALL NOT
  把文件加进 `di_contract_allowlist.txt`。
- 把「发号入口 SHALL 收口到全局 actor 单线程」固化进 spec delta 与语义锁测试；
  `BattleIdGeneratorTest` 的并发用例改为单线程严格递增（去掉线程池依赖）。
- 门禁盲区中**其它**手写 `new` 对象（`SceneServerRegistry` / `HeroOwnershipService` /
  `BattleReconciliationService`）不在本 change 扩范围，按「不静默扩范围」另开 change 登记。

## Capabilities

### New Capabilities

- `battle-id-single-owner`：定义中央服 battleId 发号器的单线程归属、进程级契约与
  DI 图覆盖要求（S1/S2/S3）。

### Modified Capabilities

无。

## Impact

- 代码：`central-server` 的 `battle/BattleIdGenerator.java`、`battle/BattleManager.java`、
  `di/CentralSingletonModule.java`；测试 `battle/BattleIdGeneratorTest.java` 与新增
  `battle/BattleIdGeneratorContractTest.java`。
- 结构变更：`implements` 新增（P6）、字段类型 `AtomicLong` → `long`（P1）、方法体改写（P1）、
  新增 getter 与 `@Provides`（P1）。按 `JVM热更友好编码规范` SHALL 走停服更新，
  SHALL NOT 走热更 patch。
- 风险：降级后若未来引导战 CS 建战入口绕过全局 actor 直调 `next()`，普通 `long`
  会发出重复 battleId（跨进程主键）。该约束由 spec delta + 语义锁长期锁定，
  留【待确认】段落，须由真机联调与后续入口设计复核。
- 无 C++ / Unity 源码改动；不涉及协议线格式（A8）。
