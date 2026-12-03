# 设计：先解环再搬实现——战斗上下文窄接口的实现归属

## Context

`BattleSession` 是编译期 Dagger 图里唯一同时实现 14 个能力域窄接口的对象。2026-11-05
`refactor-battle-object-graph-composition` 把装配职责搬进 `BattleAssembler` /
`BattleSessionModule`，并实测「现状图 224 个环 100% 经过 `BattleSession`；移除所有指向
`BattleSession` 的边后 0 个环」。当时 service 已改为依赖**窄接口**而不是具体根类，
所以图里不再有 `BattleSession` 节点——环被消掉了，但**窄接口的唯一实现仍然是它**：
Dagger 把 `BattleUnitLookup` / `BattleNotifyGateway` / … 全都绑定到同一个 `BattleSession`
实例。这正是它如今 326 方法 / 3047 行的结构成因。

因此本 change 不是「把 335 个方法搬走」的文本搬运，而是**改变绑定拓扑**：让每个窄接口
有独立的实现承载者，同时保证这些承载者不重新把环带回来。

## D1 现状实测（2026-11-29，全库 `src/main/java`）

| 项 | 实测值 | 证据 / 口径 |
|---|---|---|
| `BattleSession` | 3047 行 / 2015 有效行 / 69 字段 / 326 方法 | `BattleSession.java:118-122` 的 implements 列表；有效行剔除注释与空行 |
| 实现的窄接口 | **14 个**，共 119 个方法声明 | `battle/world/*Access|Lookup|Gateway|View` |
| 未标 `@Override` 的 facade 方法 | 236 个，其中 206 个被其它生产文件调用 | `BattleSession.java` 全量方法签名扫描 |
| 聚合契约 | `BattleContextView extends` **13 个**窄接口，自身 0 方法 | `battle/world/BattleContextView.java:11-15` |
| 依赖窄接口的 service 构造器 | **30 个** | `BattleAssembler.java:144-196` 与各 service 构造器签名 |
| 依赖 `BattleContextView` 的运行时对象 | **7 个**（`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` / `PassiveSkillInstance` 相关） | 构造器参数类型扫描 |
| `BattleSession` 具体类型引用 | 102 文件 / 259 处（54 import + 205 真实类型使用） | 去注释 + 词边界，排除 `GuideBattleSession` 等复合类名 |
| 窄接口引用 | 约 590 处 / 约 200 文件 | 17 个接口（含 3 个聚合继承项）出现次数 |
| 窄接口实现方法体 | 抽查 45 个 `@Override` **全部为薄转发**（`combatService` / `movementService` …） | `BattleSession.java` `@Override` 方法体抽样 |
| 存量规模违规 | 1 类（`BattleSession` 2015）+ 2 方法（`createSchema` 236 / `doSightDiff` 220） | `check_java_size.py --all`，已由 `java_size_allowlist.txt` 登记 |

## D2 环的两个来源（精确化上一轮的「14 个实现类互相调用」）

上一轮表述「14 个实现类之间必然互相调用」不够精确。实测后真正的环是两条：

**环 A · 实现 → service → 窄接口 → 实现。**
`BattleAssembler.java:155-186` 里 `new BattleEffectManager(session)`、
`new PassiveSkillManager(session, session, session, session)`、
`new BattleSpawnSystem(session, session, …)` 等 30 个 service 的构造参数都是 `session`
（按窄接口声明）；而 `BattleSession` 里对应窄接口的方法体又转发到这些 service 或
`BattleUnitCombatService` / `BattleUnitMovementService`。若把实现直接拆成 14 个类并保留
「转发到 service」，Dagger 解析 `BattleNotifyGatewayImpl → BattleNotifyService →
BattlePlayerLookup → BattlePlayerLookupImpl → …` 时必然回到某个已依赖窄接口的 service，
编译期报 `[Dagger/DependencyCycle]`。

**环 B · 聚合契约与运行时对象。**
`BattleContextView` 继承 13 个窄接口，是运行时动态对象（`GameUnit.getSession()` 返回类型）
与 `BattleUnitFactory` 的唯一句柄。若拆开实现，就得有一个对象同时实现 13 个接口；它必然
依赖 13 个实现者，而 `BattleUnitFactory` / `SightSystem`（构造器含 `BattleContextView`）
又依赖它 → 工厂与聚合实现者互相等待。这一条与 A 无关，是独立的第二个环源。

**结论**：解环的关键不是减少实现类数量，而是让窄接口的实现者**只依赖不反向依赖它们的
叶子对象**（状态容器 / 注册表 / 配置管理器 / 出站通道），并把聚合契约从「需要单一实现者」
改成「按能力分别注入」或「无状态纯委托门面」。

## D3 解环方案：抽一层能力底座（对齐 2026-11-05 D3）

2026-11-05 用 `BattleThreadContext` / `BattleTickDispatcher` / `BattleLifecycleState`
三个对象消环：让原本互相回调的类都改为依赖这三个**不反向依赖任何 service** 的对象。
本 change 复用同一手法，分三层：

| 层 | 内容 | 允许依赖 | 禁止依赖 |
|---|---|---|---|
| L0 能力底座 | 若干 per-battle 承载对象，按能力域分组实现 14 个窄接口 | 叶子状态：`UnitRegistry` / `PlayerRegistry` / `BattleRuntimeContext` / 各 `*ConfigManager` / `BattleOutbound` / `BattleUnicastOutbound` / `BattleThreadContext` | 任何 `battle/system/*Service`、`*TickSystem`、`*AppService`、工厂、其它能力底座 |
| L1 service | 现有 30 个 service 与 6 个 tick 系统 | L0 提供的窄接口（经构造器注入）、彼此之间保持现有 DAG | 不得反向被 L0 依赖 |
| L2 门面 | `BattleSession` / `GuideBattleSession` | L0 窄接口 + 线程门禁 + 装配结果 | 不得承载业务算法 |

L0 的实现方法体 SHALL 直接读 / 写 L0 叶子对象（例如单位查询走 `UnitRegistry`、通知走
出站通道、配置查询走 `*ConfigManager`），SHALL NOT 转发到 L1 service。这样 L0 → 叶子、
L1 → L0（接口）、L2 → L0（接口）都是单向边，图为 DAG。

`BattleContextView` 的处理按 D4 阶段 C 单独推进：优先让 7 个运行时对象改为按实际需要
声明 1-2 个窄接口（工厂分别注入）；确需一次性取得全部能力的调用方，保留一个**无运行态
字段、只做单行委托**的聚合门面，且 SHALL NOT 被 L0 实现者反向依赖。

## D4 分阶段（先解环，再搬实现）

- **阶段 A（解环，先做）**：建 L0 承载对象与 Dagger 绑定，验证编译期图为 DAG、0 环。
  此阶段**不动** `BattleSession` 的任何方法体，窄接口仍可由它实现或双绑定过渡，
  但 L0 对象必须已存在且无反向依赖。验收：`mvn -pl scene-server -am clean compile` 成功，
  `BattleDiSmokeTest` 与 `BattleConcurrentLifecycleTest` 通过。
- **阶段 B（搬实现）**：按能力域分批把窄接口实现从 `BattleSession` 迁到 L0，
  `BattleSession` 对应方法改为单行委托；每批跑定向回归，禁止一次性全量迁移。
- **阶段 C（收窄聚合契约）**：7 个运行时对象改为按能力分别注入；聚合契约退化或删除。
- **阶段 D（继承链）**：`GuideBattleSession` 的 override 与 guide 专属能力随 L0 归属同步
  处理，`supportsGuideBattleSpecialization()` / `enableGuideBattleEventRule()` 语义不变。
- **阶段 E（facade 收敛与验收）**：`BattleSession` 只留线程边界、系统装配、phase 编排与
  对外 API facade；核对有效行数是否降到规模规范阈值以内，更新 `java_size_allowlist.txt`
  的 `class:` 条目（拆分完成后由 `STALE` 强制销项），跑全套门禁与全量测试。

阶段 A 未完成前 SHALL NOT 开始阶段 B；这是本 change 的硬顺序约束。

## D5 `GuideBattleSession` 与测试入口

`GuideBattleSession extends BattleSession`，`BattleSessionModule.provideBattleSession()`
按 `SceneBattleType.GUIDE1` 分支创建它并 `attachServices()`。拆分时：
- 阶段 B 每批迁移都要同时复核子类 override，避免父类方法改委托后子类语义漂移；
- 测试侧统一入口 `BattleSessions`（2026-11-05 6.1 收口 206 处直接构造）保持不变，
  新增 / 修改的 L0 对象由 `BattleAssembler` 在 `attachServices()` 之前构造完成；
- `BattleConcurrentLifecycleTest` 的多场战斗对象图隔离断言 SHALL 扩展覆盖 L0 对象
  （跨场互不共享、同场复用同一 `@BattleScope` 实例）。

## D7 阶段 A 第一批实证订正：编译期图的真实边界

本轮执行阶段 A 时实测推翻了 D2 的一处前提，记录如下（**订正，不是新增设计**）：

- `BattleComponent` 原本只暴露 `BattleSession` 与 `BattleMessageRouter`；
  `BattleSessionModule.provideBattleSession()` 内部手工 `new BattleAssembler(...)`，
  后者手工 `new` 了 36 个 service / system；14 个窄接口在 `battle/di/` 里
  **零 `@Binds` / `@Provides` 绑定**。
- 因此 D2 里「Dagger 解析时必然回到依赖窄接口的 service，编译期报
  `[Dagger/DependencyCycle]`」的前提不成立：**service 与窄接口实现都不在编译期图里**，
  图里只有 `BattleSession` 一个战斗级节点。原 tasks 2.3 的真红方式会得到假绿。
- 订正后的阶段 A 第一批先把**环的两端真正放进图**：
  1. 解开 `BattleIdSupplier → BattleSession`（改为依赖 `BattleSeed`），
     这是叶子对象对根对象的唯一反向引用；
  2. 新建 `BattleContextModule`：`@Provides` 提供 `BattleEffectFactory` /
     `BattleSkillFactory` / `UnitRegistry`，并把 `BattleUnitLookup` 绑定到
     `UnitRegistry`（L0 权威实现，14 个窄接口里仅 2 个有现成实现者）；
  3. `BattleComponent` 增加 `BattleContextModule` 与 `BattleUnitLookup unitLookup()` 出口；
  4. `BattleSessionModule.provideBattleSession` 显式接收 `UnitRegistry` 并传给
     `BattleAssembler`，运行时装配不再自行 new 它。全程未修改 `BattleSession` 方法体。
- **0 环证据**：`mvn -pl scene-server -am clean compile -DskipTests` 成功。
- **真红证据**：临时给 `provideUnitRegistry` 加 `BattleSession session` 参数，
  编译立即失败并报
  `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession → provideUnitRegistry →
  UnitRegistry → provideBattleSession → BattleSession`；恢复参数后重新编译通过。
  这证明「编译期零环验证」在本工程真实有效，且 L0 承载者 SHALL NOT 反向依赖根对象。
- **第二批（本轮）**：把 `BattlePlayerRuntimeService`（30 个 service 之一）由图提供，
  `BattlePlayerLookup` 绑定到 `service.getPlayerRegistry()`，`BattleComponent` 增加
  `playerLookup()` 出口；`BattleSessionModule.provideBattleSession` 显式接收该 service
  并传给 `BattleAssembler`，运行时不再自行 new。这样窄接口与 service 都成为编译期图的
  真实节点，且绑定返回与运行时用的是同一份 `PlayerRegistry`，不产生状态分裂。
  0 环证据：`mvn -pl scene-server -am clean compile -DskipTests` 成功；
  真红证据：给 `providePlayerRuntimeService` 加 `BattleSession session` 参数，编译报
  `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession →
  BattlePlayerRuntimeService → BattleSession`（exit=1），恢复后重新编译通过。
- **第三批（本轮）**：`BattleConfigLookup`（10 个方法全是进程级配置只读访问）绑定到新建的
  L0 承载者 `BattleConfigLookupImpl`（Lombok `@Getter`、零手写方法、
  `implements InBattleService`），它只依赖 `ProcessSingletonModule` 已提供的 10 个配置
  管理器，无战斗运行态、无状态分裂。`BattleComponent` 增加 `configLookup()` 出口；
  同时把 `BattleSessionModule.provideBattleSession` 的 10 个具体配置参数收敛为
  `BattleConfigLookup` 一个窄接口依赖，`BattleAssembler` 从该接口取配置——
  这样根对象与 L0 之间形成真实的编译期边，也减少 provider 参数膨胀。
  0 环证据：`mvn -pl scene-server -am clean compile -DskipTests` 成功；
  真红证据：给 `provideConfigLookup` 加 `BattleSession session` 参数，编译报
  `[Dagger/DependencyCycle] Found a dependency cycle: BattleSession →
  BattleConfigLookup → BattleSession`（exit=1），恢复后重新编译通过。
- **第四批（本轮）**：抽取运行态共享容器 `battle/model/BattleRuntimeState.java`
  （`implements InBattlePojo`，Lombok `@Getter` / `@Setter`，源码零手写方法），承接
  `BattleSession` 上的 `battleInfo` / `mapId` / `creationTime` /
  `currentBattleTimeMillis` 四个运行态字段；由 `BattleContextModule.provideRuntimeState()`
  以 `@BattleScope` 提供，`BattleComponent` 增加 `runtimeState()` 出口，
  `BattleSessionModule.provideBattleSession` 显式接收并传入 `BattleAssembler`。
  根对象与后续 L0 承载者持有同一实例，SHALL NOT 出现两份状态。
  `BattleSession` 删除四个字段、改持 `runtimeState`，全部 getter/setter 单行委托到容器，
  且 `setCurrentBattleTimeMillis` 保留 `Math.max(0L, ...)` 归一化语义，
  双创建时间 getter（`getCreationTime` / `getCreateTime`）仍返回同一值。
  `BattleAssembler.forStandalone` 传 `new BattleRuntimeState()`，构造器在首次
  `attachServices` 之前赋值，`BattleSession` 构造器内不提前读运行态。
  等价性证据：新增 `BattleRuntimeStateEquivalenceTest`（5 用例：初始默认值、setter 往返、
  负数时钟归一化、跨场隔离、源码锁），定向回归 8 suites / 31 用例全绿；
  `BattleContextGraphAcyclicTest` 扩展第四批 provider 无反向依赖断言。
  0 环证据：`mvn -pl scene-server -am clean compile -DskipTests` 成功；
  真红证据：给 `provideRuntimeState` 加 `BattleSession session` 参数，编译以
  `[Dagger/DependencyCycle] Found a dependency cycle`（exit=1）失败，恢复后重新编译通过。
- **第五批（本轮）**：`BattleIdentityAccess`（9 个方法）绑定到新建的 L0 承载者
  `battle/world/BattleIdentityAccessImpl.java`（实现 `BattleIdentityAccess` 与
  `InBattleService`）。4 个方法委托第四批的 `BattleRuntimeState`，4 个方法委托
  `BattleRuntimeContext`（随机源 / objguid / 效果 ID / 随机数），`getBattleId()` 委托
  `runtimeContext.getBattleId()`（与根对象 `battleId` 同源于 `BattleSeed`，无 setter）。
  为让这 5 个方法有同一份底座，把 `BattleRuntimeContext` 由图提供：
  `BattleContextModule.provideRuntimeContext(BattleSeed seed)` 以 `@BattleScope` 创建，
  并给它补 `implements InBattleDao`（状态仓储层次，作用域 battle）以满足第 4 步
  DI 契约覆盖率门禁；`BattleSessionModule.provideBattleSession` 显式接收并传入
  `BattleAssembler`，`BattleAssembler` 不再自行 `new BattleRuntimeContext`，
  `forStandalone` 传独立实例。`BattleComponent` 增加 `runtimeContext()` /
  `identityAccess()` 出口。
  **关键：不出现两份状态**——根对象与 L0 承载者持有同一 `runtimeContext` 与
  `runtimeState`，ID 序列、随机源与运行态共用。阶段 A 仍不动 `BattleSession`
  的 9 个方法体，两条实现路径行为逐字等价。
  等价性证据：新增 `BattleIdentityAccessGraphTest`（4 用例：运行态写入互见、
  ID 序列共用同一计数器、跨场隔离、源码锁），`BattleContextGraphAcyclicTest`
  扩展第五批两个 provider 的无反向依赖断言；定向回归 11 suites / 46 用例全绿。
  0 环证据：`mvn -pl scene-server -am clean compile -DskipTests` 成功；
  真红证据：给 `provideRuntimeContext` 加 `BattleSession session` 参数，编译以
  `[Dagger/DependencyCycle] Found a dependency cycle`（exit=1）失败，恢复后重新编译通过。
  说明：真红针对 `provideRuntimeContext`（`BattleSession` 已显式依赖它）；
  `provideIdentityAccess` 尚未与根对象形成编译期边，其无反向依赖由两处静态源码锁保证。
- **第六批（本轮）**：`BattleRobotSkillMemoryAccess`（1 个方法）绑定到新建的 L0 承载者
  `battle/world/BattleRobotSkillMemoryAccessImpl.java`（实现
  `BattleRobotSkillMemoryAccess` 与 `InBattleService`），唯一方法返回 per-battle 的
  `RobotSkillMemory` 状态容器。为让根对象与 L0 持有同一实例，把 `BattleSession` 上的
  `private final RobotSkillMemory robotSkillMemory = new RobotSkillMemory()` 字段初始化器
  改为由图注入：`BattleContextModule.provideRobotSkillMemory()` 以 `@BattleScope` 创建，
  `BattleSessionModule.provideBattleSession` 显式接收并传入 `BattleAssembler`
  （`forStandalone` 传独立实例），`attachServices` 赋给根对象字段；
  `robotSkillMemoryStore()` 方法体逐字不变。`RobotSkillMemory` 已声明 `InBattleService`，
  无需补契约；其 `ConcurrentHashMap` 仍在线程归属基线里登记。
  `BattleComponent` 增加 `robotSkillMemoryAccess()` 出口。
  **关键：不出现两份状态**——机器人行为树跨节点的技能态在同一场战斗内共用一份容器。
  等价性证据：新增 `BattleRobotSkillMemoryAccessGraphTest`（3 用例：同一容器 / 同一
  `Memory` 实例 / clear 互见、跨场隔离、源码锁），`BattleContextGraphAcyclicTest`
  扩展第六批两个 provider 断言；定向回归 16 suites / 106 用例全绿，含 4 个直接调用
  `session.robotSkillMemoryStore()` 的机器人技能态测试共 57 用例。
  0 环证据：`mvn -pl scene-server -am clean compile -DskipTests` 成功；
  真红证据：给 `provideRobotSkillMemory` 加 `BattleSession session` 参数，编译以
  `[Dagger/DependencyCycle] Found a dependency cycle`（exit=1）失败，恢复后重新编译通过。
  说明：真红针对 `provideRobotSkillMemory`（`BattleSession` 已显式依赖它）；
  `provideRobotSkillMemoryAccess` 的无反向依赖由静态源码锁保证。
- 剩余批次：其余 9 个窄接口（只有 `BattleSession` 实现）与其余 service 的逐批入图，
  仍按阶段 A → B 顺序推进；前六批已完成 `BattleUnitLookup` / `BattlePlayerLookup` /
  `BattleConfigLookup` / `BattleIdentityAccess` / `BattleRobotSkillMemoryAccess`
  五组窄接口，以及 `BattleRuntimeState` / `BattleRuntimeContext` /
  `RobotSkillMemory` 三份共享 L0 底座。
  后续 L0 承载者 SHALL 依赖同一个 `@BattleScope` 容器、上下文与状态容器实例，
  SHALL NOT 自行复制字段、ID 序列或技能态。

## D8 阶段 A 收尾与阶段 B 第一批的依赖结构实证（2026-11-29）

阶段 A 六批完成后，全库实测剩余 9 个窄接口的方法集合与 `BattleSession` 实现体，结论：
**纯「入图不动方法体」的空间已耗尽**，逐批推进 SHALL 进入阶段 B（搬实现）。用户已在
本轮确认「转阶段 B」。

| 接口 | 方法数 | `BattleSession` 实现体的实际依赖 |
|---|---|---|
| `BattleOutboundGateway` / `BattleNotifyGateway` | 19 / 18 | `SightSystem`、`BattleNotifyService`（L1）；后者还直接返回 service |
| `BattleMessageGateway` | 2 | `BattleActorRuntime`（未入图，牵连 `BattleTickDispatcher` 与 6 个 tick system）、根对象私有 `processBattleMessage`、`playerMembershipService` |
| `BattleGuideAccess` | 7 | `hurtRuleService` / `spawnSystem` / `gateHelper`，且 `supportsGuideBattleSpecialization()` 被 `GuideBattleSession` 覆写（阶段 D 继承链） |
| `BattleEffectChainAccess` | 14 | `PassiveSkillManager` / `SightSystem` / `effectChainFacade` / 三个工厂 |
| `BattleLifecycleAccess` | 10 | `BattleFinishRulesService` / `spawnSystem` / combat service |
| `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` | ~40 / 12 / ~36 | 三个 combat / movement / behavior service |
| `BattleUnitSpaceLookup` | 12 | `BattleSpaceService`（其构造器又依赖 `BattleUnitSpaceLookup`）、`BattleMapNpcManager`、导航网格、`hurtRuleService` |
| `BattlePlayerIntentLookup` | 8 | `gateHelper`（`EnqueueWritePredicate(this)` / `EnqueueWriteWithResultFunction(this)` 间接持有根对象）、`HeroAiStateUtils` |

由此得到**阶段 B 的模式调整**（订正 D4 的「照旧验零环」预期，属实证订正而非新增设计）：

- 前六批的 L0 承载者只依赖已在编译期图里的叶子对象，故可由 Dagger `@Provides` 提供，
  并用「注入 `BattleSession` 反向依赖」做真红。阶段 B 的承载者必须持有 L1 service
  （由 `BattleAssembler` 手工 new、不在编译期图里），SHALL 仍由 `BattleAssembler` 装配，
  SHALL NOT 为了「入图」把整条 tick system 链硬塞进 Dagger 图。
- 每批验证改为三件套：① `mvn -pl scene-server -am clean compile` 成功（编译期图仍为
  DAG）；② 真红仍针对 `BattleContextModule` 里任一已有 L0 provider 注入 `BattleSession`
  报 `[Dagger/DependencyCycle]`，证明编译期门禁未失效（如实记录：这不是本批产生的新环）；
  ③ 行为等价性测试覆盖本批迁出的方法（返回值、异常路径、投递 / 广播时机不变）。
- `BattleSession` 对应方法改为单行委托（A1），有效行数逐批下降；阶段 E 再核对
  `java_size_allowlist.txt` 的 `class:` 基线能否 `STALE` 销项。

**阶段 B 第一批定稿：`BattleMessageGateway`**（2 个 `submitMessage` + 私有
`processBattleMessage`）。理由：方法数最少、无子类覆写、语义内聚（消息入站边界），
且 `BattleMessageRouter` 已由 `BattleComponent.battleMessageRouter()` 提供。
承载者 `BattleMessageGatewayImpl` 由 `BattleAssembler` 装配，持有 `BattleActorRuntime` /
`BattleMessageRouter` / `BattlePlayerMembershipService`（仅诊断日志）/ `battleId`（日志），
SHALL NOT 反向依赖 `BattleSession`。D3 的「L0 不转发到 L1 service」是终态目标，
阶段 B 渐进迁移中允许承载者持有 L1 service（运行时循环引用，Java 允许且非创建依赖），
但 SHALL NOT 把 service 反向注入图内 L0 provider，避免重新引入编译期环。

## D9 阶段 B 第一批实施订正与规模基线销项（2026-11-29）

第一批按 D8 定稿落地，实施中三处实证订正，并记录一个里程碑。

**订正 1 · 3 参入口必须保持自调用。** `BattleSession.submitMessage(3 参)` 原为
`return submitMessage(..., null)`，测试子类（`RobotSkillSelectionTest` 等）覆写 4 参
`submitMessage` 录制消息。首版把 3 参也改为委托到 `BattleMessageGatewayImpl`，绕过
动态分派，定向回归报 11 处「应发送 xxx」失败。恢复自调用后只有 4 参实现体迁出，
子类覆写语义逐字保留；承载者内部的 3 参重载同样是自调用。

**订正 2 · 承载者层次为 controller。** `BattleMessageRouter implements InBattleController`，
`BattleLayerContractTest.serviceDoesNotDependOnController` 禁止 `InBattleService`
实现类持有 controller 类型字段。消息入站本就是 controller 职责（入站消息入口 / 分发 /
协议适配），故承载者改声明 `InBattleController`；它依赖 `BattlePlayerMembershipService`
（service）方向正确，与 router 同层依赖不构成反向边。

**订正 3 · 框架 getter 可见性。** `BattleActorRuntime.isInBattleThread()` 原为包级，
承载者在 `battle.world` 包跨包调用不可见 → 放宽为 `public`（与 `isRunning()` /
`getMessageQueueSize()` 一致），不改语义。

**兼容桥接。** `BattleMessageConsumer`（在 `BattleSession.startBattle()` 里
`new BattleMessageConsumer(this)`）调用包级 `processBattleMessage`，故根对象保留该方法
为单行委托桥接壳（规则第 6 节），SHALL NOT 删除；实现体已全部迁到承载者。
`setBattleMessageRouter` 转发到承载者，调用方（`BattleSessionRuntimeFactory` 与 3 处
测试）零改动。

**里程碑：规模基线销项。** 第一批把 `BattleSession` 从 3040 行降到 3007 行，有效行
**1990**（< 2000），`JavaSizeContractTest.scenarioS3_repositoryPassesTheGate` 以
`STALE` 强制销项 → 删除 `java_size_allowlist.txt` 的 `class:` 条目（3 条 → 2 条）。
这提前达成了 tasks 6.2（原计划阶段 E 才做）；6.1「全部实现体迁出后只剩 facade」
仍未完成，SHALL NOT 因规模达标就宣告阶段 E 完成。

**验证**：0 环编译；真红给已有 `provideRuntimeState` 注入 `BattleSession` 报
`[Dagger/DependencyCycle]`（exit=1，恢复后 0 环，证明门禁未失效，非本批新环）；
定向 110 用例、全量 `mvn test` 1627 用例全绿；全套 12 步 `ALL CHECKS PASSED`。

## D10 阶段 B 3.2 依赖面实测（2026-11-29，本轮仅调研、不改代码）

用户要求实测 tasks 3.2 的 `BattleOutboundGateway` / `BattleNotifyGateway` 依赖面，为下一批
实施定范围。结论如下（全库脚本统计 + 逐方法核对）。

### 方法集合与实现形态

