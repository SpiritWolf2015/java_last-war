# Design：收敛 battleId 发号器的进程级契约与单线程归属

## 定位

本 change 由 2026-11-27 对 `BattleIdGenerator` 的只读核查派生：用户判定该类是进程级
单例却未实现作用域契约、且 `AtomicLong` 的并发保护没有真实并发来源，裁定「接口取
`ProcessService`，`AtomicLong` 一并降级」。按「不静默扩范围」只收敛发号器本身，门禁
盲区里其它手写 `new` 对象另开 change 登记。

## 实证结论（2026-11-27，只读）

1. **进程级单例、单点发号（A7）**：`CentralRuntimeBootstrap.java:219` 只
   `new BattleIdGenerator()` 一次，注入 `BattleManager.java:82`、
   `MatchmakingService.java:95`、`BattleReconciliationService.java:40` 三处；
   `CentralBattleChainWiringTest#battleIdGeneratorShallBeShared` 已用 `assertSame` 锁定。
2. **门禁漏检而非合规**：`scripts/ci/check_di_contract_coverage.py:96-137` 的
   `collect_points` 只识别 `@Provides` 返回类型 / `@BindsInstance` / `*Seed` 的
   `private final` 字段 / `@Inject` 构造器。实测 88 个构造点里 `BattleIdGenerator`
   为 `NOT_A_POINT`；`BattleManager` 因 `CentralSingletonModule.provideBattleManager`
   + `CentralProcessSingletonSeed` 字段被捕获且 `implements ProcessService`（compliant），
   `MatchMgr` 因 `@Inject` 构造器被捕获、未实现契约 → 登记在
   `di_contract_allowlist.txt:10`。`SceneServerRegistry` / `HeroOwnershipService` /
   `BattleReconciliationService` 同为 `NOT_A_POINT`。
3. **图确实被使用**：`CentralProcessGraphEntry.initializeGraph():122-128` 构造
   `CentralProcessSingletonSeed` 并 `DaggerCentralRootComponent.builder()...build()`，
   `CentralSingletonModule` 是「转发 seed 具名字段」的既有模式（`provideConfig` /
   `provideServerConnectionManager` / `provideMatchmakingService` / `provideBattleManager`）。
4. **所有生产写收口全局 actor 单线程**：
   - `next()` → `MatchmakingService.java:378` ← `onBattleMatched:319` ← `MatchRoomNomal` /
     `MatchListVsAI` ← `updateMatchMgr:116` ← `UpdateMatchMgrTask`（`CentralProcessGraphEntry:131`
     的 100ms `registerPeriodicTask`）。
   - `raiseTo()` → `BattleReconciliationService.java:55` ← `SyncAllBattleInfoCommand.java:40`
     ← `SyncAllBattleInfoHandler` → `ActorCommandSink.java:19` → `globalActor.submit`；
     `SyncAllBattleInfoCommand.java:8-11` 注释明确「SHALL 在全局 actor 线程内完成」。
   - `ProcessGlobalActorRuntime.java:99` 只起一条 `GlobalActorLoopTask` 虚拟线程，
     `:131-142` 串行 poll 命令 + tick。
   - `current()` 只有测试调用；`BattleManager.java:107` 的另一个 `next()` 目前无生产
     调用点（引导战 CS 入口是后续 change）。
5. **C++ 依据**：`CSBattleMgr.h:41` `GenerateBattleID() = ++m_un64MaxBattleID`、
   `CSBattleMgr.cpp:21` 初值 0，CS 主线程串行、无原子/锁。Java 全局 actor 是等价物。
   `check_battle_no_lock.py:29` 的 `SCENE_REL` 只扫 `scene-server`，本类不受该门禁约束。

## 决策

**D1 · 作用域契约取 `ProcessService`（用户裁定）**：`BattleIdGenerator` SHALL
`implements ProcessService` 且只实现这一个契约。它是进程级发号编排（§4.2 表
「非 tick 业务编排」），不是纯数据载体，故 SHALL NOT 用 `ProcessPojo`（§4.1.1
要求无任何手写方法）。加契约后 `*LayerContractTest` 的「声明即纳入」形态校验生效。

**D2 · `AtomicLong` 降级为普通 `long`**：`next()` → `++maxBattleId`、
`raiseTo()` → `maxBattleId = Math.max(maxBattleId, candidate)`、`current()` →
`return maxBattleId`。删除 CAS 循环与 `java.util.concurrent.atomic` import。
Javadoc 显式写明「SHALL 由全局 actor 单线程独占调用，SHALL NOT 引入并发保护」，
把 D4 的归属约束写进源码。