- `BattleOutboundGateway` 19 个方法；`BattleNotifyGateway extends` 它，新增约 18 个
  （按行末 `;` 精确统计为 16，跨行声明另计）；去重后两接口共 **30 个不同方法名**，
  含重载约 37 个签名。`BattleSession` 全部有 public 实现（脚本核对 `missing = NONE`）。
- 实现体**全部是薄委托、无 `gateHelper` 门禁**：门禁落在接口外的
  `updateAltarHeldNpcIcon`(1206) / `sendReconnectWorldSnapshots`(1329) 等方法。
- 全库测试源码**无子类覆写**这些网关方法（不同于第一批 `submitMessage` 的陷阱）。

### 委托目标（4 类）

| 目标 | `BattleSession` 内出现次数 | 对应方法 |
|---|---|---|
| `sightSystem`（`InBattleService`） | 13 | `sendMsgToAllWatcher` ×4、`sendMsgToWatchers` ×2、`sendMsgToWatchersByType`、`sendMsgToSelfAndOB`、`sendMsgToOB` 等 |
| `notifyService`（`InBattleService`） | 42 | 全部 `notify*` 系列、3 个 snapshot、`getNotifyService()` |
| `actionStateSyncSystem` + `skillStateSyncSystem` | 各 1 | `sendStateSnapshotToWatcher`（**委托两个 system，非单行**） |
| `unitEventBridgeService` | 3 | `createUnitBroadcastListener` |
| 出站字段 `battleOutbound` / `battleUnicastOutbound` | 2 getter + 4 处直接调用 | 见下 |

- 2 处**自调用重载**：`notifySkillModelRangeEnd(guid, uniqueId)` → 3 参、
  `notifySkillModelStartLink` 5 参 → 6 参，SHALL 保持自调用（第一批教训）。

### 关键约束 1 · 出站字段不能随接口迁走

`battleOutbound` / `battleUnicastOutbound` 除 2 个 getter 外，还在 `BattleSession` 的
4 处被直接调用（`sendToUser` ×3：1416 / 1431 / 1772；`broadcast` ×1：1834）与 5 处 null
判断（1371 / 1399 / 1423 / 1763 / 1780），这些方法**不在窄接口内**。承载者 SHALL 持有
自己那份出站引用（推荐从 `BattleSeed.getBattleOutbound()` 取，避免与
`BattleSessionRuntimeFactory:183 / 186` 的 setter 双写），根对象字段 SHALL 保留。

### 关键约束 2 · 运行时环 A（编译期不报）

约 20 个文件依赖这两个窄接口，其中构造参数 / 字段直接含 `BattleOutboundGateway` 的
L1 service 有：`SightSystem`(59)、`BattleNotifyService`(46)、`SightNotifyService`(42)、
`BattleSpawnSystem`(119)。若承载者委托到它们，形成
`Impl → SightSystem / BattleNotifyService → BattleOutboundGateway(Impl)` 的运行时循环引用。
这些 service 由 `BattleAssembler` 手工 new、不在编译期图里，故编译期不会报环（与 D8 / D9
一致）；承载者 SHALL 仍由 `BattleAssembler` 装配，SHALL NOT 把 service 反向注入图内
L0 provider。

### 层次契约

`sightSystem` / `notifyService` / `sightNotifyService` 均为 `InBattleService`，与第一批
`BattleMessageRouter`（`InBattleController`）不同，故承载者声明 `InBattleService`（同层）
或 `InBattleController`（controller → service 合法）都不触发
`BattleLayerContractTest.serviceDoesNotDependOnController`。建议沿用第一批的
`InBattleController`（出站协议适配）。

### 批次拆分建议（本批不做，待用户确认）

37 个签名 + 4 类委托 + 20 个调用方，比第一批（2 方法）大一个数量级，SHALL 拆两个子批：

- **3.2a**：`BattleOutboundGateway` 的 `sightSystem` 组 + 2 个出站 getter（约 12 方法）；
- **3.2b**：`BattleNotifyGateway` 新增的 `notifyService` 组 + 2 个 system + listener
  + 自调用重载（约 18 方法）。

每批沿用 D9 三件套：编译期 0 环 + 真红证明门禁未失效 + 行为等价性测试，并 SHALL 跑
全量 `mvn test`（D9 教训：全库 grep 反射字段名 + 保留自调用重载）。

### 本次落点

仅 `design.md` / `tasks.md` 追加实测结论，不改任何 Java 代码；3.2 任务描述按上述拆分细化。

## D11 阶段 B 3.2 实施订正与整体迁移（2026-11-30）

用户在本轮开工前的实测复核中确认「一次做完整个 3.2（推荐）」，据此订正 D10 的批次拆分。
实测发现 D10 按委托目标拆 3.2a / 3.2b 无法执行，结论如下。

### 订正 1 · D10 拆分归属漏洞

`BattleOutboundGateway` 实际 20 个方法，按委托目标为 `sightSystem` 组 9 + 出站 getter 2
+ notify / snapshot 组 9。D10 把「sightSystem 组 + 2 getter」归 3.2a、
「`BattleNotifyGateway` 新增」归 3.2b，**遗漏了 `BattleOutboundGateway` 内的 9 个
notify / snapshot 方法**（`sendHeroInfoSnapshotToWatcher` / `sendSummonLifeSnapshotToWatcher` /
`sendStateSnapshotToWatcher` / `sendAltarIconSnapshotToWatcher` / `notifyHeroInfoChanged` /
`notifyCurCp` / `notifyPassitiveSkillRelease` / `notifyAltarBSIco` / `notifyBornSoler`），
它们没有归属批次。

### 订正 2 · 出站引用 SHALL NOT 从 `BattleSeed` 取

D10「建议承载者从 `BattleSeed.getBattleOutbound()` 取，避免双写」会破坏行为等价性：
全库约 60 处测试经 `session.setBattleOutbound(...)` / `setBattleUnicastOutbound(...)` 注入
mock，且 7 个 service（`SightSystem` / `BattleNotifyService` / `SkillStateSyncSystem` /
`MovementSyncSystem` / `ActionStateSyncSystem` / `SightNotifyService` / `MoveRejectStateSyncService`）
经 `getBattleOutboundInternal()` / `getBattleUnicastOutboundInternal()` 取用。
`BattleSeed` 在这些路径多为 null；若承载者构造时固定从 seed 取，getter 将返回 null
而非注入实例。**落点**：2 个 getter 保留在 `BattleSession` 返回自己的字段，
`battleOutbound` / `battleUnicastOutbound` 字段与 setter 一律保留（接口外还有 5 处 null
判断 + 4 处直接 `sendToUser` / `broadcast` 调用）；承载者的 2 个 getter 返回构造时传入的
seed 引用，仅用于满足接口完整性，无生产调用点。

### 订正 3 · 结构约束与批次形态

`BattleNotifyGateway extends BattleOutboundGateway`：承载者一旦 `implements` 某能力接口
就必须实现其全部方法（两接口合计 38 个签名），故「按委托目标拆批」与
「承载者 implements 完整接口」不可兼得。用户选择一次做完整个 3.2：新建
`battle/world/BattleNotifyGatewayImpl.java`（`implements BattleNotifyGateway, InBattleController`），
一次实现全部 38 个签名；`BattleSession` 的 34 个方法改单行委托，2 个 getter 与
2 处自调用重载保持原样。编译期由同一接口约束保证承载者与根对象签名同步。

### 落点清单

- 新建承载者（38 方法，委托到 `sightSystem` 9 / `notifyService` / 2 个 snapshot system /
  `unitEventBridgeService` / 2 个出站引用）；`sendStateSnapshotToWatcher` 仍委托 2 个 system，
  `createUnitBroadcastListener` 委托 `unitEventBridgeService.createListener(...)`。
- 承载者由 `BattleAssembler` 在全部 service 创建后装配（`seed.getBattleOutbound()` /
  `getBattleUnicastOutbound()` 入参），不在编译期图里，运行时环 A 不被 Dagger 报环（D8 / D10）。
- `BattleSession` 新增 `notifyGateway` 字段 + `attachServices` 注入；34 个方法单行委托；
  2 getter / 2 自调用重载 / 出站字段与 setter 保留；Javadoc 逐字保留（描述 C++ 语义仍成立）。
- 新增 `BattleNotifyGatewayParityTest`（10 用例）：sight 组 9 / notify 组逐字委托、
  `sendStateSnapshotToWatcher` 双 system、`createUnitBroadcastListener` 桥接、getter 同实例、
  2 处自调用重载、根对象 getter 仍返回 setter 注入实例、根对象委托到装配承载者、源码锁。
- 验证（D9 三件套）：`mvn -pl scene-server -am clean compile -DskipTests` 0 环；真红给
  `provideRuntimeState` 注入 `BattleSession` 报 `[Dagger/DependencyCycle]` 且恢复；
  行为等价性测试 + 全量 `mvn test`。

### 教训

出站 / 运行态 getter 类「字段读取」入口在迁移前 SHALL 全库 grep 其 setter 与 getter 调用点，
不能以「从入参取避免双写」为由改语义；源码锁 SHALL 断言根对象 getter 仍返回 setter 注入实例。


## D12 阶段 B 3.3 余下窄接口依赖面实测（2026-11-30，开工前全库实测）

用户要求推进 tasks 3.3。按大型重构分批节奏，先全库实测余下 13 个窄接口的方法集合、
委托目标、门禁 / 子类覆写 / 字段 setter 分布，再定本轮范围。

### 实测口径

- 脚本解析 `battle/world/*Access|Lookup|Gateway` 的方法声明（去注释、按 `;` 切分）
  与 `BattleSession.java` 的方法体（签名行 + 大括号配对），统计 `xxx.` 委托目标；
- 扫描 `src/test` 里 `extends BattleSession|GuideBattleSession` 的子类 `@Override` 方法名；
- 扫描 config / runtime 字段 setter 在测试里的注入点。

### 结果表（13 个接口，按风险排序）

| 接口 | 方法数 | 委托目标 | 门禁 | 测试子类覆写 | 字段 setter 陷阱 |
|---|---|---|---|---|---|
| `BattleCombatAccess` | 43 | `combatService` | 0 | 无 | 无 |
| `BattleMovementAccess` | 12 | `movementService` | 0 | 无 | 无 |
| `BattleUnitBehaviorAccess` | 39 | `behaviorService` | 0 | 无 | 无 |
| `BattleUnitLookup` | 4 | `unitRegistry` | 0 | 无 | 无 |
| `BattlePlayerLookup` | 4 | `playerRuntimeService` | 0 | 无 | 无 |
| `BattleIdentityAccess` | 9 | `runtimeState` / `runtimeContext` | 0 | 无 | 无 |
| `BattleRobotSkillMemoryAccess` | 1 | 返回字段 | 0 | 无 | 无 |
| `BattleConfigLookup` | 10 | 返回 10 个配置字段 | 0 | 无 | **有**：`setUnitConfig` 等 8 个 setter 在 6/4/1/3/3 个测试文件注入 |
| `BattleUnitSpaceLookup` | 12 | `spaceService` 等 | 2 | 无 | 无 |
| `BattlePlayerIntentLookup` | 8 | `gateHelper` / `HeroAiStateUtils` | 4 | 无 | 无 |
| `BattleEffectChainAccess` | 15 | `effectManager` / 工厂 | 1 | **4 个方法被覆写** | 无 |
| `BattleGuideAccess` | 7 | `hurtRuleService` / `spawnSystem` | 2 | `GuideBattleSession` 覆写 `supportsGuideBattleSpecialization` | 无 |
| `BattleLifecycleAccess` | 9 | `combatService` / `battleFinishSink` 等 | 1 | 无 | 无 |

### 结论

1. **三个纯薄委托 service 域最干净**：`BattleCombatAccess` / `BattleMovementAccess` /
   `BattleUnitBehaviorAccess` 合计 94 个签名，全部单行委托、零门禁、零子类覆写、
   零字段 setter 陷阱（脚本 `impure=0`）。三者是独立接口、无继承关系，可按能力域拆
   3 个独立批次。
2. **阶段 A 已入图接口收敛有等价性陷阱**：`BattleConfigLookup` 的 10 个 getter
   在 `BattleSession` 里返回自己的配置字段，而 `setUnitConfig` 等 8 个 setter 在测试里
   注入 mock；若改成委托到 `BattleConfigLookupImpl`（构造期固定）会破坏等价性，
   SHALL 保留根对象 getter 直接返回字段（与 3.2 出站 getter 同类订正）。其余
   `BattleUnitLookup` / `BattlePlayerLookup` / `BattleIdentityAccess` /
   `BattleRobotSkillMemoryAccess` 无 setter，可委托到已有 L0 承载者。
3. **带门禁 / 覆写 / guide 继承链的 5 个接口留后续批次**：`BattleUnitSpaceLookup` /
   `BattlePlayerIntentLookup` / `BattleEffectChainAccess` / `BattleGuideAccess` /
   `BattleLifecycleAccess` 分别带 `gateHelper`、测试子类覆写、`GuideBattleSession`
   覆写，SHALL 按 D4「阶段 B 每批复核 override」逐批处理，不并入最干净的首批。

### 子批划分建议（本批不做，待用户确认）

- **3.3a**：`BattleMovementAccess`（12 方法，最小最干净，试点）；
- **3.3b**：`BattleCombatAccess`（43 方法）；
- **3.3c**：`BattleUnitBehaviorAccess`（39 方法）；
- **3.3d**：阶段 A 已入图且无 setter 的 4 个接口收敛（18 方法，委托到已有 L0 承载者）；
- **3.3e~**：门禁 / 覆写 / guide 类 5 个接口逐批处理。
每批沿用 D9 三件套 + 全量 `mvn test` + 独立 commit。

### 本次落点

仅 `design.md` / `tasks.md` 追加实测结论，不改 Java 代码；3.3 任务描述按上述子批细化。


## D13 阶段 B 3.3 三能力域一次迁出（2026-11-30）

用户在本轮确认「三个 service 域一次做完」。`BattleCombatAccess`(43) /
`BattleMovementAccess`(12) / `BattleUnitBehaviorAccess`(39) 共 94 个签名，
D12 实测全部为单行薄委托、零门禁、零子类覆写、零字段 setter 陷阱，且三接口互不继承，
故一次做完、一个承载者、一个 commit。

### 实证订正 1 · 三个 service 原是根对象自持的 final 字段

`BattleUnitCombatService` / `BattleUnitMovementService` / `BattleUnitBehaviorService`
**自身已 implements 对应窄接口**，且原为 `BattleSession` 的
`private final ... = new Xxx()` 字段（原 295-299），不在 `BattleAssembler` 装配范围。
D8「承载者由 BattleAssembler 装配、持有 L1 service」的前提对这批不成立。
为保持承载者与根对象持有**同一实例**（避免状态分裂），本批按
`BattleAssembler` 类注释「承接原 BattleSession 字段初始化器与构造器体里的全部对象创建」
把三个 service 的创建一并移到装配器：字段改为非 final + `attachServices` 注入，
装配器在构造器开头 new 三个 service 与承载者，第一次 `attachServices` 即可注入。

### 实证订正 2 · 两处非接口方法 SHALL 保留

`BattleSession` 里 `combatService.` 共 45 处，除 43 个接口方法外还有
`beginReliving` / `endReliving` 两个**不在三个窄接口内**的 public 方法。
批量替换 SHALL 按 94 个方法体精确匹配，SHALL NOT 做全局前缀替换，
否则会把这两处误改成承载者调用（承载者无这两个方法，编译失败）。

### 落点清单

- 新建 `battle/world/BattleUnitCapabilityGatewayImpl.java`
  （`implements BattleCombatAccess, BattleMovementAccess, BattleUnitBehaviorAccess,
  InBattleController`），94 个方法逐字委托到三个 service；`InBattleController`
  与三个 `InBattleService` 是 controller → service 合法方向。
- `BattleSession` 94 个方法改单行委托到 `unitCapabilityGateway`；新增字段 +
  `attachServices` 注入；三个 service 字段改非 final 由装配器注入；
  `beginReliving` / `endReliving` 保留直接委托。
- `BattleAssembler` 新增 4 个 import / 4 个 public 字段 / 构造器开头创建对象。
- 新增 `BattleUnitCapabilityGatewayParityTest`（8 用例）：三域逐字委托、返回值透传、
  根对象委托到装配承载者、承载者与根对象持有同一 service 且跨场隔离、
  两处非接口方法保留、源码锁（94 `@Override` / 94 委托 / 装配器接线）。
- 验证：编译期 0 环、真红 `[Dagger/DependencyCycle]` 且恢复、定向 36 用例、
  全量 `mvn test`、全套 `check_all.py`。

### 教训

「全局替换委托前缀」在存在非接口同名调用时会误伤；批量迁移 SHALL 以
「接口方法体」为精确替换单元，并先统计前缀出现次数与接口方法数的差值。


## D14 阶段 B 3.3d 四接口收敛（2026-11-30）

用户要求推进 tasks 3.3d。开工前全库实测（4 接口 18 方法 + `BattleConfigLookup` 对照），
结论与订正如下。

### 实证订正 1 · `BattleConfigLookup` 不在本批

D12 已实测：10 个 config getter 在根对象返回自己的字段，而 `setUnitConfig` 等 8 个
setter 在 6/4/1/3/3 个测试文件注入 mock。若改成委托到 `BattleConfigLookupImpl`
（构造期固定）会破坏等价性。本批 SHALL 保留 10 个 getter 原样（与 3.2 出站 getter
同类订正）。因此「4 接口」= `BattleUnitLookup` / `BattlePlayerLookup` /
`BattleIdentityAccess` / `BattleRobotSkillMemoryAccess`，合计 **18 方法**。

### 实证订正 2 · 阶段 A 的 L0 承载者不能直接复用

阶段 A 六批已把 5 个窄接口入图：`BattleUnitLookup` → `UnitRegistry`、
`BattlePlayerLookup` → `PlayerRegistry`、`BattleIdentityAccess` → `BattleIdentityAccessImpl`、
`BattleRobotSkillMemoryAccess` → `BattleRobotSkillMemoryAccessImpl`（均由
`BattleContextModule` `@Provides` 提供，`BattleComponent` 暴露 4 个出口）。但
`BattleAssembler` 不在编译期图里，无法直接取用图内实例；改 `BattleSessionModule`
provider 签名会扩大改动面且 `forStandalone` 需重建图内实例。本批按 3.2/3.3 已验证的
装配模式，新建 1 个统一承载者 `BattleLookupGatewayImpl`，持有由装配器注入、与根对象
**同一批**的 L0 叶子对象（`UnitRegistry` / `BattlePlayerRuntimeService` /
`BattleRuntimeState` / `BattleRuntimeContext` / `RobotSkillMemory` / `battleId`），
18 个方法体逐字从 `BattleSession` 迁出。承载者由 `BattleAssembler` 装配、不入编译期图，
零状态分裂。

### 实证订正 3 · 非纯委托方法 SHALL 逐字复制

18 个方法里 `isPlayerObserver` 是
`playerGuid > 0 && playerRuntimeService.isPlayerObserver(...)`（根对象独有的短路保护；
`PlayerRegistry` / `BattlePlayerRuntimeService` 均无此保护），`getBattleId` /
`robotSkillMemoryStore` / `getPlayerToHeroObjGuidMap` 也非简单单行委托。本批 SHALL
逐字复制方法体（条件随实现体迁到承载者），SHALL NOT 用「按接口签名生成委托调用」
覆盖，避免丢条件或参数名不一致（`getPlayerHeroObjGuid` 在根对象里参数名是 `playerId`）。
根对象 18 个方法统一改成单行委托到 `lookupGateway`。

### 实证订正 4 · 阶段 A 的 3 个源码锁测试同步演进

`BattleIdentityAccessGraphTest` / `BattleRobotSkillMemoryAccessGraphTest` /
`BattleRuntimeStateEquivalenceTest` 里锁定「根对象方法体直接委托 `runtimeState` /
`runtimeContext` / 返回 `robotSkillMemory`」的断言，在方法体迁出后失效（定向回归
3 处 FAIL）。本批同步改为断言「根对象委托到 `lookupGateway`」，保留 L0 provider
无反向依赖、字段由图注入、跨场隔离等仍有效的断言；运行态 setter 相关断言保留在根对象。

### 实证订正 5 · 四层门禁要求 controller 不直接持有状态容器

全量 `mvn test` 暴露 `BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary`：
`InBattleController` 实现类的字段 SHALL NOT 是 `UnitRegistry.class` 或 `BattleSession.class`
具体类型。承载者初版直接持有 `UnitRegistry` 字段触发违规。修法按依赖倒置把该字段类型
改为 `BattleUnitLookup` 窄接口（由 `UnitRegistry` 实现、同一实例），字段名与 18 个方法体
保持不变 —— controller 依赖能力接口而非具体状态容器，语义更正确且零行为变化。

### 落点清单

- 新建 `battle/world/BattleLookupGatewayImpl.java`（`implements` 四接口 +
  `InBattleController`），18 方法逐字委托到 6 个 L0 叶子对象。
- `BattleSession` 新增 `lookupGateway` 字段 + `attachServices` 注入；18 方法改单行委托；
  10 个 config getter 与 3 个运行态 setter 保留在根对象。
- `BattleAssembler` 新增 1 个字段并在构造器开头装配承载者（第一次 `attachServices`
  前即可注入）。
- 新增 `BattleLookupGatewayParityTest`（8 用例）；同步更新 3 个阶段 A 源码锁测试。
- 验证：编译期 0 环、真红 `[Dagger/DependencyCycle]` 且恢复、定向 56 用例、
  全量 `mvn test`、全套 `check_all.py`。

### 教训

批量迁移 SHALL 以「接口方法体逐字复制」为零风险单元，先统计非纯委托方法（条件逻辑、
返回字段、跨对象链式调用），SHALL NOT 用签名生成委托调用覆盖；迁移后 SHALL 全库
grep 既有源码锁，逐条判断是演进还是仍有效。


## D15 阶段 B 3.3e 五接口依赖面实测与本轮范围（2026-11-30）

用户要求推进 tasks 3.3e。开工前全库实测 5 个接口 **51 个方法**的实现体、门禁、
覆写与根对象依赖，结论：**不能按 3.2 / 3.3 / 3.3d 的模式整体迁出**。

### 实测：51 个方法按约束分类

| 接口 | 方法数 | 纯委托可迁 | GATE 门禁 | 测试 / Guide 覆写 | 复杂（传 this / 调根对象私有 / 写字段 / 静态常量） |
|---|---|---|---|---|---|
| `BattleUnitSpaceLookup` | 12 | 7 | 2 | 0 | 3 |
| `BattlePlayerIntentLookup` | 8 | 1 | 5 | 0 | 2 |
| `BattleEffectChainAccess` | 15 | 4 | 0 | 11 | 0 |
| `BattleGuideAccess` | 7 | 4 | 2 | 1 | 0 |
| `BattleLifecycleAccess` | 9 | 3 | 2 | 0 | 4 |
| **合计** | **51** | **19** | **11** | **12** | **9** |

### 硬约束（规则级，非待迁移残留）

1. `gateHelper.guardVoid(...)` / `submitCommand(...)` 线程门禁按
   `BattleSession拆分开发规则.md` 第 5 节 SHALL 由 `BattleSession` 统一收口，
   SHALL NOT 下沉到 `battle/world` 承载者（新业务类禁止复制线程判定模板）。
   11 个 GATE 方法是 facade 的**终态职责**，不是待迁移的实现体。
2. 测试子类覆写 `addEffect` / `addEffectsFromCfg` / `addEffectsFromNextCfgs` /
   `getPassiveSkillManager`，`GuideBattleSession` 覆写
   `supportsGuideBattleSpecialization()`。改成委托会绕过动态分派（第一批
   `submitMessage` 教训），SHALL 保留在根对象；guide 覆写按 D4 属阶段 D 继承链。
3. `rebornHero` 传 `this`、`addHeroAssist` 调 `resolvePlayerGuidByHeroObjGuid` /
   `getUnit` 等根对象方法、`requestBattleFinish` 用根对象字段 + `LOGGER`、
   `setNavMap` / `setBattleRushDelayMillis` 写根对象字段、`getNavMap` 用
   `DEFAULT_NAV_MAP` 静态常量（J1 禁 controller 声明常量）—— 这些 SHALL 保留。
4. 5 个接口都含「必须留根对象」的方法，因此**没有任何一个接口能被承载者整体
   `implements`**（`implements` 就要实现全部方法，包括门禁）。承载者只能是
   「部分能力委托类」，与 3.2 / 3.3 / 3.3d 的「implements 完整接口」模式不同。
5. 连锁：`BattleUnitCapabilityGatewayParityTest.nonInterfaceCombatMethodsStayInRoot`
   锁定 `combatService.beginReliving` / `endReliving` 在根对象，而这两个方法属于
   `BattleLifecycleAccess`，若迁移需同步演进该源码锁。

### 本轮范围（待用户确认）

- **选项 A**：一次做完 5 个接口的 19 个纯委托可迁方法，其余 32 个按规则保留并逐条记录；
- **选项 B**：拆子批，本轮只做 1 个接口（如最干净的 `BattleGuideAccess`），每接口独立 commit；
- **选项 C**：3.3e 整体推到阶段 D 之后，本轮只落实测文档、不改 Java 代码。

### 本次落点

仅 `design.md` / `tasks.md` 追加实测结论，不改 Java 代码；3.3e 任务描述按上述约束细化。


## D16 阶段 B 3.3e 五接口部分能力迁出与等价性验证（2026-11-30）

用户在 D15 三个选项里选择「一次做完可迁方法」（选项 A）。实施时实测对 D15 的
19 个可迁方法做了一处订正，最终迁移 **18 个**。

### 订正：19 → 18

D15 分类表把 `BattleLifecycleAccess.getFinishRules()` 计为纯委托可迁；全库 grep 发现
`BattleSession` 与 `BattleSessionRuntimeFactory` 存在 `setFinishRules(...)` 运行时 setter 注入
（与 config getter / 出站 getter 同类陷阱）。若把 getter 迁到承载者，setter 仍写根对象字段、
getter 读承载者构造时快照，会造成状态分裂。故 `getFinishRules()` SHALL 保留根对象，
可迁数由 19 订正为 18；连同 32 个受约束方法，共 33 个方法保留在根对象。

### 实施形态：部分能力委托类

5 个接口都含「必须留根对象」的方法（D15 硬约束 4），因此承载者 SHALL NOT
`implements` 任何窄接口——否则须实现全部 51 个签名，包括线程门禁。新建
`battle/world/BattlePartialCapabilityGatewayImpl.java`：

- `implements InBattleController`，**不 implements 任何窄接口**（源码锁断言零 `@Override`）；
- 18 个方法逐字委托到 10 个委托目标（space / hurtRule / effectChain / runtimeContext /
  playerRuntime / sight / unitFactory / aiFactory / effectFactory / combatService）；
- 由 `BattleAssembler` 装配、不入编译期图（与 D8 / D13 一致）；
- 承载者与根对象持有**同一批**委托目标实例（跨战斗隔离由 `@BattleScope` 保证）。

### 落点清单

- 新建 `battle/world/BattlePartialCapabilityGatewayImpl.java`，18 方法逐字委托。
- `BattleSession` 新增 `partialGateway` 字段 + `attachServices` 注入；18 方法改单行委托；
  33 个 `gateHelper.guardVoid(...)` 门禁 / 测试子类与 `GuideBattleSession` 覆写 / 传 `this` /
  写字段 / 静态常量方法，以及 `getFinishRules()`、10 个 config getter、2 个出站 getter 全部保留。
- `BattleAssembler` 新增 1 个字段，在第二次 `session.attachServices(this)` 前装配承载者。
- 新增 `BattlePartialCapabilityGatewayParityTest`（8 用例）；同步演进
  `BattleUnitCapabilityGatewayParityTest` 的 3.3 源码锁。

### 源码锁演进

`BattleUnitCapabilityGatewayParityTest.nonInterfaceCombatMethodsStayInRoot` 原本锁定
`combatService.beginReliving` / `endReliving` 留在根对象（D13）；这两方法属
`BattleLifecycleAccess`，本批随 18 个方法迁出，故源码锁演进为断言
`partialGateway.beginReliving(` / `partialGateway.endReliving(`，并新增
`assertEquals(0, count(session, "combatService."))`。

### 陷阱修复

新建测试文件初始为纯 LF（CR=0 / LF=276），触发 Spotless 整文件重排导致
`mvn clean compile` 失败；按项目既有约定转为 CRLF 后通过，与 D14 教训一致：新写 Java
文件 SHALL 先按存量行尾落地。

### 验证（D9 三件套 + 门禁）