**D3 · 用 `@Provides` 让覆盖率门禁捕获，SHALL NOT 扩 allowlist**：在
`CentralSingletonModule` 增加 `provideBattleIdGenerator(BattleManager)`，返回
`battleManager.getBattleIdGenerator()`。Dagger 解析 `BattleManager` 参数走既有
`provideBattleManager(seed)` → `seed.getBattleManager()`，即 bootstrap 构造的那个
实例，其 `battleIdGenerator` 已由 `configure(...)` 注入 → **同一实例，不产生第二套
发号器**，与 `CentralBattleChainWiringTest` 的三处共享断言一致。为转发在
`BattleManager` 增加 public getter，Javadoc 注明「供编译期 DI 图转发，SHALL NOT
用于业务取号」。构造点所在文件 `di/CentralSingletonModule.java` 不含 `/battle/`，
覆盖率脚本判 `scope=process`，与 `ProcessService` 一致 → compliant。
SHALL NOT 修改 `check_di_contract_coverage.py` 判据、SHALL NOT 向
`di_contract_allowlist.txt` 新增条目。

**D4 · 归属约束固化 + 测试同步**：spec delta 的 S1/S2/S3 由
`BattleIdGeneratorContractTest` 逐条锁定（源码无并发 API、`implements ProcessService`、
`@Provides` 存在、三处共享）。`BattleIdGeneratorTest` 的
`concurrentNextProducesUniqueIds`（8 线程 × 200）改为单线程「连续发号严格递增且无
重复」；`BattleReconciliationServiceTest` 的 `current()` 断言保持不变。

**D5 · 门禁盲区另开 change 登记**：`SceneServerRegistry` / `HeroOwnershipService` /
`BattleReconciliationService` 等手写 `new` 对象仍 `NOT_A_POINT`。修脚本会牵连一批
对象、超出本 change 范围，按「不静默扩范围 / 越界发现另开 change」登记，不在本轮
改动 `check_di_contract_coverage.py` 或补它们的契约。

## Architecture Principles Compliance

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 满足：发号器只保留计数与取号，不改职责。 |
| 2 | OCP | 满足：方法签名不变，只改实现与声明。 |
| 3 | LSP | 不适用，无继承体系新增。 |
| 4 | DIP | 满足：`@Provides` 依赖既有 `BattleManager` 绑定，SHALL NOT 容器反查。 |
| 5 | ISP | 满足：`ProcessService` 为空标记接口。 |
| 6 | LoD | 满足：图转发只经一层既有绑定。 |
| 7 | CARP | 满足：组合复用既有 seed 转发。 |
| 8 | A1 BattleSession 边界 | 不涉及，改动限于 central-server。 |
| 9 | A2 单例 / 无 Spring | 满足：SHALL NOT 引入 `getInstance()` / Spring 注解 / 第二套装配入口。 |
| 10 | A3 虚拟线程 | 满足：不新起线程，复用既有全局 actor。 |
| 11 | A4 无静默降级 | 满足：删掉的是多余的并发兜底，不是业务降级。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 完整移植 / 无死代码 | 满足：对齐 C++ 单线程 `++`，删 Java 自造原子保护；`@Provides` 为既有转发模式，非死代码。 |
| 14 | A7 battle 内 ID | 满足：单点发号保持，三处共享同一实例不变。 |
| 15 | A8 线格式 | 不涉及，SHALL NOT 改动协议字段。 |
| 16 | A9 外部源码只读 | 满足：C++ 只作只读引用，绝对路径。 |
| 17 | A10 一文件一主体 / 禁 lambda | 满足：新增测试独立文件，SHALL NOT 用 lambda / 匿名类 / enum-switch。 |
| 18 | A10 P1/P5/P6 结构变更 | 登记：`implements`（P6）、字段类型（P1）、新增 getter/`@Provides`（P1），SHALL 按停服更新发布，SHALL NOT 走热更 patch。 |

## 【待确认】

- 未来「引导战 CS 建战入口」（记为后续 change）若绕过全局 actor 从连接虚拟线程
  直调 `next()`，普通 `long` 会发出重复 battleId。该入口当前不存在、无法真机实证，
  SHALL NOT 写成「已验证安全」；须在后续 change 中把「所有发号入口 SHALL 收口到
  全局 actor」作为前置条件复核。

- 2026-11-28 销项订正（只增不改）：后续 change `port-cs-guide-battle-creation-entry`
  已补齐引导战 CS 建战入口，并用
  `GuideBattleEntryContractTest#s2_nextShallOnlyReachGlobalActorPaths` 把「所有发号入口
  SHALL 收口全局 actor」转成全库源码扫描 + 真红语义锁。本条【待确认】的前提「该入口
  当前不存在」已不成立，予以销项；真机联调仍由该 change 3.1 保留【待确认】。

## 文档沉淀声明

本 change 为纯工程化 / 重构（作用域契约、并发保护降级、DI 图覆盖），不产生新的
C++ 语义移植结论；按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节不适用按
server token 回写知识库，SHALL 在归档说明里注明「无 C++ 语义变更，不同步对应
服务器知识库」。