- 编译期 0 环：`mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS。
- 真红：临时给 `BattleContextModule.provideRuntimeState()` 注入 `BattleSession`，编译报
  `[Dagger/DependencyCycle] Found a dependency cycle`，恢复后编译通过 → 门禁未失效。
- 定向回归：12 个测试类共 104 用例，Failures 0 / Errors 0。
- 全量 `mvn test`、全套 `check_all.py`（12 步）、`openspec validate --changes` 通过。
- 本批独立本地 commit，留在本地未推送。

### 阶段 B 状态

3.3e 完成 18 个可迁方法迁出；33 个保留方法不是「待迁移残留」，而是 facade 终态职责
（门禁 / LSP 覆写 / 根对象私有依赖）与阶段 D 继承链待复核项。阶段 B 剩余 3.4 / 3.5 验收、
以及阶段 C / D / E 仍在进行，6.1「全部实现体迁出后只剩 facade」未完成，不得宣告阶段 E 完成。


## D17 阶段 B 3.4 facade 行为一致性验收（2026-11-30）

用户要求补齐 tasks 3.4。对应 spec scenario「拆分前后行为等价」与 Requirement
「BattleSession SHALL 在拆分后保持对外 facade 行为不变」。

### 定位：跨批总体不变量，与单批 ParityTest 互补

前 5 批 ParityTest 逐批验证「承载者 → 委托目标」与「根对象 → 承载者」的委托正确性。
3.4 新建 `BattleFacadeBehaviorParityTest`（8 用例，方法名均带 `facadeBehaviorParity`
场景引用），验收跨批次的总体不变量，SHALL NOT 重复逐方法委托验证。

### 四类不变量（8 用例）

1. **契约签名集合逐字保持**（2 用例）：`BattleSession.class.getInterfaces()` 的 14 个
   直接接口 Set 锁定；`BattleContextView` extends 的 13 个父接口 Set 锁定；BattleSession
   仍是聚合契约实现者。反射 BFS 遍历 14 + 3 = 17 个接口，逐个锁定 `getDeclaredMethods()`
   数量（实测 43/10/0/15/7/9/9/2/12/18/20/8/4/1/39/4/12，总 213），每个接口方法断言
   `BattleSession.class.getMethod(name, paramTypes)` 存在且返回类型一致。
2. **委托纯度总闸**（2 用例）：源码按语句切分（跳过注释 / 注解、累积折行续行），167 处
   `\w+Gateway\.` 调用全部匹配纯转发语句 `^(?:return )?\w+Gateway\.\w+\(.*\);$`，且不含
   `gateHelper.` / `LOGGER.`；5 个承载者委托次数锁定 3/34/94/18/18。线程门禁与委托互斥：
   含 `guardVoid(` 的行不含委托调用，28 个 guardVoid、33 处 gateHelper 调用、门禁命令构造
   与 `return finishRules;` 仍在根对象。
3. **端到端行为等价**（3 用例）：返回值 / 参数逐字透传（跨 lookup / notify /
   unitCapability 3 个承载者）；异常路径不漂移（`assertThrows` + `assertSame` 证明 facade
   未新增 try/catch）；广播顺序（`InOrder` 验证 `sendStateSnapshotToWatcher` 双 system 顺序
   经 facade 不变）。
4. **装配完整性**（1 用例）：5 个承载者字段非 null、同场同一实例、跨场隔离。

### 实测常数与口径

14 直接接口 / 13 聚合父接口 / 17 接口声明数 / 213 方法 / 167 委托 / 28 guardVoid /
33 gateHelper 均由全库实测。design D1 的「119 个方法声明」是拆分前含聚合继承的旧口径，
本批改用反射 `getDeclaredMethods()` 的逐接口口径，避免含糊。5 处委托语句因 120 行宽折行
（如 `notifySkillModelStartLink`、`takeFinalDamageWithPassive` ×3、`tryStartForceMove`），
故按「语句」而非「逐行」判定纯转发：跳过注释 / 注解 / 空行，把折行续行累积到分号或
大括号结尾后整句匹配。

### 验证

- 本批仅新增 `src/test` 验收测试，未触及 `battle/di` 与生产代码；编译期 0 环与真红沿用
  3.3e 基线（commit `8a04236e`），SHALL NOT 重复注入反向依赖做空验证。
- 定向回归：6 类 48 用例全绿（新增 8 用例 + 5 个既有 ParityTest）。
- 全量 `mvn test`、全套 `check_all.py`（12 步）、`openspec validate --changes` 通过。
- 本批独立本地 commit，留在本地未推送。

### 阶段 B 状态

3.4 完成；3.5（线程门禁不扩散验收）、阶段 C / D / E 仍在进行，6.1 未完成不得宣告阶段 E 完成。


## D18 阶段 B 3.5 线程门禁不扩散验收（2026-11-30）

用户要求补齐 tasks 3.5。对应 spec scenario「线程门禁不扩散」与 `BattleSession拆分开发规则.md`
第 5 节（禁止新业务类复制线程判定与命令投递样板）。

### 定位：补 CI 门禁未覆盖的文本维度

`scripts/ci/check_thread_ownership_no_lock.py`（`check_all.py` 第 3 步）管并发 API
（锁 / 原子类 / 并发容器），但**不检查门禁模板文本**。3.5 新建
`BattleThreadGateNoDuplicationTest`（6 用例，方法名均带 `threadGateNotDuplicated` 场景引用）
把拆分规则第 5 节落成可执行源码锁，与 CI 脚本互补，不重复。

### 门禁模板的实测形态

- 统一模板 `battle/util/BattleThreadGateHelper.java`：`runVoid` / `runBooleanWithResult` /
  `guardVoid` / `guardBoolean`，内部只经 `BattleThreadContext.shouldEnqueueToBattleThread()`
  与函数式 `enqueueWrite` / `enqueueWriteWithResult`。
- 根对象 `BattleSession.java`（712-747 行）：`submitCommand(BattleCommand)`、
  `shouldEnqueueToBattleThread()`、`enqueueWriteIfNeeded(...)`、
  `enqueueWriteIfNeededWithResult(...)`，28 处 `gateHelper.guardVoid(...)` 命令投递。
- 线程归属唯一来源 `battle/manager/BattleThreadContext.java`。

### 6 用例

1. 11 个 L0 载体（阶段 A 3 个 `*Impl` + 阶段 B 5 个承载者 + 3 个共享容器
   `BattleRuntimeState` / `BattleRuntimeContext` / `RobotSkillMemory`）与 8 个
   `battle/world/*Impl.java` 均存在。
2. 11 个载体全文零命中 13 个门禁模板关键字（`shouldEnqueueToBattleThread`、
   `submitCommand(`、`enqueueWriteIfNeeded`、`enqueueWriteWithResult`、`guardVoid(`、
   `guardBoolean(`、`runVoid(`、`runBooleanWithResult(`、`BattleThreadGateHelper`、
   `BattleThreadContext`、`EnqueueWritePredicate`、`EnqueueWriteWithResultFunction`、
   `gateHelper.`）。
3. `battle/world/` 全目录（实测 33 个 `.java`）零命中，目录级扫描自动覆盖新增载体。
4. 11 个载体不持有线程上下文 / 不构造命令（4 关键字 `BattleCommand` / `Command(` /
   `threadContext` / `ActorCommandSink`），跨线程写仍经统一 helper。
5. **对称断言防造假绿**：helper 仍含 `shouldEnqueueToBattleThread()` 与门禁 API；
   `BattleThreadContext` 仍含 `shouldEnqueueToBattleThread()` / `submitCommand(...)`；
   `BattleSession` 仍含 4 个门禁入口方法 —— 防止「删空门禁让测试假绿」。
6. 根对象仍独占 28 处 `guardVoid`、33 处 `gateHelper.` 与门禁命令构造。

### 口径说明

- 扫描**包含注释与 Javadoc**：门禁模板的复制往往先在注释 / 示例里出现，且真红以注释形式
  注入，故按全文文本判定，SHALL NOT 跳过注释（与 3.4 `statements()` 跳过注释的口径不同）。
- `BattleMessageGatewayImpl` 的 `actorRuntime.isInBattleThread()` / `submitMessage(...)` 是
  消息入站实现体的线程分支（迁自根对象），不是 `shouldEnqueueToBattleThread()` /
  `submitCommand(...)` 门禁模板，实测零命中，SHALL NOT 误判。

### 真红（tasks 明确要求）

`.tmp_red35.py`：临时在 `BattlePartialCapabilityGatewayImpl` 类内插入 2 行含
`shouldEnqueueToBattleThread()` / `submitCommand(` / `enqueueWriteIfNeeded` /
`gateHelper.guardVoid(` 的注释，跑 `-Dtest=BattleThreadGateNoDuplicationTest` 定向测试
SHALL FAIL，`finally` 恢复文件；恢复后正常态定向全绿。因测试是文本级源码锁，注释与代码
同等命中，足以证明门禁未失效。`.tmp_red35.py` 提交前清理。

### 验证

- 正常态定向回归：10 类 66 用例全绿（含 tasks 3.6 指定的 4 类与 5 个既有 ParityTest）。
- 真红：注入态 FAIL、恢复态绿。
- 全量 `mvn test`、全套 `check_all.py`（12 步，含第 3 步 `check_thread_ownership_no_lock.py`
  零违规、第 5 步 `check_hotswap_shape.py --all`）、`openspec validate --changes` 通过。
- 本批仅新增 `src/test` 验收测试，未触及生产代码；编译期 0 环与真红沿用 3.3e 基线
  （`8a04236e`）。本批独立本地 commit，留在本地未推送。

### 阶段 B 状态

3.1~3.5 实质任务全部完成（3.6 为每批验证步骤，随本批一并执行）；阶段 C 聚合契约收窄、
阶段 D `GuideBattleSession` 继承链、阶段 E facade 收敛仍在进行，6.1 未完成不得宣告阶段 E 完成。


## Goal / Non-Goal

- Goal：编译期 DI 图在窄接口实现拆分后保持无环；`BattleSession` 回到 facade 角色；
  对外行为、协议、线程模型与 C++ 对齐结论逐字不变。
- Non-Goal：不改 `GameUnit` / `SightSystem` 等其它大类的体积（由规模规范另批跟踪）；
  不改窄接口的**方法集合**（保持调用方零改动）；不引入新的运行时动态对象创建入口；
  不改变 `BattleAssembler` 的构造顺序语义之外的装配契约；不迁移进程级单例的持有方式。

## 落点（按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节）

| 目标 | 目录 | 依据 |
|---|---|---|
| 窄接口的能力底座实现（L0） | `battle/world/` | 属「运行态与数据模型」的对外契约承载，与窄接口同包便于绑定 |
| 聚合契约 / 窄接口定义 | `battle/world/` | 现有位置，不改包名以免放大调用点 |
| Dagger 绑定与装配 | `battle/di/`（`BattleSessionModule` / `BattleAssembler` / 新增 `*Module`） | 装配层，不属 model / world / system / service |
| `BattleSession` 委托壳 | `battle/manager/BattleSession.java` | 线程边界 + facade 白名单 |
| 语义锁测试 | `scene-server/src/test/.../battle/` | 按模块就近 |

每个新增类 SHALL 单独一个 `.java` 文件、恰好一个顶层类型、按职责声明恰好一个
`InBattle*` 契约（L0 属 dao / service 层，视职责定），依赖单向 controller → service →
dao → pojo；SHALL NOT 提供跨战斗全局反查入口。

## Architecture Principles Compliance

按 `openspec/architecture-principles.md` 检查清单 1-20 逐条核对（范围为本 change 的
结构重构与分阶段任务，不含其它模块）：

| # | 检查项 | 结论 |
|---|---|---|
| 1 | SRP | 触及并改善。把 14 个能力域从单一根对象拆到各自承载者，每个类只负责一组能力；`BattleSession` 只剩 facade。 |
| 2 | OCP | 触及并改善。新增能力只加绑定与承载者，不改装配代码里的分支。 |
| 3 | LSP | 触及。`GuideBattleSession` 继承链须保持可替换（D5），阶段 B 逐批复核 override。 |
| 4 | DIP | 触及并改善。service 继续依赖窄接口而非具体实现；L0 实现者由 Dagger 绑定注入，不 new 具体实现。 |
| 5 | ISP | 触及并改善。运行时对象从聚合契约收窄到 1-2 个窄接口（阶段 C），不再被迫看到 13 个能力域。 |
| 6 | LoD | 触及并改善。消除 `session.getXxx().getYyy()` 跨层链，L0 直接持有叶子对象。 |
| 7 | CARP | 涉及。继承链只保留 `GuideBattleSession → BattleSession`，新增能力一律组合，不加深继承层次。 |
| 8 | A1 战斗根对象只加门禁与单行委托 | 满足且为本 change 目标。迁移后 `BattleSession` 只留参数校验 + 线程门禁 + 单行委托。 |
| 9 | A2 单例由编译期图持有 / 无 Spring | 满足。L0 对象由 `@BattleScope` 图持有，不引入 `getInstance()` / 容器反查 / Spring 注解。 |
| 10 | A3 `VirtualExecutors` | 不涉及。不新增异步与线程。 |
| 11 | A4 Nacos 无本地兜底 | 不涉及。 |
| 12 | A5 路由唯一归属 | 不涉及。 |
| 13 | A6 C++ 语义 | 不涉及（纯结构重构），不改变任何 C++ 对齐结论。 |
| 14 | A7 battle 内 ID | 不涉及。 |
| 15 | A8 线格式 | 不涉及。 |
| 16 | A9 外部源码只读 | 满足。不触碰 `cpp_lastwar` / `unity_lastwar`。 |
| 17 | A10 一文件一主体 / 禁 lambda·匿名类·switch | 满足。新增 L0 类各自独立文件，无嵌套类型 / lambda / 方法引用 / switch。 |
| 18 | A10 P1/P5/P6 与 patch 发布 | 涉及。拆分会增删类与方法、改 `implements`，属结构变更；SHALL 走停服更新，若本次要 patch 则按 `JVM热更友好编码规范.md` 拆分两次发布或改走停服更新。 |
| 19 | A10 / 4.1.2 四层卫生 J1~J4 | 满足。L0 类不在契约类里放 static final 常量（放 `XxxConsts`）、类名后缀与契约层次一致、不写无序列化语义的 `transient`；`check_layer_hygiene.py` 第 11 步全量硬门禁不受影响。 |
| 20 | A10 / 规模规范 | 满足。新增 L0 类各自远小于 2000 有效行、方法远小于 200 有效行；`BattleSession` 拆分后 SHALL 核对是否降到阈值内并销项基线；`check_java_size.py` 第 12 步全量硬门禁不受影响。 |

## 验证策略

- 阶段 A 的「0 环」是编译期证据：`mvn -pl scene-server -am clean compile -DskipTests`
  成功即证明 Dagger 图无环；失败时 SHALL 以 `[Dagger/DependencyCycle]` 为准回退该批绑定，
  SHALL NOT 用懒加载 / `Provider<T>` / 容器反查绕过。
- 每批定向回归（前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21`）：
  `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattleDiSmokeTest,BattleConcurrentLifecycleTest" test`。
- 每批 `python scripts/ci/check_all.py`（含第 3 步线程归属、第 5 步热更形态、
  第 11 步四层卫生、第 12 步规模门禁）。
- 最终 `mvn test` 全量 + `openspec validate --changes`，证据（命令 / 退出码 / 用例数 /
  commit hash）逐批记入 tasks.md。

## D19 阶段 C 开工前全库实测（2026-11-30，本轮仅调研、不改代码）

### 订正 1 · D1「7 个运行时对象」清单与实证不符

D1 记 7 个 = `GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` / `SightContext` /
`PassiveSkillInstance 相关`。全库 `src/main/java` 实测：

- 前 6 个确实持有 `BattleContextView` 静态类型的字段或构造参数；
- 第 7 个「`PassiveSkillInstance` 相关」零命中：`passive/` 目录只有
  `PassiveSkillManager.java:341` 的 `BattleIdentityAccess battleSession = identity`（窄接口局部变量，
  fallback 经 `GameUnitUtils.getSession(owner)`），没有任何 `PassiveSkillInstance` 持有聚合契约；
- 实际第 7 个是 `skill/SkillEffect.java`（字段 `boundSession` + `bindBattleSession` 参数 +
  `resolveBattleSession()` 返回 + 4 处局部变量）；
- 另有 **5 处消费端**静态类型仍是 `BattleContextView`：`GameUnitUtils`（3 局部变量 +
  `getSession(GameUnit)` 返回）、`BattleUnitCombatService`（4 局部变量）、
  `BattleUnitMovementService`（8 局部变量 + 3 私有方法参数）、`SightSystem`（构造参数）、
  `RobotBtUtil`（`sessionOf` 返回）。

⇒ 阶段 C 的「7 个运行时对象」按前 6 + `SkillEffect` 计；5 处消费端需按能力域一并处理，
否则类型收窄不闭环。tasks 4.3 的「7 个运行时对象」断言按此订正后的清单落地。

### 依赖面表（生产代码，静态类型为 `BattleContextView` 的位置）

| 文件 | 位置 | 实际调用 | 归属窄接口 |
|---|---|---|---|
| `GameUnit.java` | 字段 `battleSession` + 构造参数 + Lombok `getBattleSession()` | `getEffectFactory()` | `BattleConfigLookup` |
| `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` | 构造参数 / 字段，纯透传链 | 无直接调用 | 透传到 `GameUnit` |
| `GameUnitUtils.java` | 3 局部变量 + `getSession(GameUnit)` 返回 | `getMovementAccess` / `getBehaviorAccess` / `getCombatAccess` 各返回窄接口，fallback `session != null ? session : new XxxService()` | 组合（3 个能力域） |
| `SkillEffect.java` | `boundSession` + `bindBattleSession` + `resolveBattleSession` + 4 局部变量 | `addEffectsFromCfg` / `addEffectsFromNextCfgs` / `getPassiveSkillManager` | `BattleEffectChainAccess` + `BattleConfigLookup` |
| `SightContext.java` | 字段 `session` + 2 构造参数 + `getSession()` 返回 | `getPlayerLookup` / `resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` / `getSightSystem` / 消费方 `getCurrentBattleTimeMillis` | `BattlePlayerLookup` + `BattleConfigLookup` + `BattleIdentityAccess` |
| `SightSystem.java:181-191` | 构造参数 `BattleContextView session` | 赋给 `outbound` / `identity` / `playerView` 三个字段 + 传给 `SightContext`；无 `session.` 直接调用 | `BattleOutboundGateway`+`BattleNotifyGateway` / `BattleIdentityAccess` / `BattlePlayerLookup`（3 能力域，需分别注入） |
| `BattleUnitCombatService.java` | 4 局部变量 | `notifyBlastHurt` / `getPassiveSkillManager` / `resetPos` / `beginReliving` / `rebornHero` / `getSkillManager` / `getCurrentBattleTimeMillis` | 多能力域 |
| `BattleUnitMovementService.java` | 8 局部变量 + 3 私有方法参数 | `resetPos` / `resetPosByPath` / `notifySkillModelStartForceMoveStop` / `getPassiveSkillManager` / `getAllUnits` | `BattleUnitSpaceLookup` + `BattleNotifyGateway` + `BattleConfigLookup` + `BattleUnitLookup` |
| `RobotBtUtil.java:19` | `sessionOf(GameUnit)` 返回 | 约 60 处消费方 | 见订正 2 |

### 订正 2 · 消费方已按能力域收窄（既成事实）

`RobotBtUtil.sessionOf(unit)` 的约 60 处消费方**全部**把返回值赋给具体窄接口变量
（`BattleUnitLookup` / `BattleUnitSpaceLookup` / `BattleMessageGateway` /
`BattlePlayerIntentLookup` / `BattleIdentityAccess` / `BattleConfigLookup` /
`BattleRobotSkillMemoryAccess`），无一处直接用聚合契约调方法。`sight/object/` 5 个类也大多走
`ctx.getPlayerLookup()` / `getUnitRegistry()` / `getSightNotifyService()`，只有
`BuffSightObject.java:116` 与 `RangeSightObject.java:164` 走 `getSession()`（后者已赋给
`BattleConfigLookup`）。⇒ 阶段 C 的实质是把字段 / 参数 / 返回值的**静态类型**对齐这个既成事实，
而非改写调用逻辑。

### 风险 1 · `GameUnit.getBattleSession()` 是唯一入口，消费面广

`getSession(` / `getBattleSession()` 在 `scene-server` 约 60 个文件出现（含
`LeadingEffectTest` 15 / `RangeEffectTest` 22 / `LinkEffectTest` 10 等测试）。
改 `GameUnit.battleSession` 字段类型会连带 Lombok `getBattleSession()` 与
`GameUnitUtils.getSession()` 的返回类型；`session != null ? session : new XxxService()` 的
fallback 语义 SHALL 逐字保持。

### 风险 2 · 3.4 / 2.x 源码锁与 tasks 4.2 冲突

`BattleFacadeBehaviorParityTest` 锁定 `DIRECT_INTERFACES` 含 `BattleContextView`、
`VIEW_PARENTS` 13 个、`DECLARED_METHOD_COUNTS("BattleContextView", 0)`、
`BattleContextView.class.isAssignableFrom(BattleSession.class)`；`BattleContextViewContractTest`
锁定 13 个窄接口覆盖聚合契约全部方法、`BattleSession` 实现全部 13 个。tasks 4.2 若删除聚合契约
或把它改成带 `default` 委托方法的接口，两处源码锁 SHALL 同步演进。
补充：`BattleContextView.java` 当前已是「纯继承组合接口、自身 0 方法、零运行态字段」，4.4 要求的
「零运行态字段」已天然满足；「方法体仅单行委托」只能以 `default` 方法实现，会改变
`getDeclaredMethods()` 数量，须同步 3.4 源码锁。

### 风险 3 · 测试 mock 面

`mock(BattleContextView.class)` 在 `SkillManagerTest` / `NpcTypeConfigStub` /
`NavigationServiceTest` / `BattleMovementAppServiceTest` / `MoveGateTest` /
`BattleUnitEventBridgeServiceTest` 等字段与局部出现；字段 / 返回类型变更需同步。

### 订正 3 · 「C1 最干净」初判被复核推翻

`SightSystem.java:184-191` 把同一个 `session` 引用赋给 `outbound` / `identity` /
`playerView` 三个字段并传给 `SightContext`，因此「全文零 `session.` 调用」不等于「参数未使用」：
`SightSystem` 构造参数实际触及 3 个能力域，`SightContext.session` 也触及
`BattlePlayerLookup` / `BattleConfigLookup` / `BattleIdentityAccess`。两者都不是「1-2 个窄接口」，
C1 风险被低估，SHALL NOT 作为第一批。阶段 C 的「分别注入」正是指把这一个聚合参数拆成
多个窄接口构造参数，由 `BattleAssembler` 注入。

### 子批候选（按风险递增，已按上述实证重排）

| 子批 | 范围 | 风险 | 说明 |
|---|---|---|---|
| **C2（最干净）** | `SkillEffect.boundSession` | 低 | 恰好 2 个窄接口（`BattleEffectChainAccess` + `BattleConfigLookup`）；实现形态为「2 个窄接口字段 + `bindBattleSession` 拆 2 参」，`FlyEffectTest` 的 `bindBattleSession(this)` 改传 `this, this`（`BattleContextView` IS-A 两者，合法向上转型）；`resolveBattleSession()` 的 `GameUnitUtils.getSession(caster)` 返回聚合契约，同样可向上转型赋给 2 窄接口。**不触碰 3.4 / 2.x 源码锁** |
| C1 | `SightSystem` 构造参数 + `SightContext.session` + `sight/object/` 2 处 `getSession()` | 中 | 实际 3-4 能力域，需由 `BattleAssembler` 分别注入 3 个窄接口；改动集中 `sight/` 包但构造点较多 |
| C3 | `GameUnit` 根字段 + `GameUnitUtils` + `Hero`/`NPC`/`BattleNpc`/`BattleUnitFactory` 构造链 + 3 处消费端 | 高 | 唯一入口与 60+ 消费点，SHALL 最后做 |
| C4 | 4.2 聚合契约退化 / 删除 + 4.4 验收 | 高 | 跨 3.4 / 2.x 源码锁，SHALL 在 C1~C3 全部完成后单独一批 |

### 订正 4 · C2 同样存在硬阻断，阶段 C 不能按「对象逐个收窄」推进（实施前复核）

按用户确认的「C2 SkillEffect」准备实施时，全库复核 `bindBattleSession` / `boundSession` /
`resolveBattleSession` 的全部使用点，发现三处与初判冲突：

1. **方法归属订正**：`getPassiveSkillManager()` 不在 `BattleConfigLookup`，而在
   `BattleEffectChainAccess.java:22`；`BattleConfigLookup.java` 对 `getPassiveSkillManager` /
   `getEffectFactory` / `getUnitFactory` / `getAiFactory` 全部零命中。⇒ `SkillEffect` **自身**
   只用到 1 个窄接口 `BattleEffectChainAccess`（`addEffectsFromCfg` / `addEffectsFromNextCfgs` /
   `getPassiveSkillManager`），比初判的「2 个窄接口」更窄。
2. **子类 `FlyEffect` 复用同一个聚合引用**：`FlyEffect.java:38-44` 声明 4 个不同能力域的字段
   `identity`(`BattleIdentityAccess`) / `outbound`(`BattleOutboundGateway`) /
   `unitLookup`(`BattleUnitLookup`) / `notifyGateway`(`BattleNotifyGateway`)，
   `:66-69`、`:227-230`、`:714` 全部由 `resolveBattleSession()` 赋值。因此
   `resolveBattleSession()` 的返回类型必须同时是这 4 个接口的父类型 ⇒ 只能保持
   `BattleContextView`，SHALL NOT 收窄为 `BattleEffectChainAccess`。
3. **生产调用点与设计意图**：`BattleSession.java:2559-2562` 注释明确「效果链式展开需经它取
   全能力视图」并 `effect.bindBattleSession(this)`；`FlyEffectTest.RecordingSession extends
   BattleSession`，`bindBattleSession(this)` 传的就是完整根对象（生产 1 处 + 测试 2 处）。

⇒ C2 若要做，必须同时改 `FlyEffect` 的 4 个字段来源（由工厂 / `BattleEffectManager` 分别
注入）+ `SkillEffectFactory` 签名 + `BattleSession` 绑定点 + `FlyEffectTest`，已不是
「最干净的一块」。**上表 C1 / C2 的「低风险 / 最干净」判断一并作废。**

### 根因 · 聚合引用的单一来源

C1 被 `SightSystem` 三字段赋值拖住、C2 被 `FlyEffect` 子类拖住，两者同因：运行时对象共享
同一个 `BattleSession` 聚合引用（`GameUnit.getBattleSession()` → `GameUnitUtils.getSession()` /
`SightContext.getSession()` / `resolveBattleSession()`），任何单点收窄都会被复用该引用的相邻
对象或子类反制。这正是 D2「环 B」的运行时表现。

⇒ 阶段 C 的硬顺序 SHALL 重排为：**先解决聚合引用的来源（前置结构批次），再逐对象收窄
静态类型**。两条候选路径：

- **路径 A（分别注入）**：先让 `BattleUnitFactory` / `SkillEffectFactory` / `SightContext`
  由 `BattleAssembler` 分别注入各自所需的窄接口，运行时对象不再从 `getBattleSession()` 取
  同一个聚合引用；之后 4.1a~4.1c 才能独立成立。
- **路径 B（无状态门面）**：先建 `BattleContextViewFacade`（实现 13 窄接口、单行委托到 5 个
  承载者），让 `GameUnit` 注入门面而非 `BattleSession`，并同步演进 3.4 / 2.x 源码锁；
  环 B 先解除，再逐对象收窄。

两条路径都涉及跨多文件结构改动，SHALL 由用户确认终态后再开工，SHALL NOT 继续按 D4 原顺序
直接搬。

### 本轮范围与验证

本轮交付为「全库实测 + D19 订正 + tasks 4.1 拆分 + 4.0 前置结构批次登记」的文档 commit，
不改 Java 代码（C2 硬阻断已实证）。后续批次沿用 D9 三件套（编译期 0 环 + 真红 + 行为等价）
并跑全量 `mvn test`、`check_all.py` 12 步、`openspec validate --changes`；4.3 / 4.4 两个验收
测试在前置结构批次与各收窄子批完成后落地。

## D20 阶段 C 4.0 第一子批：SightContext 静态类型收窄（2026-12-01）

### 开工前注入链复核（订正 D19 路径 A 描述）

- `SkillEffectFactory` 是 `BattleEffectFactory` 内部的无参 `new SkillEffectFactory()`，
  不持有聚合契约、不由 `BattleAssembler` 装配；`SkillEffect.boundSession` 由
  `BattleSession.addEffect()` 运行时绑定（D19 订正 4）。
- `SightContext` 由 `SightSystem.java:189-191` 内部 `new`，同样不由 `BattleAssembler` 装配；
  真正由装配器注入 `session` 的运行时对象只有 `BattleUnitFactory`（:188）与 `SightSystem`（:197）。
- `BattleAssembler.java:194-225` 的 36 个 service 构造虽都传 `session`，但参数声明已是窄接口
  （阶段 A 成果），不属于本轮待收窄面。
- **单位链边界**：`GameUnitUtils.getSession(unit)` 是 60+ 消费点取「全能力集合」的唯一入口，
  纯分别注入无法让 `GameUnit` 字段脱离聚合契约；单位链要么保留聚合门面（路径 B），要么把
  60+ 消费点逐个改为按能力注入。本批不触碰单位链。

### 实施形态

选 `SightContext` 作为第一子批：它是 7 个运行时对象之一、消费面最小，且不牵动
`SightSystem` 的 20+ 处测试构造点。

| 文件 | 改动 |
|---|---|
| `sight/api/SightContext.java` | 字段 `BattleContextView session` 拆为 4 个窄接口字段 `playerLookup` / `configLookup` / `identity` / `effectChain`；两个构造器改为按能力域传参；删 `getSession()`，新增 `getConfigLookup()` / `getIdentity()`；`getPlayerLookup()` 返回窄接口字段；`getSightNotifyService()` 改经 `effectChain.getSightSystem()` |
| `battle/system/SightSystem.java:189-191` | 创建 `SightContext` 时把同一个 `session` 按 4 个能力域视图分别传参（`BattleContextView` IS-A 全部 4 个窄接口，合法向上转型）；**不改 `SightSystem` 构造签名** |
| `sight/object/BuffSightObject.java:115-116` | `ctx.getSession().getCurrentBattleTimeMillis()` → `ctx.getIdentity().getCurrentBattleTimeMillis()` |
| `sight/object/RangeSightObject.java:164` | `ctx.getSession()` → `ctx.getConfigLookup()` |
| 4 个测试文件共 4 处 `new SightContext(...)` | 适配 5 参窄接口构造器（`CssSightMgrExtraLightTest` 2 处、`CssSightMgrDoSightDiffIntegrationTest` 1 处、`CssSightSourceAdapterTest` 1 处） |

方法归属实证：`resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` ∈ `BattlePlayerLookup`；
`getCurrentBattleTimeMillis` ∈ `BattleIdentityAccess`；`getSightSystem` ∈ `BattleEffectChainAccess`；
`getSkillConfig` ∈ `BattleConfigLookup`（`BattleConfigLookup` 只有 10 个配置 getter，
`getPassiveSkillManager` / `getEffectFactory` / `getUnitFactory` / `getAiFactory` 全零命中）。

### 验收测试

新增 `SightContextNarrowingTest`（5 用例，方法名均带 `runtimeObjectNarrowed`）：① `SightContext`
源码零 `BattleContextView` / 零 `getSession()`、4 窄接口字段齐备；② 4 个 getter 返回构造时
注入的同一实例；③ 玩家查询能力仍委托到注入的窄接口（对称断言防假绿）；④ 两个 sight object
改用窄接口 getter；⑤ `SightSystem` 创建点按 4 个能力域分别传参。tasks 4.3 的完整
`RuntimeObjectContextNarrowingTest`（断言 7 个运行时对象）SHALL 在 7 个对象全部收窄后
一次性建立，本批不预先建半吊子验收类。

### 真红与验证

- **与本批相关的真红**：临时在 `SightContext` 类体内注入含 `BattleContextView getSession()`
  的注释，跑 `-Dtest=SightContextNarrowingTest` → `returncode 1` /
  `Tests run: 5, Failures: 1, Errors: 0` → `finally` 恢复，`RED:` 残留计数 0。
  显式区分 `Failures: 1` 与 `Errors: 0`，确认真红来自断言失败而非文件找不到。
  两处踩坑：① Windows 下 `subprocess` 找不到 `mvn`（`FileNotFoundError [WinError 2]`），
  按项目既有约定改用 `shutil.which('mvn')` 解析绝对路径；② 首版测试直接用
  `Files.readString(Path.of("scene-server/src/..."))`，surefire 工作目录是 `scene-server/`
  模块根，导致 `NoSuchFileException`（首次真红的 3 个 `Errors` 即由此产生，属假红）。
  按 `BattleThreadGateNoDuplicationTest` / `BattleFacadeBehaviorParityTest` 的既有
  `repoRoot()`（向上探测 `common/pom.xml` + `scene-server/pom.xml`）改为
  `repoRoot().resolve(rel)` 后正常态 5/5 全绿、真红为真红。
  **后续源码锁测试 SHALL 复用 `repoRoot()`，不得直接用模块相对路径。**
- **编译期 0 环**：`mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS。
- **Dagger 真红沿用基线**：本批未触达 `battle/di` 与 Dagger 图，按 D17 / D18 先例不做空验证，
  沿用 3.3e（`8a04236e`）基线。
- 8 个改动 Java 文件实测均为纯 CRLF（CR=LF），`mvn spotless:apply` 后 Spotless 8 files clean。
- 正常态定向：`mvn -pl scene-server -am test -Dtest=SightContextNarrowingTest` 5/5 全绿。
- 全量 `mvn test`：8 模块 BUILD SUCCESS。
- `check_all.py` 12 步 `ALL CHECKS PASSED`（`java-size: allowlist=2 skipped=2 violations=0 stale=0`、
  `layer-hygiene: scanned=1313 violations=0`、`encoding: scanned=2996 violations=0`）。
- `openspec validate --changes`：`1 passed, 0 failed`。
- 第 6 步 hotswap structural diff 以 report 模式记录 `SightContext` 的 P1 结构变更
  （+2 方法 / -2 方法 / +4 字段 / -1 字段）；按 `JVM热更友好编码规范.md`，结构变更 SHALL
  走停服更新，patch 发布才阻断，本批 report 模式不阻断。

### 状态

4.0 前置结构批次**未整体完成**：本批只完成 `SightContext` 的静态类型收窄；
`SightSystem` 构造参数仍是 `BattleContextView`（下一步可拆成 3 个窄接口参数，由
`BattleAssembler` 分别注入）；`BattleUnitFactory` / 单位链 / `SkillEffect` 线未动。
阶段 C 不得宣告完成。

## D21 阶段 C 4.0 第二子批：SightSystem 构造参数拆分（2026-12-01）

### 范围

承 D20 第一子批。用户明确要求「拆分视线系统构造参数」，把 `SightSystem` 构造签名里的
`BattleContextView session` 换成按能力域声明的窄接口参数。

### 实测：`session` 在 SightSystem 里触及 5 个能力域

`SightSystem.java:181-192` 原构造把同一个 `session` 赋给 3 个字段并 4 次传给 `SightContext`：

| 用途 | 字段 / 调用 | 能力域 |
|---|---|---|
| `getBattleUnicastOutboundInternal()` / `getBattleOutboundInternal()` | `outbound`（:59） | `BattleOutboundGateway` |
| `getCurrentBattleTimeMillis()` / `getBattleId()` | `identity`（:61） | `BattleIdentityAccess` |
| `isPlayerObserver()` / `resolvePlayerGuidByHeroObjGuid()` | `playerView`（:63） | `BattlePlayerLookup` |
| `SightContext` 第 2 参 `getSkillConfig()` | `configLookup` | `BattleConfigLookup` |
| `SightContext` 第 4 参 `getSightSystem()` | `effectChain` | `BattleEffectChainAccess` |

`PlayerRegistry implements BattlePlayerLookup, InBattleDao`（:14），故原第二参数
`playerLookup` 是独立承载者，与 `playerView`（来自 session）语义不同，SHALL NOT 合并。

### 实施

| 文件 | 改动 |
|---|---|
| `battle/system/SightSystem.java` | 删 `import BattleContextView`，新增 `BattleConfigLookup` / `BattleEffectChainAccess`；构造签名拆为 7 参：`BattleOutboundGateway outbound` / `BattleIdentityAccess identity` / `BattlePlayerLookup playerView` / `BattleConfigLookup configLookup` / `BattleEffectChainAccess effectChain` / `BattlePlayerLookup playerLookup` / `UnitRegistry unitRegistry`；字段逐字从对应参数赋值；`new SightContext(playerView, configLookup, identity, effectChain, new NowMillisSupplier(this), unitRegistry)` |
| `battle/di/BattleAssembler.java:197` | `new SightSystem(session, session, session, configLookup, session, playerRuntimeService.getPlayerRegistry(), unitRegistry)` —— `configLookup` 用独立承载者 `BattleConfigLookupImpl`（与 `session.getSkillConfig()` 返回同一配置实例，行为等价），其余 4 个能力域仍由 `session` 提供（`BattleEffectChainAccess` 无独立承载者） |
| 10 个测试文件共 21 处 `new SightSystem(...)` | 由 3 参改为 7 参；传 `BattleSession` mock 的多个窄接口视图（mock IS-A 全部 5 个接口，合法向上转型），`playerLookup` / `unitRegistry` 参数不变 |

**行为等价口径**：本批只改构造参数类型与赋值来源，不改任何方法体；`SightContext` 的 4 个窄接口
仍由同一个 `session` 的不同视图提供（D20 形态），故无协议 / 数值 / 时序变化。

### 验收测试

- 演进 `SightContextNarrowingTest` 第 5 用例：断言 `SightContext` 创建点改为
  `playerView, configLookup, identity, effectChain,`，并对称断言 `session, session, session, session`
  已消除。
- 新增 `SightSystemConstructorNarrowingTest`（4 用例，方法名均带 `runtimeObjectNarrowed`）：
  ① `SightSystem` 源码零 `BattleContextView`；② 7 个窄接口构造参数齐备；③ 字段逐字来自对应
  窄接口参数、对称断言 `this.outbound = session;` 已消除；④ `BattleAssembler` 按 7 参注入且
  `configLookup` 为独立承载者。复用 `repoRoot()` 定位（D20 教训）。

### 真红与验证

- 真红：临时在 `SightSystem` 类体内注入含 `BattleContextView` 的注释，跑
  `-Dtest=SightSystemConstructorNarrowingTest` → `returncode 1` /
  `Tests run: 4, Failures: 1, Errors: 0` → `finally` 恢复，`RED:` 残留 0。
- 编译期 0 环：`mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS。
- 14 个改动 Java 文件实测纯 CRLF（CR=LF），`mvn spotless:apply` 后 14 files clean。
- 定向回归 15 类 101 用例全绿（两个 NarrowingTest 5+4、`SightSystemTest` 20、
  `SightSystemIntegrationTest` 3、`RemoveUserFromSightCallTest` 5 及其余 sight 类）。
- 全量 `mvn test`、`check_all.py` 12 步、`openspec validate --changes` 结果见本批提交记录。
- Dagger 真红沿用 3.3e 基线（本批未触达 `battle/di` 的 Dagger 绑定，只改装配器调用点）。
- 第 6 步 hotswap structural diff `mode=report files=2 compared=2 changes=0`：脚本判据只覆盖
  P1 增删方法/字段、P5 枚举值、P6 类层次，构造参数类型变化不在其静态判据内（§3.3 保守检测）。
  但构造签名变更按 `JVM热更友好编码规范.md` 3.2 仍属结构变更，SHALL 走停服更新、
  patch 发布才阻断，不得把 `changes=0` 当成可 patch 的证据。

### 状态

4.0 前置结构批次仍未整体完成：`BattleAssembler` 的 5 个能力域参数里 4 个仍传 `session`
（`BattleEffectChainAccess` 无独立承载者，`BattleOutboundGateway` 的承载者 `notifyGateway`
在装配顺序上晚于 `sightSystem`）；单位链（`GameUnit`）与 `SkillEffect` 线未动。
阶段 C 不得宣告完成。

## D22 阶段 C 4.0 第三子批：装配器 SightSystem 剩余会话参数拆分（2026-12-01）

### 范围（用户确认）

用户明确「拆分装配器剩余会话参数」指上一批 `new SightSystem(...)` 里剩下的 4 个 `session`
实参（四个候选项中选 A）。开工前实测把范围歧义摆清楚：

- `BattleAssembler.java` 里 `session` 共 **67 处**、**25 行**构造调用；
- 6 个接口（`BattleOutboundGateway` / `BattleEffectChainAccess` / `BattleUnitSpaceLookup` /
  `BattlePlayerIntentLookup` / `BattleGuideAccess` / `BattleLifecycleAccess`）全库无独立实现类
  （`grep implements ...` 零命中，只有 `BattleContextView extends` 它们）；
- `BattleNotifyGateway` 有 `notifyGateway`，但 `BattleNotifyGatewayImpl` 依赖 `sightSystem`，
  在装配顺序上晚于 `sightSystem`（:232 vs :197），存在环，SHALL NOT 提前；
- 能安全换成独立承载者的只有 `BattleConfigLookup`→`configLookup`、
  `BattleUnitLookup` / `BattlePlayerLookup` / `BattleIdentityAccess` /
  `BattleRobotSkillMemoryAccess`→`lookupGateway`。

各 service 构造器的窄接口参数类型已全量解析（61 个 `new Xxx` 类），证实绝大多数构造参数
落在上述 6 个「无承载者」接口与 `BattleNotifyGateway` 上，故「装配器全部 60+ 实参」选项
在当前结构下无法一次性拆分。

### 实施

`BattleAssembler.java:197`：

```java
// 前
new SightSystem(session, session, session, configLookup, session, ...);
// 后
new SightSystem(session, lookupGateway, lookupGateway, configLookup, session, ...);
```

把第 2 参 `BattleIdentityAccess identity` 与第 3 参 `BattlePlayerLookup playerView`
从 `session` 换成 `lookupGateway`；第 1 参 `BattleOutboundGateway outbound`（`notifyGateway`
有环）与第 5 参 `BattleEffectChainAccess effectChain`（无承载者）保留 `session`。

### 行为等价实证

`BattleSession.java` 里这 4 个能力方法均单行委托到 `lookupGateway`：

| 方法 | 委托点 |
|---|---|
| `getBattleId()` | `return lookupGateway.getBattleId();`（:870） |
| `getCurrentBattleTimeMillis()` | `return lookupGateway.getCurrentBattleTimeMillis();`（:1961） |
| `resolvePlayerGuidByHeroObjGuid(...)` | `return lookupGateway.resolvePlayerGuidByHeroObjGuid(...);`（:2715） |
| `isPlayerObserver(...)` | `return lookupGateway.isPlayerObserver(...);`（:2739） |

`BattleLookupGatewayImpl.isPlayerObserver` 保留 `playerGuid > 0` 短路（:96-97），与根对象
委托路径逐字一致。⇒ 传 `lookupGateway` 只是跳过一层 facade 单行委托，行为严格等价。

### 验收测试演进

`SightSystemConstructorNarrowingTest` 第 4 用例改为断言新注入形态 + 对称断言旧形态消除 +
`playerLookup` / `unitRegistry` 参数不变；新增第 5 用例断言 `BattleSession` 的 4 个能力方法
均委托到 `lookupGateway`（行为等价性源码锁）。定向回归纳入 `BattleLookupGatewayParityTest`。

### 真红与验证

- 真红：临时把 `BattleAssembler` 的 `new SightSystem(...)` 恢复为 4 个 `session` 的旧形态，
  跑 `-Dtest=SightSystemConstructorNarrowingTest` → 第 4 用例 FAIL（`Failures: 1 / Errors: 0`）
  → `finally` 恢复。
- 编译期 0 环 / 定向回归 / 全量 `mvn test` / `check_all.py` 12 步 / openspec validate 结果
  见本批提交记录。
- Dagger 真红沿用 3.3e 基线（本批只改装配器调用点实参，不改图绑定）。

### 状态

4.0 前置结构批次仍未整体完成：`BattleAssembler` 里 `session` 仍有 **65 处**（25 行构造调用
中除本行外的 24 行 + `attachServices` 2 处 + `BattleUnitFactory` 等）；其中 6 个无承载者接口
与 `notifyGateway` 的顺序环需路径 B / 4.1c 才能彻底消除。单位链与 `SkillEffect` 线未动。
阶段 C 不得宣告完成。

## D23 阶段 C 4.0 收尾规划：剩余 session 参数的承载者方案（2026-12-01，本轮仅规划、不改代码）

### Context 与目标

用户要求「规划剩余参数承载者方案」。承 D20~D22：4.0 三个子批已把 `SightContext` /
`SightSystem` / 装配器 `SightSystem` 注入点的静态类型收窄，但 `BattleAssembler` 里 `session`
仍有 65 处。本轮**只产出方案与分批计划，不改 Java 代码**，方案确认后再逐批实施。

### 现状实测（全库 `src/main/java`）

**接口 / 实现者矩阵**（方法数为接口自身声明数，`extends` 另计）：

| 接口 | 声明方法 | 独立实现者 | 状态 |
|---|---|---|---|
| `BattleConfigLookup` | 10 | `BattleConfigLookupImpl` | 已用（`configLookup`） |
| `BattleUnitLookup` | 4 | `BattleLookupGatewayImpl` / `UnitRegistry` | 已用（`lookupGateway`） |
| `BattlePlayerLookup` | 4 | `BattleLookupGatewayImpl` / `PlayerRegistry` | 已用（`lookupGateway`） |
| `BattleIdentityAccess` | 9 | `BattleLookupGatewayImpl` / `BattleIdentityAccessImpl` | 已用（`lookupGateway`） |
| `BattleRobotSkillMemoryAccess` | 1 | `BattleLookupGatewayImpl` / `...Impl` | 已用 |
| `BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` | 43 / 12 / 39 | `BattleUnitCapabilityGatewayImpl` | 已用（service 构造参数未声明这 3 个） |
| `BattleEffectChainAccess` | 15 | **无** | 待建 |
| `BattleUnitSpaceLookup`（extends `BattleUnitLookup`） | 12 | **无** | 待建 |
| `BattlePlayerIntentLookup`（extends `BattlePlayerLookup`） | 8 | **无** | 待建 |
| `BattleGuideAccess` | 7 | **无** | 待建 |
| `BattleLifecycleAccess` | 9 | **无** | 待建 |
| `BattleOutboundGateway` | 20 | 仅 `BattleNotifyGatewayImpl` 间接（implements 子接口 `BattleNotifyGateway`） | 顺序环 |
| `BattleNotifyGateway`（extends `BattleOutboundGateway`） | 18 | `BattleNotifyGatewayImpl` | 顺序环 |
| `BattleMessageGateway` | 2 | `BattleMessageGatewayImpl` | 顺序环 |
| `BattleContextView` | 0（extends 13） | 仅 `BattleSession` | 聚合契约 |

- 5 个「零实现者」接口合计 **51 方法**，正是 3.3e 的「5 接口 51 方法」；其中 **18 个**纯委托
  方法已迁到 `BattlePartialCapabilityGatewayImpl`，**33 个**按规则级硬约束必须留在
  `BattleSession`（11 个 `gateHelper` 门禁、12 个测试子类 / `GuideBattleSession` 覆写、
  9 个传 `this` / 调私有方法 / 写字段 / 静态常量、1 个 `getFinishRules()` setter 陷阱，见 D15/D16）。
- `BattleContextView` 的 13 个父接口声明方法合计 185，加上 3 个父契约
  （`BattleUnitLookup` 4 + `BattlePlayerLookup` 4 + `BattleOutboundGateway` 20）合计 **213**
  ——与 3.4 `BattleFacadeBehaviorParityTest` 锁定值一致。
- **装配顺序环**：`BattleNotifyGatewayImpl` 构造依赖 `SightSystem`(:197) /
  `ActionStateSyncSystem`(:199) / `SkillStateSyncSystem`(:202) / `BattleNotifyService`(:218) /
  `BattleUnitEventBridgeService`(:221)，故只能在 :232 创建；`BattleMessageGatewayImpl` 依赖
  `BattleActorRuntime`(:229)，故 :230 创建。二者都晚于需要它们的 service（如
  `BattleUnitTickSystem`(:211) 声明 `BattleMessageGateway` 参数）。且
  `BattleNotifyGatewayImpl` 的广播方法委托回 `SightSystem`，`SightSystem` 的 `outbound`
  字段又是 `BattleOutboundGateway` ⇒ **天然互相依赖**，不能靠单纯调整创建顺序解环。

### 硬约束（方案必须同时满足）

1. **33 个保留方法**（D15/D16）SHALL 留在 `BattleSession`：线程门禁由 facade 收口、
   测试子类 / `GuideBattleSession` 覆写按 LSP 保留、传 `this` / 调私有方法 / 写字段 /
   静态常量不得下沉。⇒ 承载者若要 implements 完整窄接口，只能**单行委托回根对象**。
2. **3.4 / 2.x 源码锁**：`BattleFacadeBehaviorParityTest` 锁定 14 直接接口集合、
   `VIEW_PARENTS` 13 个、`DECLARED_METHOD_COUNTS` 17 接口 / 213 方法、
   `BattleContextView.class.isAssignableFrom(BattleSession.class)`；
   `BattleContextViewContractTest` 锁定 13 窄接口覆盖全部方法、`BattleSession` 实现全部 13 个。
   ⇒ 方案 SHALL NOT 改 `BattleSession` 的 implements 列表、SHALL NOT 改 `BattleContextView`
   的父接口集合。
3. **规模门禁**：单类 ≤2000 有效行、单方法 ≤200 有效行；`check_java_size.py` 第 12 步全量硬门禁。
4. **热更形态**：一文件一主体、禁 lambda / 方法引用 / 匿名类 / `switch`；新增类各自独立文件。
5. **编译期图**：承载者由 `BattleAssembler` 装配、不入 Dagger 图（D8 / D13），运行态循环引用
   在 Java 运行时允许，但 SHALL NOT 反向注入图内 L0 provider。

### 候选方案对比

| 方案 | 做法 | 新增类方法数 | 改动面 | 撞源码锁 | 评价 |
|---|---|---|---|---|---|
| **A 剩余能力门面（推荐）** | 新建 `BattleResidualCapabilityFacade`，implements 7 个「零实现者 + 顺序受限」接口（`BattleEffectChainAccess` / `BattleUnitSpaceLookup` / `BattlePlayerIntentLookup` / `BattleGuideAccess` / `BattleLifecycleAccess` / `BattleNotifyGateway` / `BattleMessageGateway`），**全部方法单行委托回 `BattleSession`**；由 `BattleAssembler` 在 :163 前创建，25 行构造调用中对应参数改传该门面 | 约 **99**（71 声明 + 28 继承自父契约 / 父接口） | 1 新类 + `BattleAssembler` 25 行 | 否 | 改动集中、风险最低；`session` 可降到约 5 处；单位链（`BattleUnitFactory` / `GameUnit`）仍需后续批次 |
| B 全量聚合门面 | 新建 `BattleContextViewFacade implements BattleContextView`，213 方法全量单行委托；同时替换 `BattleUnitFactory(session)` | 213 | 1 新类 + `BattleAssembler` 25 行 + 单位链 | 否（约束 2 仍满足） | 一步到位消除绝大多数 `session`，但类更大、单位链与 60+ 消费点风险集中 |
| C 分组承载者 + 改 service 签名 | 把 5 个零实现者接口按可迁方法拆成新窄接口，建多个承载者；25 行 service 构造器签名同步改 | 51（拆散） | 36 个 service 文件 + 25 行构造 | 是（改接口集合） | 真正 ISP，但撞约束 1 的 33 个保留方法与约束 2，工作量最大 |
| D 仅解顺序环 | 把 `notifyGateway` / `messageGateway` 提前创建、其依赖的 service 改 setter 注入 | 0 | `BattleAssembler` 顺序 + 2 个承载者 | 否 | 只能解决 3 个顺序受限接口，5 个零实现者接口仍需门面；且引入 setter / 可变字段 |

### 推荐方案 A 的分批计划

- **批 1（4.0d）**：新建 `BattleResidualCapabilityFacade`（约 99 个单行委托方法，独立文件、
  纯委托无运行态字段，仅持有 `BattleSession` 引用）。方法体 SHALL 逐字保持 `BattleSession`
  的现有语义（含 `gateHelper` 门禁方法的转发）。用脚本按接口方法签名生成，生成后
  `mvn -pl scene-server -am clean compile` 验编译期 0 环。
- **批 2（4.0e）**：`BattleAssembler` 25 行构造调用中，声明为上述 7 个接口（含
  `BattleOutboundGateway` 间接）的 `session` 实参改传 `residualFacade`；已有承载者的
  5 类参数继续用 `configLookup` / `lookupGateway`。**保留** `session` 的约 5 处：
  `attachServices(this)` ×2、`BattleUnitFactory(session)`、`BattleLifecycleCoordinator(session, ...)`、
  `SessionHeartbeatDelegate(session)`（需具体类型或聚合契约）。
- **批 3（验收）**：演进 `SightSystemConstructorNarrowingTest` / 新建
  `RuntimeObjectContextNarrowingTest`（4.3 的完整 7 对象断言），新增
  `BattleResidualFacadeDelegationOnlyTest`（零运行态字段、方法体仅单行委托、编译期图仍为 DAG），
  源码锁真红 + 全量 `mvn test` + `check_all.py` + `openspec validate`。
- **批 4（4.1c / 路径 B）**：单位链 `BattleUnitFactory` / `GameUnit.battleSession` /
  `GameUnitUtils.getSession()` 的 60+ 消费点——按 D19 订正 4，纯分别注入无法闭环，
  SHALL 在方案 B（全量门面）或「消费方逐个按能力注入」之间单独决策，不在 4.0 范围内。
- **批 5（4.2 / 4.4）**：聚合契约退化 / 删除 + 3.4 / 2.x 源码锁同步演进，最后做阶段 D / E。

### 方案 A 的关键风险

1. **委托回根对象不构成「解环」**：facade → `BattleSession` → gateway 仍是运行时环，
   只是把「service 直接持有根对象」改成「service 持有门面」。按 D8，门面由装配器 new、
   不入编译期图，故编译期 0 环不变；但 SHALL NOT 在文档里宣称「环已消除」，
   只能说「运行时对象的静态依赖面从聚合契约收窄到门面」。
2. **99 个委托方法的等价性**：`submitMessage` / `processBattleMessage` 等含自调用重载、
   动态分派与线程门禁，SHALL 逐字复制 `BattleSession` 的委托语句（D9 / D11 教训），
   不得改成「直接调 `messageGateway`」而绕过子类覆写。
3. **规模 / 形态**：99 方法约 350 有效行，远低于 2000；但 SHALL 用 `implements` 单一类、
   不在类内声明嵌套类型 / lambda / `switch`（约束 4）。
4. **源码锁**：新增类不 implements `BattleContextView` / 不改 `BattleSession` 的 implements，
   3.4 的 `DIRECT_INTERFACES` / `VIEW_PARENTS` / 213 方法数与 `isAssignableFrom` 全部不变，
   `BattleContextViewContractTest` 的 13 接口覆盖判定也不变。

### 本轮范围

仅规划：D23 方案 + tasks 4.0d~4.0e 的待确认批次登记。**不改 Java 代码、不勾选任务**。
方案（A / B / C / D）由用户确认后，再从批 1 开始逐批实施，每批独立本地 commit。

## D24 阶段 C 4.0 方案 A 批 1：新建 BattleResidualCapabilityFacade（2026-12-02）

### 范围与编号订正

用户经 AskUserQuestion 确认「方案 A 剩余能力门面（推荐）」。本批按 D23 分批计划只做批 1：
新建门面类，**不改 `BattleAssembler`（批 2 才接线）、不写验收测试（批 3）**。

D23 把「批 1」记作 4.0d、「批 2」记作 4.0e，与 tasks.md 里 4.0d = 方案确认、
4.0e = 批 1~3 的登记错位。本轮按 tasks 实际编号订正：

| tasks 项 | 含义 | 本轮状态 |
|---|---|---|
| 4.0d | 方案确认（A / B / C / D） | 已确认 A，勾选 |
| 4.0e | 批 1：建门面类 | 本轮完成，勾选 |
| 4.0f | 批 2：`BattleAssembler` 25 行改参 | 待办（新增） |
| 4.0g | 批 3：验收测试 + 源码锁真红 + 全量验证 | 待办（新增） |

### 实施形态

- 新增 `scene-server/.../battle/world/BattleResidualCapabilityFacade.java`（567 行，纯 CRLF、
  UTF-8 无 BOM、无行尾空白、无 >120 字符行）。
- `implements` 7 个「零实现者 / 顺序受限」窄接口 + `InBattleController`：
  `BattleEffectChainAccess`(15) / `BattleUnitSpaceLookup`(12) / `BattlePlayerIntentLookup`(8) /
  `BattleGuideAccess`(7) / `BattleLifecycleAccess`(9) / `BattleNotifyGateway`(18) /
  `BattleMessageGateway`(2)；3 个父契约 `BattleUnitLookup`(4) / `BattlePlayerLookup`(4) /
  `BattleOutboundGateway`(20) 经 extends 纳入，合计 **99** 个 `@Override` 方法。
- 99 个方法全部单行委托（99 处 `session.`）：`return session.xxx(args);` 或 `session.xxx(args);`，
  4 处长调用按 120 行宽折行，无一处复制实现体。类内仅 1 个委托目标引用字段，
  无其它运行态字段、零门禁模板、零 `gateHelper`、零 lambda / 方法引用 / 匿名类 /
  `switch` / 嵌套类型。
- 由 `BattleAssembler` 装配、不入编译期 Dagger 图（D8 / D13）。**本批门面尚无调用点**，
  是批 2 接线前的中间态；SHALL NOT 宣称运行时环已消除（D23 关键风险 1）。

### 实证订正 · 层次契约拦截（D23 约束表遗漏）

首版字段为 `private final BattleSession session;`，`check_all.py` 第 9 步
`BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary`（:303-311）报：

> `BattleResidualCapabilityFacade field session must not hold a battle state container`

判据是**精确类型比较**——`InBattleController` 实现类的字段 SHALL NOT 是
`UnitRegistry.class` 或 `BattleSession.class`。这与 3.3d 同类拦截（把
`BattleLookupGatewayImpl` 字段类型由 `UnitRegistry` 改为 `BattleUnitLookup` 窄接口）
完全同构，D23 的 5 条硬约束未把该门禁列入。

修复：字段静态类型由具体根类 `BattleSession` 收窄为聚合契约 `BattleContextView`；
构造器参数仍为 `BattleSession`（`BattleSession implements BattleContextView`，由 3.4
`BattleContextView.class.isAssignableFrom(BattleSession.class)` 锁定），运行时是同一个
根对象 ⇒ 99 个委托方法的动态分派、线程门禁、测试子类 / `GuideBattleSession` 覆写与
`submitMessage` 自调用重载语义全部不变。这同时是阶段 C 要的「类型从具体战斗根类
收成契约」的一次收窄，比 D23 原描述（仅持有 `BattleSession` 引用）更贴合目标。

`BattleContextView` 覆盖 99 个方法的实证：13 个父接口含本批 7 个主接口；3 个父契约经
`BattleUnitSpaceLookup extends BattleUnitLookup` / `BattlePlayerIntentLookup extends
BattlePlayerLookup` / `BattleNotifyGateway extends BattleOutboundGateway` 间接纳入。
`mvn -pl scene-server -am clean compile` 编译成功即证明 99 处 `session.xxx()` 均可解析。

### 硬约束复核（D23 硬约束）

1. 33 个保留方法（D15/D16）仍留在 `BattleSession`，门面只做委托 ✓
2. `BattleSession` implements 列表与 `BattleContextView` 父接口集合均未改；
   3.4 的 17 接口 / 213 方法、`VIEW_PARENTS` 13 个与 `isAssignableFrom` 全部不变 ✓
3. 规模：567 行 / 有效行远低于 2000，单方法最长 3 行 ✓
4. 热更形态：一文件一主体，无 lambda / 方法引用 / 匿名类 / `switch` / 嵌套类型 ✓
5. 编译期图：门面不入图，图仍为 DAG ✓

### 验证（D9 三件套 + 门禁）

- 编译期 0 环：`mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS。
- Dagger 真红沿用 3.3e 基线：本批只新增非图内类、不改图绑定，空验证无意义
  （D9 / 4.0b 先例）。
- 行为等价性测试按 D23 分批计划放在批 3（`BattleResidualFacadeDelegationOnlyTest`），
  本批验收口径为「99 处单行委托 + 编译解析 + 全量回归 + 12 步门禁」。
- 全量 `mvn test` / `check_all.py` 12 步 / `openspec validate --changes` 结果见本批提交记录。

### 状态

4.0 前置结构批次仍未整体完成：`BattleAssembler` 里 `session` 仍有 **65 处**，批 2（4.0f）
才把 25 行构造调用中对应参数改传门面；单位链（4.1c / 路径 B）、4.2 聚合契约退化、
4.3 / 4.4 验收均未做。**阶段 C SHALL NOT 宣告完成。**

## D25 阶段 C 4.0 方案 A 批 2：装配器 25 行构造调用按能力域改参（2026-12-02）

### 范围

承 D24：批 1 已建 `BattleResidualCapabilityFacade`（99 个单行委托方法，尚无调用点）。
本批把它接入 `BattleAssembler`，把构造调用中传 `session` 的实参按参数静态类型分别改传
门面 / 已有承载者，其余按硬约束保留。不改 service 签名、不改图绑定。

### 全库实测（D23 规划与实证的三处偏差）

脚本按「`new Xxx(` 括号匹配 + 顶层逗号切分实参 + 各 service 构造器参数类型」逐处核对：
装配器共 247 行、`session` 65 处；其中 **25 行构造调用、61 个 `session` 实参**，
参数静态类型分布：

| 参数类型 | 处数 | 本批动作 |
|---|---|---|
| 门面 implements 的 7 接口 + `BattleOutboundGateway`（间接） | 35 | 改传 `residualFacade` |
| `BattleIdentityAccess` | 14 | 改传 `lookupGateway` |
| `BattleConfigLookup` | 8 | **保留 `session`**（硬约束 1） |
| `BattleContextView` / `BattleSession`（具体类型） | 4 | 保留 `session` |
| `attachServices(this)` ×2 + 参数声明 ×2 + 门面创建 1 处 | 5 | 保留 / 新增 |

**订正 1 · D23 的「已有承载者 5 类参数继续用 configLookup / lookupGateway」与实证不符**：
这 22 处（`BattleConfigLookup` 8 + `BattleIdentityAccess` 14）在 4.0 之前**全部仍传 `session`**
（4.0a~4.0c 只改了 `SightSystem` 一行的 7 参），并非「已经在用承载者」。本批才按类型分流改参。

**订正 2 · `BattleConfigLookup` 参数 SHALL 保留 `session`**：
`BattleSession.java:445-629` 的 10 个 config getter 直接返回根对象自身字段
（`return unitConfig;` 等），由 `attachServices` 从 `configLookup` 赋值；全库 **55 处**
`setXxxConfig(...)` 调用（10 个测试类，如 `RobotBuyItemAbsorbPrepareSkillTest` /
`AltarBornSoldierSpawnTest` / `StaticBuildingSpawnTest`）在装配后覆盖这些字段。
若把这 8 处参数改传 `BattleConfigLookupImpl`，service 将拿到构造期固定的默认配置，
测试 setter 注入不再生效 ⇒ 行为回归。这是 3.3d 已登记的「8 个 config setter 陷阱」，
与 3.3e 的 33 个保留方法同属规则级硬约束，SHALL NOT 在本批绕过；留待 4.1c / 路径 B
单独决策。

**订正 3 · `session` 目标数从「约 5 处」订正为 17 处**：
D23 批 2 预估改参后降到约 5 处。实测因上述 8 处硬保留，改后 `session` 共 **17 处**
（65 → 17，减少 48 处）：8 处 `BattleConfigLookup` + 4 处具体类型 +
`attachServices` ×2 + 参数声明 ×2 + 门面创建 1 处。4.0 未整体完成，SHALL NOT 宣告收窄完成。

### 行为等价实证

- `residualFacade`（35 处）：门面字段静态类型 `BattleContextView`、构造器接收 `BattleSession`，
  运行时即同一个根对象；99 个方法全部单行委托回根对象（D24），动态分派 / 线程门禁 /
  子类覆写 / 自调用重载语义不变（D23 关键风险 1）。SHALL NOT 宣称运行时环已消除。
- `lookupGateway`（14 处）：3.3d 已把 `BattleIdentityAccess` 等 18 个方法收敛到
  `BattleLookupGatewayImpl` 且 `BattleSession` 全部单行委托；4.0c 已有把 `SightSystem` 的
  `BattleIdentityAccess` / `BattlePlayerLookup` 两参从 `session` 换成 `lookupGateway` 并通过
  全量测试的先例。全库测试 `BattleIdentityAccess` 方法覆写实测 0 处。
- `BattleConfigLookup` 8 处与具体类型 4 处保留：语义逐字不变。

### 实施形态

- `BattleAssembler` 新增 `import BattleResidualCapabilityFacade`、字段
  `public BattleResidualCapabilityFacade residualFacade;`；在构造器 :163 前
  `residualFacade = new BattleResidualCapabilityFacade(session);`（门面只存引用、不调方法，
  早于全部 service 创建，不改变装配顺序环）。
- 25 行构造调用按上表分流改参（49 处替换）；4 行因 `residualFacade` 变长超过 120 字符，
  按「逗号后断行 + 续行 12 空格」折行（规范规则 7）。纯 CRLF、无行尾空白、无 >120 行。
- **同步演进 `SightSystemConstructorNarrowingTest` 第 4 用例**：该源码锁断言
  `BattleAssembler` 里 `new SightSystem(...)` 的实参形态（D22 真红即基于此），批 2 改参后
  必须从 `session` 形态改锁 `residualFacade` 形态，并加两条对称断言防回退、一条门面创建断言
  防假绿。D23 原把该演进放批 3，实证 MUST 与改参同批，否则批 2 验证即红 —— 订正分批归属。
- 不改 `BattleContextView` 父接口集合、不改 `BattleSession` implements 列表、不改图绑定
  （3.4 / 2.x 源码锁全部不变）。

### 验证（D9 三件套 + 门禁）

- 编译期 0 环：`mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS，
  同时证明 49 处替换的类型可解析（`BattleLookupGatewayImpl` 是 `BattleIdentityAccess`、
  门面是 7 接口 + 3 父契约的子类型）。
- Dagger 真红沿用 3.3e 基线（本批只改装配器调用点实参，不改图绑定，D9 / 4.0b 先例）。
- 全量 `mvn test` 8 模块 BUILD SUCCESS；`check_all.py` 12 步 `ALL CHECKS PASSED`
  （第 9 步层次契约门禁、第 12 步 `allowlist=2 violations=0` 全绿）；
  `openspec validate --changes` 1 passed 0 failed。
- 第 6 步 hotswap structural diff（report）记录 `STRUCT P1 +field residualFacade`：新增字段属
  结构变更，日常停服更新允许，`HOTSWAP_PATCH_MODE=1` 才阻断（D21 同类订正）。

### 状态

4.0 前置结构批次仍未整体完成：`session` 仍有 17 处，批 3（4.0g）才补验收测试；
单位链（4.1c / 路径 B）、4.2 聚合契约退化、4.3 / 4.4 验收均未做。
**阶段 C SHALL NOT 宣告完成。**

## D26 阶段 C 4.0 方案 A 批 3：门面委托纯粹性验收（2026-12-02）

### 范围

承 D24 / D25：批 1 建门面、批 2 接线。本批补验收测试与源码锁真红，
并修正批 1 遗留的类 Javadoc 与字段类型不一致（规则 29）。不改 service 签名、不改图绑定。

### D23 批 3 规划的三处订正

**订正 1 · `SightSystemConstructorNarrowingTest` 已在批 2 演进**：
D23 把它列在批 3，但该源码锁断言 `BattleAssembler` 里 `new SightSystem(...)` 的实参形态
（D22 真红基于此），批 2 改参后 MUST 同批改锁 `residualFacade` 形态，否则批 2 验证即红
（见 D25）。本批不重复演进。

**订正 2 · `RuntimeObjectContextNarrowingTest`（4.3 完整 7 对象断言）本批不做**：
D19 依赖面表实测，运行时对象中仅 `SightContext`（4.0a）与 `SightSystem`（4.0b）
已收窄为窄接口；`GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` /
`GameUnitUtils` / `SkillEffect` / `BattleUnitCombatService` / `BattleUnitMovementService` /
`RobotBtUtil` 仍持有 `BattleContextView` 静态类型，属 4.1a~4.1c 范围（D19 订正 4 明确
单位链需路径 B 单独决策）。此时写「7 对象 SHALL NOT 声明 BattleContextView」必 FAIL，
SHALL NOT 用豁免或缩小清单制造假绿。**tasks 4.3 保持未勾选**，留到 4.1 完成后单独批次。
已收窄的 2 个对象由 `SightContextNarrowingTest`（5 用例）与
`SightSystemConstructorNarrowingTest`（5 用例）覆盖。

**订正 3 · `BattleResidualFacadeDelegationOnlyTest` 断言口径**：
D23 写「零运行态字段」，但门面按 D24 因层次契约必须持有 1 个 `BattleContextView` 委托目标
字段，且门面**不是** `BattleContextView` 的实现者（唯一聚合实现者仍是 `BattleSession`，
3.4 源码锁锁定）。故断言订正为「除不可变委托目标引用外零运行态字段」；
spec scenario「聚合契约退化为纯委托门面」的 4.4 完整验收（针对聚合契约实现者）
仍留到 4.2 聚合契约退化后，**tasks 4.4 保持未勾选**。

### 实施形态

- 新增 `BattleResidualFacadeDelegationOnlyTest.java`（6 用例，方法名带
  `contextViewDelegationOnly` 场景引用）：
  1. 反射断言门面仅 1 个字段、类型 `BattleContextView`（非 `BattleSession`）、private final；
  2. 99 个方法全部单行委托（99 `getDeclaredMethods()` / 99 `@Override` / 99 `session.` /
     38 `return session.`，按 `@Override` 切分逐方法体正则 `(return )?session\.\w+\(.*\);`）；
  3. 零门禁模板 / 热更敏感形态 / 业务逻辑关键字（13 个禁止模式）+ 一文件一主体；
  4. 门面不 implements `BattleContextView`、直接接口恰好 8 个、对称断言唯一聚合实现者
     仍是 `BattleSession`；
  5. `BattleComponent` / `BattleContextModule` 不含门面（不入编译期图），装配器在
     `new BattleLookupGatewayImpl(` 之前创建门面；
  6. 装配器接线形态锁定（37 `residualFacade` / 3 类名 / 17 `session` 单词 / SightSystem
     门面实参），防回退。
- 修正 `BattleResidualCapabilityFacade` 类 Javadoc：批 1 把字段静态类型收窄为
  `BattleContextView` 后，类注释仍写「只持有 {@link BattleSession} 引用」，按规则 29
  （改代码同步改注释）订正为「仅持有聚合契约视图、构造器接收 {@link BattleSession}」。
- 纯 CRLF、无 >120 行、无行尾空白；`mvn spotless:apply` 后格式稳定。

### 真红（tasks 明确要求）

临时在门面注入 `private int extraState;` 与首个方法体内 `int injected = 1;`，
跑 `-Dtest=BattleResidualFacadeDelegationOnlyTest`：
`Tests run: 6, Failures: 2`（`ninetyNineMethodsArePureDelegation` /
`facadeHoldsOnlyImmutableContractView`）、`BUILD FAILURE`；
`finally` 恢复文件后 `RESTORED=True`。证明测试不是空转绿灯。

### 验证（D9 三件套 + 门禁）

- 编译期 0 环 / Dagger 真红沿用批 2 基线（本批只新增 src/test 验收 + 改类注释，不改生产逻辑
  与图绑定，D9 / 3.4 先例）。
- 定向回归 5 类 64 用例全绿（`BattleResidualFacadeDelegationOnlyTest` 6 /
  `SightSystemConstructorNarrowingTest` 5 / `SightContextNarrowingTest` 5 /
  `BattleFacadeBehaviorParityTest` 8 / `BattleLayerContractTest` 40）。
- 全量 `mvn test` / `check_all.py` 12 步 / `openspec validate --changes` 结果见本批提交记录。

### 状态

4.0 前置结构批次（4.0a~4.0g）至此全部完成，但阶段 C 未整体完成：
`session` 仍有 17 处（8 处 `BattleConfigLookup` 硬保留 + 4 处具体类型 + 5 处装配期），
单位链（4.1c / 路径 B）、4.2 聚合契约退化、4.3 / 4.4 完整验收、阶段 D / E 均待办。
**阶段 C SHALL NOT 宣告完成。**

## D27 阶段 C 4.1 开工前全库实测（2026-12-02，本轮仅调研、不改代码）

### Context 与目标

4.0 前置结构批次（D20~D26）已全部落盘：方案 A 的 `BattleResidualCapabilityFacade` 建好并接线，
`BattleAssembler` 的 `session` 从 65 处降到 17 处。本轮在 4.1 动手前重扫全库
`src/main/java` 的 `BattleContextView` 静态类型残留，订正 D19 在 4.0 之前给出的清单与
tasks 4.1a~4.1c，并给出 4.1 的可执行子批划分。**本轮不改 Java 代码。**

### 订正 1 · 4.0 后 `BattleContextView` 静态类型全景（17 生产文件，按性质分 6 组）

全库 `grep -rln BattleContextView --include=*.java */src/main/java` 命中 17 文件。逐行剔除
import / Javadoc 后，真实类型位置分 6 组：

| 组 | 文件 | 位置 | 是否待收窄 |
|---|---|---|---|
| A 契约定义与根对象实现 | `BattleContextView.java:11` / `BattleSession.java:125` | 接口声明 / `implements` 列表 | 否（3.4 / 2.x 源码锁锁定 14 直接接口、13 父接口、213 方法） |
| B 门面委托目标 | `BattleResidualCapabilityFacade.java:49` | `private final BattleContextView session;` | 否（D24 层次契约要求 controller 不持具体 `BattleSession`，这是刻意收窄） |
| C Javadoc 文字 | `BattleCombatAccess.java:14` / `BattleMovementAccess.java:15` / `UnitRegistry.java:26` / `BattleSession.java:2513,2518,2523` | 注释 | 否，但 4.2 清理残留引用时 SHALL 同步 |
| D 单位链（6 文件） | `GameUnit.java:35,227` / `Hero.java:163` / `NPC.java:75` / `BattleNpc.java:12` / `BattleUnitFactory.java:22,24` / `GameUnitUtils.java:596,602,608,613` | 字段 + 构造参数 + 3 局部变量 + `getSession()` 返回 | **是，4.1c 主战场** |
| E 效果链（1 文件） | `SkillEffect.java:67,145,149,210,263,291,312` | `boundSession` 字段 / `bindBattleSession` / `resolveBattleSession()` / 4 局部变量 | **是，4.1a，硬阻断见订正 4** |
| F 消费端（3 文件） | `RobotBtUtil.java:19` / `BattleUnitCombatService.java:260,278,436,773` / `BattleUnitMovementService.java:91,112,143,193,248,311,398,512,642,663,752,811` | 方法返回 / 局部变量 / 私有方法参数 | **是，随 4.1c 一并** |

`SightContext.java` / `SightSystem.java` 已从命中集合消失；`sight/object/` 全目录
`getSession()` 生产零命中。

### 订正 2 · D19 清单与 tasks 4.1 的偏差（4.0 已替 4.1b 完成主体）

- D19「7 个运行时对象」= 前 6 + `SkillEffect`；`SightContext` 已由 4.0a 改为 4 窄接口字段
  （`SightContext.java:23-32`），不再是聚合契约 ⇒ **订正为 6 个**：`GameUnit` / `Hero` /
  `NPC` / `BattleNpc` / `BattleUnitFactory` / `SkillEffect`。
- D19「5 处消费端」中 `SightSystem` 已由 4.0b/4.0c 拆为 7 窄接口构造参数
  （`BattleAssembler.java:200`）⇒ **订正为 4 处**：`GameUnitUtils` /
  `BattleUnitCombatService` / `BattleUnitMovementService` / `RobotBtUtil`
  （`GameUnitUtils` 同时是单位链入口，见订正 6）。
- tasks 4.1b（C1）的三项实体——`SightSystem` 构造参数、`SightContext.session`、
  `sight/object/` 2 处 `getSession()`——**已由 4.0a/4.0b/4.0c 全部落地**，本轮实证零残留
  ⇒ 4.1b SHALL 勾选为「已由 4.0 完成」，其尾项「`BattleUnitFactory` 分别注入」实属单位链，
  归并到 4.1c，不再单开工。
- spec Requirement 3 点名的 6 个运行时对象中 `SightContext` 已合规；
  `SightContextNarrowingTest`（5 用例，`runtimeObjectNarrowed`）已部分交付 4.3。

### 订正 3 · 消费端「既成事实」被再次扩大

D19 订正 2 只点名 `RobotBtUtil` 约 60 处与 `sight/object/`。本轮补到 3 个新增证据：

- `SkillEffectFactory.java:50`：`BattleIdentityAccess identity = GameUnitUtils.getSession(caster);`；
- `NpcUtils.java:94`：`BattleConfigLookup session = npc.getBattleSession();`；
- `BattleUnitMovementService.java:642,663,752,811` 4 个私有方法参数虽声明
  `BattleContextView`，但方法体内只调用窄接口能力（见 D19 依赖面表）。

⇒ 4.1 的实质仍是**把字段 / 参数 / 返回值的静态类型对齐既成事实**，不是改写调用逻辑；
与 D19 订正 2 结论一致，且更强。生产 `getBattleSession()` 仅 8 处，其中 4 处属
`BattleRuntime` 同名方法（返回 `BattleSession`，与单位链无关），真正读单位字段的只有
`GameUnitUtils` 4 处 + `NpcUtils` 1 处。

### 订正 4 · C2 硬阻断仍成立，且 4.0 门面不能替代

D19 订正 4 的三条证据全部复现：

1. `FlyEffect.java:38-44` 4 字段静态类型分别是 `BattleIdentityAccess` /
   `BattleOutboundGateway` / `BattleUnitLookup` / `BattleNotifyGateway`；`:66-69` /
   `:227-230` / `:714` 共 9 处由 `resolveBattleSession()` 赋值 ⇒ 返回值必须同时是
   4 者的共同父类型；
2. `BattleSession.java:2562` 生产唯一绑定点仍是 `effect.bindBattleSession(this)`；
3. `FlyEffectTest.java:70,80` 两处 `effect.bindBattleSession(this)`，
   `RecordingSession extends BattleSession` 传完整根对象。

**新增第 4 条**：4.0 建成的 `BattleResidualCapabilityFacade` implements 7 接口 +
`InBattleController`，经 `BattleNotifyGateway` 间接覆盖 `BattleOutboundGateway`，但**不**
`implements` `BattleIdentityAccess` / `BattleUnitLookup` / `BattlePlayerLookup`，也不是
`BattleContextView` 的实现者（D26 源码锁
`assertFalse(BattleContextView.class.isAssignableFrom(facade))`）⇒ 它不能作为 `FlyEffect`
4 字段的共同注入源，`resolveBattleSession()` 仍只能返回 `BattleContextView` 或一个等价的
4 能力聚合。C2 若要做，唯一符合 spec scenario「分别声明为对应窄接口」的路径是给
`FlyEffect` 4 字段分别注入（改 `SkillEffectFactory` / `BattleEffectFactory` /
`BattleEffectManager` / `BattleSession.addEffect` / `FlyEffectTest`），SHALL NOT 只把
`boundSession` 字段类型改窄。

### 订正 5 · 装配器 17 处 `session` 的归类：唯一聚合注入入口

`BattleAssembler.java` 现有 17 处 `session` 单词，逐行归类：

| 类别 | 处数 | 行 | 静态类型 |
|---|---|---|---|
| 构造 / 静态工厂参数声明与透传 | 3 | `:144` `:152` `:159` | `BattleSession`（装配器自身签名） |
| 门面创建 | 1 | `:165` | `BattleResidualCapabilityFacade(BattleSession)`，D24 刻意 |
| **注入运行时对象图** | **1** | **`:191 new BattleUnitFactory(session)`** | **`BattleContextView`** |
| 生命周期回调 | 2 | `:195` `:247` | `session.attachServices(this)` |
| service 构造实参 | 10 | `:198` `:208` `:211` `:212` `:215` `:226` `:227` `:228` `:240` `:243` | 全非 `BattleContextView`（D25 的 8 处 `BattleConfigLookup` + 2 处具体类型），仅变量名叫 `session` |

⇒ 4.0 已从装配器侧切断聚合引用的**绝大多数**出口；`:191` 是 `BattleContextView`
进入单位链 / 效果链的唯一源头，4.1c SHALL 优先处理该行，而不是再改其余 16 处。
逐文件复核确认这 10 处 service 构造参数的静态类型全非 `BattleContextView`（本轮以
脚本扫全库 `BattleContextView` 参数/字段声明行验证，装配器 service 调用行零命中）。

### 订正 6 · `GameUnitUtils` fallback 与 D4 语义是 4.1c 的规则级硬约束

`GameUnitUtils.java:596/602/608` 三个 `getXxxAccess` 的 fallback 是
`BattleContextView session = unit.getBattleSession(); return session != null ? session : new XxxService();`，
返回类型分别为 `BattleMovementAccess` / `BattleUnitBehaviorAccess` / `BattleCombatAccess`。
该写法能编译，依赖 `BattleContextView extends` 这 3 个父接口
（`BattleContextView.java:14`）。若把 `GameUnit.battleSession` 收窄成不含这 3 者的聚合或
单个窄接口，3 处 fallback 立即无法编译 ⇒ SHALL 同时改 fallback 语义，或让新注入源仍覆盖
这 3 个能力域。D4 明确「不改 `GameUnitUtils.getSession()` 的对外语义」，实施时 SHALL
逐字保持 `session != null ? session : new XxxService()` 的 null 兜底与实例来源。

### 订正 7 · `BattleUnitFactory` 的注入非对称性（新增实测）

`BattleUnitFactory.java` 的 `battleContext` 字段/参数只有 1 处使用：
`:63 new BattleNpc(..., battleContext)`；`:43 createHero(...)` 走 `Hero` 的 8 参 null 变体，
**不传** `battleContext`。`GameUnit` / `Hero` / `NPC` 各有「带 / 不带 `BattleContextView`」
双构造器（`GameUnit.java:220,225`、`Hero.java:157,162`、`NPC.java:68,73`），`BattleNpc`
只有带参构造器。⇒ 工厂创建的 NPC 才被注入聚合引用，Hero 的 `battleSession` 为 null、
靠 `GameUnitUtils` 的 fallback 兜底；收窄时 SHALL 保持这一非对称行为，SHALL NOT 顺手给
`createHero` 补注入（属改行为，越出阶段 C 范围）。

### 订正 8 · spec Scenario「聚合契约退化为纯委托门面」与 tasks 4.2 / 4.4 的口径冲突

spec delta「聚合契约退化为纯委托门面」要求「聚合契约的**实现者** SHALL 无运行态字段、
只做单行委托」。实证：

- `BattleContextView` 唯一实现者是 `BattleSession`（`BattleContextView.java:15` 自身
  0 方法 / 0 字段，3.4 与 `BattleContextViewContractTest` 源码锁锁定它 implements），
  而 `BattleSession` 是战斗根对象，带线程门禁、生命周期与 69 字段，**不可能**变成
  「零运行态字段、只做单行委托」；
- 真正满足「零运行态字段 + 99 单行委托 + 不被反向依赖」的是
  `BattleResidualCapabilityFacade`，但它**刻意不 implements** `BattleContextView`
  （D26 源码锁锁定），否则会成为第二个聚合实现者、与 D2 环 B 冲突；
- D26 的 `BattleResidualFacadeDelegationOnlyTest`（6 用例，方法名
  `contextViewDelegationOnly`）已在实质上交付 tasks 4.4 要求的
  `ContextViewDelegationOnlyTest` 断言。

⇒ tasks 4.2「删除聚合契约」不可行（会撞 3.4 / 2.x 源码锁与门面字段类型）；4.2 / 4.4
SHALL 重定为「保留 `BattleContextView` 作为根对象对外 API 视图，确认无运行时对象再依赖它，
并把 4.4 验收归并到 D26 已有测试（或改名对齐）」。本轮只登记，不改 tasks 4.2 / 4.4 的
勾选状态，待用户确认终态口径后再改。

### 硬约束表（4.1 方案必须同时满足）

| # | 约束 | 来源 |
|---|---|---|
| 1 | 17 接口 / 213 方法签名逐字不变，`BattleSession` 直接接口集合含 `BattleContextView` | 3.4 `BattleFacadeBehaviorParityTest`、`BattleContextViewContractTest` |
| 2 | `BattleResidualCapabilityFacade` 字段静态类型必须是 `BattleContextView`（controller 不持具体根类 / 状态容器） | `BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary`、D24、D26 |
| 3 | `GameUnitUtils.getSession()` 对外语义与 3 处 `null` fallback 不变 | D4、tasks 4.1c |
| 4 | `FlyEffect` 4 字段分别注入，SHALL NOT 引入第二个聚合实现者 | spec Requirement 3 scenario、D19 订正 4 |
| 5 | 装配器 `:191` 是唯一聚合注入入口，其余 16 处 SHALL NOT 顺手改 | D25、订正 5 |
| 6 | `createHero` / `createNpc` 注入非对称行为不变 | 订正 7 |
| 7 | 新写 / 新改代码即合规：一文件一主体、无 lambda / switch、四层契约、2000/200 有效行 | `check_all.py` 12 步 |
| 8 | `mock(BattleContextView.class)` 2 文件、`FlyEffectTest` 2 处、测试 `getBattleSession()` 16 文件 | 订正 1 / 4，改动返回类型时同步 |

### 4.1 子批划分建议（本批不做，待用户确认）

| 子批 | 范围 | 风险 | 说明 |
|---|---|---|---|
| **4.1b'** | 归并确认 | 无 | 4.1b 三项实体已由 4.0 完成，勾选并把 `BattleUnitFactory` 尾项移到 4.1c；不改代码 |
| **4.1a'（C2）** | `SkillEffect` / `FlyEffect` / `SkillEffectFactory` / `BattleEffectFactory` / `BattleEffectManager` / `BattleSession.addEffect` / `FlyEffectTest` | 中高 | 4 窄接口分别注入，`resolveBattleSession()` 降级；改动面跨 skill / effect / battle 三个包 |
| **4.1c'（C3）** | `BattleAssembler:191` → `BattleUnitFactory` → `BattleNpc` / `NPC` / `Hero` / `GameUnit` → `GameUnitUtils` → 3 消费端 + `RobotBtUtil` | 高 | 唯一大块，撞 fallback 语义、双构造器链、16 个测试文件；SHALL 最后做 |
| **4.2'/4.4'** | 聚合契约口径与验收归并 | 中 | 按订正 8 重定，不改 17 接口 / 213 方法 |

终态仍需用户确认：路径 A（分别注入，spec 原意）或路径 B 补全（建全 13 接口的
`BattleContextViewFacade` 注入 `GameUnit`，`BattleSession` 退为仅实现者）。路径 B 会撞
约束 1 / 2，成本更高。

### 本轮范围与验证

本轮交付为「全库实测 + D27 订正 + tasks 4.1 重排」的文档 commit，不改 Java 代码。
验证：`openspec validate --changes`、`python scripts/ci/check_all.py` 全套 12 步。
后续批次沿用 D9 三件套（编译期 0 环 + 真红 + 行为等价）并跑全量 `mvn test`；
4.3 完整验收在 4.1a' / 4.1c' 完成后落地。

## D28 阶段 C 4.1a' C2 分别注入实施（2026-12-02）

### Context 与目标

D27 实测后用户选择「4.1a' C2 分别注入」：消除 `SkillEffect` / `FlyEffect` 的
`BattleContextView` 静态类型，对齐 spec Requirement 3「运行时动态对象 SHALL NOT 依赖聚合
战斗上下文契约」。

### 订正 1 · D27 4.1a' 的「改工厂构造签名」路径是硬阻断

D27 把 `SkillEffectFactory` / `BattleEffectFactory` 列入联动范围。开工前全库实测
`new BattleEffectFactory` 共 **13 处无参创建点**：

| 类别 | 位置 |
|---|---|
| 生产 7 | `BattleAssembler.java:151`（`forStandalone`）、`:188`；`BattleContextModule.java:59`（`@Provides @BattleScope`）；`BuffManager.java:56`；`Skill.java:108`；`SkillManager.java:74,79` |
| 测试 6 | `RemoveUserFromSightCallTest.java:42,73`；`SummonEffectNotifyTest.java:80`；`BattleRandomInjectionTest.java:41`；`MoveEffectInstantPathLandingTest.java:64`；`BattleEffectFactory.java:28` 内部 `new SkillEffectFactory()` |

其中 `BattleContextModule.provideEffectFactory()` 是 Dagger 编译期图的 L0 provider，在
`BattleAssembler` 构建**之前**执行、拿不到 `residualFacade` / `lookupGateway`；
`forStandalone` 同样早于承载者创建。改构造签名会直接撞阶段 A 建立的 0 环图（D2 / D7），
且需改 13 处调用点。⇒ 该路径作废，本批**不改任何工厂构造签名**。

### 订正 2 · 绑定面比 D19 / D27 估计更窄

全库 `boundSession` / `bindBattleSession` / `resolveBattleSession`（`SkillEffect` 版）只命中
4 个文件：`SkillEffect.java` / `FlyEffect.java` / `BattleSession.java:2562` /
`FlyEffectTest.java:70,80`。14 个其它 `SkillEffect` 子类零使用。
`BattleMovementMessageService.resolveBattleSession(Long)` 与
`BattleCommandExecutor.resolveBattleSession(long)` 是不同类、返回 `BattleSession` 的同名方法，
SHALL NOT 误改（本批零触碰）。

### 订正 3 · `SkillEffect` 的第 5 处局部变量来源

D19 依赖面表记 `SkillEffect` 4 处局部变量全走 `resolveBattleSession()`。实测
`triggerNextEffects`（原 `SkillEffect.java:291`）**直接** `GameUnitUtils.getSession(caster)`，
不经 `boundSession`。本批只收窄其静态类型，SHALL 逐字保持该回退来源（D4）：若改成
`resolveEffectChain()`，会引入「优先显式绑定」这一新语义。连同 `resolveEffectChain()`
自身的 `return GameUnitUtils.getSession(caster);`，`SkillEffect` 内
`GameUnitUtils.getSession(caster)` 共 2 处，由源码锁计数锁定。

### 订正 4 · 方案改为「绑定方法注入」

`SkillEffect` 新增 5 窄接口绑定方法：

```java
public void bindBattleContext(BattleEffectChainAccess effectChain, BattleIdentityAccess identity,
    BattleOutboundGateway outbound, BattleUnitLookup unitLookup, BattleNotifyGateway notifyGateway) {
    this.effectChain = effectChain;
}
```

`FlyEffect` 覆写并保存另外 4 项；`BattleSession.addEffect` 一行
`effect.bindBattleContext(this, this, this, this, this)`。`BattleSession` IS-A 全部 5 项：
直接 `implements` `BattleUnitLookup` / `BattleOutboundGateway`，经 `BattleContextView` 继承
`BattleEffectChainAccess` / `BattleIdentityAccess` / `BattleNotifyGateway`（`BattleNotifyGateway`
继承 `BattleOutboundGateway`）。`FlyEffectTest.RecordingSession extends BattleSession` 同理，
2 处绑定改 5 参即可。

⇒ `BattleEffectFactory` / `SkillEffectFactory` / `BattleEffectManager` / `BattleAssembler` /
`BattleContextModule` / 13 处 `new FlyEffect(...)` 测试构造点**全部零改动**；
聚合引用仍来自同一个根对象，但静态类型从 13 能力聚合收窄为 5 个窄接口。

### 实施形态（5 文件）

| 文件 | 改动 |
|---|---|
| `skill/SkillEffect.java` | 删 `import BattleContextView`，加 5 窄接口 import；`boundSession` → `effectChain`（`BattleEffectChainAccess`）；`bindBattleSession` → `bindBattleContext`（5 窄接口参数 + Javadoc）；`resolveBattleSession` → `resolveEffectChain`（返回窄接口，回退保留）；4 处局部变量类型收窄；`triggerNextEffects` 的跨行声明合并为单行 |
| `effect/FlyEffect.java` | 新增 `BattleEffectChainAccess` import；新增 `@Override bindBattleContext` 存 4 字段并 `super`；删 `onBegin` 4 行与 `onUpdate` 4 行 `resolveBattleSession()` 赋值（保留 `identity == null → return true` 早退）；`triggerHit` 去掉 `notifyGateway != null ? ... : resolveBattleSession()` 兜底，改为直接用字段 |
| `battle/manager/BattleSession.java` | `:2562` 改 `bindBattleContext(this, this, this, this, this)`，注释按规则 29 同步为「按 5 项能力视图绑定」 |
| `effect/FlyEffectTest.java`（测试） | `RecordingSession` 两个 `addEffect` 覆写的绑定改 5 参 |
| `battle/world/SkillEffectChainNarrowingTest.java`（新增测试） | 7 用例源码锁，方法名带 `runtimeObjectNarrowed` |

### 行为等价实证

- 运行时对象仍是同一个 `BattleSession`（绑定传 `this`）；`addEffectsFromCfg` /
  `addEffectsFromNextCfgs` / `getPassiveSkillManager` 三个被调能力全部在
  `BattleEffectChainAccess.java:30,41,22` 内，收窄后零语义变化。
- `FlyEffect` 4 字段原在 `onBegin` / `onUpdate` 从 `resolveBattleSession()` 取（即
  `boundSession` = 根对象），现由绑定一次注入（同一根对象）；绑定发生在 `addEffect`
  （`begin` 之前），取值相同。
- `onUpdate` 的 `identity == null → return true` 早退保留；`triggerHit` 的
  `notifier != null` 兜底改为 `notifyGateway != null`，绑定后等价。
- `FlyEffectTest` 13 用例零行为改动，与 7 个相关源码锁合计 8 类 55 用例定向回归全绿。

### 硬约束复核（D27 硬约束表）

| # | 结果 |
|---|---|
| 1 17 接口 / 213 方法、`BattleSession implements` 集合 | ✅ 未动 |
| 2 门面字段静态类型 | ✅ 未动 |
| 3 `GameUnitUtils.getSession()` 对外语义与回退 | ✅ 2 处逐字保持 |
| 4 `FlyEffect` 分别声明窄接口、无第二聚合实现者 | ✅ 4 字段 + 5 参绑定 |
| 5 装配器 `:191` 唯一聚合注入入口 | ✅ 未动 |
| 6 工厂 `createHero` / `createNpc` 非对称 | ✅ 工厂链零改动 |
| 7 一文件一主体 / 无 lambda·switch / 2000·200 有效行 | ✅ 新测试转 CRLF + spotless |
| 8 `mock(BattleContextView.class)` 2 文件 / `FlyEffectTest` 2 处 | ✅ mock 未动，2 处绑定同步 |

### 验证

- `mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS（编译期 0 环；本批
  未改任何 Dagger provider 绑定，沿用阶段 A / 4.0 基线，不做空的真红注入）。
- 定向回归 8 类 55 用例：`Tests run: 55, Failures: 0, Errors: 0`。
- 真红：临时在 `SkillEffect.java` 注入
  `// RED PROBE: BattleContextView boundSession; bindBattleSession(this)` 注释，
  `-Dtest=SkillEffectChainNarrowingTest` 报 `Tests run: 7, Failures: 1` / `BUILD FAILURE`，
  `RED OK`；`finally` 恢复，`RESTORED=True` 且恢复后 `BattleContextView` 零命中。
- 全量 `mvn test` 8 模块、`python scripts/ci/check_all.py` 12 步、
  `openspec validate --changes` 均通过（见提交记录）。
- 第 6 步 hotswap structural diff 会报告 `SkillEffect` / `FlyEffect` 的方法与字段结构变更，
  属停服更新允许范围，本批不宣称可 patch。

### 状态

tasks 4.1a 勾选；`SkillEffect.java` / `FlyEffect.java` 全库零 `BattleContextView`、
零 `boundSession` / `bindBattleSession` / `resolveBattleSession`（SkillEffect 版）。
4.1c 单位链、4.2 / 4.4 口径重定、4.3 完整验收、阶段 D / E 仍待办。
**阶段 C SHALL NOT 宣告完成。**

## D29 阶段 C 4.1c' 开工前全库实测（2026-12-02，本轮仅调研、不改代码）

### Context 与目标

4.1a' 完成后用户选择「4.1c' C3 单位链」。本轮全库实测单位链、`GameUnitUtils.getSession()`
消费面、构造链与源码锁的真实规模，核对 D19 / D27 的「按对象逐个收窄」是否可直接落地，
并给出终态方案对比。**本轮不改 Java 代码。**

### 订正 1 · `BattleContextView` 实际覆盖 16 个接口，不是 13 个

`BattleContextView.java:11-15` 声明 13 个直接父接口，但其中 3 个自带父契约：

- `BattleNotifyGateway extends BattleOutboundGateway`（:11）
- `BattleUnitSpaceLookup extends BattleUnitLookup`（:11）
- `BattlePlayerIntentLookup extends BattlePlayerLookup`（:6）

⇒ 3 个间接父契约 `BattleUnitLookup` / `BattlePlayerLookup` / `BattleOutboundGateway`，
合计 16 接口 / 213 方法。`BattleContextViewContractTest.PARENT_CONTRACTS`（:38-39）明确
列出这 3 个，`BattleFacadeBehaviorParityTest.DECLARED_METHOD_COUNTS` 也按 13+3 计。
这解释了 `BattleUnitLookup session = RobotBtUtil.sessionOf(unit);`
（`RobotAbsorbingCondition.java:26`）为何能编译：返回值经 `BattleUnitSpaceLookup` 间接
IS-A `BattleUnitLookup`。

### 订正 2 · `GameUnit` 自身只需 1 个能力，`getBattleSession()` 却是 60+ 消费方的反查入口

`GameUnit` 是 `InBattlePojo`（`@Getter` / `@Setter`，:30-32），
`private final BattleContextView battleSession`（:35）。全库 `GameUnit.java` 中对该字段的
唯一直接调用是 :261 `battleSession.getEffectFactory()` —— 该方法在
`BattleEffectChainAccess.java:57`，**不在 `BattleConfigLookup`**（D19 依赖面表把它归到
`BattleConfigLookup` 是错的；D19 订正 4 已指出 `BattleConfigLookup` 对 `getEffectFactory`
零命中）。⇒ `GameUnit` 真正需要的只是 `BattleEffectChainAccess`，其余 15 个能力域全是
消费方经 `getBattleSession()` / `GameUnitUtils.getSession()` 反查。

### 订正 3 · `getSession()` 消费面远超 D19 估计，且已按能力域收窄（既成事实）

D19 只点名 `RobotBtUtil` 约 60 处。本轮全库实测生产侧 `GameUnitUtils.getSession(` 分布：

| 消费方 | 处数 | 赋值目标 |
|---|---|---|
| `ai/robot/` 约 40 个节点（经 `RobotBtUtil.sessionOf`） | ~60 | `BattleUnitLookup` / `BattleUnitSpaceLookup` / `BattleMessageGateway` / `BattlePlayerIntentLookup` / `BattleIdentityAccess` / `BattleConfigLookup` / `BattleRobotSkillMemoryAccess` |
| `AiBehaviorService` | 6 | `BattleUnitSpaceLookup` |
| `BattleUnitCombatService` | 8 | 4 处仍 `BattleContextView`、2 处 `BattleLifecycleAccess`、其余窄接口 |
| `BattleUnitMovementService` | 8 | 全部仍 `BattleContextView` |
| `BattleUnitBehaviorService` | 1 | `BattleUnitSpaceLookup` |
| `GuideBattleEventRule` | 1 | `BattleConfigLookup` |
| `BuffInstance` | 6 | `BattleEffectChainAccess` |
| `BuffManager` | 3 | `BattleEffectChainAccess` / `BattleIdentityAccess` |
| `SkillEffect` / `SkillEffectFactory` / `NpcUtils` | 3 | `BattleEffectChainAccess` / `BattleIdentityAccess` / `BattleConfigLookup` |

⇒ 除 3 个消费端共 13 处仍声明 `BattleContextView` 外，**其余全部已赋给窄接口变量**。
要消除 `GameUnit.battleSession` 的聚合类型，`getSession()` 的单一返回类型必须同时覆盖
这 11+ 个能力域 ⇒ 这正是 `BattleContextView`（16 接口）存在的理由，也是 D2「环 B」的
运行时表现。**D19 / D27 的「按对象逐个收窄」在 `getSession()` 单点返回上不成立。**

### 订正 4 · `GameUnitUtils` 3 处 fallback 是规则级硬约束

`getMovementAccess` / `getBehaviorAccess` / `getCombatAccess`（:595/601/607）都是
`BattleContextView session = unit.getBattleSession(); return session != null ? session : new XxxService();`，
返回 `BattleMovementAccess` / `BattleUnitBehaviorAccess` / `BattleCombatAccess`。编译依赖
`BattleContextView extends` 这 3 个父接口。若 `GameUnit` 改成分别持有窄接口字段，3 处
fallback 必须按能力域拆成独立判空 + 独立兜底；D4「不改变对外语义」要求逐字保持
「有 session 用 session、无 session `new XxxService()`」。

### 订正 5 · 构造链测试面约 180 处带 session

按括号匹配实测实参个数（生产 / 测试）：

| 构造 | 分布 |
|---|---|
| `new Hero(` | 8 参：生产 1 + 测试 70；**9 参（带 battleSession）：测试 157** |
| `new NPC(` | 测试 10 参 20、9 参 3、5 参 1 |
| `new BattleNpc(` | 生产 10 参 1 |
| `new BattleUnitFactory(` | 生产 1 参 1、测试 1 参 3 |

⇒ 改 `GameUnit` / `Hero` / `NPC` 构造签名会牵动约 180 处测试构造点。
`createHero`（`BattleUnitFactory.java:43`）走 8 参 null 变体、`createNpc`（:62）经
`BattleNpc` 10 参注入的非对称行为（D27 订正 7）SHALL 保持。

### 订正 6 · 3 消费端仍需收窄的位置不是「1-2 个窄接口」

- `BattleUnitCombatService`：:260 `s`、:278/:281 `session`、:436 `session`、:773 `session`
  共 4 处 `BattleContextView` 局部变量；调用 `notifyBlastHurt` / `getPassiveSkillManager` /
  `resetPos` / `beginReliving` / `rebornHero` / `getSkillManager` / `getCurrentBattleTimeMillis`，
  跨多个能力域。
- `BattleUnitMovementService`：8 处局部变量 + 4 处私有方法参数（:642/663/752/811），
  调用 `resetPos` / `resetPosByPath` / `notifySkillModelStartForceMoveStop` /
  `getPassiveSkillManager` / `getAllUnits`，跨 4 能力域。
- `RobotBtUtil.sessionOf`（:19）返回 `BattleContextView`，是 ~60 处机器人节点的唯一入口。

⇒ 单点收窄需要把每个局部变量拆成多个窄接口变量，或保留一个覆盖这些能力的聚合。

### 硬约束（4.1c' 方案必须同时满足）

| # | 约束 | 来源 |
|---|---|---|
| 1 | 17 接口 / 213 方法签名不变；`BattleSession` 直接接口集合含 `BattleContextView` | 3.4 `BattleFacadeBehaviorParityTest`、`BattleContextViewContractTest` |
| 2 | `BattleResidualCapabilityFacade` 字段静态类型必须是 `BattleContextView` | D24 / D26、`BattleLayerContractTest` |
| 3 | `GameUnitUtils.getSession()` 对外语义与 3 处 null fallback 不变 | D4、tasks 4.1c |
| 4 | `createHero` / `createNpc` 注入非对称行为不变 | D27 订正 7 |
| 5 | `BattleAssembler:191` 是唯一聚合注入入口 | D27 订正 5 |
| 6 | 新写 / 新改代码即合规（一文件一主体、无 lambda·switch、2000·200 有效行） | `check_all.py` 12 步 |
| 7 | 六处源码锁：`SightContextNarrowingTest` / `SkillEffectChainNarrowingTest` / `SightSystemConstructorNarrowingTest` / `BattleResidualFacadeDelegationOnlyTest` / `BattleFacadeBehaviorParityTest` / `BattleContextViewContractTest` | 4.0 / 4.1a' 产物 |

### 终态方案对比（本批不做，待用户确认）

| 方案 | 做法 | spec 达标 | 改动面 | 撞源码锁 |
|---|---|---|---|---|
| **A 真分别注入（多批）** | `GameUnit` 只持 `BattleEffectChainAccess`；`GameUnitUtils.getSession()` 拆成 N 个 typed getter；60+ 消费点改名；3 fallback 按能力域拆；构造链加窄接口参数 | ✅ 完全达标 | 极大：60+ 消费点 + ~180 测试构造 + 双构造器链 + 17 文件 `getBattleSession()` | 删 `getBattleSession()` 撞 17 测试文件；需演进 3.4 |
| **B 小聚合替代（单批）** | 新建 `BattleUnitContext`（只覆盖实际用到的 ~11 能力域），`GameUnit.battleSession` 与 `getSession()` 返回它；`BattleSession` 新增 implements | ⚠️ 消除 `BattleContextView` 字面引用，但仍持一个聚合 | 中：1 新接口 + 类型替换 + 3 消费端收窄 | 3.4 `DIRECT_INTERFACES` 14→15；`BattleContextViewContractTest` 不动 |
| **C 仅收窄消费端（单批）** | `GameUnit.battleSession` 保持，只把 3 消费端 13 处 + `RobotBtUtil` 的局部变量 / 参数收窄 | ❌ `GameUnit` / `Hero` / `NPC` / `BattleNpc` / `BattleUnitFactory` 仍持聚合 | 小：3-4 文件 | 无 |
| **D 门面补全（路径 B）** | 新建 `BattleUnitContextFacade` 实现 16 接口 / 213 方法、单行委托到各承载者；`GameUnit` 注入门面 | ⚠️ 运行时对象不再持根对象，但仍持聚合 | 大：新门面 + 装配 + 源码锁演进 | 3.4 / D26 / `BattleContextViewContractTest` |

推荐判断：若以 spec Requirement 3 完全达标为目标 → 方案 A，但 SHALL 拆多批
（本轮只做其中一块）；若以本批可见收敛且风险可控为目标 → 方案 B 或 C。
两条路径都涉及「是否允许 `BattleSession` 直接接口集合变化」这一 3.4 源码锁口径，
SHALL 由用户确认后再开工。

### 本轮范围与验证

本轮交付为「全库实测 + D29 订正 + 终态方案对比」的文档 commit，不改 Java 代码。
验证：`openspec validate --changes`、`python scripts/ci/check_all.py` 全套 12 步。
后续按用户确认的方案分批实施，沿用 D9 三件套（编译期 0 环 + 真红 + 行为等价）
并跑全量 `mvn test`；4.3 完整验收在 4.1c' 完成后落地。

## D30 阶段 C 4.1c' 方案 A 完整分批计划与 A-1 实施（2026-12-02）

### Context 与目标

D29 实测后用户经 AskUserQuestion 确认「A 完整方案（拆多批）」：以 spec Requirement 3
完全达标为目标，不采用 B/C/D 折中。本轮定稿完整分批计划并开第一子批 A-1。

### 方案 A 分批（A-0 ~ A-5）

| 子批 | 范围 | 风险 | 状态 |
|---|---|---|---|
| A-0 | 分批计划 + 消费端细粒度实测（本 design） | 无 | 本轮 |
| A-1 | 3 消费端 12 处单能力域声明按能力域收窄 | 低 | 本轮 |
| A-2 | `GameUnitUtils` typed getter 层 + 4 处跨能力域声明拆分 + 3 个 `getXxxAccess` fallback 按能力域拆 | 中 | 待办 |
| A-3 | 60+ 消费点从 `getSession(unit)` 改为对应 typed getter；拆 `RobotBtUtil.sessionOf` 单一入口 | 高 | 待办 |
| A-4 | `GameUnit` 字段拆为 N 个窄接口（`BattleAssembler:191` 分别注入）、双构造器链、约 180 处测试构造点、删 `getBattleSession()`、保持 `createHero`/`createNpc` 非对称 | 极高 | 待办 |
| A-5 | 六处源码锁演进、`RuntimeObjectContextNarrowingTest`（4.3）完整验收、按 D27 订正 8 重定 4.2 / 4.4 口径 | 中 | 待办 |

每批独立跑 D9 三件套 + 全量 `mvn test` + `check_all.py` 12 步 + openspec validate +
本地 commit（不 push）。**A-2~A-5 未完成前 SHALL NOT 宣告阶段 C 完成。**

### A-1 细粒度实测：16 处声明的能力域归属

在 `battle/world/` 窄接口中定位消费端调用方法的声明：

| 方法 | 归属接口 |
|---|---|
| `notifyBlastHurt` / `notifySkillModelStartForceMoveStop` | `BattleNotifyGateway` |
| `getPassiveSkillManager` | `BattleEffectChainAccess` |
| `resetPos` / `resetPosByPath` | `BattleUnitSpaceLookup` |
| `getAllUnits` / `getSkillManager` | `BattleUnitLookup` |
| `getCurrentBattleTimeMillis` | `BattleIdentityAccess` |
| `beginReliving` / `rebornHero` | `BattleLifecycleAccess` |

`BattleUnitSpaceLookup extends BattleUnitLookup`（`BattleUnitSpaceLookup.java:11`）⇒ 一个
`BattleUnitSpaceLookup` 变量即可同时覆盖 `resetPosByPath` 与 `getAllUnits`。
D29 订正 1 的 16 接口继承链同样保证 `GameUnitUtils.getSession()` 返回 `BattleContextView`
可向上转型赋给全部 5 个窄接口 ⇒ A-1 收窄零语义变化。

16 处声明分类：

- **单能力域可收窄 12 处**：COMBAT `:260` / `:278` / `:436`（3）；MOVE `:91` / `:112` /
  `:143` / `:398` / `:512` + 4 个私有方法参数 `:642` / `:663` / `:752` / `:811`（9）。
- **跨能力域保留 4 处**：COMBAT `:773`（`getSkillManager` + `getCurrentBattleTimeMillis`）；
  MOVE `:193` / `:248` / `:311`（`getPassiveSkillManager` + 透传给 `BattleUnitLookup`
  私有方法）。为收窄而拆成两个变量会引入重复 `getSession` 调用，留 A-2 typed getter 层处理。
- **入口保留 1 处**：`RobotBtUtil.sessionOf`（~60 处机器人节点），留 A-3。

### A-1 实施形态（3 文件）

| 文件 | 改动 |
|---|---|
| `battle/combat/BattleUnitCombatService.java` | 新增 3 个窄接口 import；`:263` `s` → `BattleNotifyGateway`、`:281` `session` → `BattleEffectChainAccess`、`:439` `session` → `BattleUnitSpaceLookup`；保留 `:776` 跨能力域声明与 `BattleContextView` import（余 2 处命中） |
| `battle/move/BattleUnitMovementService.java` | 新增 4 个窄接口 import；9 处声明收窄（3×`BattleUnitSpaceLookup`、1×`BattleNotifyGateway`、5×`BattleUnitLookup`）；保留 3 处跨能力域声明与 import（余 4 处命中） |
| `battle/world/ConsumerSiteNarrowingTest.java`（新增测试） | 6 用例源码锁，方法名带 `runtimeObjectNarrowed` |

### 行为等价实证

- `GameUnitUtils.getSession(unit)` 返回类型未变（仍 `BattleContextView`），所有窄接口赋值
  都是向上转型，运行时对象仍是同一个 `BattleSession`。
- 4 个私有方法参数从 `BattleContextView` 收窄为 `BattleUnitLookup` 后：`:94` / `:146` /
  `:515` 传 `BattleUnitSpaceLookup`（IS-A `BattleUnitLookup`）、`:401` 传 `BattleUnitLookup`、
  `:196` / `:251` / `:314` 传 `BattleContextView`（经继承链 IS-A），全部编译通过。
- 3 处跨能力域声明与 `RobotBtUtil.sessionOf` 保持原样，避免为收窄引入重复调用。
- `BattleAssembler` / `GameUnit` / `GameUnitUtils` / 工厂链 / `getBattleSession()` 零改动，
  由源码锁第 5 用例对称锁定，防止把「部分收窄」误记为「全部收窄」。

### 硬约束复核（D29 硬约束表）

| # | 结果 |
|---|---|
| 1 17 接口 / 213 方法、`BattleSession implements` 集合 | ✅ 未动 |
| 2 门面字段静态类型 | ✅ 未动 |
| 3 `getSession()` 对外语义与 3 处 null fallback | ✅ 未动 |
| 4 `FlyEffect` 分别声明窄接口、无第二聚合实现者 | ✅ 未动 |
| 5 `BattleAssembler:191` 唯一聚合注入入口 | ✅ 未动 |
| 6 工厂 `createHero` / `createNpc` 非对称 | ✅ 未动 |
| 7 一文件一主体 / 无 lambda·switch / CRLF + spotless | ✅ 3 文件全部纯 CRLF |
| 8 六处源码锁与 mock 2 文件 | ✅ 未动，定向回归全绿 |

### 真红与验证

- `mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS（编译期 0 环；本批
  未改任何 Dagger provider 绑定，沿用阶段 A / 4.0 基线）。
- 定向回归 13 类 93 用例：`Tests run: 93, Failures: 0, Errors: 0`（含
  `BattleCombatAppServiceTargetingTest` / `BattleMovementAppServiceTest` /
  `GameUnitMovementStabilityTest` / `MoveGateTest` 等 movement / combat 相关用例）。
- 真红：临时把 MOVE 首处 `BattleUnitSpaceLookup session = ...` 回退为
  `BattleContextView session = ...`，`-Dtest=ConsumerSiteNarrowingTest` 报
  `Tests run: 6, Failures: 2` / `BUILD FAILURE`，`RED OK`；`finally` 恢复，
  `RESTORED=True` 且恢复后 `GOOD count=3` / `BAD count=3`。
- 全量 `mvn test` 8 模块、`python scripts/ci/check_all.py` 12 步、
  `openspec validate --changes` 均通过（见提交记录）。
- 第 6 步 hotswap structural diff 本批只改局部变量 / 参数类型，属方法体变更，
  不影响停服更新判定。

### 状态

tasks 新增 4.1c.1~4.1c.5，A-1（4.1c.1）勾选；A-2 ~ A-5 待办。
`BattleUnitCombatService` / `BattleUnitMovementService` 单能力域声明已按能力域收窄，
跨能力域 4 处与 `RobotBtUtil.sessionOf` 入口按计划保留。
**阶段 C SHALL NOT 宣告完成。**

## D31 阶段 C 4.1c' 方案 A 第二子批 A-2 实施（2026-12-02）

### Context 与目标

A-1 完成后用户选择「A-2 完整」：按 D30 一次做完 typed getter 层、4 处跨能力域
声明拆分与 3 个 `getXxxAccess` fallback 收窄。

### 开工前实测：消费方能力域集合

全库 `= GameUnitUtils.getSession(` / `= RobotBtUtil.sessionOf(` 赋值目标共 **95 处**，
去重后 11 个窄接口：

| 窄接口 | 处数 |
|---|---|
| `BattleUnitSpaceLookup` | 22 |
| `BattleUnitLookup` | 19 |
| `BattleMessageGateway` | 11 |
| `BattleEffectChainAccess` | 9 |
| `BattleNotifyGateway` | 9 |
| `BattleIdentityAccess` | 8 |
| `BattlePlayerIntentLookup` | 6 |
| `BattleConfigLookup` | 3 |
| `BattleLifecycleAccess` | 2 |
| `BattleOutboundGateway` | 2 |
| `BattleRobotSkillMemoryAccess` | `RobotBtUtil` 内部同类调用 |

`GameUnitUtils` 原有 3 个带 fallback 的 typed getter（`getMovementAccess` /
`getBehaviorAccess` / `getCombatAccess`）+ `getSession`；725 行，新增 11 个 getter 后
793 行，远低于 2000 有效行门禁。

### 实施形态（4 文件）

| 文件 | 改动 |
|---|---|
| `gameobject/unit/GameUnitUtils.java` | 新增 11 个具名 typed getter（`getUnitLookup` / `getUnitSpace` / `getMessageGateway` / `getPlayerIntent` / `getIdentity` / `getConfigLookup` / `getRobotSkillMemory` / `getEffectChain` / `getLifecycle` / `getNotifyGateway` / `getOutbound`），每个纯 `return unit.getBattleSession();` 向上转型；3 个 `getXxxAccess` 局部变量类型从 `BattleContextView` 收窄为各自返回窄接口，`session != null ? session : new XxxService()` 逐字保持；`getSession` 返回类型与 `BattleContextView` import 保留（A-4 才收敛） |
| `battle/combat/BattleUnitCombatService.java` | `:777` 跨能力域声明拆为 `BattleUnitLookup lookup = getUnitLookup(unit)` + `BattleIdentityAccess identity = getIdentity(unit)`，分别判空；`getSkillManager` / `getCurrentBattleTimeMillis` 各调对应窄接口；删 `BattleContextView` import |
| `battle/move/BattleUnitMovementService.java` | `:196` / `:251` / `:314` 三处各拆为 `BattleUnitLookup lookup` + `BattleEffectChainAccess effectChain`；`checkDynamic` 由 `lookup` 判空、被动触发由 `effectChain` 判空、透传给 4 个私有方法用 `lookup`；删 `BattleContextView` import、补回 `BattleEffectChainAccess` import |
| `battle/world/ConsumerSiteNarrowingTest.java`（演进） | 6 → 8 用例：A-1 的「跨能力域保留」对称断言改为「已拆分」；新增 typed getter 层 11 签名与 3 个 fallback 收窄断言；`RobotBtUtil.sessionOf` 与上游单位链的对称断言保留 |

### 行为等价实证

- 11 个 typed getter 全部返回 `unit.getBattleSession()`（与 `getSession` 同一字段），
  运行时对象仍是同一个 `BattleSession`；getter 只是静态类型向上转型，零语义变化。
- 4 处拆分后两个变量 runtime 是同一对象：`lookup == null || identity == null`、
  `checkDynamic = lookup != null`、`pm = effectChain != null ? ...` 与原单次
  `session != null` 完全等价；多调一次无副作用的 getter 不改变行为。
- 3 个 fallback 只改局部变量静态类型，null 兜底与 `new XxxService()` 实例来源逐字保持（D4）。
- `GameUnit` / `BattleAssembler` / 工厂链 / `RobotBtUtil.sessionOf` 零改动，由源码锁
  第 3、7 用例对称锁定，防止把「A-3 未完成」误记为完成。
- 改完后 `BattleUnitCombatService` / `BattleUnitMovementService` **零 `BattleContextView`**
  （含 import）；`GameUnitUtils` 只剩 `getSession` 返回类型与对应 import 2 处。

### 硬约束复核（D29 硬约束表）

| # | 结果 |
|---|---|
| 1 17 接口 / 213 方法、`BattleSession implements` 集合 | ✅ 未动 |
| 2 门面字段静态类型 | ✅ 未动 |
| 3 `getSession()` 对外语义与 3 处 null fallback | ✅ 返回类型与兜底逐字保持 |
| 4 无第二聚合实现者 | ✅ 未动 |
| 5 `BattleAssembler:191` 唯一聚合注入入口 | ✅ 未动 |
| 6 工厂 `createHero` / `createNpc` 非对称 | ✅ 未动 |
| 7 一文件一主体 / 无 lambda·switch / CRLF + spotless | ✅ 4 文件全部纯 CRLF |
| 8 六处源码锁与 mock 2 文件 | ✅ 源码锁同批演进，定向回归全绿 |

### A-3 预告

A-3 把 60+ 消费点从 `getSession(unit)` 改为对应 typed getter，并拆
`RobotBtUtil.sessionOf` 单一入口。11 个 getter 已就位，A-3 不再需要新建 getter
（除非发现新的能力域）；`GameUnitUtils.getSession()` 在 A-4 之前仍保留。

### 真红与验证

- `mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS（编译期 0 环）。
- 定向回归 13 类 95 用例：`Tests run: 95, Failures: 0, Errors: 0`。
- 真红：临时把 MOVE 一处 `BattleUnitLookup lookup = GameUnitUtils.getUnitLookup(unit);`
  改回 `= GameUnitUtils.getSession(unit);`（编译仍通过、静态类型仍合法），
  `-Dtest=ConsumerSiteNarrowingTest` 报 `Tests run: 8, Failures: 1` / `BUILD FAILURE`，
  `RED OK`；`finally` 恢复，`RESTORED=True` 且 `GOOD count=3`。
- 全量 `mvn test` 8 模块、`python scripts/ci/check_all.py` 12 步、
  `openspec validate --changes` 均通过（见提交记录）。

### 状态

tasks `4.1c.2` 勾选；A-3 ~ A-5 待办。
`BattleUnitCombatService` / `BattleUnitMovementService` 已彻底不依赖聚合契约，
`GameUnitUtils` 建立 typed getter 层。`RobotBtUtil.sessionOf` 与 `GameUnit` 根字段
仍按 D30 留 A-3 / A-4。**阶段 C SHALL NOT 宣告完成。**

## D32 阶段 C 4.1c' A-3 开工前全库实测（2026-12-02，本轮仅调研、不改代码）

### Context 与目标

A-2 完成后用户选择「A-3 完整」（把消费点改为 typed getter、拆
`RobotBtUtil.sessionOf`）。开工前全库实测调用面，核对 D29 / D30 的「60+ 消费点」
估计是否成立，并识别判空与链式调用等风险。**本轮不改 Java 代码。**

### 订正 1 · 调用点 147 处 / 65 文件，不是「60+」

全库扫描 `GameUnitUtils.getSession(` / `RobotBtUtil.sessionOf(` / 同类内 `sessionOf(`：

- **147 处调用、65 个生产文件**，包分布：`ai/robot` 40、`skill` 9、`effect` 6、
  `battle/system` 2、`buff` 2、`ai` 1、`battle/combat` 1、`battle/move` 1、
  `damage` 1、`passive` 1、`passive/effect` 1。
- 形态分类：赋值型（本行有类型）104、字段/变量重新赋值 20、`nowMillis` 参数 8、
  判空 5、链式方法调用 4、其它参数传递 3、`return` 2、`sessionOf` 定义 1。
- 95 处显式声明的能力域（与 D31 的 11 个 typed getter 一一对应）：
  `BattleUnitSpaceLookup` 22 / `BattleUnitLookup` 19 / `BattleMessageGateway` 11 /
  `BattleEffectChainAccess` 9 / `BattleNotifyGateway` 9 / `BattleIdentityAccess` 8 /
  `BattlePlayerIntentLookup` 7 / `BattleConfigLookup` 5 / `BattleLifecycleAccess` 2 /
  `BattleOutboundGateway` 2 / `BattleRobotSkillMemoryAccess` 1。

### 订正 2 · 新增 3 个此前未纳入范围的消费面

D29 / D30 只点名 `ai/robot` 约 60 处 + `AiBehaviorService` / `BattleUnitCombatService` /
`BattleUnitMovementService` / `BuffInstance` / `BuffManager` / `GuideBattleEventRule`。
本轮补全发现 20 个文件此前未纳入：

- `effect/` 5 个 `SkillEffect` 子类（`LeadingEffect` / `LinkEffect` / `RangeEffect` /
  `DamageEffect` / `HealEffect`）直接把 `getSession(caster)` 赋给 4~7 个窄接口字段
  （`notifyGateway` / `playerLookup` / `intent` / `outbound` / `unitLookup` / `identity` /
  `effectChain`）。它们与 `FlyEffect` 同属运行时动态对象，**4.1a' 只覆盖了基类与
  FlyEffect，未覆盖这 5 个子类**。
- `passive/`：`PassiveSkillManager:343`；`passive/effect/PassiveEffectRelive:58,92`
  链式调 `beginReliving` / `endReliving`。
- `skill/`：`Skill:821-827,914-915`、`SkillManager:355,358,484`、
  `PurifySkillEffect:40`；另有 `damage/` 1 处。

⇒ A-3 的「消费点改名」SHALL 覆盖这 3 个包，否则 A-4 删除 `getSession()` 时会留下
编译失败。spec Requirement 3 的「运行时动态对象」范围也随本订正扩大。

### 订正 3 · `RobotBtUtil.sessionOf` 的 `unit == null` 判空语义

`sessionOf`（:19-24）对 `unit == null` 返回 `null`，而 `GameUnitUtils` 的 11 个 typed
getter（A-2）是纯 `return unit.getBattleSession();`，传 null 会 NPE。测试里零
`sessionOf(null)` 调用，但生产 robot 节点的 `unit` 参数未经全局保证非 null ⇒ 直接把
`sessionOf(unit)` 换成 `getXxx(unit)` 存在潜在 NPE 回归。

两条处理路径：

- **(a)（推荐）** 给 11 个 typed getter 补
  `unit == null ? null : unit.getBattleSession()` 判空，同批演进
  `ConsumerSiteNarrowingTest` 的 `return unit.getBattleSession();` 计数断言；
  `getSession` 保持原样（D4）。单一入口、不重复 helper。
- (b) 在 `RobotBtUtil` 保留一组带判空的窄接口 helper（11 个），robot 节点调
  `RobotBtUtil.xxxOf(unit)`，其它消费点调 `GameUnitUtils.getXxx(unit)`。

### 订正 4 · 43 处非赋值型不是「纯改名」

| 形态 | 处数 | 判定依据 |
|---|---|---|
| 字段/变量重新赋值 | 20 | 查同文件字段或方法内变量声明的静态类型 |
| `nowMillis` 参数 | 8 | 固定 `BattleIdentityAccess` → `getIdentity` |
| 判空 | 5 | 任意 getter 均可（只用 `== null`） |
| 链式方法调用 | 4 | `getUnit` → `getUnitLookup`；`getBattleId` → `getIdentity`；`beginReliving` / `endReliving` → `getLifecycle`（归属已实测） |
| 其它参数传递 | 3 | 查被调方法签名（`AiBehaviorService:978` / `RobotAcquireTargetAction:61` / `RobotHeroBehaviorTreeUtils:39` 的 `var`） |
| `return` | 2 | 按所在方法返回类型（`SkillEffect:171` → `getEffectChain`；`RobotBtUtil:23` 随 `sessionOf` 删除） |

⇒ 需要逐处判定，SHALL NOT 用整库 sed 机械替换（见 `Java注释与日志语言规则.md`
第 5 节的批量替换审阅要求）。

### 分批建议（本批不做，待用户确认）

| 子批 | 范围 | 文件数 | 风险 |
|---|---|---|---|
| **A-3a（推荐先做）** | 104 处赋值型 + 20 处字段/变量重新赋值（按声明类型机械映射）+ 8 处 `nowMillis` 参数 + 删 `sessionOf` | ~50 | 中 |
| **A-3b** | 5 处判空 + 4 处链式 + 3 处参数传递 + 2 处 `return` + `effect` / `passive` / `skill` 子类字段逐个判定 | ~15 | 中高 |
| **A-3c** | 判空语义订正（11 getter 补判空）+ 源码锁演进 + 验收 | 2 | 低 |

或按包分批：A-3a `ai/robot` 40 文件、A-3b 其余 25 文件。

### 本轮范围与验证

本轮交付为「全库实测 + D32 订正 + 分批建议」的文档 commit，不改 Java 代码。
验证：`openspec validate --changes`、`python scripts/ci/check_all.py` 全套 12 步。
后续按用户确认的范围分批实施，沿用 D9 三件套并跑全量 `mvn test`。
**阶段 C SHALL NOT 宣告完成。**

## D33 阶段 C 4.1c' 方案 A 第三子批 A-3 实施（2026-12-02）

### Context 与目标

D32 实测（147 处 / 65 文件）后用户选择「A-3 一次做完」：全量改名 +
判空订正 + 源码锁同批演进，不拆子批。

### 实施形态

**1. 映射表生成**：脚本按「赋值目标类型 / 字段声明 / 链式方法 / 被调方法签名 /
返回类型」逐处推断，得到 144 处自动替换 + 3 处 special + **0 unresolved**。

| 判定依据 | 目标 getter |
|---|---|
| 11 个窄接口声明 | `getUnitLookup` / `getUnitSpace` / `getMessageGateway` / `getPlayerIntent` / `getIdentity` / `getConfigLookup` / `getRobotSkillMemory` / `getEffectChain` / `getLifecycle` / `getNotifyGateway` / `getOutbound` |
| `BattlePlayerLookup`（2 处） | `getPlayerIntent`（`BattlePlayerIntentLookup extends BattlePlayerLookup`，向上转型） |
| `beginReliving` / `endReliving` | `getLifecycle` |
| `getBattleId` / `nowMillis(...)` | `getIdentity` |
| `getUnit` / `getPassiveSkillManager` | `getUnitLookup` / `getEffectChain` |
| `resolveNormalAttackSkillId(...)` | `getConfigLookup` |
| `findNearestEnemyByHate(...)` | `getUnitSpace` |
| 纯判空 `== null` | 任意 getter（用 `getUnitLookup`） |
| 跨行声明（向上 2 行） | 按声明类型 |

**2. 65 文件批量替换**：144 处调用改为 `GameUnitUtils.getXxx(...)`；24 个 `ai/robot`
文件补 `GameUnitUtils` import（原本只调 `RobotBtUtil.sessionOf`），由 spotless 排序。
按 `Java注释与日志语言规则.md` 第 5 节要求，`git diff` 逐文件抽查关键文件
（COMBAT 三元 / `RobotBtUtil` / `RobotHeroBehaviorTreeUtils`）后再跑全量回归。

**3. 3 处 special**：

- 删 `RobotBtUtil.sessionOf` 方法（:19-24）与 `BattleContextView` import；内部 4 处
  改 `getRobotSkillMemory` / `getConfigLookup` ×2 / `getPlayerIntent`。
- `RobotBtUtil.nowMillis(RobotBtUtil.sessionOf(unit), unit)` 8 处改
  `nowMillis(GameUnitUtils.getIdentity(unit), unit)`。
- `RobotHeroBehaviorTreeUtils` 的 `var session = sessionOf(heroUnit)` 拆为
  `BattleIdentityAccess identity = getIdentity(heroUnit)` +
  `BattleConfigLookup config = getConfigLookup(heroUnit)`：原 `session` 同时供
  `resolveAiTypeFromBattle(BattleIdentityAccess)` 与 `getRobotAiConfig()` 使用，
  跨 2 能力域，两个变量 runtime 同一对象，`identity != null && config != null`
  与原 `session != null` 等价。

**4. 判空订正（D32 订正 3 路径 a）**：11 个 typed getter 补
`return unit == null ? null : unit.getBattleSession();`，`getSession` 保持
`return unit.getBattleSession();`（D4）。`sessionOf` 原有的 `unit == null` 语义
由 getter 层统一承接。

**5. 源码锁同批演进**：`ConsumerSiteNarrowingTest` 8 用例中用例 3 改为
「删 `sessionOf` + 全库扫描零 `getSession` / `sessionOf` 调用」，用例 4 的
return 计数改为 11 判空 + 1 原样；`SkillEffectChainNarrowingTest` 4 处
`getSession(caster)` 断言改 `getEffectChain(caster)`。

### 实证订正：脚本推断偏差由编译捕获

脚本按「全文件同名变量」推断时，COMBAT `:285` 的
`session = GameUnitUtils.getSession(unit);`（`session` 声明为
`BattleEffectChainAccess`）被误判为 `getLifecycle`（同文件后有
`BattleLifecycleAccess session`）。编译报
`BattleLifecycleAccess 无法转换为 BattleEffectChainAccess`，修为 `getEffectChain`
后 0 环通过。

**安全性质**：11 个 typed getter 全部返回同一个 `unit.getBattleSession()`，
推断偏差只会导致「静态类型不兼容 → 编译失败」，**不会静默改变运行时行为**。
这是 A-3 能对 65 文件做批量替换的前提。

改完后全库生产代码 `GameUnitUtils.getSession(` / `sessionOf(` 调用**零残留**；
`BattleContextView` 生产残留 14 → 13 个文件（`RobotBtUtil` 的 import 被 spotless
清理），剩余均为 A-4 单位链与 A-5 契约/门面/Javadoc。

### 行为等价实证

- 所有 typed getter 返回同一字段、同一运行时对象，改名零语义变化。
- 判空订正保留 `sessionOf` 的 `unit == null` 语义；`getSession` 保持原样，
  3 个 `getXxxAccess` fallback 仍逐字为 `session != null ? session : new XxxService()`。
- `RobotHeroBehaviorTreeUtils` 拆分后两变量 runtime 同一对象，判空等价。
- `GameUnit` / `BattleAssembler:191` / 工厂链 / `getBattleSession()` 零改动，
  由源码锁对称锁定。
- 定向回归覆盖 `LeadingEffectTest` / `LinkEffectTest` / `RangeEffectTest` /
  `RobotConfigDrivenBehaviorTreeTest` / `RobotHighFreqNodesSemanticTest` /
  `SkillManagerTest` 等 A-3 新纳入消费面的测试，208 用例全绿。

### 硬约束复核（D29 硬约束表）

| # | 结果 |
|---|---|
| 1 17 接口 / 213 方法、`BattleSession implements` 集合 | ✅ 未动 |
| 2 门面字段静态类型 | ✅ 未动 |
| 3 `getSession()` 对外语义与 3 处 null fallback | ✅ 保持原样 |
| 4 无第二聚合实现者 | ✅ 未动 |
| 5 `BattleAssembler:191` 唯一聚合注入入口 | ✅ 未动 |
| 6 工厂 `createHero` / `createNpc` 非对称 | ✅ 未动 |
| 7 一文件一主体 / 无 lambda·switch / CRLF + spotless | ✅ 65 文件全部纯 CRLF |
| 8 六处源码锁与 mock 2 文件 | ✅ 3 处旧断言同批演进，定向全绿 |

### A-4 预告

A-4 删 `GameUnitUtils.getSession()` 与 `GameUnit.battleSession` 聚合字段，改为
N 个窄接口字段（由 `BattleAssembler:191` 分别注入）；此时 `getSession` 已零调用点，
typed getter 层成为唯一入口，A-4 只需把 11 个 getter 的实现从
`unit.getBattleSession()` 改为 `unit.getXxx()`，并处理约 180 处测试构造点。

### 真红与验证

- `mvn -pl scene-server -am clean compile -DskipTests` BUILD SUCCESS（编译期 0 环）。
- 定向回归 22 类 **208 用例**：`Tests run: 208, Failures: 0, Errors: 0`。
- 真红：临时把 `RobotAbsorbAction` 一处 `GameUnitUtils.getUnitSpace(unit)` 改回
  `GameUnitUtils.getSession(unit)`（编译仍通过），`-Dtest=ConsumerSiteNarrowingTest`
  报 `Tests run: 8, Failures: 1` / `BUILD FAILURE`，`RED OK`；`finally` 恢复，
  `RESTORED=True` 且 `GOOD count=1`。
- 全量 `mvn test` 8 模块、`python scripts/ci/check_all.py` 12 步、
  `openspec validate --changes` 均通过（见提交记录）。

### 状态

tasks `4.1c.3` 勾选；A-4 / A-5 待办。
`GameUnitUtils.getSession()` 已零调用点但按 D4 保留到 A-4；
`RobotBtUtil.sessionOf` 已删除；全库消费点只依赖 11 个 typed getter。
**阶段 C SHALL NOT 宣告完成。**

## D34 阶段 C 4.1c' A-4 开工前全库实测（2026-12-02，本轮仅调研、不改代码）

### Context 与目标

A-3 完成后用户选择「A-4 完整」（描述含「`GameUnit` 拆为 N 个窄接口字段、
约 180 处测试构造点适配、删 `getBattleSession()`/`getSession()`」）。开工前实测
单位链与测试面，发现两处与预估不符的结构约束，需确认终态方案后再实施。
**本轮不改 Java 代码。**

### 实测 1 · `getBattleSession()` 是 Lombok 生成，删除会牵动 18 个测试文件

`GameUnit` 是 `InBattlePojo`（`@Getter`/`@Setter`），
`private final BattleContextView battleSession;` 由 Lombok 生成
`getBattleSession()`。全库生产 19 处命中里 16 处属 `GameUnitUtils`
（3 个 `getXxxAccess` fallback + `getSession` + 11 个 typed getter）、
1 处 `NpcUtils`，另 3 处是 `BattleRuntime.getBattleSession()`（返回
`BattleSession`，与本字段无关）。测试侧 **18 个文件**大多是
`lenient().when(unit.getBattleSession()).thenReturn(...)` 的 Mockito 注入，
`BattleLayerContractTest:1257` 还有 `verify(unit).getBattleSession();`。
⇒ 一旦删除该 getter，这些注入点全部编译失败；「180 处测试构造点」之外还有
这批 mock 适配。

### 实测 2 · 构造链 5 个文件全部声明 `BattleContextView`

| 文件 | 声明 |
|---|---|
| `GameUnit.java` | `:35` 字段、`:227` 9 参构造参数、`:13` import、`:86` Javadoc |
| `Hero.java` | `:163` 9 参构造参数 |
| `NPC.java` | `:75` 10 参构造参数 |
| `BattleNpc.java` | `:12` 10 参构造参数 |
| `BattleUnitFactory.java` | `:22` 字段、`:24` 构造参数、`:15` Javadoc |

测试：157 处 9 参 `new Hero(...)`、20 处 10 参 `new NPC(...)`、3 处
`new BattleUnitFactory(...)`；第 9/10 参统一是 `session`
（`BattleSession` 实例或 `mock(BattleContextView.class)`）。
`BattleAssembler:191 new BattleUnitFactory(session)` 是唯一注入入口。

### 实测 3 · 改 `BattleContextView` 父接口集合会撞 2 处源码锁

`BattleFacadeBehaviorParityTest.VIEW_PARENTS`（13 个，:72）与
`BattleContextViewContractTest`（「13 个窄接口 + 3 个父契约」，:38/:42/:51/:90）
都锁定 `BattleContextView.class.getInterfaces()` 的直接父接口集合。
若把 13 个父接口重组为 1 个新聚合 + `BattleGuideAccess`，两处源码锁
SHALL 同批演进；`BattleSession` 直接 implements 集合与 213 方法签名
则保持不变。

### 方案对比

| 方案 | 做法 | 测试改动 | 4.3 达标 | 风险 |
|---|---|---|---|---|
| **Y 彻底拆字段**（用户上一轮看到的描述） | `GameUnit` 14 个窄接口字段（Lombok 14 getter）+ 构造链 14 参 + 180 处测试构造点适配 + 18 文件 mock 从 `getBattleSession()` 改 `getXxx()` + 删 `getBattleSession()`/`getSession()` | **极大**（~200 处） | ✅ 完全 | 高：POJO 14 字段可读性差，构造链 22 参 |
| **Z 按能力域收窄类型（推荐）** | 新建 `BattleUnitContext`（extends 14 个窄接口、0 方法）；`BattleContextView extends BattleUnitContext, BattleGuideAccess`（父接口 13→2，方法集合不变）；5 个运行时对象的字段/参数类型 `BattleContextView` → `BattleUnitContext`；删 `getSession()`；2 处源码锁同批演进；新增 4.3 验收 | **零**（`BattleSession` 与 `mock(BattleContextView.class)` 均 IS-A `BattleUnitContext`） | ✅ 零 `BattleContextView` 声明 | 中：改聚合契约父接口集合 |
| W 混合 | `GameUnit` 拆 14 字段但保留单构造参数，手写 `getBattleSession()` 桥接 | 中 | ⚠️ 撞 `InBattlePojo` 4.1.1 禁手写方法 | 中 |

**方案 Z 的依据**：`BattleContextView.java:6-7` 类注释原文「要收窄的是类型——
从具体战斗根类收成单位实际需要的那组能力」。`BattleUnitContext` 正是这组
能力（14 个窄接口，比 `BattleContextView` 的 16 接口更窄），契合设计意图；
`BattleContextView` 的方法集合（213 方法）与 `BattleSession` 的直接
implements 集合逐字不变，只是父接口重组，故 facade 行为与 3.4 的
`DIRECT_INTERFACES` / `DECLARED_METHOD_COUNTS` 不受影响。

**方案 Z 与用户看到的「拆为 N 个窄接口字段」不同**（`GameUnit` 仍 1 个字段，
但静态类型不再是聚合契约），且测试零改动；SHALL 由用户确认后再开工。

### 硬约束（A-4 任一方案必须满足）

| # | 约束 |
|---|---|
| 1 | 17 接口 / 213 方法签名不变；`BattleSession` 直接接口集合含 `BattleContextView` |
| 2 | `BattleResidualCapabilityFacade` 字段静态类型必须是 `BattleContextView` |
| 3 | `GameUnit` 是 `InBattlePojo`，SHALL NOT 手写方法（4.1.1） |
| 4 | 3 个 `getXxxAccess` fallback 的 `session != null ? session : new XxxService()` 逐字保持（D4） |
| 5 | `createHero` / `createNpc` 注入非对称行为不变（D27 订正 7） |
| 6 | `BattleAssembler:191` 仍是唯一注入入口 |
| 7 | 六处源码锁 + 新增 `RuntimeObjectContextNarrowingTest`（4.3） |

### 本轮范围与验证

本轮交付为「全库实测 + D34 方案对比」的文档 commit，不改 Java 代码。
验证：`openspec validate --changes`、`python scripts/ci/check_all.py` 全套 12 步。
后续按用户确认的方案实施 A-4，沿用 D9 三件套并跑全量 `mvn test`。
**阶段 C SHALL NOT 宣告完成。**

## D35 阶段 C 4.1c' 方案 A 第四子批 A-4 实施（2026-12-02）

### Context 与目标

D34 实测后用户选择「方案 Z 收窄类型」：以「单位实际需要的那组能力」替换
运行时对象对全量聚合契约的静态依赖，而非把 `GameUnit` 拆成 14 个字段。

### 实施形态

1. **新建 `battle/world/BattleUnitContext.java`**：`extends` 14 个能力域窄接口
   （11 个 typed getter + 3 个 `getXxxAccess` fallback 所需的全部接口）、自身 0 方法；
   中文 Javadoc 说明它是「单位实际需要的那组能力」并点明 SHALL NOT 成为第二套方法来源。
2. **`BattleContextView` 父接口重组**：`extends BattleUnitContext, BattleGuideAccess`
   （13 → 2 个直接父接口），**方法集合 213 逐字不变**；类 Javadoc 按规则 29 同步。
   `BattleSession` 直接 implements 集合（14 个）不变。
3. **5 个运行时对象类型替换**：`GameUnit` / `Hero` / `NPC` / `BattleNpc` /
   `BattleUnitFactory` 的 `BattleContextView` 字段 / 构造参数 / import / Javadoc
   共 14 处改为 `BattleUnitContext`。
4. **`GameUnitUtils` 删 `getSession()`** 与对应 import；11 个 typed getter 与 3 个
   `getXxxAccess` fallback 保持 `unit.getBattleSession()` 不动（Lombok getter 现返回
   `BattleUnitContext`，可向上转型赋给各窄接口）。
5. **`BattleAssembler:191` / 测试构造点 / 测试 mock 注入零改动**：`BattleSession`
   与 `mock(BattleContextView.class)` 均 IS-A `BattleUnitContext`。

### 实证订正：A-3 全库扫描遗漏测试侧 3 处调用

删 `getSession` 后 `test-compile` 暴露 **3 处测试代码**仍调
`GameUnitUtils.getSession(...)`（A-3 的零残留断言只扫 `src/main/java`）：

| 位置 | 修正 |
|---|---|
| `BattleLayerContractTest:1256` | `getUnitLookup(unit)`，`verify(unit).getBattleSession()` 保持；方法清单 `getSession` → `getUnitLookup` |
| `BattleWorldLifecycleServiceTest:76,98` | `getUnitLookup(npc)` / `getUnitLookup(target)` |

⇒ A-3 的「全库零残留」口径订正为「生产侧零残留 + 测试侧 3 处由 A-4 收口」。

### 源码锁同批演进

| 文件 | 演进 |
|---|---|
| `BattleFacadeBehaviorParityTest` | `VIEW_PARENTS` 13→2（`BattleUnitContext`/`BattleGuideAccess`）；Javadoc 13/17→2/18；BFS 接口总数 17→18（新接口进入遍历）；`DECLARED_METHOD_COUNTS` 加 `BattleUnitContext: 0`；**213 方法总数与 14 直接接口集合不变** |
| `BattleContextViewContractTest` | 断言基于方法签名而非直接父接口集合 ⇒ **零改动** |
| `ConsumerSiteNarrowingTest` | 用例 4 的 `getSession` 存在断言改「已删除」、裸 `return unit.getBattleSession()` 计数 1→0；用例 7 的 `GameUnit` 字段断言改 `BattleUnitContext` + 零聚合契约 |
| `SkillEffectChainNarrowingTest` | 零改动（`mock(BattleContextView.class)` 仍合法） |
| `RuntimeObjectContextNarrowingTest`（新增，tasks 4.3） | 6 用例：6 个运行时对象零 `BattleContextView` 声明、`BattleUnitContext` 14 父接口 / 0 方法、`BattleContextView` 2 父接口、根对象 14 直接接口对称断言、`getSession` 已删除 |

### 行为等价实证

- `BattleContextView` 的 213 方法签名与 `BattleSession` 的 14 个直接 implements
  集合逐字不变；父接口重组只改静态结构，`BattleFacadeBehaviorParityTest`
  的 `assertEquals(213, checked)` 仍通过。
- `GameUnit.getBattleSession()` 由 Lombok 生成、返回 `BattleUnitContext`，
  `BattleSession` IS-A 它 ⇒ 157 处 9 参 `new Hero(...)`、20 处 10 参 `new NPC(...)`、
  18 个测试文件的 `when(unit.getBattleSession()).thenReturn(...)` 全部零改动。
- 11 个 typed getter / 3 个 fallback 仍返回同一运行时对象，零语义变化。
- `BattleResidualCapabilityFacade` 字段仍为 `BattleContextView`（D24 / D26 硬约束），
  `BattleAssembler:191` 仍是唯一注入入口，工厂 `createHero` / `createNpc` 非对称不变。

### 硬约束复核（D34 硬约束表）

| # | 结果 |
|---|---|
| 1 17 接口 / 213 方法、`BattleSession` 直接接口集合 | ✅ 逐字不变 |
| 2 门面字段静态类型 | ✅ 未动 |
| 3 `GameUnit` 是 `InBattlePojo`，无手写方法 | ✅ 仅换字段类型，Lombok 生成 getter |
| 4 3 个 `getXxxAccess` fallback 逐字保持 | ✅ 仅字段返回类型变化 |
| 5 `createHero` / `createNpc` 非对称 | ✅ 未动 |
| 6 `BattleAssembler:191` | ✅ 未动 |
| 7 一文件一主体 / 无 lambda·switch / CRLF | ✅ 新接口与验收测试均纯 CRLF |
| 8 六处源码锁 + 新增 4.3 验收 | ✅ 4 处演进、2 处零改动、定向全绿 |

### 真红与验证

- `mvn -pl scene-server -am test-compile -DskipTests` 与 `clean compile` 均
  BUILD SUCCESS（编译期 0 环，含测试代码编译）。
- 定向回归 12 类 **112 用例**：`Tests run: 112, Failures: 0, Errors: 0`。
- 真红：临时在 `GameUnit.java` 注入 `// RED PROBE: BattleContextView` 注释，
  `-Dtest=RuntimeObjectContextNarrowingTest` 报
  `Tests run: 6, Failures: 1` / `BUILD FAILURE`，`RED OK`；`finally` 恢复，
  `RESTORED=True` 且恢复后零 `BattleContextView`。
- 全量 `mvn test` 8 模块、`python scripts/ci/check_all.py` 12 步、
  `openspec validate --changes` 均通过（见提交记录）。

### 状态

A-4 已完成；6 个运行时对象（含 4.1a' 的 `SkillEffect`）现全部零 `BattleContextView` 声明，
`GameUnitUtils.getSession()` 已删除，typed getter 层成为唯一入口。
A-5 收口见 D36。

## D36 阶段 C A-5 收口：4.2 / 4.4 口径重定与验收归并（2026-12-03）

### 背景与决策

A-4 方案 Z 已把 `BattleContextView` 重组为纯继承组合接口
（`extends BattleUnitContext, BattleGuideAccess`，自身 0 方法 / 零运行态字段），
6 个运行时对象（4.1a' 的 `SkillEffect` + 4.1c' 的 5 个）全部零 `BattleContextView` 声明。
tasks 4.2「把聚合契约退化为无运行态字段、只做单行委托的门面，否则删除」在方案 Z 下
已实质达成——聚合契约自身就是「零运行态字段、0 方法（无需委托体）」的终态。

按 D27 订正 8 的实证结论：spec scenario「聚合契约退化为纯委托门面」中
「实现者 SHALL 无运行态字段、只做单行委托」无法由 `BattleSession`（战斗根对象、69 字段）满足；
真正满足该形态的是 `BattleResidualCapabilityFacade`（1 个不可变契约视图字段 + 99 个单行委托），
但它刻意不 implements `BattleContextView` 以避免成为第二个聚合实现者（D2 环 B）。
因此 4.2 / 4.4 重定为：

1. 保留 `BattleContextView` 作为根对象对外 API 视图，SHALL NOT 删除
   （删除会撞 3.4 / 2.x 源码锁与门面字段类型）；
2. 4.4 验收归并到 D26 已有的 `BattleResidualFacadeDelegationOnlyTest`
   （6 用例，方法名前缀 `contextViewDelegationOnly`），SHALL NOT 新建同义测试类；
3. 「无运行时对象再依赖聚合契约」由 4.3 的 `RuntimeObjectContextNarrowingTest` 承担。

### spec scenario 追溯映射

| spec scenario「聚合契约退化为纯委托门面」 | 验收落点 |
|---|---|
| 实现者无运行态字段 | `contextViewDelegationOnly_facadeHoldsOnlyImmutableContractView`（1 个 private final 契约视图字段） |
| 只做单行委托 | `contextViewDelegationOnly_ninetyNineMethodsArePureDelegation`（99 @Override / 99 session. / 38 return） |
| 不被委托实现者反向依赖 | `contextViewDelegationOnly_facadeIsNotAggregateImplementor` + `_assemblerWiringIsLocked` |
| 编译期图保持 DAG | `contextViewDelegationOnly_facadeStaysOutOfCompileTimeGraph` + `BattleFacadeBehaviorParityTest` |
| 无运行时对象依赖聚合契约 | `RuntimeObjectContextNarrowingTest`（6 对象零声明） |

### 六处源码锁终态复核

| 源码锁 | 本轮状态 |
|---|---|
| `BattleFacadeBehaviorParityTest` | A-4 已演进：VIEW_PARENTS = `BattleUnitContext` + `BattleGuideAccess`、接口数 18；✅ |
| `BattleContextViewContractTest` | 基于 213 方法签名断言，A-4 方法集合不变 → 零改动；✅ |
| `ConsumerSiteNarrowingTest` | A-3 / A-4 已演进：零 `getSession` / `sessionOf` + 6 对象断言；✅ |
| `SkillEffectChainNarrowingTest` | A-3 已演进：`getEffectChain` + 零 `BattleContextView`；✅ |
| `SightContextNarrowingTest` / `SightSystemConstructorNarrowingTest` | 4.0 已收窄，零改动；✅ |
| `BattleResidualFacadeDelegationOnlyTest` | 4.4 归并落点，形态未变 → 零改动；✅ |

本轮 Java 源码零改动（仅 tasks / design 口径收口）。

### 验证

- `mvn test` 8 模块全绿；
- `python scripts/ci/check_all.py` 12 步 `ALL CHECKS PASSED`；
- `openspec validate --changes` 通过。

### 状态

tasks `3.6` / `4.0` / `4.1` / `4.1c.5` / `4.2` / `4.4` 勾选，阶段 C 全部子批完成。
`ContextViewDelegationOnlyTest` 按订正 8 归并为 `BattleResidualFacadeDelegationOnlyTest`，未新建同义类。

## D37 阶段 D GuideBattleSession 继承链复核（2026-12-03）

### 复核范围与结论

5.1 `GuideBattleSession`（59 行）4 个 override 逐条核对：

- `supportsGuideBattleSpecialization()` 恒返回 `true`，父类默认 `false`，未被本轮任何委托改造触及；
- `processSpecializedHeartbeat` / `processSpecializedTimeout` / `onBattleFinished`
  仅写入 guide 专属字段，父类为默认空实现，LSP 成立、无语义漂移。

5.2 `BattleSessionModule.provideBattleSession` GUIDE1 分支时序：

- `new GuideBattleSession(...)` → `BattleSession` 构造器先
  `attachServices(BattleAssembler.forStandalone(...))`，故构造器中
  `enableGuideBattleEventRule()` 委托的 `partialGateway` 已非空，无 NPE；
- DI 装配器随后 `attachServices` 重新注入全部 service，模块再次
  `enableGuideBattleEventRule()`：`BattleHurtRuleService` 实现为
  `if (guideBattleEventRule == null) new GuideBattleEventRule()` 后重赋
  `objCanBeHurtChecker`，重复调用仅重设同一实例，幂等无副作用。C++
  `CSSGuideBattle` 构造器（`SSGuideBattle.cpp:31-42`）亦只初始化字段，
  受击规则由 `CheckObjCanBeHurt` 动态启用——Java 双重调用是幂等表达，非语义漂移；
- guide step 重触发时序由 `handleGuideStepComp` 的
  `supportsGuideBattleSpecialization() && battleType == GUIDE1` 双门禁锁定，
  与装配顺序无关。

结论：阶段 D 无需改 Java 代码，现有 `BattleSessionGuideSpecializationTest` /
`BattleDiSmokeTest` / `BattleSessionRuntimeFactoryTest` 已覆盖 5.1 / 5.2 关键语义。

### 验证

tasks 5.3 原命令 `mvn -pl scene-server ...` 缺 `-am`，实测触发 protobuf 依赖缺失的编译失败；
正确命令为 `mvn -pl scene-server -am "-Dtest=..." -Dsurefire.failIfNoSpecifiedTests=false test`
（common 模块无匹配用例须用 `-Dsurefire.failIfNoSpecifiedTests=false`，
`-DfailIfNoTests=false` 无效）。定向 7 类 25 用例：
`Tests run: 25, Failures: 0, Errors: 0` / `BUILD SUCCESS`。

### 状态

tasks 5.1 / 5.2 / 5.3 勾选。

## D38 阶段 E facade 收敛与规模销项复核（2026-12-03）

### 6.1 复核口径订正

tasks 6.1「核对删除全部已迁出的实现体后，只剩线程边界、系统装配、phase 编排
facade 与对外 API facade」中的「已迁出」SHALL 限定为本 change
（`decouple-battle-context-implementations`）范围内迁出的 `BattleContextView`
上下文实现体，而非 `BattleSession` 的全部历史业务方法。

实测证据：

- `BattleFacadeBehaviorParityTest.facadeBehaviorParity_allDelegationsAreSingleForwardingStatements`
  锁定本 change 167 处委托全部为纯转发语句、无实现体残留；
- `facadeBehaviorParity_gateAndDelegationAreDisjoint` 锁定线程门禁方法与委托互斥；
- `facadeBehaviorParity_broadcastOrderUnchangedThroughFacade` 锁定多 system 广播顺序；
- `python scripts/ci/check_java_size.py --all`：`scanned=1315 allowlist=2
  violations=0 stale=0`，6.2 提前达成的 1990 有效行口径保持。

`BattleSession` 中仍有 `broadcastBattleHeroInfoSnapshot()`（61 行）、
`sendReconnectWorldSnapshots()`（41 行）、`addHeroAssist()`（40 行）等历史业务方法：
它们构造 protobuf 快照 / 处理英雄辅助，**不依赖 `BattleContextView`**，不在本 change
迁出范围；SHALL NOT 顺手迁出（避免静默扩范围，与本 change Non-Goal 一致）。

### 6.3 复核

窄接口方法集合逐字未变由两处源码锁保证：

- `BattleContextViewContractTest`：213 个方法签名集合对称断言（含参数与返回类型）；
- `BattleFacadeBehaviorParityTest.facadeBehaviorParity_contractInterfaceSetUnchanged`：
  14 个直接接口 + 2 个聚合父接口（A-4 重组后）逐字锁定（BFS 接口数 18）。

调用方零改动承诺保持。

### 验证

`mvn test` 8 模块 BUILD SUCCESS；`python scripts/ci/check_all.py` 12 步 ALL CHECKS PASSED；
`openspec validate --changes` 1 passed, 0 failed。

### 状态

tasks 6.1 / 6.3 勾选。阶段 E 完成，进入最终验收与归档（7.1~7.6）。
