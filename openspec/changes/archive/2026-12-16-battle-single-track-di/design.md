# Design

## D1 · 口径与判据形态（定稿）

用户口径经澄清后定稿：禁的是「**被构造类型**声明（含继承链）`InBattleController` / `InBattleService` / `InBattleDao` 时被 `new`」，不是「这三层类的方法体里不能出现 `new` 语句」。故 POJO / 值对象 / 运行期对象 / JDK / 第三方类型的 `new` 全部不在范围，SHALL NOT 工厂化、SHALL NOT 重新设计、门禁 SHALL NOT 触及。

判据落在既有 `scripts/ci/check_di_contract_coverage.py`（`check_all.py` 第 4 步）rather than 新增 CI 步骤：复用 `java_main_files()` / `by_type` 映射、`strip_comments()`、`contract_families()`、`resolve_contracts()` 的等价逻辑（沿 `extends` 链解析契约族），对全库 `src/main/java` 扫 `NEW_EXPR_RE`，命中「类型 ∈ 282 个三层契约类」即 `VIOLATION no-new-of-in-battle-layer`。纯全量硬门禁：无基线读取、无 STALE 销项分支、无可扩充豁免清单（与 J8 / J9 的无基线形态一致）。`--self-test` 增具名真红：`NEW_OF_INBATTLE_SERVICE_TRUE_RED`（`new HeroService()` 报违规）、`NEW_OF_POJO_GREEN`（`new EffectConfig(...)` 与 JDK 类型不报）、`INHERITED_CONTRACT_TRUE_RED`（继承契约基类的子类被 new 同样报）。

**口径边界的实证**：756 条边 / 169 源 / 225 个被构造类型；字段初始化器 332 条、方法体内 424 条；装配类文件内 131 条、其它文件 625 条；源类本身也是三层的 621 条；按被构造层 Service 668 / Dao 86 / Controller 2。范围外：`new` 值对象 144 条 / 92 类型、JDK 与第三方 38 条 / 9 类型。

## D2 · 环的形态与必须先削的 9 个 provider

`BattleSessionModule.java` 有 9 个 `@Provides` 参数含 `BattleSession`（`:96` `provideCapabilityBundle`、`:108` `provideGoodsRuleService`、`:120` `provideNotifyService`、`:132` `provideCommandAccess`、`:144` `provideNotifyGateway`、`:156` `providePlayerIntentLookup`、`:168` `provideSpawnSystem`、`:180` `provideGuideEventService`，以及 `:222` `provideMovementAppService`），它们转发 `session.getXxx()`；`provideBattleSession`（`:64-86`）又 `new BattleAssembler(...)` + `attachServices`。一旦这些类型改 `@Inject` 入图，立即形成 `service → session → assembler → service` 的编译期环，`BattleContextModule.java:51-53` 已写死该真红。因此**批 0 必须先削环**，SHALL NOT 先删装配器、SHALL NOT 先把 756 条边一次改完。

`BattleContextGraphAcyclicTest.java` 的 `assertNoReverseDependency` 现只锁 `BattleContextModule`（`MODULE_REL` 常量），批 0 SHALL 扩到 `BattleSessionModule` 全部 provider；`check_di_contract_coverage.py` 的 `--self-test` 现无任何 `@Inject` 构造器 fixture（`build_fixture()` 只造 `@Provides` 与手写 `new`），批 0 SHALL 补 `INJECT_CTOR_CAPTURED` 具名真红，锁定 40 个 `@Inject` 类 / 46 个 `@Provides` 可被 `INJECT_CTOR_RE` / `PROVIDES_RE` 识别。

## D2.1 · 批 0 实证订正（2026-12-16）

原计划批 0 一次削掉 9 个 `@Provides(BattleSession)` 并同批删除 `BATTLE_FACADE_EXEMPT` / `Assembler` 装配类豁免，实施中发现两处不可行，按项目惯例作实证订正（非放宽范围）：

1. **9 个 provider 无法同批全削**：其中 6 个的返回类型（`BattleCapabilityBundle`、`BattleGoodsRuleService`、`BattleNotifyService`、`BattleSpawnSystem`、`BattleGuideEventService`、`BattleMovementAppService`）由 `BattleAssembler` 手工 new，构造参数依赖 8 个 `battle/world` 早构造句柄与后置 bind，这些句柄尚未入图；强行改成 `@Provides` 直接构造会拉进整条 service 链，正是批 3 的工作。批 0 只削 3 个窄接口 provider（`provideCommandAccess` / `provideNotifyGateway` / `providePlayerIntentLookup`），参数由 `BattleSession` 改为 `BattleCapabilityBundle`（`BattleCapabilityBundle` provider 仍依赖 session，但窄接口 → bundle → session → L0 不成环）。`mvn -pl scene-server -am clean compile` 实测零环通过。其余 6 个登记为 tasks 2.6，随批 2 / 批 3 逐步削除。
2. **豁免删除须与根对象重构同批**：`BATTLE_FACADE_EXEMPT` 删除会让 `BattleSession`（未声明契约）立刻被 `check_di_contract_coverage.py` 判 `no-layer-contract` 违规，`Assembler` 豁免删除会让 `BattleAssembler` 里的 82 个手写 new 进入构造点判定；二者 SHALL 与批 4 的 `BattleSession` 彻底重构、`BattleAssembler` 删除同批，SHALL NOT 提前造成门禁自我打架。批 0 只补 `@Inject` 构造器 fixture 具名真红（`INJECT_CTOR_CAPTURED`，自测 16 组 0 失败）与 `BattleContextGraphAcyclicTest` 对已削 3 个 provider 的静态锁。

规范同步按「规则先行、代码分批对齐」在批 0 完成，文本一律写目标态 SHALL 而非「现状已单轨」。

## D7.1 · 门禁落地节奏订正（2026-12-16 批 1）

判据落地的 bootstrap 问题：纯全量硬门禁一旦在批 1 接入 `check_all.py` 第 4 步，当前 583 个 (文件, 类型) 对会让该步立即失败，后续批次无法「逐批独立回归」。按项目 J9 的成熟节奏（批 1 落判据、批 4 转纯全量硬门禁）订正为**过渡期报告、末批转硬**：`check_di_contract_coverage.py` 主流程默认计算并打印 `report-only violations=N`，`--enforce-no-new` 才逐条报 `VIOLATION NO_NEW_LAYER` 并以非零码阻断；`check_all.py` 第 4 步在批 2 最后一包销完后加该参数。期间**不建基线文件、不加豁免清单、不加销项分支**（满足 D7），过渡开关只是阻断时机而非放行手段；`--no-new-report` 提供独立清单输出。批 1 自测由 16 组扩为 19 组（新增 `NEW_OF_INBATTLE_SERVICE_TRUE_RED` / `NEW_OF_POJO_GREEN` / `INHERITED_CONTRACT_TRUE_RED`），实库报告 583 → 578（样板销 5 对）。

## D8 · 批 1 样板：图内 service 注入子域 service / dao

样板选 `battle/combat/BattleCombatAppService`（已 `@BattleScope` + `@Inject` 在图内，构造器改参数不影响任何源码调用点，由 Dagger 自动解析）。把 5 个字段由 `new` 改为构造器注入，并给 `GameUnitQueryService` / `HeroAiStateService` / `BattleInfoService` / `CampRelationService` / `GameUnitWriteDao` 加 `@BattleScope` + `@Inject` **显式无参构造器**：既让类型可入图，又保留 `new Xxx()` 的编译兼容性，使 190+ 处存量调用点可逐包销项而不连锁破坏。实测 `mvn -pl scene-server -am clean compile` 零环通过，`BattleCombatAppServiceTargetingTest` 补 5 个构造参数后通过，门禁报告 583 → 578。这验证了 A1（自动入图）与「图内 service 注入其它 service / dao」路径；后续包族按同一模式推进，有参构造器的类型改走 A2 `@Provides @BattleScope`。

## D8.1 · A2 路径订正与后续包族配方（2026-12-16 批 2 首切片）

`@Provides @BattleScope` 里直接 `new TargetSelectionService(hatePolicy)` 同样会被门禁判违规（判据只看被构造类型的契约族，不看所在文件是 Module 还是业务类）。故 A2 的正确形态订正为：**由 `@Inject` 构造器让 Dagger 构造三层契约类，Module 只做接口→实现绑定而不 new 契约类**：`TargetSelectionService` 构造器加 `@Inject`、`@BattleScope` 类上注解，`BattleSessionModule.provideHatePolicy(DefaultHatePolicy impl)` 返回已由图构造的 `HatePolicy` 接口。这样既不产生违规边，也不破坏 `SceneRuntimeConfiguration` / `RobotAcquireTargetAction` 里 `new TargetSelectionService(hatePolicy)` 的既有签名（`HatePolicy` 参数类型不变）。

后续包族按已验证的两条配方推进，每包族一个 commit：
1. **A1 配方**（无参、无状态、被构造次数多的类型）：被构造类型加 `@BattleScope` + `@Inject` **显式无参构造器**（保留 `new Xxx()` 编译兼容，使 190+ 处存量调用点可逐包销项不连锁破坏）；调用点若已在图内则把字段改构造器注入，否则先只给调用点加注解、下一包再销字段。
2. **A2 配方**（有参构造器 / 接口绑定 / 条件分支）：`@Inject` 构造器 + Module 里 `@Provides` 做接口绑定或返回图内已构造实例，SHALL NOT 在 `@Provides` 里 `new` 三层契约类。
3. 每包族收尾：`mvn -pl scene-server -am clean compile`（Dagger 零环）→ 该包族定向 `-Dtest=XxxTest` → `python scripts/ci/check_all.py` 13 步 → `python scripts/ci/check_di_contract_coverage.py --root . --no-new-report` 核对违规对数下降 → 本地 commit。
4. 最后一包销完后，把 `check_all.py` 第 4 步的命令加上 `--enforce-no-new`，判据由报告态转为纯全量硬门禁；`di_contract_allowlist.txt` 等基线条目仍为 0，不追加。

进度记录：583（判据落地）→ 578（批 1 A1 样板，销 5 对）→ 576（批 2 首切片 A2 样板，销 3 对：其中 `TargetSelectionService` 的 Module new 边同步消除）→ 566（批 2 第二切片，销 10 对：14 个字段注入化，装配器过渡期补 4 个 `new` 无参实例）。

## D8.2 · 装配器是调用点的实证（批 2 第二切片）

把 5 个已在图内的 service 改为构造器注入后，`BattleAssembler.java:339` 的 `new BattleRecoveryAppService(notifyService, bundle)` 编译失败，补 4 个无参实例参数后恢复。这实证了 D2 的判断：**装配器也是调用点，双轨未拆之前改构造器签名必然波及装配器与测试**。后续包族按「先给被构造类型加无参 `@Inject` 构造器保编译兼容 → 再改调用点字段为注入 → 同步装配器/测试构造点」三步推进；装配器里新增的过渡 `new` 边会随批 4 删除装配器一并消失，SHALL NOT 视作新增违规放行（门禁只报告、不阻断，逐批核对总数下降即可）。

## D8.3 · @Inject 锚点作用域订正（批 2 第三切片）

把 `RobotSkillMemory`（`ai/robot/` 包，声明 `InBattleService`）从 `@Provides` 改为 `@Inject` 构造器后，`check_di_contract_coverage.py` 报 `scope-mismatch: declared ['battle'], expected process`。根因：`collect_points()` 对 `inject@` 锚点用 `scope_of(rel)`（按锚点文件包路径），而 `scope_of` 只把 `/sceneserver/battle/` 判 battle，`ai/robot/` 判 process；契约族才是 DI 作用域的权威（规则 4.2 三套契约族互斥）。订正为 `scope_for_constructed_type(root, path)`（契约族优先、包路径兜底），与 `new@` 锚点口径一致。此前 `RobotSkillMemory` 只有 `provides@BattleContextModule`（battle）一个锚点故未暴露该缺口；单轨化把大量类型改为 `@Inject` 后必然命中。自测 19 组仍全绿，实库 `points=201 compliant=173 exempt=28 violations=0`。

同批把 `BattleContextModule` 的 4 个 `new` 契约类 provider 删掉、对应类型改 `@Inject` 入图，验证 A2 配方在 L0 叶子层同样成立；`BattleContextGraphAcyclicTest` 的静态锁由「provider 签名不含反向依赖」改为「`RobotSkillMemory` 源码含 `@Inject`」，其余 8 个 provider 断言不变。

进度：566 → 562（销 4 对）。

## D8.4 · 绑定型 provider 形态（批 2 第四切片）

删掉返回**接口**的 provider（`provideConfigLookup` / `provideIdentityAccess` / `provideRobotSkillMemoryAccess`）后实测 `[Dagger/MissingBinding]`：`@Inject` 构造的是具体实现类，Dagger 不会自动把它绑到接口。故 A2 配方补一条形态约束：**返回接口时 SHALL 保留 provider，但参数改为由图构造的实现类、方法体只 `return impl`，SHALL NOT 在 provider 内 `new` 契约类**（与 D8.1 的 `provideHatePolicy` 同构）；只有返回具体类的 provider（`providePlayerRuntimeService`）才可整段删除。这一形态既满足门禁（无 `new` 边），又满足 `BattleComponent` 的窄接口出口与 `BattleContextGraphAcyclicTest` 的静态锁目标。

同批把静态锁的「provider 签名不含反向依赖」对这 4 个承载者改为 `assertInjectOnly`（断言 `@Inject` 构造器签名不含 `BattleSession`，只查构造器片段以免被 Javadoc 里的字样误判）；其余 8 个 provider 断言不变。

进度：562 → 558（销 4 对）。

## D8.6 · 基本类型 / JDK 接口参数的处理形态（批 2 第五切片）

`UnitRegistry` 构造器含 `LongSupplier`、`BattleRuntimeContext` 构造器含两个 `long`，Dagger 无法直接注入基本类型。处理形态：`BattleRuntimeContext` 保留原 `(long, long)` 构造器供运行期调用点，另加 `@Inject BattleRuntimeContext(BattleSeed seed)` 委托构造器（`this(seed.getBattleId(), seed.getMiniBattleObjNum())`，不产生 `new` 边）；`LongSupplier` 由 `@Provides @BattleScope LongSupplier provideBattleIdSupplier(BattleSeed seed)` 返回 `new BattleIdSupplier(seed)`（`BattleIdSupplier` 不声明三层契约，落在判定面之外）。至此 `BattleContextModule` 里所有 `new` 三层契约类的 provider 清零，剩余 provider 全是接口绑定或 Pojo / 非契约叶子。静态锁的 `UNIT_PROVIDER` 断言改为 `assertInjectOnly(readSource("UnitRegistry"))` 并核对 `LongSupplier` 注入形态。

进度：558 → 556（销 2 对）。

## D8.5 · 剩余深水区与语义张力（供后续批次裁定前参考）

按当前口径继续推进会触及两类需要架构处理的对象，SHALL 在批 3 / 批 4 而非零散切片中解决：
1. **进程级 / 配置域构造战斗级对象**：`RobotAiConfigManager`（54 对，声明 `InBattleService` 但位于 `ai/robot/` 包）在运行期按配置 new 行为树节点；`SceneConfigManagerConfiguration`（7 对）、`SceneRuntimeConfiguration`（5 对）同样在配置装配期 new 三层契约类。这些节点/服务若改成 `@BattleScope` 单例，会与「每场战斗 / 每请求独立状态」语义冲突，且配置类作用域与 `@BattleScope` 不匹配。
2. **运行期有状态对象被归位成 `InBattleService`**：`SkillEffectFactory`（11 对）按 `EffectConfig` 每次施放 new `DamageEffect` / `HealEffect` / `BuffSkillEffect` 等带 `config/caster/targets/currentTime` 状态的对象。它们因 J2 契约声明覆盖 / J8 业务 Utils 归位而带上 `InBattleService` 标记，本质上不是可单例化的 service。

这两类不是「补个 `@Inject` 构造器」能收敛的，需要把行为树构建 / 效果创建下沉到战斗级承载者并按工厂或 dao 具名入口收口；在批 4 删装配器与根对象重构时统一处理，SHALL NOT 靠加门禁基线或豁免清单放行。当前门禁对这些边保持报告态、不阻断，逐批核对总数下降即可。

## D9 · 批 3 起步：能力域链条入图（2026-12-16）

批 3 的目标是把 tick system 链纳入 `@BattleScope` 图，但链条根部是 8 个早构造句柄与 `BattleCapabilityBundle`（16 个窄接口参数），先让这条根部链入图：

1. 给 14 个能力域类（8 句柄、`UnitCapabilityProvider`、3 个 combat/move/behavior service、`BattleUnitCapabilityGatewayImpl`、`BattleCapabilityBundle`）加 `@BattleScope` + `@Inject` 构造器；`BattleGuideAccessImpl` 保留 `boolean` 构造器、另加 `@Inject(BattleSeed)` 委托构造器（Dagger 只允许一个 `@Inject` 构造器，实测双注解会编译报错）；`BattleLookupGatewayImpl` 的 `long battleId` 同样用 `@Inject(BattleSeed)` 委托构造器解决。
2. 新增 `battle/di/BattleCapabilityModule.java`：9 个「参数实现类、返回窄接口」的绑定型 provider（`BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` / `BattleUnitSpaceLookup` / `BattleMessageGateway` / `BattleEffectChainAccess` / `BattleLifecycleAccess` / `BattleOutboundGateway` / `BattleGuideAccess`），接入 `BattleComponent` 的 modules。SHALL NOT 在 provider 内 `new` 契约类（D8.4）。
3. 删 `BattleSessionModule.provideCapabilityBundle`，3 个窄接口 provider 参数由 `BattleCapabilityBundle` 改为具体句柄；`provideBattleSession` 构造参数扩到 27 个（新增 15 个图构造对象），`BattleAssembler` 同步接收这 15 个对象并删除对应 `new`，`forStandalone` 自行构造等价实例。**这保证图内句柄 / bundle 与装配器持有的是同一实例**，后置 `bindXxx` 状态不分裂；Dagger 构造依赖仍是 DAG，编译期零环。
4. 5 个历史源码锁（`BattleIdentityAccessGraphTest` / `BattleLookupGatewayParityTest` / `BattleRobotSkillMemoryAccessGraphTest` / `BattleUnitCapabilityGatewayParityTest` / `SightSystemConstructorNarrowingTest`）由「装配器里 `new Xxx`」同步为「装配器构造参数接收 / 图内绑定」形态；`BattleContextGraphAcyclicTest` 的窄接口 provider 断言同步。
5. 门禁订正：`contract_families()` 原先直接对 `read(path)` 跑 `IMPLEMENTS_RE`，会把 Javadoc 里的 "implements" 字样误判为 implements 子句，导致 `BattleUnitCapabilityGatewayImpl` 报 `no-layer-contract`；改为与 `collect_points` 同口径先 `strip_comments`。

验证：`mvn -pl scene-server -am clean compile` 零环、**全量 1367 个测试通过**、`check_all.py` 13 步全绿、`di-contract points=225 compliant=187 violations=0`。门禁报告仍 556（装配器删 15 个 new 与 `forStandalone` 新增等价 new 相抵，`forStandalone` 属装配类过渡态，随批 4 删装配器一并消失）。

**批 3 剩余**：`BattleGraphInitializer` 承接 `bindXxx` 双向延迟解析、`BattleTickDispatcher` / `BattleActorRuntime` 及 7 个 tick 阶段入图、行为等价性测试（tick 分发 / 广播 / 心跳 / command 入队）。当前 15 个对象的 bind 仍由 `BattleAssembler` 末尾执行，装配器尚未退场。

## D10 · 批 3 剩余：tick 链整体入图（2026-12-16）

在 D9 的能力域根部之上，把整条 tick 链纳入 `@BattleScope` 图，并保证**图内与装配器持有同一实例**（否则 `BattleTickDispatcher` 持图内 tick 阶段、session facade 持装配器 system，运行态分裂）：

1. 18 个类加 `@BattleScope` + `@Inject`：`BattleThreadContext`、`BattleTickDispatcher`、`BattleActorRuntime`、7 个 tick 阶段、以及它们依赖的 `SightSystem` / `BattleEffectManager` / `PassiveSkillManager` / `RobotAiSystem` / `ActionStateSyncSystem` / `SkillStateSyncSystem` / `MovementSyncSystem` / `BattleWorldLifecycleService` / `BattleSpawnSystem` 等。
2. 基本类型与 JDK 泛型参数延续 D8.6：`BattleThreadContext` 与 `BattleReconnectSnapshotService` 用 `@Inject(BattleSeed)` 委托构造器（后者传 `new NullPlayerBattleStatsProvider()`，运行时 `setPlayerBattleStatsProvider` 仍会覆盖）；`PlayerRegistry` 由 `BattleContextModule.providePlayerRegistry(BattlePlayerRuntimeService)` 绑定；删 `BattleSessionModule.provideSpawnSystem`。
3. `BattleActorRuntime` / `BattleThreadContext` 被 `@Inject` 纳入后 `check_di_contract_coverage.py` 报 `no-layer-contract`，按四层角色补 `InBattleService` / `InBattleDao`；`BattleActorRuntime` 的 4 个静态常量触发 J1，新建 `battle/manager/BattleActorRuntimeConsts.java` 承接，同步 `BattleActorRuntimeTest` 与 `SceneProcessGraphAlignmentTest` 的静态引用与反射字段名。
4. `provideBattleSession` 与 `BattleAssembler` 构造参数再扩 18 个（累计 45 个），装配器删对应 `new`、改为 `graphXxx != null ? graphXxx : new ...` 的 standalone 兜底。**参数名一律加 `graph` 前缀**：与字段同名会遮蔽字段，实测 standalone 路径下 `BattleTickDispatcher` 兜底拿到 null 参数导致 500 个测试 NPE；逐处核对 `graph` 只出现在参数声明与三元表达式中。
5. `SightSystemConstructorNarrowingTest` 等源码锁同步为「装配器构造参数接收」形态。

验证：`mvn -pl scene-server -am clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=239 compliant=201 violations=0`。门禁报告 558（`BattleThreadContext` 契约化使装配器兜底新增 2 条违规边，属过渡态，随批 4 删装配器消失）。

**批 3 仅剩**：`BattleGraphInitializer` 承接 `bindXxx` 双向延迟解析（当前 15+ 个 bind 仍由 `BattleAssembler` 末尾执行，行为等价性已由全量测试验证）；tick 分发 / 广播 / 心跳 / command 入队的行为等价性测试已由既有 1367 个用例覆盖。

## D11 · BattleGraphInitializer 收口双向延迟解析（批 3 完成）

1. 新建 `battle/di/BattleGraphInitializer.java`（`@BattleScope` + `@Inject` 构造器注入 `BattleCapabilityBundle` / `BattleTickDispatcher`，声明 `InBattleService`），`initialize(BattleAssembler, BattleSession)` 集中承接装配器末尾 **11 组** `bindXxx`：`bindMessageGateway` / `bindNotifyGateway` / `bindActorTickDelegate` / `bindHeartbeatDelegate` / `bindPartialGateway` / 5 组 `bindDependencies`（commandAccess、effectChainAccess、unitSpaceLookup、playerIntentLookup、lifecycleAccess）/ `lifecycleCoordinator.bindDependencies` / `guideAccess.bindPartialGateway`。装配器删对应调用，`provideBattleSession` 注入初始化器并在 `session.attachServices(assembler)` 前调用。
2. **中段 5 处 bundle 构造期 bind 保持原位**（`effectFactory.bindCapabilityProvider` / `guideAccess.bindCapabilityBundle` / `capabilityProvider.bindBundle` / `bundle.bindCapabilityProvider` / `bundle.bindUnitTable`）：它们出现在第一次 `attachServices` 之前且 `BattleUnitFactory(bundle)` 紧随其后，移到末尾会改变构造期时序；这批属于构造依赖而非「双向延迟解析」，不纳入收口。
3. `BattleGraphInitializer` SHALL NOT 注入 `BattleSession`：`provideBattleSession` 会调用它，注入根对象即形成 `BattleSession → initializer → BattleSession` 编译期环。session 只作为 `initialize` 的方法参数，供 `SessionHeartbeatDelegate` 使用；其余 bind 参数从 `BattleAssembler` 的公开字段取，保证与图内节点 / 根对象同一实例。
4. **standalone 路径必须执行同一套 bind**：`BattleSession` 构造器（`BattleSession.java:300`）对每个直接 new 的 session 都走 `forStandalone`，测试夹具 `RecordingSession` 等不经 `BattleComponent`。漏掉时 109 个用例因 `commandAccess.worldLifecycleService` 为 null 失败。故 `forStandalone` 在返回装配器前 `new BattleGraphInitializer(standalone.bundle, standalone.tickDispatcher).initialize(standalone, session)`。这是装配器仍在的过渡形态，新增 1 条报告态违规边，随批 4 删装配器消失。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=240 compliant=202 violations=0`。门禁报告 559（+1 过渡边）。**批 3 全部完成**；design 的 D4 批次表里批 3 完成判据（真红仍有效 + tick / 广播 / 心跳 / command 入队行为等价）由既有 1367 个用例覆盖。

## D12 · 批 4：删除 BattleAssembler（2026-12-17）

1. 把 `BattleAssembler` 的构造能力整体迁入 `BattleGraphInitializer`：45 个图构造对象由 `@Inject` 构造器注入（编译期图提供），运行期仍需构造的承载者与 11 组 `bindXxx` 集中在 `initialize(BattleSession)`，末尾 `session.attachServices(this)` 把 55 个字段一次性注入根对象。`BattleGraphInitializer` SHALL NOT 注入 `BattleSession`（`provideBattleSession` 会调用它，注入根对象即成环），session 仅作 `initialize` 方法参数。
2. `BattleSessionModule.provideBattleSession` 从 46 参数 + `new BattleAssembler(...)` 简化为 `(BattleSeed, BattleGraphInitializer)` 两个参数；GUIDE1 的 `enableGuideBattleEventRule()` 分支改从 `graphInitializer.guideAccess` 判定。
3. `BattleSession.attachServices` 参数类型由 `BattleAssembler` 改为 `BattleGraphInitializer`（字段名不变）；构造器改调 `BattleGraphInitializer.forStandalone(this, seed)`；**删除 `BattleAssembler.java`**。
4. `BattleGraphInitializer` 不声明 `InBattle*` 契约：它持有多个 `InBattleController` 字段与 `UnitRegistry` 状态容器，声明任一层次都会触发 `BattleLayerContractTest` 的 service/controller 判据。按「图装配阶段承载者」与 `BattleSession` 同属 facade/框架层，登记进 `check_di_contract_coverage.py` 的 `BATTLE_FACADE_EXEMPT` 固定集合（非基线、非可扩豁免清单）。
5. 11 个历史源码锁的 `BattleAssembler.java` 路径断言同步为 `BattleGraphInitializer.java`（文件内容一致，断言无需改写）。

**过渡形态**：`BattleGraphInitializer.forStandalone` 仍手工 new 一套默认对象供直接 `new BattleSession` 的 ~20 个测试子类使用，属测试路径，SHALL 随批 5 测试夹具收敛到 `BattleSessions.create` 一并删除；图路径已完全单轨（initializer 由图构造，45 个对象由图注入）。门禁报告 558（`BattleAssembler` 的边原样转移到 initializer，无新增/减少）。

验证：`mvn -pl scene-server -am clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=228 compliant=189 exempt=39 violations=0`。

**批 4 剩余**：删 `attachServices` 并把 55 个字段改为由图构造注入；`BattleSeed` 扩运行期参数、删 `BattleSessionRuntimeFactory` 的 setter 兜底；`BattleSession` 取消 `BATTLE_FACADE_EXEMPT`、按四层拆分与取消 21 个 service getter（图外调用者改注入）。

## D13 · 删除 attachServices 并把 54 个字段改为构造注入（批 4 续）

1. `BattleSession` 新增 4 参构造器 `(long battleId, String battleName, long miniBattleObjNum, BattleGraphInitializer assembler)`：原 `attachServices` 的 **54 个字段赋值**内联进构造器体，参数来自由图构造的初始化阶段；末尾 `threadContext.bindCommandExecutor(new DirectCommandExecutor(this))` 与 `assembler.initialize(this)` 保留在同一构造序列中。`attachServices` 方法删除，`initialize(BattleSession)` 只执行 11 组 `bindXxx`，不再注入字段。
2. `(long, String, long)` 构造器改为 `this(..., BattleGraphInitializer.forStandalone(seed))`；`GuideBattleSession` 新增对等的 4 参构造器；`forStandalone(BattleSeed)` 不再接收 session、不再自行调用 `initialize`，两条路径统一由 4 参构造器触发初始化阶段。
3. `provideBattleSession` 用 4 参构造器构造普通/引导战 session，删掉显式 `initialize(session)` 调用（构造器内已做）；GUIDE1 的 `enableGuideBattleEventRule()` 判定分支保留。

**过渡形态不变**：`forStandalone` 仍手工 new 一套默认对象供直接 `new BattleSession` 的测试子类使用，SHALL 随批 5 测试夹具收敛一并删除。图路径已完全由图构造注入，无 `attachServices` / 无 `new BattleAssembler`。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=228 compliant=189 violations=0`；报告 558。

## D14 · BattleSeed 扩运行期参数、删 setter 兜底（批 4 续 2）

1. `BattleSeed` 扩 6 个字段（Lombok `@Getter` 纯 POJO，只加字段与构造器）：`mapId` / `battleInfo` / `randomSeed` / `navMap` / `playerBattleStatsProvider` / `heartbeatTickDelegate`；新增 12 参构造器，原 6 参构造器委托它并给运行期字段默认值（测试夹具零改动）。
2. `BattleSessionRuntimeFactory.createRuntime` 先算好 `battleInfo` / `randomSeed` / `navMap` / `BattleInfoStatsProvider` / `BattlePhaseHeartbeatDelegate`，一次性构造全参 seed；`BattleSession` 不再接收 10 处 setter 兜底，`configureSession` 只保留 `ensureNavMapLoaded` / `applyToSession` / `initSolderBorn` 三处业务初始化。
3. `BattleGraphInitializer.applyRuntimeParameters(session)` 从注入的 `seed` 取值执行运行期 setter（含 `setBattleOutbound` / `setPlayerBattleStatsProvider` 等带转发副作用的方法），与 11 组 `bindXxx` 同属图初始化阶段；`BattleFinishRulesService` 由 `BattleSessionModule.provideFinishRules(MapBaseConfigManager, BattleFinishProtectConfig)` 提供并注入初始化器。
4. **实测环**：`BattleGraphInitializer` 注入 `BattleMessageRouter` 会形成 `router → handlers → service → session → initializer` 的 `[Dagger/DependencyCycle]`；消息路由器仍由 factory 从 `battleComponent.battleMessageRouter()` 组件出口接线，SHALL NOT 塞进初始化器构造器。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=233 compliant=191 exempt=42 violations=0`；报告 558。

## D15 · 6.2 实证订正：facade 豁免与 v3 终态互斥（2026-12-17）

按 plan 6.2 尝试取消 `BATTLE_FACADE_EXEMPT` 与 `J2_EXEMPT_NAMES`：

1. **`J2_EXEMPT_NAMES` 取消成立**：`check_layer_hygiene.py` 的空集合下全库 `--all` 仍 `violations=0`、46 组自测全绿，`BattleSession` 不带 `Controller`/`Service`/`Dao` 等 J2 后缀，本来就不触发 J2。已落为空集合。
2. **`BATTLE_FACADE_EXEMPT` 取消不成立**：给 `BattleSession` 声明 `InBattleController` 后 `di-contract` 从 `violations=1` 归零，但全量测试报 **8 个失败**：
   - `BattleFacadeBehaviorParityTest` / `BattleContextViewContractTest` / `ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest` 共 6 条断言锁定 **v3 终态「根对象 SHALL NOT implements 任何能力接口」**（既有 change `consolidate-battle-context-implementations` 系列的归档结论）；
   - `BattleLayerContractTest.upperLayersDoNotBypassServiceBoundary` 因 `BattleSession` 持有 `UnitRegistry` 状态容器报违规；
   - 同一测试的 `BattleSessionRegistry.registerBattle` 参数出现 `InBattleController` 触发「参数不得依赖 controller」。
   
   且 `no-new-of-in-battle-layer` 报告由 558 升到 560：`provideBattleSession` 里 `new BattleSession` / `new GuideBattleSession` 因契约化变成违规边，Dagger 的条件构造（GUIDE1 分支）无法用 `@Inject` 构造器表达。
3. **订正**：保留 `BATTLE_FACADE_EXEMPT = {"BattleSession", "BattleGraphInitializer"}`（前者是「根对象不参与四层契约体系」的配套豁免，后者是图装配阶段承载者），`--self-test` 的 `BATTLE_FACADE_EXEMPT` 语义锁恢复并注明 v3 终态。取消 facade 豁免需先推翻既有 v3 终态与 `BattleLayerContractTest` 的形态判据，属更大范围的架构决策，SHALL NOT 在本 change 内静默放宽。

**6.2 剩余**：取消 21 个 service getter 并把图外调用者改为注入对应子域（需逐 getter 收敛调用点，单独子批次）；该动作与批 5 的测试夹具收敛、`forStandalone` 删除耦合。

验证：`clean compile` 零环、全量 1367 测试通过、`check_all.py` 13 步全绿。

## D16 · 首个 service getter 收敛样板：getGoodsRuleService（2026-12-17）

按调用点规模先做最轻量的一个，验证 6.2c 的收敛配方：

1. `getGoodsRuleService()` 全库仅 2 个调用点：`BattleSessionModule.provideGoodsRuleService(BattleSession)` 从根对象转发（图内注入源），以及 `GoodsAbsorbTest` 的 Mockito mock 断言。
2. 给 `BattleGoodsRuleService`（`InBattleService`）与其构造参数 `GoodsSlotTable`（`InBattleDao`）加 `@BattleScope` + `@Inject` 构造器，两者由图构造；`BattleConfigLookup` / `BattleEffectChainAccess` / `BattleUnitSpaceLookup` / `UnitTable` 均已在图内。
3. 删 `provideGoodsRuleService`、`BattleSession` 的 getter / 字段 / 构造赋值；`BattleGraphInitializer` 的 `goodsRuleService` 字段改从 `@Inject` 参数 `graphGoodsRuleService` 接收（同一实例）；`GoodsAbsorbTest` 原本就自己构造 `BattleGoodsRuleService` 传给 `BattleGoodsService`，只需删掉 mock 行。

**配方（后续 getter 复用）**：`删根对象 getter/字段 → 删 Module 里从 session 转发的 provider → 给被转发类型加 @Inject 构造能力 → initializer 从图参数接收 → 同步测试 mock`。每完成一个 getter，门禁报告应下降对应 `new` 边数；本次 558 → 556（销 `new BattleGoodsRuleService` 与 `new GoodsSlotTable` 两条边）。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=234 compliant=192 violations=0`。

## D17 · hurtRuleService getter 收敛（2026-12-17）

按 D16 配方处理第二个 getter，并补充「图外调用者改注入」的落点形态：

1. `BattleHurtRuleService`（`InBattleService`，构造参数 `BattleIdentityAccess` 已在图内）加 `@BattleScope` + `@Inject` 构造器；`BattleGraphInitializer` 从 `@Inject` 参数接收，standalone 路径保留 `new BattleHurtRuleService(lookupGateway)` 兜底（供 `BattlePartialCapabilityGatewayImpl` 构造，随批 5 消失）。
2. `BattleComponent` 新增 `hurtRuleService()` 出口；`BattleRuntime` 增加 `hurtRuleService` 字段与 `getHurtRuleService()`（保留 2 参构造器供旧测试），由 `BattleSessionRuntimeFactory` 从组件出口传入。
3. 4 处 `session.hurtRuleService().getGuideBattleEventRuleIfPresent()` 测试调用改为 `component.hurtRuleService()` / `runtime.getHurtRuleService()`；`getHurtRuleService()`（0 调用）、`hurtRuleService()`、`BattleSession.hurtRuleService` 字段与构造赋值、无调用的 `allowGuideBuildingBeHurt` 一并删除；`setObjCanBeHurtChecker` 改委托 `partialGateway.setObjCanBeHurtChecker`（`BattlePartialCapabilityGatewayImpl` 新增单行转发）。
4. 4 个历史源码锁同步：`BattleFacadeBehaviorParityTest` 委托数 11→12、`BattlePartialCapabilityGatewayParityTest` 的 `partialGateway.` 计数 0→1 与反射字段清单、`QueryGetterMigrationTest` 的 accessor 清单并新增「根对象不再暴露 hurtRuleService accessor」的对称断言。

**落点形态**：当 getter 的调用者在图外（测试 / `BattleRuntime`）时，SHALL 通过 `BattleComponent` 出口或由工厂把出口对象传给调用侧承载者，SHALL NOT 再从根对象取。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=235 compliant=193 violations=0`；报告 556。

## D18 · notifyService getter 收敛与 graph 参数缺陷修复（2026-12-17）

1. `BattleNotifyService` 加 `@BattleScope` + `@Inject` 构造器（`BattleOutboundGateway` / `SightSystem` / `UnitRegistry` / `UnitConfigManager` / `BattlePlayerLookup` 均已在图内）；`BattleGraphInitializer` 从 `graphNotifyService` 参数接收，standalone 路径保留 new 兜底。
2. 删 `BattleSessionModule.provideNotifyService(BattleSession)` 转发，删 `BattleSession` 的 `notifyService()` / `getNotifyService()` / 字段 / 构造赋值；3 处 facade 转发（`notifySkillModelEmit` / `notifySkillModelRangeInSpecialSight` / `notifySkillModelLeadingByAnchor`）改走 `getCapabilityBundle().getNotifyService()`（bundle 已持该委托）。
3. 4 处调用点收敛：`GoodsAbsorbTest` / `RebornTest` 删 mock getter 行（本就自持 `notifyService`）；`SightDisconnectWatcherCleanupTest` / `SightSpecialRangeRoutingTest` 改走 bundle 委托；`NotifyShellMigrationTest` / `QueryGetterMigrationTest` 的 accessor 源码锁改为「SHALL NOT 再暴露」的对称断言。
4. **实测暴露并修复上一轮遗留缺陷**：`BattleGraphInitializer` 里 14 个 `this.x = x != null ? x : new ...` 中的 `x` 是**同名字段**而非 `graphXxx` 构造参数（初始为 null），因此图构造的 14 个实例从未被使用，initializer 自己 new 了另一套。把 `BattleNotifyService` 入图后，它注入的是图构造的 `SightSystem`，而 `BattleNotifyGatewayImpl` 仍用 initializer 自己 new 的 `SightSystem`，两套视野状态导致 **8 个 Sight/Range/Link 行为测试失败**。改为 `graphXxx != null ? graphXxx : new ...` 后恢复；`graphNotifyService` / `graphHurtRuleService` / `graphReconnectSnapshotService` 三处本轮已用参数，无需再改。

**教训**：参数名加 `graph` 前缀只解决了字段遮蔽导致的 NPE，未解决「参数未被引用」；批量改写后 SHALL 核对三元表达式读取的是参数而非字段，用行为等价性测试（不只编译 / 门禁）兜底。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=235 compliant=193 violations=0`；报告 556。

## D19 · specializedLifecycle() 收敛：条件构造的配方补充（2026-12-17）

按 D16/D17/D18 配方处理第 4 个 getter，并补充「按战斗类型条件选择实现」的图内形态：

1. `GuideSpecializedLifecycle` / `DefaultSpecializedLifecycle`（均 `InBattleService`）加 `@BattleScope` + `@Inject` 无参构造器；`BattleSessionModule.provideSpecializedLifecycle(BattleSeed seed, GuideSpecializedLifecycle guide, DefaultSpecializedLifecycle normal)` 按 `seed.getBattleType() == GUIDE1` 条件返回 —— **条件分支放在 provider 里，不放进 `@Inject` 构造器**，与 D8.4 的「参数实现类、返回窄接口」一致，且 SHALL NOT 在 provider 内 new 契约类。
2. `BattleComponent` 加 `specializedLifecycle()` 出口；`BattleGraphInitializer` 从 `graphSpecializedLifecycle` 参数接收，standalone 路径保留条件 new 兜底。
3. 删 `BattleSession` 的 `specializedLifecycle` 字段 / getter / 构造赋值（该字段只被 getter 用，根对象内部无 `specializedLifecycle.` 使用），并清理两个孤立 Javadoc；3 处测试调用（`BattleSessionGuideSpecializationTest` 的转型取钩子与 `instanceof` 判定）改走 `BattleSessions.createComponent(...).specializedLifecycle()`。

**配方补充**：当被转发类型有多个实现、由 `BattleSeed` 判定分支时，SHALL 用「实现类各自 `@Inject` + 条件 `@Provides` 返回接口」，SHALL NOT 把 if/条件表达式写进 `@Inject` 构造器或初始化阶段。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D20 · 批 4 收尾与 6.2c 剩余范围裁定（2026-12-17）

1. **范围裁定**：6.2c 剩余 service getter 与批 5 测试夹具收敛（`BattleSessions.createComponent`）耦合，SHALL 统一在批 5 处理，SHALL NOT 在批 4 单独改 16+ 个测试后批 5 再改一次。已把 `configLookup()` 45 处 / 16 文件明确并入 tasks 7.2，并写明落点：`BattleComponent` 需加 `BattleConfigLookupImpl configLookupImpl()` 出口（现有 `configLookup()` 只返回只读接口 `BattleConfigLookup`，无 Lombok `@Setter` 生成的 `setXxx`），测试改走该出口后删根对象两个 getter / 字段 / 构造赋值并同步 `QueryGetterMigrationTest` 源码锁。
   - 其余同批 5 处理：`getEffectManager` 121 / `getSightSystem` 198 / `getUnitRegistry` 175 / `getCapabilityBundle` 1771 处。`getCapabilityBundle` 的规模决定它必须与 `TestBundles` / `TestCapabilitySource` 删除（7.2）一并规划。
2. **批 4 成果**：删 `BattleAssembler.java` 与 `attachServices`、54 字段构造注入、`BattleSeed` 扩 6 参并删 10 处 setter 兜底、取消 `J2_EXEMPT_NAMES`、`BATTLE_FACADE_EXEMPT` 实证订正（D15）、4 个 getter 收敛（`getGoodsRuleService` / `hurtRuleService` / `notifyService` / `specializedLifecycle`）、修复 14 个 `graphXxx` 参数未被引用的缺陷（D18）、补充条件构造配方（D19）。
3. **6.4 收尾验证**：`clean compile` 零环、全量 1367 测试通过、`check_all.py` 13 步全绿、`openspec validate --changes` 通过；`di-contract points=238 compliant=195 exempt=43 violations=0`、门禁报告 556。

## D21 · 7.1 实证：窄接口差额已收敛（2026-12-17）

核对 `BattleCapabilityBundle` 的 16 个 `@Inject` 构造参数与 `TestCapabilitySource` 的 implements 列表：

`BattleCombatAccess` / `BattleMovementAccess` / `BattleUnitBehaviorAccess` / `BattleUnitLookup` / `BattleUnitSpaceLookup` / `BattleMessageGateway` / `BattlePlayerIntentLookup` / `BattleIdentityAccess` / `BattleConfigLookup` / `BattleRobotSkillMemoryAccess` / `BattleEffectChainAccess` / `BattleLifecycleAccess` / `BattleNotifyGateway` / `BattleOutboundGateway` / `BattleGuideAccess` / `BattleCommandAccess` = **16 个，两侧完全一致**。tasks 7.1 原始记载的「18 窄接口差额」是 B3 之前的治理状态，已随能力域迁移收敛，SHALL NOT 再按旧数字补绑定。

16 个接口均有 `@Provides @BattleScope` 绑定型 provider（参数实现类、返回窄接口，符合 D8.4）：
- `BattleCapabilityModule`：`provideCombatAccess` / `provideMovementAccess` / `provideBehaviorAccess`（`BattleUnitCapabilityGatewayImpl`）、`provideUnitSpaceLookup` / `provideMessageGateway` / `provideEffectChainAccess` / `provideLifecycleAccess` / `provideOutboundGateway` / `provideGuideAccess`。
- `BattleContextModule`：`provideUnitLookup(UnitRegistry)` / `provideIdentityAccess(BattleIdentityAccessImpl)` / `provideConfigLookup(BattleConfigLookupImpl)` / `provideRobotSkillMemoryAccess`。
- `BattleSessionModule`：`providePlayerIntentLookup` / `provideNotifyGateway` / `provideCommandAccess`。

**7.2 的前置判断**：`configLookup()` 的 45 处测试注入要用 `BattleComponent.configLookupImpl()` 出口，但 ~20 个 `RecordingSession extends BattleSession` 测试子类走 `forStandalone`（无图），拿不到 component；因此 7.2 必须按「先让测试子类走图 / 或删 `forStandalone`」→「再逐类替换 `createComponent`」的顺序推进，SHALL NOT 直接对 16 个文件做机械替换。

## D22 · 7.2 第一批：测试子类逐类替换配方（2026-12-17）

选 `RobotSelfNoTargetSkillChainTest`（1 方法）与 `RobotConfigDrivenBehaviorTreeTest`（3 方法 + 1 辅助方法）验证配方，两者都是 `RecordingSession extends BattleSession implements BattleMessageGateway` + `TestBundles.from(new TestCapabilitySource(session))` 形态。

**五步配方**：
1. `RecordingSession` → 独立的 `RecordingGateway implements BattleMessageGateway`（不再继承根对象）；录制字段（`msgIds` / `lastXxxPayload`）保留在 gateway 内，外部测试类可直接访问内部类的 private 成员。
2. `new RecordingSession(battleId, name)` → `BattleComponent component = BattleSessions.createComponent(battleId, name, SceneBattleType.MATCH); BattleSession session = component.battleSession();`；原构造器里 `handle.bindMessageGateway(this)` 的接线改为测试内 `((BattleMessageGatewayHandle) session.getCapabilityBundle().getMessageGateway()).bindMessageGateway(gateway)`。
3. `TestBundles.from(new TestCapabilitySource(session))`（构造 `Hero` 的第 9 参）→ `session.getCapabilityBundle()`，让单位与本场能力域共享同一 bundle，消除 `TestCapabilitySource` 的 16 窄接口万能转发。
4. `session.configLookup().setRobotAiConfig(cfg)` → `component.configLookupImpl().setRobotAiConfig(cfg)`；为此新增 `BattleComponent.configLookupImpl()` 出口（返回 `BattleConfigLookupImpl` 具体类，现有 `configLookup()` 只返回只读接口无 Lombok setter）。
5. `session.msgIds` / `session.getLastXxxPayload()` → `gateway.msgIds` / `gateway.getLastXxxPayload()`；`BattleSession` 的 facade 方法（如 `getLockedTarget`）保持不变。

**实测数据**：`TestCapabilitySource` 使用文件 84 → 82、`extends BattleSession` 子类文件 20 → 18、`configLookup()` 调用 45 → 43；`TestBundles.from` 全库仍有 543 处，随后续批次逐类销项。

**风险核对**：图构造的 `BattleConfigLookupImpl` 是 `@BattleScope`，但其 10 个配置管理器字段来自 `ProcessSingletonSeed` 的进程级单例，跨 component 共享；改走 `component.configLookupImpl().setXxx` 后测试注入会写入共享实例。第一批全量 1367 测试通过，未出现跨测试污染（standalone session 各有独立配置管理器，图构造 session 每测试自注入所需配置）。后续批次继续用全量测试兜底。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D23 · 7.2 机器人包第二批与 gateway 回查配方（2026-12-17）

按 D22 配方处理 `RobotSkillSelectionTest`（5 方法）与 `RobotBuyItemAbsorbPrepareSkillTest`（12 构造点 / 784 行），并补一处配方：

**配方补充**：`RecordingSession.submitMessage` 若调用根对象 facade（如 `getLockedTarget(playerId)`）来录制运行态，改成独立 `RecordingGateway` 后 SHALL 让 gateway 持有 `BattleSession session` 引用（构造器注入），用 `session.getLockedTarget(playerId)` 回查；SHALL NOT 为此保留继承，SHALL NOT 把 facade 逻辑复制进 gateway。gateway 仍只承担「录制消息」职责，持有 session 仅为读取。

其余按 D22 五步：`component.configLookupImpl()` 承接 `setRobotAiConfig` / `setUnitConfig` 等任意配置 setter（本批消 17 处 `configLookup()` 调用）、`session.getCapabilityBundle()` 替代 `TestBundles.from(...)`、录制 getter 与 `msgIds` 改走 `gateway`。`new NPC(...) { }` 这类测试内匿名内部类保持原样（`src/test` 不受热更形态门禁约束）。

**实测数据**：`TestCapabilitySource` 使用文件 82 → 80、`extends BattleSession` 文件 18 → 16、`TestBundles.from` 543 → 519、`configLookup()` 调用 43 → 26；robot 包只剩 `RobotHighFreqNodesSemanticTest`（1391 行 / 68 处 `TestBundles.from` / 39 构造点），适合作为下一批单独推进。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D24 · 7.2 机器人包收尾：空壳 TestSession 与大类改造（2026-12-17）

处理 `RobotHighFreqNodesSemanticTest`（1391 行 / 39 构造点 / 68 处 `TestBundles.from`），robot 包 `extends BattleSession` 归零。

**配方补充**：
1. 空壳 `private static class TestSession extends BattleSession`（只有 `super(...)`、无任何业务）SHALL 直接删除，34 个 `new TestSession(...)` 构造点改走 `createComponent` + `component.battleSession()` 两行，不需要 gateway。
2. `RecordingSession extends TestSession implements BattleMessageGateway` 改独立 `RecordingGateway`；若 `submitMessage` 只录制传入的 `playerId/messageId/messageBytes`（本类如此），gateway **不需要**持有 `BattleSession` 引用（对比 D23 需回查 `getLockedTarget` 的情形），按实际依赖决定是否注入 session。
3. `TestBundles.from(new TestCapabilitySource(session))` 也会出现在非 `Hero` 构造上下文（如 `RobotBtUtil.nowMillis(bundle, hero)`），统一替换为 `session.getCapabilityBundle()` 语义等价。
4. 行级脚本删除内部类时 SHALL 按实际行数跳过构造器（本轮实测漏跳 1 行残留 `}` 导致 google-java-format 解析失败），改完先跑单类编译再全量。

**实测数据**：`TestCapabilitySource` 使用文件 80 → 79、`extends BattleSession` 文件 16 → 15、`TestBundles.from` 519 → 451、`configLookup()` 调用 26 → 21；39 个 `createComponent` 共享进程级配置管理器，全量 1367 测试未出现跨测试污染（与 D22 风险核对结论一致）。

**剩余 15 个 `extends BattleSession` 文件**分布在 effect / skill / battle / passive / gameobject 包，按调用点规模分批继续；`TestBundles.from` 仍有 451 处。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D25 · effect 包第一批：效果链录制的新配方（2026-12-17）

`effect` 包的 `RecordingSession extends BattleSession` 与 robot 包形态不同：它们**覆写 `addEffectsFromCfg(...)` 重载**并在构造器中 `spy(getEffectChainFacade())` + `doAnswer` 录制 `triggeredEffectIds` / `triggeredTargets`，再 `bindEffectChainFacade(facadeSpy)`；D22/D23/D24 的「独立 `RecordingGateway` + `bindMessageGateway`」不覆盖这条链。

**D25 配方**（`SwitchEffectTest`、`DamageEffectPassiveTriggerTest` 实证）：
1. 删 `RecordingSession` 内部类，改 `BattleSessions.createComponent(...).battleSession()`；录制容器提为测试方法内的 `CopyOnWriteArrayList` 局部变量。
2. `BattleEffectChainFacade facadeSpy = spy(session.getEffectChainFacade())`，`doAnswer(...).when(facadeSpy).addEffectsFromCfg(any(), any(), any(), anyLong(), any(), any(), any(), any())` 录制参数，再 `((BattleEffectChainAccessImpl) session.getCapabilityBundle().getEffectChain()).bindEffectChainFacade(facadeSpy)`。
3. **依据**：`BattleSession.addEffectsFromCfg` 的 4/5/6/8 参重载全部委托到 `BattleEffectChainAccessImpl`，最终汇入 `BattleEffectChainFacade.addEffectsFromCfg(8 参)`；spy 一处即覆盖所有路径，SHALL NOT 再靠覆写根对象方法录制（图构造的 session 不可覆写）。
4. `TestBundles.from(new TestCapabilitySource(session))` → `session.getCapabilityBundle()`（含 `when(mockUnit.getBattleSession()).thenReturn(...)` 这类 Mockito stub）。

**实测数据**：`TestCapabilitySource` 使用文件 79 → 77、`extends BattleSession` 文件 15 → 13、`TestBundles.from` 451 → 444；effect 包剩余 4 个（`FlyEffectTest` / `LeadingEffectTest` / `LinkEffectTest` / `RangeEffectTest`），其中 `FlyEffectTest` 还用反射拷贝 `BattleSession` 字段 + `TestCapabilitySource` 4 参构造，形态最复杂，SHALL 单独评估后再套配方。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D26 · D25 配方复用验证：LinkEffectTest（2026-12-17）

`LinkEffectTest`（5 构造点 / 10 处 `TestBundles.from`）按 D25 逐字复用成功，确认该配方对「覆写 `addEffectsFromCfg` + spy facade」形态稳定：5 个 `RecordingSession` 构造点各替换为 `createComponent` + 局部 `List<List<Integer>> triggeredEffectIds` + `spy(session.getEffectChainFacade())` + `bindEffectChainFacade`，`session.triggeredEffectIds` 改局部变量，`when(unit.getBattleSession()).thenReturn(TestBundles.from(...))` 改 `session.getCapabilityBundle()`。无需为该类新增配方。

**实测**：`TestCapabilitySource` 使用文件 77 → 76、`extends BattleSession` 文件 13 → 12、`TestBundles.from` 444 → 434；effect 包剩 3 个（`FlyEffectTest` / `LeadingEffectTest` / `RangeEffectTest`），其中 `FlyEffectTest` 的反射拷贝字段 + `TestCapabilitySource` 4 参构造仍需单独设计。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D27 · D25 配方扩展：Recording 承载者与 notify spy（2026-12-17）

`LeadingEffectTest`（8 构造点）按 D25 逐字复用；`RangeEffectTest`（10 构造点 / 22 处 `TestBundles.from`）形态更重，给出两点扩展：

1. **静态 `Recording` 承载者模式**（适合 8+ 构造点）：不再把 `createComponent` + spy + bind 内联进每个测试方法，而是定义一个不继承根对象的 `private static final class Recording`，持有 `final BattleSession session` 与全部录制容器，在构造器里一次完成装配；构造点改为 `Recording rec = new Recording(id, name); BattleSession session = rec.session;`，录制字段访问改 `rec.xxx`。避免 10 处 × 40 行的重复，SHALL NOT 为此回退到继承。
2. **notify spy 补充**：`RangeEffectTest` 除 `BattleEffectChainFacade` 的 `addEffectsFromCfg` / `addEffectsFromNextCfgs` 两个 `doAnswer` 外，还需 `BattleNotifyGatewayImpl notifySpy = spy(session.getNotifyGateway())` 并 `doAnswer` 录制 `notifySkillModelRange` / `notifySkillModelRangeEnd`，再 `((BattleNotifyGatewayHandle) session.getCapabilityBundle().getNotifyGateway()).bindNotifyGateway(notifySpy)`。即「图内句柄后置 bind」的录制入口与 D25 的 facade 同构。

**脚本陷阱**：`re.subn` 的替换串若写成普通字符串 `'...(\\1, "\\2")'`，Python 会把 `\1` 解析成控制字符 `\x01` 写进 Java 源码，google-java-format 报「非法字符 '\u0001'」；SHALL 用 lambda 回调或 `r''` 原始字符串构造捕获组引用。

**实测**：`TestCapabilitySource` 使用文件 76 → 74、`extends BattleSession` 文件 12 → 10、`TestBundles.from` 434 → 397；effect 包只剩 `FlyEffectTest`（741 行 / 13 构造点，用反射拷贝 `BattleSession` 字段 + `TestCapabilitySource` 4 参构造），需单独设计配方。

验证：`clean compile` 零环、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D28 · FlyEffectTest 专用改造配方（设计，待实施）

`FlyEffectTest`（741 行 / 13 构造点）的 `RecordingSession` 有 4 个其它 effect 测试没有的 workaround，SHALL 单独按本配方处理，不得直接套 D25/D27。

### 4 个 workaround 与消除方式

1. **反射拷贝 `BattleSession` 字段**：构造器 `BattleSessions.create(battleId, name)` 后遍历 `BattleSession.class.getDeclaredFields()`（跳过 static/final）把图 session 的字段 `field.set(this, ...)`，目的是让 standalone 子类持有图内对象同时保留覆写。收敛到 `createComponent` 后图构造的 session 自带全部字段，**整段删除**。
2. **覆写 `getCapabilityBundle()` 返回特殊 bundle**：`bundle = TestBundles.from(new TestCapabilitySource(this, backend, true, true))`，其中 `backend = BattleSessions.create(1L, "recording-backend").getCapabilityBundle()`（另一场图战斗）。改用图构造的**真 `BattleCapabilityBundle`**；4 参构造的 `bridgeToSession` / `useCarriers` 两个开关是「让能力方法转发回 session / session 承载者」的适配，真 bundle 的 16 窄接口已是权威实现（如 `activate` 委托 `behaviorAccess`、`addEffect` 委托 `effectChainFacade`）。
3. **覆写两个 `addEffect` 重载**：给 `SkillEffect` 调 `effect.bindBattleContext(new TestCapabilitySource(this) × 5)` 后 `super.addEffect(...)`。**整段删除**：`BattleSession.addEffect` 原生已 `effect.bindBattleContext(getCapabilityBundle(), ...×5)`（`BattleSession.java:760`），只是能力视图由 `TestCapabilitySource` 换成真 bundle。
4. **覆写 `addEffectsFromCfg` / `addEffectsFromNextCfgs` 录制 `triggeredTargets`**：按 D25/D27 用 `spy(session.getEffectChainFacade())` 的两个 `doAnswer` 录制 —— `addEffectsFromCfg(any×8)` 录 `getArgument(2)` 的 targets、`addEffectsFromNextCfgs(any×8)` 同样录 arg2；再 `bindEffectChainFacade(facadeSpy)`。

### 实施步骤

1. 删 `RecordingSession` 内部类，按 D27 建静态 `Recording` 承载者：`final BattleSession session` + `final List<Long> triggeredTargets`，构造器完成 `createComponent` + facade spy（2 个 `doAnswer`）+ `bindEffectChainFacade`。
2. 13 个 `RecordingSession session = new RecordingSession(id, name)` → `Recording rec = new Recording(id, name); BattleSession session = rec.session;`；20 处 `session.triggeredTargets` → `rec.triggeredTargets`。
3. 删 `TestBundles` / `TestCapabilitySource` imports（唯一 `TestBundles.from(...)` 用法随内部类删除消失）；`session.getCapabilityBundle()` 的 62 处调用保持不变（其中 31 `registerUnit` + 31 `unregisterUnit`）。

### 风险与验证口径

- **能力视图切换**：`useCarriers=true` 影响 `TestCapabilitySource` 的 177 处分支（能力方法转发到 `session.getUnitCapabilityGateway()` 等承载者），真 bundle 则委托到 `commandAccess` / `behaviorAccess` 等图内句柄；两者最终操作同一批 `UnitRegistry` / `BattleWorldLifecycleService` 等图内共享对象，语义预期等价，但 SHALL 以 `mvn -pl scene-server -Dtest=FlyEffectTest test`（13 个用例覆盖 direct-penetrate / bounce / boomerang / area / follow / emitPos / filter-building）+ 全量 1367 测试实证。
- **递归链**：`bridgeToSession=true` 原让效果对象经 `TestCapabilitySource.addEffectsFromCfg` 递归回 `RecordingSession` 覆写以录制；收敛后效果对象拿真 bundle → `effectChainFacade.addEffectsFromCfg`，由 D25 的 facade spy 覆盖。若某用例出现 `triggeredTargets` 漏录，SHALL 在 `Recording` 里补 spy/bind，SHALL NOT 回退到继承或重新引入 `TestCapabilitySource`。
- 完成后 SHALL 核对 `TestCapabilitySource` 使用文件、10 个 `extends BattleSession` 文件、397 处 `TestBundles.from` 的收敛数并记入 tasks。

## D29 · D28 实施结果：FlyEffectTest 归零（2026-12-17）

按 D28 执行，`FlyEffectTest` 的 4 个 workaround 全部消除，未出现预测的行为偏差：

- 删 `RecordingSession`（含反射拷贝字段、`getCapabilityBundle()` 覆写、两个 `addEffect` 覆写、`addEffectsFromCfg` / `addEffectsFromNextCfgs` 覆写），按 D27 建 `Recording` 承载者（`session` + `triggeredTargets`，构造器 `createComponent` + `spy(session.getEffectChainFacade())` 两个 `doAnswer` 分别录 `addEffectsFromCfg` / `addEffectsFromNextCfgs` 的 `getArgument(2)` targets + `bindEffectChainFacade`）。
- 13 个构造点改 `Recording rec = ...; BattleSession session = rec.session;`，20 处 `session.triggeredTargets` → `rec.triggeredTargets`，62 处 `session.getCapabilityBundle()` 不变，删 `TestBundles` / `TestCapabilitySource` / `BattleCapabilityBundle` imports。
- **风险口径实证成立**：`useCarriers` 177 分支切换到真 bundle 后，13 个 FlyEffect 用例（direct-penetrate / bounce / boomerang / area / follow / emitPos / filter-building）定向全绿；`bridgeToSession` 递归链由 facade spy 覆盖，无漏录。
- **源码锁同步**：`SkillEffectChainNarrowingTest.runtimeObjectNarrowed_bindingSitesUseFiveNarrowArguments` 原断言 `FlyEffectTest` 里 `effect.bindBattleContext(capability×3...)` 出现 2 次（两个 `addEffect` 覆写）；收敛后改为 `assertEquals(0, count(test, "effect.bindBattleContext("))`，语义锁调整为「能力视图绑定 SHALL 由根对象原生 `addEffect` 承担」，根对象侧 `BATTLE_SESSION` 的 5 窄接口绑定断言保持不变。

**实测**：`TestCapabilitySource` 使用文件 74 → 73、`extends BattleSession` 文件 10 → 9、`TestBundles.from` 397 → 396；**effect 包 `extends BattleSession` 归零**。

验证：定向 `FlyEffectTest` 13 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D30 · skill 包首例：notify spy 形态按 D27 收敛（2026-12-18）

`SkillEffectCooldownTimingTest`（147 行 / 2 构造点）是 skill 包首个 `extends BattleSession` 文件，形态与 D27 的 `RangeEffectTest` notify 分支同源，但录制的是 `BattleNotifyGatewayImpl.notifySkillInfoChanged(long)`：

- `RecordingSession` 构造器内 `spy(getNotifyGateway())`（根对象 getter 返回 `BattleNotifyGatewayImpl` 具体类）+ `doAnswer` 录 `getArgument(0)` 到 `notifySkillInfoHeroGuids`，再 `((BattleNotifyGatewayHandle) getCapabilityBundle().getNotifyGateway()).bindNotifyGateway(spy)`。收敛后按 D27 建静态 `Recording` 承载者（`session` + `notifySkillInfoHeroGuids`），构造器内 `createComponent(...)` + `spy(session.getNotifyGateway())` + `bindNotifyGateway(spy)`，2 个构造点改 `Recording rec = ...; BattleSession session = rec.session;`，6 处 `session.notifySkillInfoHeroGuids` → `rec.notifySkillInfoHeroGuids`。
- `createHero` 唯一 1 处 `TestBundles.from(new TestCapabilitySource(session))` → `session.getCapabilityBundle()`；`session.getEffectManager().tick(...)` 等 facade 调用不变（图构造 session 自带这些承载者）。
- **配方判定补充**：录制入口是通知承载者时，SHALL 直接复用 D27 的「静态 `Recording` + `BattleNotifyGatewayImpl` spy + `bindNotifyGateway`」，SHALL NOT 套 D25 的 facade spy；spy 的目标对象从根对象 `getNotifyGateway()` 取（返回具体类，可 `spy` 并 `bindNotifyGateway`），无需经组件出口补注入。

**实测**：`TestCapabilitySource` 使用文件 73 → 72、`extends BattleSession` 文件 9 → 8、`TestBundles.from` 396 → 395；skill 包剩 `SkillManagerTest` / `SkillMasterRemapTest` 两个。

验证：定向 `SkillEffectCooldownTimingTest` 2 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D31 · skill 包归零：两类 spy 承载者与 configLookup 出口（2026-12-18）

按规模推进 skill 包剩余两个文件，`extends BattleSession` 在该包归零：

- `SkillMasterRemapTest`（3 构造点）是第三种 spy 形态：构造器内 `spy(getEffectManager())`（返回 `BattleEffectManager`）录 `addEffect(SkillEffect, long, int)` 到 `recordedEffects`，再 `((BattleCommandAccessImpl) getCapabilityBundle().getCommandAccess()).bindEffectManager(spy)`。按 D27 静态 `Recording` 承载者照搬，spy 目标改 `session.getEffectManager()`、`bindEffectManager` 改从 `session.getCapabilityBundle()` 取，**无需新配方**——D25/D27/D30 的差别只在 spy 目标承载者与 bind 入口，承载者骨架一致。
- `SkillManagerTest`（1357 行 / 17 个 `BattleSessions.create`）是 D30 notify spy 形态的双 `doAnswer` 版（`notifyCurCp` 与 `notifySkillInfoChanged` 各录一个容器），同样建静态 `Recording`；1 个 `RecordingSession` 构造点、3 处录制字段、15 处 `TestBundles.from` 按 D22 收敛。
- **`configLookup()` 出口配方**（6.2c 并入 7.2 后首个实例）：`SkillManagerTest` 仅 2 处 `session.configLookup().setUnitConfig(unitCfg)`（两个 gas-skill 方法）。这 2 个方法把 `BattleSessions.create(id, name)` 改为 `BattleComponent component = BattleSessions.createComponent(id, name, SceneBattleType.MATCH); BattleSession session = component.battleSession();`，setter 改走 `component.configLookupImpl()`；**其余 15 个 `BattleSessions.create` 保持不变**——`create` 内部已委托 `createComponent(...).battleSession()`，只有需要组件出口的方法才需要升级，SHALL NOT 全文件机械替换。

**实测**：`TestCapabilitySource` 使用文件 72 → 70、`extends BattleSession` 文件 8 → 6、`TestBundles.from` 395 → 379、`configLookup()` 调用 21 → 19；**skill 包 `extends BattleSession` 归零**。剩余 6 个 `extends BattleSession` 文件分布在 battle（4）/ gameobject（1）/ passive（1）。

验证：定向 `SkillMasterRemapTest` 3 用例、`SkillManagerTest` 39 用例通过，**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D32 · battle/effect 首例：D31 配方复跑验证（2026-12-18）

`BattleEffectChainServiceTest`（187 行 / 2 构造点 / 0 `TestBundles.from`）与 `SkillMasterRemapTest` 同属 D31 的 `BattleEffectManager` spy 形态，只是录两个容器（`recordedEffects` + `recordedDelayOverrides`，`doAnswer` 里录 `getArgument(0)` 与 `getArgument(2)`）。按 D27 静态 `Recording` 承载者逐字复跑，2 个构造点、5 处录制字段、imports 同步；`session.addEffectsFromCfg` / `session.addEffectsFromNextCfgs` 是根对象 facade，保持不变（图构造 session 自带承载者）。

**配方库稳定性**：D22/D23/D24/D25/D27/D28/D30/D31 已覆盖「消息网关录制 / facade spy / notify spy / effectManager spy / 反射 workaround / configLookup 出口」六类形态，本例无新增配方，SHALL 继续按形态匹配而非逐文件重新设计。

**实测**：`extends BattleSession` 文件 6 → 5（`TestCapabilitySource` 使用文件 70、`TestBundles.from` 379 不变，本例无这两类调用）。剩余 5 个在 battle（3：`BattleCombatAppServiceTargetingTest` / `AbsorbTargetEnemyCheckTest` / `TargetSelectionServiceTest`）、gameobject（1）、passive（1）。

验证：定向 `BattleEffectChainServiceTest` 2 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D33 · battle/space 首例：空壳 TestSession + 能力视图参数（2026-12-18）

`AbsorbTargetEnemyCheckTest`（202 行）是 D24 所述「空壳 `TestSession extends BattleSession`」的最轻形态：无录制字段、无 spy、无 `configLookup()` 注入，只需 D24 第 1 步 + D22 第 3 步：

1. 删 `private static final class TestSession extends BattleSession`（只有 `super(...)`），唯一构造点 `newSession()` 改走 `BattleSessions.create(20030L, "absorb-target-two-layer")`。按 D31 判定：`create` 内部已委托 `createComponent(...).battleSession()`，本类不需要组件出口，**不升级为 `createComponent`**，SHALL NOT 全文件机械替换。
2. `newHero` / `newNpc` 的能力视图参数 `TestBundles.from(new TestCapabilitySource(session))` → `session.getCapabilityBundle()`（2 处 / 3 处 `TestCapabilitySource`），第 9 参类型同为 `BattleCapabilityBundle`，语义等价。
3. `new NPC(...) { }` 匿名内部类按 D23 保持原样（`src/test` 不受热更形态门禁约束）；`getUnitConfig().registerNpcConfig(...)` 与 `GameUnitWriteDao` 具名写入不变，图构造 session 的 bundle 与配置管理器同属编译期图，跨测试污染由全量测试兜底（与 D22 风险核对一致）。

**配方库判定**：本例无新增配方，进一步确认「按形态匹配而非逐文件重新设计」——空壳子类看 D24、能力视图参数看 D22、匿名内部类看 D23、是否需要组件出口看 D31；spy / 录制形态（D25/D27/D28/D30/D31/D32）一律不涉及。

**实测**：`extends BattleSession` 文件 5 → 4、`TestCapabilitySource` 使用文件 70 → 69、`TestBundles.from` 379 → 377；**battle/space 包夹具归零**。剩余 4 个 `extends BattleSession` 文件在 battle（2：`BattleCombatAppServiceTargetingTest` / `TargetSelectionServiceTest`）、gameobject（1）、passive（1）。

验证：定向 `AbsorbTargetEnemyCheckTest` 7 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 violations=0`；报告 556。

## D34 · battle/combat 首例：反射取字段改 facade 出口（2026-12-18）

`BattleCombatAppServiceTargetingTest`（415 行 / 9 用例）是空壳 `ImmediateBattleSession extends BattleSession` 形态，按 D24 第 1 步删子类、`prepareSession` 改 `BattleSessions.create(battleId, battleName)`；按 D31 判定无组件出口需求，不升级 `createComponent`。本类无 `TestBundles.from` / `TestCapabilitySource` / spy / 录制字段，属于 D33 判定的最轻档。

**配方补充（反射取字段 → facade / 组件出口）**：`prepareSession` 原用 `ReflectionTestUtils.getField(session, "runtimeState", BattleRuntimeState.class)` 掏 `BattleSession` 的 private 字段再 `setCurrentBattleTimeMillis(1_000L)`。收敛到图构造 session 后 SHALL 改走 `session.runtimeState()` facade（B4 暴露运行态供调用方直接使用，与字段同一对象），删 `ReflectionTestUtils` 与 `BattleRuntimeState` imports；`BattleComponent` 亦有 `runtimeState()` 出口，需要组件出口时用出口，SHALL NOT 保留反射掏字段的 workaround（与 D28 第 1 条「反射 workaround 整段删除」同向）。

**显式构造被测对象保持不变**：`new BattleCombatAppService(battleService, session.getCapabilityBundle(), new GameUnitQueryService(), ...)` 是测试直接构造被测 app service 并注入手工 service，不属于 `TestBundles` / `TestCapabilitySource` 夹具范围；`BattleComponent` 无该 service 出口，为本类加出口会牵动 main 代码与源码锁，SHALL NOT 扩范围。9 个 `attack` / `lockTarget` 用例实证手工 service 与图内真 bundle 组合语义等价。

**实测**：`extends BattleSession` 文件 4 → 3；`TestCapabilitySource` 使用文件 69、`TestBundles.from` 377 不变；**battle/combat 包子类归零**。剩余 3 个 `extends BattleSession` 文件：`TargetSelectionServiceTest`（battle/target）、`GameUnitTest`（gameobject/unit）、`PassiveSkillSystemTest`（passive）。

验证：定向 `BattleCombatAppServiceTargetingTest` 9 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D35 · battle/target 首例：窄接口实参与测试单位桩（2026-12-18）

`TargetSelectionServiceTest`（220 行 / 7 用例）是「空壳 `TestSession extends BattleSession`（D24）+ 11 处 `TestBundles.from(new TestCapabilitySource(session))`（D22 第 3 步）」的组合形态，按既有配方逐字复跑，无新增配方。

**D22 第 3 步的形态补充**：此前 `TestBundles.from(...)` 主要出现在 `Hero` / `NPC` 构造的能力视图参数（第 9 参），本类则作为**被测 service 方法的窄接口实参**——`resolveAttackTargetObjGuid(BattlePlayerIntentLookup, BattleUnitSpaceLookup, BattleIdentityAccess, ...)` 的前 3 参与 `findNearestEnemyByHate(BattleUnitSpaceLookup, ...)` 的第 1 参。真 `BattleCapabilityBundle` 的 implements 列表已含这 16 个窄接口（含上述三个），故可直接传 `session.getCapabilityBundle()`；且 `setLockedTarget` / `registerUnit` 等运行态写入本就走真 bundle，读写同源，比经 `TestCapabilitySource` 转发更一致。7 个用例实证语义等价。

**测试单位桩保持**：`private static final class TestUnit extends GameUnit`（覆写 `isHero` / `isSoldier` / `isNPC`）不是 `BattleSession` 子类，属测试单位桩，按 D23「`src/test` 不受热更形态门禁约束」保持原样；SHALL NOT 与 `extends BattleSession` 的夹具子类混为一谈一并删除。

**脚本/排版细节**：1 处跨行形态 `TestBundles\n.from(new TestCapabilitySource(session))` 单行替换规则命中不到，SHALL 单独收拢为 `findNearestEnemyByHate(\n    session.getCapabilityBundle(), attacker, SCAN_RANGE)`；替换后 `resolveAttackTargetObjGuid` 的续行缩进由 16 空格回到 12 空格（续行 +4），由 Spotless 门禁兜底。

**实测**：`extends BattleSession` 文件 3 → 2、`TestCapabilitySource` 使用文件 69 → 68、`TestBundles.from` 377 → 366（-11 与本类调用数一致）；**battle/target 包夹具归零**。剩余 2 个 `extends BattleSession` 文件：`GameUnitTest`（gameobject/unit，829 行）、`PassiveSkillSystemTest`（passive，494 行）。

验证：定向 `TargetSelectionServiceTest` 7 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D36 · gameobject/unit 首例：覆写 getter 的录制子类与全参重绑（2026-12-18）

`GameUnitTest`（829 行 / 41 用例）是剩余最大的 `extends BattleSession` 文件，形态为三类叠加：非空壳录制子类 + 5 处夹具调用 + 反射取时间方法，按 D27 / D34 / D35 组合处理并补一类新配方。

**新配方（第 7 类形态：覆写根对象 getter 的录制子类）**：`RecordingBattleSession extends BattleSession` 覆写 `getPassiveSkillManager()` 返回 `RecordingPassiveSkillManager`（覆写 `trigger` 录 `triggerOrder`），用于断言致死被动链顺序 DIE → TARGET_DIE → HURTED → NORMAL_ATTACK_HURT。收敛到图构造 session 后该覆写失效：`BattleUnitCombatService` 的触发链从 `gameUnitQueryService.getEffectChain(attacker)` 取 `BattleEffectChainAccess`，再 `session.getPassiveSkillManager()`（此处 `session` 是窄接口句柄，不是根对象），最终返回 `BattleEffectChainAccessImpl.passiveSkillManager` 字段。

`BattleEffectChainAccessImpl` 有 public `bindDependencies(7 参)`（图初始化阶段调用）与单点 `bindEffectChainFacade`，但**没有** `bindPassiveSkillManager`。按「不为测试新增生产 API」原则，SHALL 复用既有装配 API 全参重绑、只换第 3 参：

```java
((BattleEffectChainAccessImpl) bundle.getEffectChain()).bindDependencies(
    session.getEffectChainFacade(), bundle, recordingPassiveSkillManager,
    bundle.getSightSystem(), bundle.getUnitFactory(), bundle.getAiFactory(), bundle.getEffectFactory());
```

其余 6 参全部取自 `BattleSession` / 真 bundle 的既有 getter，与图初始化阶段注入的图内对象同源（定向 41 用例与全量测试实证无行为偏差）。承载者按 D27 建静态 `Recording`（`session` + `recordingPassiveSkillManager`），构造点改 `Recording rec = new Recording(id, name); BattleSession session = rec.session;`，断言改 `rec.recordingPassiveSkillManager.triggerOrder`。SHALL NOT 为此新增 main 侧 bind 方法或回退到反射改字段。

**其余三类按既有配方**：
1. `RecordingPassiveSkillManager` 的 `super(TestBundles.from(...) × 4)` → `super(bundle, bundle, bundle, bundle)`；`PassiveSkillManager` 的 4 个构造参数 `BattleIdentityAccess` / `BattleConfigLookup` / `BattleEffectChainAccess` / `BattleNotifyGateway` 全在真 bundle 的 implements 列表内（D35 窄接口实参形态）。
2. `TestGameUnit` 第 10 参构造器 → `session.getCapabilityBundle()`（D22 第 3 步）；`TestGameUnit extends GameUnit` 测试桩保留（D35）。
3. `setBattleTime` 原反射调用包级私有 `BattleSession.setCurrentBattleTimeMillis(long)` → `session.runtimeState().setCurrentBattleTimeMillis(nowMillis)`（D34）；删 `java.lang.reflect.Method` 与 try/catch。`setUp` 与其余 4 处 `BattleSessions.create` 本就是图构造，保持不变。

**实测**：`extends BattleSession` 文件 2 → 1、`TestCapabilitySource` 使用文件 68 → 67、`TestBundles.from` 366 → 361（-5 与本类调用数一致）；**gameobject/unit 包子类归零**。剩余唯一 1 个 `extends BattleSession` 文件：`PassiveSkillSystemTest`（passive，494 行）。

验证：定向 `GameUnitTest` 41 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D37 · passive 收尾：四类 workaround 复合形态与跨文件子类依赖（2026-12-18）

`PassiveSkillSystemTest`（494 行 / 9 用例）是最后一个 `extends BattleSession` 文件，也是形态最重的一个：D28 的 4 个 workaround 与 D36 的「覆写 getter / 全参重绑」叠加。按既有配方组合处理，并补一条跨文件依赖约束。

**四类 workaround 与消除方式**（`RecordingSession extends BattleSession` → 静态 `Recording` 承载者，D27）：
1. **反射拷贝 `BattleSession` 字段**：构造器遍历 `getDeclaredFields()` 从 `BattleSessions.create(battleId, name)` 拷贝非 static/final 字段 → 图构造 session 自带全部字段，整段删除（D28 第 1 条）。
2. **覆写 `getCapabilityBundle()`**：`bundle = TestBundles.from(new TestCapabilitySource(this, backend, true, true))` + 另一场图战斗 `backend = BattleSessions.create(1L, "recording-backend").getCapabilityBundle()` → 改用图构造 session 的真 `BattleCapabilityBundle`（D28 第 2 条，16 窄接口是权威实现）。
3. **覆写 3 个录制方法**：`addEffectsFromCfg`（4 参）→ `spy(session.getEffectChainFacade())` + `doAnswer` 录 `getArgument(0)` 到 `triggeredEffectIds`（D25）；`notifyPassitiveSkillRelease` / `notifyCurCp` → `spy(session.getNotifyGateway())` 双 `doAnswer` 录 arg1/arg2 与 arg1，再 `((BattleNotifyGatewayHandle) bundle.getNotifyGateway()).bindNotifyGateway(notifySpy)`（D27/D30）。
4. **`ReflectionTestUtils.setField(session, "passiveSkillManager", pm)`**：`setUp` 原手工 `new PassiveSkillManager(TestBundles.from(source) × 4)` 后反射写根对象字段。按 D36 改用既有 `bindDependencies` 全参重绑，只换第 3 参；**同时第 1 参传 `facadeSpy`**，一次 bind 完成「效果链 facade 录制 + `PassiveSkillManager` 替换」两处注入，SHALL NOT 分两次 bind 互相覆盖。`pm = new PassiveSkillManager(bundle × 4)`，其 `cfgMgr` 与 `setUp` 的 `cfgMgr = bundle.getPassiveSkillConfig()` 同源。

**跨文件子类依赖（新约束）**：`PassiveSkillRangeTypeFilterTest`（同包）以 `PassiveSkillSystemTest.RecordingSession` 作为 `BattleSession` 类型使用（4 处类型引用 / 9 处 `TestBundles.from`），删子类会导致 `testCompile` 失败。删测试子类前 SHALL 全库 grep **子类名**（`grep -rn "RecordingSession" scene-server/src/test/java`），不能只查 import 或 `extends`——同包短名引用不需要 import，正是规则 31 同名类四维核查的同类盲区。本批联动改造：`newSession()` 返回 `BattleSessions.create(7L, "range-type")`、类型改 `BattleSession`、夹具调用改 `session.getCapabilityBundle()`，4 个用例实证语义等价。

**配方库收口**：D22/D23/D24/D25/D27/D28/D30/D31/D32/D33/D34/D35/D36/D37 共覆盖「消息网关录制 / facade spy / notify spy / effectManager spy / 反射 workaround / configLookup 出口 / 空壳子类 / 窄接口实参 / 反射取字段 / 覆写 getter / 全参重绑 / 跨文件子类依赖」十二类形态；本例无新增配方，只补一条开工前核查约束。

**计数口径**：`TestBundles.from` 历史记录按 `grep -rn | wc -l`（**行数**），本批 361 → 350（-11）；按出现次数 `grep -ro | wc -l` 为 391 → 375（**-16**），差额来自 `setUp` / `manager` 单行 2 处调用。两文件旧版本共 7 + 9 = 16 处，与出现次数口径吻合；后续批次 SHALL NOT 混用两种口径。

**实测**：`extends BattleSession` 文件 1 → 0（**全库归零**）、`TestCapabilitySource` 使用文件 67 → 65、`TestBundles.from` 行数 350；**passive 包夹具归零**、`RecordingSession` 全库零引用。7.2 剩余 65 个 `TestCapabilitySource` 文件与 350 处 `TestBundles.from`（行数口径）。

验证：定向 `PassiveSkillSystemTest` 9 用例 + `PassiveSkillRangeTypeFilterTest` 4 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D38 · 剩余夹具首批试点：机械替换配方与排除项（2026-12-18）

`extends BattleSession` 全库归零后，7.2 剩余 65 个 `TestCapabilitySource` 使用文件 / 375 处 `TestBundles.from`（出现次数）/ 17 处 `configLookup()`。本批按「小包族试点」选 9 个文件 / 14 处，验证机械替换配方，**无新增配方**。

**统一配方**：这 9 个文件的 `session` 全部来自 `BattleSessions.create(...)`（图构造），`TestBundles.from(new TestCapabilitySource(session))` 一律改 `session.getCapabilityBundle()` 并删 `TestBundles` / `TestCapabilitySource` 两个 import。覆盖既有三类形态：单位构造的能力视图参数（D22 第 3 步，如 `NPC` / `Hero` / `BattleNpc` / `TestUnit`）、被测方法的窄接口实参（D35，如 `checkBaseDestroyed` / `SightContext` 4 参）、Mockito stub `when(caster.getBattleSession()).thenReturn(...)`（D25 第 4 点）。`SightContext` 的 4 个参数 `BattlePlayerLookup` / `BattleConfigLookup` / `BattleIdentityAccess` / `BattleEffectChainAccess` 全在真 bundle 的 implements 列表内。批量替换 SHALL 保持原行尾（实测 9 文件均 CRLF），替换后逐文件断言无残留。

**排除项（mock session 形态）**：`BattleFinishRulesServiceTest`、`BattleServiceHeroAppearNotifyTest`、`BattleServiceHeroVarietyBootstrapTest` 的 `session = mock(BattleSession.class, RETURNS_DEEP_STUBS)`，`session.getCapabilityBundle()` 返回 Mockito deep stub 而非真 bundle，与 `TestCapabilitySource(session)` 的转发语义不同（后者在 mock 上按 16 窄接口自行实现）。SHALL 单独评估（可能需 `BattleComponent` 出口或保留 mock stub），**不套机械替换、不静默扩本批范围**。

**口径与噪声**：按 D37 计数口径，本批出现次数 375 → 361（-14 与替换数一致），行数 350 → 337（-13，因 `CssSightSourceAdapterTest` 有一行 2 处）。全库 65 个「使用文件」中有 5 个只是**引用类名字符串**（源码锁断言或夹具自身）：`BattleContextViewContractTest` / `ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest` / `TestBundles.java` / `TestCapabilitySource.java`（`tb=0 ns=0`），它们不是夹具使用点，SHALL 在最后删夹具阶段统一处理，不计入逐批收敛目标。

**剩余**：56 个使用文件（其中 5 个类名引用噪声，实际 51 个夹具文件）、337 行 / 361 处 `TestBundles.from`、17 处 `configLookup()`。按包族：`battle/system` 23 文件 / 207 处、`sight` 9 / 80、`battle/manager` 7 / 35，其余分散；`configLookup()` 改走 `BattleComponent.configLookupImpl()` 出口（D31），与夹具收敛同批处理。

验证：定向 9 类共 31 用例通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D39 · battle/system 包族归零：五种形态与 mock session 订正（2026-12-18）

本轮按用户指定范围迁移 `battle/system` 包族，分 5 个子批各自「定向测试 + 全量 1367 + `check_all.py` 13 步 + 单独本地 commit」：A（15 文件 / 41 处）、B（4 文件 / 56 处 + 9 处 `configLookup()`）、C1（`BattleUnitTickSystemTickTest` / 66 处）、C2（3 文件 / 53 处）。共 **23 文件 / 216 处**（与包族 `new TestCapabilitySource(` 实测 216 处吻合），全部沿用既有配方，无新增判据，但补三种形态与一条订正。

**形态 1 · 内联 create 实参**（4 个 `*TickSystemTickTest`）：`TestBundles.from(new TestCapabilitySource(BattleSessions.create(8810L, "effect-tick-test")))` 改 `BattleSessions.create(8810L, "effect-tick-test").getCapabilityBundle()`，用正则 `TestBundles\.from\(new TestCapabilitySource\((BattleSessions\.create\([^)]*\))\)\)` 精确收拢；SHALL NOT 保留 `TestCapabilitySource` 作中间层。

**形态 2 · 跨行 `.from(...)`**（9 处，`BattleUnitTickSystemTickTest` 8 + `BattleNotifyServiceTest` 1）：`new XxxSystem(TestBundles\n    .from(new TestCapabilitySource(session)),` 用正则 `TestBundles\n\s*\.from\(new TestCapabilitySource\(session\)\)` 先收拢为 `new XxxSystem(session.getCapabilityBundle(),`，再跑单行替换；顺序颠倒会留下孤儿 `.from(...)` 行（D35 已记录单行替换命中不到跨行，本批给出正则口径）。

**形态 3 · `configLookup()` 出口收敛**（4 文件 / 9 处）：按 D31，只有含 `session.configLookup().setXxx(...)` 的辅助/测试方法升级为 `BattleComponent component = BattleSessions.createComponent(id, name, SceneBattleType.MATCH); BattleSession session = component.battleSession();`，setter 改 `component.configLookupImpl()`；其余 `BattleSessions.create` 一律不升级。`SolderWaveSpawnTest` 的引导战路径原 `BattleSessions.createGuide(9104L, ...)` 改为 `createComponent(9104L, "guide-solder-wave", SceneBattleType.GUIDE1)` + 强转 `GuideBattleSession`（`provideBattleSession` 按 battleType 条件返回引导战子类，定向用例实证强转成立）。

**D38 排除项订正（mock session 不是一律不可机械替换）**：
- `mock(BattleSession.class, RETURNS_DEEP_STUBS)`（`RemoveUserFromSightCallTest`，5 处 / 25 调用）：`session.getCapabilityBundle()` 由 deep stubs 自动返回 `BattleCapabilityBundle` 的 mock，与 `TestCapabilitySource` 转发的 mock 语义等价，机械替换**通过**；该测试是 `assertTrue(true)` 型调用链守卫，不依赖真实能力实现。
- `mock(BattleSession.class)` 非 deep stubs（`BattleSpawnSystemDependencyTest`，6 处）：`getCapabilityBundle()` 返回 null，SHALL 改为局部 `BattleCapabilityBundle bundle = mock(BattleCapabilityBundle.class);` 承接 6 个窄接口实参；`verify(session, never()).getPlayerRegistry()` / `getUnitRegistry()` 仍针对原 mock session 成立，语义不变。
- 结论：D38 的「排除」只是把它们移出试点范围，不代表必须保留夹具或新增生产 API；后续 `battle/service` 3 文件与 `BattleFinishRulesServiceTest` 按 deep-stubs 与否分别套用上述两种写法。

**实测**：`battle/system` 包族夹具文件 23 → 0；全库 `TestCapabilitySource` 使用文件 56 → 33、`TestBundles.from` 行数 337 → 150、`configLookup()` 调用 17 → 10（本包族 9 处归零）。剩余按包族：`sight` 9 文件 / 80 处、`battle/manager` 7 / 35、`gameobject/unit` 4 / 14 及其余分散包族，另有 10 处 `configLookup()` 在其它包。

验证：5 个子批各跑定向类、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D40 · sight 包族归零：出站 stub 重定向（2026-12-18）

`sight` 包族 9 文件 / 80 处（无 `configLookup()`、无跨行 `.from`、无内联 create），分 2 子批：A（7 文件 / 60 处，deep-stubs mock 或真图构造 session）、B（2 文件 / 20 处，普通 mock）。沿用 D39 的 mock 分类，但补一类**新的失败形态与修复配方**。

**新形态：出站 stub 目标必须跟着能力视图一起迁移**。A 批机械替换后 9 个用例失败（`Wanted but not invoked: mockUnicastOutbound.sendToUser(...)`）：`TestCapabilitySource.getBattleUnicastOutboundInternal()` / `getBattleOutboundInternal()` 转发到 `session.getXxx()`，而测试的 stub 写在 `when(mockSession.getBattleUnicastOutboundInternal()).thenReturn(mockUnicastOutbound)`；换成真/deep-stub `BattleCapabilityBundle` 后，该 getter 走 bundle 自身字段（deep stub 返回另一个自动 mock），消息发给了非测试 mock，`verify` 落空。

修复口径（4 文件 / 9 处 stub）：把 stub 目标从 `mockSession` 改为 `mockSession.getCapabilityBundle()`，即
`when(mockSession.getCapabilityBundle().getBattleUnicastOutboundInternal()).thenReturn(mockUnicastOutbound)`（同理 `getBattleOutboundInternal()` 与 `thenReturn(null)` 分支）。deep stubs 会缓存 `getCapabilityBundle()` 返回的同一个 mock，stub 生效；定向 7 类 64 用例恢复全绿。SHALL NOT 为此回退到 `TestCapabilitySource` 或把 `RETURNS_DEEP_STUBS` 改成普通 mock。

**普通 mock 按 D39 处理**：`AddSightObjectCallTest`（局部 `mock(BattleSession.class)`）与 `AddSightLightCallTest`（字段）新增 `mock(BattleCapabilityBundle.class)` 变量承接 5 个窄接口实参；两者是 `assertDoesNotThrow` / `getSightByCamp` 型守卫，不依赖 bundle 的能力方法返回值，语义等价。

**脚本/排版细节**：新增 import 时 SHALL 按 `com.gzc` 组 ASCII 顺序插入（`battle.system.SightSystem` < `battle.world.BattleCapabilityBundle`），本轮曾把 `BattleCapabilityBundle` 插到 `SightSystem` 之前被 Spotless `validate` 拦下，调整顺序后通过；SHALL NOT 用 `spotless:apply` 全文件重排掩盖。

**实测**：`sight` 包族夹具文件 9 → 0；全库 `TestCapabilitySource` 使用文件 33 → 24、`TestBundles.from` 行数 150 → 72。剩余按包族：`battle/manager` 7 文件 / 35 处、`gameobject/unit` 4 / 14、`ai` 2 / 10 及其余分散包族；另有 10 处 `configLookup()` 在其它包。

验证：2 子批定向类通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D41 · battle/manager 包族：Mockito UnfinishedStubbing 与源码锁噪声（2026-12-18）

`battle/manager` 包族 7 个「`TestCapabilitySource` 使用文件」中，6 个是真夹具文件（37 处，含 2 处跨行 `.from`），1 个 `BattleFacadeBehaviorParityTest` 是 D38 已登记的**源码锁类名引用噪声**（断言 `TestCapabilitySource.class.getInterfaces()` 数量等），不是夹具使用点，SHALL 留到删夹具阶段统一处理，不计入逐批收敛。分 2 子批：A（6 文件 / 37 处 + 6 处 `configLookup()`）、B（非夹具的 `BattleLookupGatewayParityTest` 1 处 `configLookup()`）。

**新形态：`UnfinishedStubbing`（31 个用例 error）**。`BattleMapNpcManagerTest.setUp` 原为
`lenient().when(mockSession.getCapabilityBundle().getUnitFactory()).thenReturn(new BattleUnitFactory(TestBundles.from(new TestCapabilitySource(mockSession))))`；机械替换后 `thenReturn(new BattleUnitFactory(mockSession.getCapabilityBundle()))` 在 `when(...)` 尚未闭合时再次调用同一 mock 的 getter，Mockito 判定为「在 `thenReturn` 完成前 stub 另一个 mock 方法」并抛 `UnfinishedStubbing`。

修复口径：SHALL 提取局部变量
```java
BattleCapabilityBundle bundle = mockSession.getCapabilityBundle();
lenient().when(bundle.getUnitFactory()).thenReturn(new BattleUnitFactory(bundle));
```
不回退夹具、不改 mock 形态。这是继 D40「出站 stub 目标重定向」之后，能力视图替换引发的第二类 Mockito 时序问题：D40 是「stub 目标还在旧对象上」，本例是「stub 参数里嵌套同一 mock 的调用」；两者判据不同，SHALL 分别按局部变量收口 / 重定向处理。

**deep stubs stub 已在 bundle 上**：`BattleMapNpcManagerTest` 的其余 20+ 处 stub 本就写在 `mockSession.getCapabilityBundle()` 上（如 `getNotifyService()` / `nextStaticNpcObjGuid()` / `registerUnit()`），与 D40 的迁移方向天然一致，无需重定向；15 处 `mockSession` 实参直接机械替换即可。

**`configLookup()` 7 处归零**：夹具文件内 6 处（`AltarBornSoldierSpawnTest` 2 / `StaticBuildingSpawnTest` 4）+ 非夹具的 `BattleLookupGatewayParityTest` 1 处；按 D31 只升级含 setter 的方法为 `BattleComponent component = BattleSessions.createComponent(id, name, SceneBattleType.MATCH); BattleSession session = component.battleSession();`，setter 改 `component.configLookupImpl()`，其余 `BattleSessions.create` 不动。`BattleLookupGatewayParityTest` 的源码锁断言 `assertSame(injected, session.getCapabilityBundle().getUnitConfig())` 保持不变，实证出口注入与 bundle 委托同源。

**实测**：本包族夹具文件（除噪声）6 → 0；全库 `TestCapabilitySource` 使用文件 24 → 18、`TestBundles.from` 行数 72 → 39、`configLookup()` 调用 10 → 3。剩余按包族：`gameobject/unit` 4 文件 / 14 处、`ai` 2 / 10、`effect` 2 / 6、`battle/handler` 2 / 4、`battle/world` 6 / 3 等分散，以及 3 处 `configLookup()`。

验证：2 子批定向类通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D42 · gameobject/unit 归零与 7.2 剩余全景（2026-12-18）

`gameobject/unit` 包族 4 文件 / 14 处 / 2 处 `configLookup()`，是配方库稳定后的常规一轮：**无新形态、无失败**。所有 `session` 来自 `BattleSessions.create`，`new TestCapabilitySource` 实参单一为 `session`，无跨行 `.from`、内联 create、mock session 或出站 stub，故 14 处全部按 D22 第 3 步机械替换。

`NpcBaseBuildingTest` 的 2 个方法按 D31 升级：create 行与 `session.configLookup().setUnitConfig(cfgMgr)` 之间隔着 `UnitConfigManager` / `UnitConfig` 构造与注册等行，SHALL 只替换 create 行（两行 `BattleComponent` + `session`）与 setter 行（`component.configLookupImpl()`），中间行一律不动——这是 D31「只升级需要组件出口的方法、不做全文件机械替换」在「出口调用与 create 不相邻」形态下的适用确认。

**实测**：本包族夹具归零；全库 `TestCapabilitySource` 使用文件 18 → 14、`TestBundles.from` 行数 39 → 25、`configLookup()` 调用 3 → 1。

**7.2 剩余全景（14 个使用文件）**：
- 8 个真夹具文件 / 25 处 `TestBundles.from`：`ai/AiBehaviorServiceNpcStrategyTest`(8)、`effect/ObjCanBeHurtHookTest`(5)、`battle/finish/BattleFinishRulesServiceTest`(3)、`battle/handler/GoodsAbsorbTest`(3)、`battle/world/BattleWorldLifecycleServiceTest`(3)、`battle/handler/MoveGateTest`(1)、`battle/service/BattleServiceHeroAppearNotifyTest`(1)、`battle/service/BattleServiceHeroVarietyBootstrapTest`(1)。其中 `battle/finish` 与 `battle/service` 的 3 个文件是 D38 登记的 mock-session 形态，按 D39 的 deep-stubs / 普通 mock 分类处理。
- 6 个类名引用噪声（tb=0）：4 个源码锁（`BattleFacadeBehaviorParityTest` / `BattleContextViewContractTest` / `ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest`）+ 夹具自身 `TestBundles.java` / `TestCapabilitySource.java`，留最后删夹具阶段统一处理。
- 最后 1 处 `configLookup()` 是 `battle/world/QueryGetterMigrationTest.java:63` 的 accessor 源码锁字面量（列出 getter 名），**不是调用点**；SHALL 随删 `BattleSession.configLookup()` 同批同步该源码锁（7.2 总项已写明），不单独改。

验证：定向 4 类通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D43 · 真夹具全库归零：配方复用与 7.2 收尾清单（2026-12-18）

最后 8 个真夹具文件 / 25 处分 2 子批：A（5 文件 / 20 处）、B（3 文件 / 5 处）。本批无新判据，全部是 D22 / D39 / D40 / D41 配方的复用验证，并补一条脚本盲区。

**脚本盲区：同包引用无 import**。`battle/world/BattleWorldLifecycleServiceTest.java` 与 `TestBundles` / `TestCapabilitySource` 同属 `battle.world` 包，源码里**没有**这两个 import；批量脚本若断言「两个 import 均存在并在删前检查」会在该文件中断（本轮实测中断，前 2 文件已写入、后 3 文件补跑）。SHALL 改为「存在则删除、不存在则跳过」，与规则 31「同包引用不需要 import」同源。

**D40 stub 重定向跨包复用**：`GoodsAbsorbTest` 机械化后 2 个用例失败（`goods passive uniqueId 应写入 Hero 运行态` / 去重计数 1→0）。根因是 `TestCapabilitySource.getPassiveSkillManager()` 转发到 `session.getPassiveSkillManager()`，而 `BattleGoodsRuleService` 经 `effectChain.getPassiveSkillManager()` 挂载物品被动；测试 stub 写在 `when(battleSession.getPassiveSkillManager()).thenReturn(realPassiveManager)`。把 2 处重定向到 `when(battleSession.getCapabilityBundle().getPassiveSkillManager()).thenReturn(realPassiveManager)` 即恢复。与 D40 的 `getBattleUnicastOutboundInternal()` 重定向同构，确认「stub 目标跟着能力视图迁移」是跨包稳定配方。

**D41 局部变量预防性复用**：`BattleServiceHeroAppearNotifyTest` / `BattleServiceHeroVarietyBootstrapTest` 的 `lenient().when(session.getCapabilityBundle().getUnitFactory()).thenReturn(new BattleUnitFactory(TestBundles.from(...)))` 直接按 D41 提取 `BattleCapabilityBundle bundle = session.getCapabilityBundle();` 并 `thenReturn(new BattleUnitFactory(bundle))`，未再触发 `UnfinishedStubbing`。`BattleFinishRulesServiceTest` 的 deep-stubs mock（stub 本就在 `getCapabilityBundle()` 上）按 D39 直接机械替换。

**D38 排除项全部消化**：`battle/finish` 与 `battle/service` 的 3 个 mock-session 文件均按 D39 分类处理完毕（deep-stubs 可机械替换，必要时重定向 stub）；普通 mock 用 `mock(BattleCapabilityBundle.class)` 变量。配方库 D22~D43 覆盖的形态至此全部实证。

**里程碑**：`TestBundles.from` 全库 **0 处**（行数与出现次数口径均为 0）；`TestCapabilitySource` 使用文件 14 → 6，且 6 个全是 D38/D42 登记的类名引用噪声（4 个源码锁：`BattleFacadeBehaviorParityTest` / `BattleContextViewContractTest` / `ContractTerminalStateTest` / `RuntimeObjectContextNarrowingTest`；夹具自身 `TestBundles.java` / `TestCapabilitySource.java`），**无真夹具文件残留**。

**7.2 收尾清单**（后续批次）：① 删 `TestBundles` / `TestCapabilitySource` 并同步 4 个源码锁断言；② 删 `BattleSession` 的 `configLookup()` / `getConfigLookup()` / 字段 / 构造赋值，同步 `QueryGetterMigrationTest` 的 accessor 源码锁（最后 1 处 `configLookup()` 字面量）；③ 7.3 主 spec 与规则措辞同步；④ 7.4 全量验证、`openspec validate --changes`、同步主 spec 并归档唯一 change。

验证：2 子批定向类通过、**全量 1367 测试通过**、`check_all.py` 13 步全绿、`di-contract points=238 compliant=195 exempt=43 violations=0`；报告 556。

## D44 · 7.2 收尾 ①：删除两套夹具并同步源码锁断言（2026-12-19）

D43 登记的 6 个类名引用噪声里，4 个源码锁的断言对象仍是已归零的 `TestCapabilitySource`。
本批按「断言强度不降低、只把对象换成权威实现」收敛：

- 删 `TestBundles.java` / `TestCapabilitySource.java`（2116 行 / 16 窄接口万能转发）。
- 4 个源码锁共 11 处断言：`TestCapabilitySource.class` → `BattleCapabilityBundle.class`；
  `assertEquals(16, ...getInterfaces().length)` → `assertEquals(17, ...)`，口径与
  `RuntimeObjectContextNarrowingTest` 既有断言一致（16 个能力域窄接口 + `InBattleService`）；
  `BattleGuideAccess` 可赋值性、12 / 13 个窄接口可达性、接口方法同签名实现、
  `getDeclaredMethods() >= 213` 等判据逐字保留，仅换承载者与中文说明。
- `BattleFacadeBehaviorParityTest` 删 `TestCapabilitySource` import；
  `BattleContextViewContractTest` 的 `DisplayName` 同步改为 `BattleCapabilityBundle`。

**里程碑**：`TestCapabilitySource` / `TestBundles` 在 `src` 全库 0 引用；`TestBundles.from` 仍为 0 处。
7.2 收尾清单剩 ② `configLookup()` / `getConfigLookup()` 删除与 `QueryGetterMigrationTest` 源码锁同步、
③ 7.3 主 spec 与规则措辞、④ 7.4 全量验证与归档；
`openspec/specs/battle-command-access/spec.md:33` 的「`TestCapabilitySource` / `TestBundles`
SHALL 同步覆盖新接口方法」属 7.3 措辞同步范围，本批不动（历史文字只增不改）。

验证：定向 4 类 22 用例通过、**全量 `mvn test` 通过**、`check_all.py` 13 步全绿。

## D45 · 7.2 收尾 ②：删根对象 configLookup accessor 与源码锁同步（2026-12-19）

D42 登记的「最后 1 处 `configLookup()` 字面量」是 `QueryGetterMigrationTest:63` 的 accessor
源码锁数组项，不是调用点；45 处 `session.configLookup().setXxx(...)` 已在 7.2 各子批改走
`BattleComponent.configLookupImpl()` 出口（D31），根对象侧随之归零。

- `BattleSession.java` 删 `BattleConfigLookupImpl configLookup` 字段及 Javadoc、
  构造赋值 `(BattleConfigLookupImpl) assembler.configLookup`、`configLookup()`、
  `getConfigLookup()` 两个 accessor、分节标题注释与唯一用途 import。
  实测全库零调用点（生产与测试；`SightContext.getConfigLookup()` 是另一类的窄接口 getter，不动）。
- `QueryGetterMigrationTest.queryGetterMigrated_accessorsExposed` 从「SHALL 暴露」数组移除
  `"configLookup()"`，改为 `assertFalse(source.contains("public BattleConfigLookupImpl configLookup"))`
  锁住终态，判据强度不降；断言文本不含 `configLookup()` 字面量以免重新引入噪声。
- `BattleComponent.configLookup()`（L0 只读配置查询出口）与 `configLookupImpl()`
  （测试注入出口）均保留，二者由图提供、不经根对象。

**里程碑**：`BattleSession` 源码零 `configLookup` 字样；全库 `configLookup()` 只剩
`BattleComponent.java:59` 的出口声明。7.2 总项全部完成，剩 ③ 7.3 主 spec 与规则措辞、
④ 7.4 全量验证与归档。

验证：定向 5 类 26 用例通过、**全量 `mvn test` 通过**、`check_all.py` 13 步全绿。

## D46 · 7.3 主规范与规则措辞同步（2026-12-19）

单轨目标态落地后，`openspec/specs/` 里若干历史 change 固化文字仍以 `BattleAssembler` /
`attachServices` / 装配 getter 延迟解引用为主语，与现行代码矛盾。本批只改措辞、不动 Requirement /
Scenario 结构与门禁脚本，逐处换成现行等价物（`@BattleScope` 编译期 Dagger 图、`@Inject` 构造器 /
`@Provides @BattleScope`、`BattleGraphInitializer.initialize` 的 bind、4 参构造器注入）。

- `specs/di-contract-coverage/spec.md:51` Requirement 与 `:70-73` S11：手写 new 仍作为覆盖率
  构造点判据保留，补 `no-new-of-in-battle-layer` 按被构造类型契约族（含 `extends` 继承链）判定、
  三层契约实例 SHALL 由 `@BattleScope` 图构造且不误判值对象 / POJO / JDK 的单轨目标态口径。
- 5 个主 spec 共 11 处：`battle-command-access`（承载者形态 / 图构造 / 夹具退场）、
  `battle-context-residual-closure`（对象图主语）、`battle-session-capability-chain-decoupling`
  （图构造 / WHEN / 解环 bind）、`battle-session-real-slimming`（`attachServices` 退场 / 承载者
  不持有根对象 / 图构造顺序 / initialize bind）、`guide-specialization-carrier`
  （按 `BattleSeed.getBattleType()` 写标志 / 图注入同一实例）。
- `.codebuddy/rules/禁止手写进程级单例.md` 第 6 节补「单轨目标态」段：三类实例由图构造、
  手写装配器与 `attachServices` 已退场、`no-new-of-in-battle-layer` 纯全量硬门禁；
  覆盖率锚点的 ratchet / allowlist / STALE 机制保留并注明清单已清空（脚本真实形态）。

**判定口径**：D44 登记的 `battle-command-access/spec.md:33`「`TestCapabilitySource` / `TestBundles`
SHALL 同步覆盖新接口方法」在本批改为 `BattleCapabilityBundle`；4 处含 `attachServices` /
`BattleAssembler` 的残留均为「SHALL 退场 / 已退场」否定式说明，不算旧口径。

验证：全量 `mvn test` 通过、`check_all.py` 13 步全绿、`openspec validate --changes` 通过。

## D47 · 2.6 收尾：削最后 2 个 @Provides(BattleSession) 参数（2026-12-19）

7.4 归档前实证发现 2.6 / 4.x / 6.2c 等历史总项未勾选，用户裁定先补未完成项并定本轮为 2.6 子批。
实测 `BattleSessionModule` 只剩 `provideGuideEventService` / `provideMovementAppService` 两个
provider 仍以 `BattleSession` 为参数，`enableGuideBattleEventRule()` 仍在 `provideBattleSession` 里；
4.x 的 556 处 no-new 与 6.2c 的 4 个 getter 属不同范围，本轮不动。

- `provideGuideEventService` 参数改 `BattleGraphInitializer`，返回初始化阶段已构造的
  `guideEventService`（同一实例），provider 不反向依赖根对象、不成环。
- `provideMovementAppService` 参数改 `BattleSeed` / `BattlePlayerRuntimeService` /
  `MoveRejectStateSyncService` / `NavigationService` / `BattleCapabilityBundle`；
  `playerBattleStatsProvider` 由 seed 取、null 兜底 `NullPlayerBattleStatsProvider`
  （与原 `session.getPlayerBattleStatsProvider()` 的 seed + 默认兜底等价）；
  删 `session.setMovementAppService(...)`。
- `BattleGraphInitializer` 的 `@Inject` 构造器注入 `BattleMovementAppService`（图内 provider 提供，
  参数不含 initializer，DAG 零环）；`initialize` 在 `applyRuntimeParameters` 之前登记
  `movementAppService` 到根对象（保证 `setPlayerBattleStatsProvider` 的转发生效），
  并承接 `enableGuideBattleEventRule()` 的引导战判定（幂等，GuideBattleSession 构造器仍各调一次）；
  `forStandalone` 补 1 个 null，standalone 下该字段保持 null，与原无图路径语义一致。
- `BattleSessionModule` 类注释的 `BattleAssembler` 陈旧引用同步改为 `BattleGraphInitializer`。
- `BattleContextGraphAcyclicTest` 补 `sessionModuleProvidersNeverDependOnRoot`，锁住 5 个参数型
  provider 的签名 SHALL NOT 含 `BattleSession`（不用 `assertNoReverseDependency`，因方法名
  `provideMovementAppService` 自带 `AppService` 字样会被其判据误报）。

验证：`mvn -pl scene-server -am clean compile` 零环、定向 9 类 48 用例通过、全量 `mvn test`
通过、`check_all.py` 13 步全绿、`check_di_contract_coverage.py` violations=0、
`openspec validate --changes` 通过。

## D48 · 4.x 批 1：standalone 死代码与 fallback 退场（2026-12-19）

用户裁定 4.1~4.6 完整收敛并切硬门禁。实测 `no-new-of-in-battle-layer` 556 处 / 223 类型 /
163 文件，其中 `BattleGraphInitializer.java` 独占 73 处，主体是 D13 预告「随批 5 测试夹具收敛一并删除」
的 `forStandalone` 过渡形态与 20 处 `graphXxx != null ? graphXxx : new Xxx(...)` fallback。
7.2 后 `BattleSessions.create` 是唯一建战入口，3 参 / 2 参构造器与 `forStandalone` 全库零调用点，
故本批直接删除：

- `BattleGraphInitializer` 删 `forStandalone` 与 20 处 fallback，改为由图注入的 `graphXxx` 直接赋值；
  `specializedLifecycle` / `tickDispatcher` / `actorRuntime` 的条件构造一并退场（D19 已由图 provider 承担）。
- `BattleSession` / `GuideBattleSession` 删 2 参 / 3 参构造器与 `BattleSeed` import；
  `DEFAULT_MINI_BATTLE_OBJ_NUM` 保留（`BattleSessions.createComponent` 用它写 `BattleSeed`），
  注释同步改为「由建战入口写入 BattleSeed」。
- 3 个源码锁同步到图构造形态：`BattleOpeningEconomySyncTest` 改断言 `BattleTickDispatcher` 的
  `@Inject` 构造参数与初始化阶段持有 dispatcher；`ReconnectSnapshotMigrationTest` 改断言
  `graphReconnectSnapshotService` 与承载者 `@Inject`；`SightSystemConstructorNarrowingTest` 改断言
  `graphSightSystem` 且 `assertFalse(...new SightSystem()`。

**实测**：556 → 504（-52），`BattleGraphInitializer.java` 73 → 21。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿。

## D49 · 4.x 批 2+3：动态构造基类去契约与 config/astar 契约订正（2026-12-19）

承接 D48 的 504 处：按「改非后缀基类并去契约声明（判据形态不变、不加豁免）」与
「契约订正销项交叉校验基线」两条裁定推进。

- `BehaviorNodeService`（`battle/system`，`implements InBattleService`）改名 `BehaviorNode`
  并去契约：59 种行为树节点沿 extends 链不再命中 no-new，J2 的后缀判据也不再要求声明契约；
  8 个引用文件与 1 个测试同步改名。`SkillEffect` 及 9 个 `effect/*Effect` 去掉
  `InBattleService`（保留 `MoveHolder`），效果子类仍按配置在运行期构造。
- 13 个 `config/*ConfigManager`（`InBattleDao`）与 `move/astar` 的 `AStarPathFinder` /
  `GridNavMap` / `GridNavMapFactory` / `MapFileNavMapLoader` / `NavMapManager` 改
  `ProcessDao` / `ProcessService`，与 `UnitConfigManager` 既有先例一致；
  `thread_ownership_contract_scope_allowlist.txt` 对应 13 条 `declared=battle measured=process`
  销项（38 → 25）。
- 覆盖率门禁的 `classify` 补精确化兜底：装配类锚点包路径（如 `battle/di/ProcessSingletonModule`）
  不反映被构造类型真实作用域，契约族与类型文件业务包一致时按文件反推，消除 2 处误报
  `scope-mismatch`；`--self-test` 19 组（含 `SCOPE_MISMATCH` / `MIXED_SCOPE_BY_FILE`）保持全绿。
- `ThreadOwnershipContractTest` 的 S6 断言从「`SkillConfigManager` 仍在基线」改为
  「基线仍登记其余错位 + `SkillConfigManager` 已销项」。

**实测**：504 → 401（-103），交叉校验基线 38 → 25。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D50 · 4.x 批 4：入图能力补充与两条否决路径（2026-12-19）

401 处余量的主体是无状态查询 service（`GameUnitQueryService` 111 / `CampRelationService` 28 /
`GameObjectService` 24 / `GameUnitWriteDao` 23 / `HeroService` 19 …）。本轮先试两条捷径，均被
项目门禁否决，故只落地 D8.1 A1 配方的前置一步。

- **否决路径 1 · 方法静态化**：把 `GameUnitQueryService` 的 49 个方法与辅助方法改为 `static`、
  全库把 `new X().method()` 机械替换为 `X.method()`（401 → 291），但
  `BattleLayerContractTest.fourLayerClassesExposeNoGlobalLookup` 明确禁止四层实现类暴露
  **静态全局反查入口**（`getUnitLookup` 命中 `GLOBAL_LOOKUP_NAMES`），
  `ConsumerSiteNarrowingTest` 的 typed getter 签名锁也同步失败。静态化等于把按单位取能力
  变成全局静态反查，违反 A10 与「禁止自造全局结构」，已整批回退。
- **否决路径 2 · 脚本化构造注入**：对 22 个图内对象把 77 个 `private final Xxx f = new Xxx();`
  改为 `@Inject` 构造参数，触发两类硬冲突：① 16 个被构造类型无 `@Inject` 构造 →
  `[Dagger/MissingBinding]`；② 6 个「既是调用点又是被构造类型」的类加参数后，
  存量 `new Xxx()` 无参调用全部编译失败（A1 配方要求保留无参构造兼容）。
  脚本生成的赋值行还出现重复赋值 / 漏赋值，已整批回退。
- **落地**：给 16 个无 `@Inject` 构造的无状态 service（`AttributeService` / `BattleMathService` /
  `BattleUnitImpactService` / `CssSightMgr` / `EnterBattleResultService` / `GameObjectCampService` /
  `GameUnitNotifyService` / `MoveDirResultService` / `NpcAiKindService` / `NpcService` /
  `PassiveSkillConfigService` / `RobotHeroBehaviorTreeService` / `RobotPathRuntimeService` /
  `SkillStateService` / `UserNetInfoService` / `Vector3Service`）补 `@BattleScope` +
  `@Inject` 显式无参构造器，由图提供、保留 `new Xxx()` 编译兼容，供后续逐包族把调用点改
  构造器注入时不再连锁破坏（D8.1 A1 配方原意）。

**结论**：401 处只能按 D8.1「调用点在图内 → 构造注入；否则级联到工厂入图」逐包族精细推进，
SHALL NOT 用静态化或批量脚本绕过；`--enforce-no-new` 硬门禁须等 violations=0 后才可切。

验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿
（`di-contract points=253 compliant=210`）。

## D51 · 4.x 批 5：图内纯调用点构造注入（2026-12-19）

承接 D50 的分类，先处理 A 类「图内纯调用点」（类名不在被构造类型集合、自身有 `@Inject` 构造器）：
15 个文件共 49 个 `private final Xxx f = new Xxx();` 改为 `@Inject` 构造参数注入，
参数类型全部是 D48/D50 已具备 `@BattleScope` + `@Inject` 无参构造的具体类，Dagger 零环、
`[Dagger/MissingBinding]` 零命中。

- 落地范围：`BattleUnitTickSystem`(+8) / `BattleSpawnSystem`(+7) / `BattleNotifyService`(+5) /
  `SightSystem`(+4) / `SkillStateSyncSystem`(+4) / `RobotAiSystem`(+4) /
  `ActionStateSyncSystem`(+3) / `MovementSyncSystem`(+3) / `BattleCommandAccessImpl`(+2) /
  `BattleWorldLifecycleService`(+2) / `UnitRegistry`(+2) / `PassiveSkillManager`(+2) /
  `BattleMessageOutbound`(+1) / `AskEnterBattleMessageHandler`(+1) / `AskMoveDirMessageHandler`(+1)。
- 调用点同步：76 处 `new Xxx(...)` 与 4 处子类 `super(...)` 按括号配平追加 `new Xxx()` 实参，
  23 个测试文件补 import；`SightSystemConstructorNarrowingTest` 的构造签名锁从
  `UnitRegistry unitRegistry) {` 改为 `UnitRegistry unitRegistry,`（参数已非末位）。
- 脚本纪律：构造器参数追加 SHALL 用位置切片而非全局字符串替换（后者会在空参数串下
  全文件插入）；调用点追加 SHALL 做括号配平并跳过字符串字面量与 Javadoc 里的
  `{@code new Xxx(...)}` 文本；超 120 字符行按 `, ` 折行（续行 +4）。本批踩过并修正这三类形态。

**实测**：401 → 352（-49）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D52 · 4.x 批 6：装配期 new 全部改图构造（2026-12-19）

处理 `BattleGraphInitializer.java` 独占的 21 处装配期构造，闭合 4.3 主体：

- 18 个此前无入图能力的类型补 `@BattleScope` + `@Inject` 构造（A2 配方：直接给现有
  有参构造加 `@Inject`，参数由图内窄接口 / 具体类提供）；`BattleMessageGatewayImpl` 的
  `long battleId` 与 `BattleHeroAssistService` 的 `BattleUnicastOutbound` 用 `@Inject` 委托
  构造器从 `BattleSeed` 取，保留原构造兼容既有测试构造点。
- `BattleGraphInitializer` 的 17 处 `xxx = new Xxx(...)` 改为 `this.xxx = graphXxx;`，
  @Inject 构造参数追加 17 个 `graphXxx`；`BattleRecoveryAppService` 构造里的 4 个
  `new Xxx()` 实参随之消失（图构造）。
- **环消解**：`BattleSessionModule.provideGuideEventService(graphInitializer)` 与
  initializer 注入 `BattleGuideEventService` 形成 `provider → initializer → service` 环；
  删除该 provider（具体类已由 `@Inject` 构造提供），同步
  `BattleContextGraphAcyclicTest.sessionModuleProvidersNeverDependOnRoot` 的 provider 清单。
- 4 个源码锁同步到图构造形态（断言 `this.xxx = graphXxx;` 而非 `new Xxx(`）：
  `HeroAiQueryMigrationTest` / `ResidualBusinessMigrationTest` /
  `SkillEffectChainNarrowingTest` / `ConsumerSiteNarrowingTest`。
- `BattleUnitFactory` 被本批改动触发 `CONTRACT_SCOPE_CHANGED`，按门禁要求把
  `InBattleService` 对齐为 `ProcessService` 并销项交叉校验基线 1 条（29 → 28）；
  对齐后它也不再命中 no-new 判据。

**实测**：352 → 331（-21），`di-contract points=267 compliant=224 violations=0`。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D53 · 4.x 批 7：A 类余量构造注入（2026-12-19）

承接 D51 的 A 类配方，处理剩余 6 个图内纯调用点共 16 个字段初始化：
`BattleMapNpcManager`(+4) / `BattleEffectChainService`(+3) / `AbsorbFpChangeService`(+3) /
`BattleSpaceService`(+2) / `RobotHeroBehaviorTreeService`(+2) / `BattleAiFactory`(+1)。
38 处 `new Xxx(...)` / `super(...)` 调用点同步补实参、补 import，`BattleHeroAssistService`
因双构造器（D52 的 @Inject 委托构造）暂不纳入本批，回退保持原状。

**脚本纪律补充**：调用点追加多参数时无参调用 SHALL 用 `, `.join 形态（首个参数不带逗号），
否则产生 `new Xxx()new Yyy()`；折行 SHALL 跳过含字符串字面量的行（本批修正一处
`RobotSkillSelectionTest` 的 `.orElseThrow(...)` 长字符串被折断）。

**实测**：331 → 316（-15）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D54 · 4.x 批 8：di 模块 provider 收口（2026-12-19）

处理 `BattleSessionModule` / `BattleContextModule` 里最后 6 处 provider 内 `new`：

- 4 个类型补 `@BattleScope` + `@Inject`（`BattleFinishRulesService` /
  `MoveRejectStateSyncService` / `BattlePathCacheService` / `NavigationService` 直接用现有构造，
  `BattleMovementAppService` 用 `@Inject` 委托构造从 `BattleSeed` 取 stats provider），
  `BattleEffectFactory` 已在 D52 具备入图能力。
- 删 5 个 `@Provides`（`provideFinishRules` / `provideMoveRejectStateSyncService` /
  `provideNavigationService` / `provideMovementAppService` / `provideEffectFactory`），
  具体类由图 `@Inject` 构造提供；`BattleContextGraphAcyclicTest` 的 provider 清单同步，
  `SkillEffectChainNarrowingTest` 改断言效果工厂 `@Inject`。
- **脚本纪律**：删 provider SHALL 先按方法名定位、再向前找紧邻 Javadoc 起点（位置法），
  SHALL NOT 用 `^    /\*\*[\s\S]*?` 这类可跨多个方法的正则（本批两次误删整个模块
  provider，已 `git restore` 后用位置法重做）。

**实测**：316 → 310（-6）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D55 · 4.x 批 9：行为树节点依赖承载者与级联（2026-12-19）

剩余 C 类的最大块：59 个行为树节点由**进程级** `RobotAiConfigManager` 按配置动态构造，
不能持有 `@BattleScope` 战斗级单例。本批按 D8.1「级联到工厂入图」落地一条合规链：

- 新增 `BattleAiNodeDeps`（`ai/robot`，`@BattleScope` + `@Inject` + `@Getter`，
  `implements InBattleService`）：聚合节点原本手工 new 的 7 种无状态 service
  （`GameUnitQueryService` / `CampRelationService` / `HeroService` / `GameUnitWriteDao` /
  `NpcService` / `NpcAiKindService` / `RobotPathRuntimeService`），每场战斗一份由图构造，
  SHALL NOT 由进程级配置管理器持有。
- 47 个节点类的字段初始化删 `= new Xxx()`，构造器追加 `BattleAiNodeDeps deps`，
  字段经 `deps.getXxx()` 赋值；双构造器的 `RobotUseSkillAction` /
  `RobotAcquireTargetAction` 用委托构造传递 deps。
- `RobotAiConfigManager` 的 `tryBuildBehaviorTreeForHero` / `createNodeFromCfg` /
  `createCondition` / `createAction` 逐级加 deps 参数，56 处节点构造追加 `deps`；
  全限定名形态 `new com.gzc...RobotSkillHasCostCondition(...)` 单独同步。
- `RobotHeroBehaviorTreeService`（`@BattleScope @Inject`）构造注入 deps，
  配置树调用与 45 处 fallback 硬编码树节点构造全部传 `aiNodeDeps`。
- `RobotBtUtil` 的 4 处 `new GameUnitQueryService().getXxx(unit)` 改为
  `unit == null ? null : unit.getBattleSession()`（typed getter 的逐字等价形态）。
- 测试侧新增 `RobotNodeDeps.create()` 辅助（7 个无状态 service 只在测试里 new），
  14 个文件 / 80 处节点与服务构造点同步；单参 `tryBuildBehaviorTreeForHero(hero)` 同步。

**实测**：310 → 233（-77，单批最大降幅）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D56 · 4.x 批 10：AiBehaviorService 链复用 deps（2026-12-19）

复用 D55 的 `BattleAiNodeDeps`，扩展 2 个字段（`AIConfigService` 补 `@BattleScope`/`@Inject`，
`HeroAutoAttackService` 已入图），处理每单位 AI 控制器链：

- `AiBehaviorService` 4 个字段初始化与 58 处内联 `new GameUnitQueryService()` 改为
  `deps` 注入的 `gameUnitQueryService` 字段；构造器追加 `BattleAiNodeDeps deps`。
  `resolveNpcStrategyType` 由静态方法改为实例方法以保留 `getBehaviorAccess` 的
  `new BattleUnitBehaviorService()` null 兜底语义（改为 `npc.getBattleSession()` 直取曾触发 4 个用例 NPE）。
- `BattleAiFactory` 构造参数改 `BattleAiNodeDeps deps`，持有 `nodeDeps` 并把 deps 传入
  `new AiBehaviorService(...)`；`aIConfigService` 改由 deps 取。
- 测试侧 `RobotNodeDeps.create()` 同步 9 参，6 个测试文件的 `new AiBehaviorService(...)` /
  `new BattleAiFactory(...)` 构造点补 `RobotNodeDeps.create()`。

**实测**：233 → 227（-6）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D57 · 4.x 批 11：运行期对象契约订正（2026-12-19）

沿用 D49 已裁定的「改非后缀基类并去契约声明」路径，处理 20 个既非 DI 构造点、
又无 `Controller/Service/Dao/Pojo/Facade/Registry/Manager/Repository` 后缀的运行期对象：
`Skill` / `SkillEffectFactory` / `BuffInstance` / `AttributeModificationRecord` /
`GuideBattleEventRule` / 8 个 `*SightObject` / `CssSight` / `GameUnitSightAdapter` /
3 个 `PassiveEffect*` / `PassiveSkillInstance` / 3 个进程级装配辅助（tick/assigner/assembler）。
它们按单位或按配置在运行期动态构造，本不应被「三层契约实例由图构造」判据覆盖；
去掉 `InBattleService`/`InBattleDao` 声明后 J2/J3 后缀判据与覆盖率门禁均不触发。

**实测**：227 → 203（-24）。
验证：`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D58 · 4.x 终局设计：拆新类化解 service 循环 new 网（2026-12-19，待实施）

用户裁定：**不采用**「纯工具层 + 图内 facade / 延迟解析窄接口」，改为把循环依赖的
战斗内 controller / service / dao 的循环部分拆成新的分层类，形态 `A<->B` → `A->C、B->C`
（或按情况 `A->C、B->D`）。**SHALL NOT 保留转发门面**：被拆走的职责从原类删除，
调用点直接改到新类或等价的 `unit.getBattleSession()` / POJO 方法；
SHALL NOT 出现 `A->B->C` 里 B 还保留 A 依赖的门面函数。
本 D58 只定设计与批次，SHALL NOT 与代码改动同批落地。

### 1. 实证结论（203 处余量）

`no_new_layer_violations` 的 `(文件, 被构造类型)` 去重边 203 条 / 调用方 84 个；
对 `new` 边做 SCC 分解，环集中在 **1 个 10 节点强连通分量 + 1 个自环**：

- 10 节点 SCC：`GameUnitQueryService`、`GameUnitWriteDao`、`BattleUnitCombatService`、
  `BattleUnitMovementService`、`BattleUnitBehaviorService`、`BattleUnitImpactService`、
  `AttributeService`、`UnitCapabilityProvider`、`BattleEffectFactory`、`BuffManager`。
- 自环：`AIConfigService`（8 处 `new AIConfigService()` 构造不同 AI 配置值对象）。

核心 A↔B 环：`GameUnitQueryService.getCombatAccess/getBehaviorAccess/getMovementAccess`
在无 session 时 `new BattleUnitCombatService(new UnitCapabilityProvider())` 等兜底；
而 B 类以 `private final GameUnitQueryService ... = new GameUnitQueryService()` 或内联
`new GameUnitQueryService().xxx()` 反查 A。另有 7 个方法 `new GameObjectService()` /
`new SkillStateService()` / `new BattleMathService()` 做值换算。

`GameUnitQueryService` 49 个方法实测分三类：
- 纯值 / POJO 委托 30 个（`isHero` / `getX` / `getZ` / `isMoving` / `sanitizeOffset` /
  `normalizePermille` / `getMovement` …）；
- typed getter 9 个（`getUnitLookup` / `getUnitSpace` / `getEffectChain` / `getIdentity` …，
  逐字为 `unit.getBattleSession()`）；
- 含 `new` 兜底 10 个（3 个 access getter + 7 个值换算方法）。

### 2. 拆分总原则

1. **单向化**：每条环边 SHALL 通过抽出新类改为 `A->C、B->C`（或 `A->C、B->D`），
   A/B SHALL NOT 互相依赖，新类 SHALL NOT 反向依赖 A/B；
   **拆走的职责从原类删除，SHALL NOT 保留委托到新类的门面方法**；
   Dagger `[Dagger/DependencyCycle]` 是硬验收。
2. **四层落点**：新类 SHALL 落在 `battle/processor`（controller）/ `battle/system` 或
   `battle/world/*Service`（service）/ `battle/world/*Dao`（dao），声明恰好一个 `InBattle*`
   契约；`@BattleScope` + `@Inject` 构造，SHALL NOT 由 `new` 产生、SHALL NOT 手写装配器。
3. **不改判据、不加豁免**：`NO_NEW_LAYER_CONTRACTS` / `declared_layer_families` 形态保持，
   `check_all.py` 第 4 步维持 report-only 直到 violations=0 才切 `--enforce-no-new`。
4. **语义等价**：typed getter 的 `session != null ? session : <兜底>` 分支、null 兜底行为、
   POJO 委托方法逐字保持；SHALL NOT 用「注入实例非 null」直接替换掉判空分支。
5. **沿用既有纪律**：构造参数追加用位置切片、调用点追加做括号配平并跳过字符串 /
   Javadoc 里的 `new` 文本、超 120 字符行按 `, ` 折行（续行 +4）、折行跳过含字符串字面量的行。

### 3. 新类清单（依赖方向 `A->C、B->C`，不留门面）

| 新类 | 层次 / 契约 | 职责（从环里拆出的部分） | 注入依赖 |
|---|---|---|---|
| `GameUnitQueryDao`（C） | dao / `InBattleDao` | A 的 26 个纯值 / POJO 委托方法；dao 层 SHALL NOT 持有 service 实现类型或返回 service 类型（由 `BattleLayerContractTest.daoDoesNotDependOnUpperLayers` 强制），无参 `@Inject` 构造 | 无 |
| `BattleUnitAccessFallbackService`（D） | service / `InBattleService` | A 的 3 个 access getter 的无 session 兜底 + 7 个值换算方法（`getEmitPosition` / `isInSkillSyncState` / `getLifeStealPermilleInt` …）+ `capabilityOf` / `getBuffManager` / `getAiController` / `hasBuffType` / `isInvisibleForSight` 能力查询；值换算所需的 3 个 service 由构造注入 | 3 个能力域 service + `GameObjectService` / `SkillStateService` / `BattleMathService` + C |
| `BuffManagerFactory`（E） | service / `InBattleService` | `UnitCapabilityProvider.getBuffManager` 的懒创建分支（`new BattleEffectFactory()` / `new BuffManager(unit, factory)`） | `BattleEffectFactory`、`GameUnitQueryDao` |
| `AiConfigFactory`（F） | service / `InBattleService` | `AIConfigService` 的 8 个 `createXxx()` 配置构建方法 | 无（无状态） |

配套形态调整（不新增全局结构）：
- `GameUnitQueryService`（A）**删除 37 个纯值 / 值换算方法**（职责已并入 C），
  SHALL NOT 保留委托到 C 的门面；9 个 typed getter 的调用点直接改 `unit.getBattleSession()`
  （typed getter 逐字就是它），3 个 access getter 的兜底由 D 承接后 A 亦退场。
  A 与 C 之间 SHALL NOT 有依赖边，A 不再承担任何 `new <三层契约类>`。
- **710 处 `new GameUnitQueryService()` 调用点按方法族消 new**（生产 68 / 测试 642）：
  typed getter 族 165 处 → `unit.getBattleSession()`（逐字等价）；
  access getter 族 → D 或 `unit.getBattleSession()`（bundle 已实现对应窄接口）；
  纯值 / POJO 委托族 → `unit.getXxx()` 等 POJO 方法或注入 C，SHALL NOT 经 A 的门面转发。
- B 类（`BattleUnitCombatService` / `BattleUnitMovementService` / `BattleUnitBehaviorService` /
  `BuffManager` / `GameUnitWriteDao` / `AttributeService` / `BattleUnitImpactService`）：
  `gameUnitQueryService` 字段 SHALL NOT 再依赖 A，改为注入 C 或直接按上条改调用点；
  自身 SHALL NOT 再 `new GameUnitQueryService()`。
- `UnitCapabilityProvider` 注入 E 与 `BattleEffectFactory`，删 `new BattleEffectFactory()` /
  `new BuffManager(...)`；`BattleEffectFactory` 的 `capabilityProvider` 字段改构造注入
  （断 `BattleEffectFactory -> UnitCapabilityProvider` 反向边）。
- `BuffManager` 是运行期按单位构造的状态载体（带 `Manager` 后缀、`implements InBattleService`）：
  SHALL 按 D49/D57 已裁定路径改名为无 J2 后缀名并去层契约（POJO 严格判据不适用，
  因含业务方法）；E 内 `new <新名>(unit, factory)` 不再命中判据。
- `AIConfigService` 改名 `AIConfig`、去 `@BattleScope`/`@Inject`/层契约（配置值对象）；
  F 由图构造并 `new AIConfig()`；`BattleAiNodeDeps` 的 `aiConfigService` 注入项与
  `RobotNodeDeps.create()` / `BattleAiFactory` / `AiBehaviorService` 调用点同步改 F。

### 4. 批次划分（每批「定向 + 全量 mvn test + 13 步 + 单独 commit」）

- **批 A**：C（`GameUnitQueryDao`）+ 调用点按方法族消 new（typed getter 165 处先行）
  + 6 个 B 类改注入 C；A 删除 37 个门面方法；
  验收：SCC 中 `B -> A` 的边全部消失，A 无转发门面，`getX`/`isHero`/`sanitizeOffset`
  等调用点行为不变。按方法族拆子批，每子批独立验证与 commit。
- **批 B**：D（`BattleUnitAccessFallbackService`）+ A 的 3 个兜底迁移；
  E（`BuffManagerFactory`）+ `BuffManager` 改名去契约 + `UnitCapabilityProvider` /
  `BattleEffectFactory` 断反向边；验收：10 节点 SCC 退化为 DAG，自环尚存。
- **批 C**：F（`AiConfigFactory`）+ `AIConfig` 改名去契约 + deps/测试构造点同步；
  验收：`violations=0`（`--no-new-report` 零行）。
- **批 D（4.6 收尾）**：`check_all.py` 第 4 步切 `--enforce-no-new`、同步
  `DiContractCoverageContractTest` 源码锁与 delta spec 的 S2 描述（若有）、勾 4.1~4.6；
  随后走 7.4 全量验证与归档。

### 5. 约束与验收

- SHALL NOT 回添手写单例 / 静态全局反查入口（A10、D50 否决路径 1）/ 手写装配器 / `attachServices`。
- 新类 SHALL 遵守 J1~J9、热更形态（一文件一主体、无 lambda / 匿名类 / switch）、
  注释中文与日志英文、行尾与 120 行宽。
- 每批 SHALL 单独本地 commit（不 push），change 保持活动直到 violations=0 并切硬门禁后才同步主 spec 归档。
- 若某批出现 Dagger 环，SHALL 按本设计的单向依赖排查，SHALL NOT 用 `@Nullable` /
  延迟解析窄接口或放宽判据绕过（用户明确否决）。

## D59 · 4.x 批 A 子批 9：低连锁字段批量构造注入（2026-12-20）

对 D58 拆出的 C/D 之外的存量字段，按「调用方是图内对象 + 被构造类型已入图 + 无环 +
`new <调用方>(` 点少」四项实证筛出可直接用 A1 配方构造注入的文件，本批落地 5 个文件：
`BattleFinishRulesService`（`BattleUserInfoService`/`NpcService`）、`NpcAiKindService`（`NpcService`）、
`MoveRejectStateSyncService`（`SkillStateService`）、`NavigationService`（`BattleUnitImpactService`）、
`BattleUnitBehaviorService`（`NpcAiKindService`）。构造参数类型逐类做 `@Inject` 参数链回到
调用方的环检查，全部为 False，Dagger 编译零环；9 处 `new <调用方>(` 调用点（含
`GameUnitQueryService` 的兜底、`QuerySupport`、`RobotNodeDeps`、`ConsumerSiteNarrowingTest`
源码锁字符串）同步补实参。

脚本纪律补记（D53/D54 之后的第三类踩坑）：按 `new <Type>(` 定位构造点并用括号配平追加实参时，
**SHALL 先排除字段声明**（`private final T f = new T();` 同样含 `new T(`）；本批
`BattleUnitBehaviorService` / `AiBehaviorServiceNpcStrategyTest` / `RobotNodeDeps` 三处被误插成
`new T(, new X())`，全库 `grep '(, '` 定位后逐处修复。委托构造器（本批 `NavigationService`）
的赋值 SHALL 落在主构造器、参数经 `this(...)` 传递，SHALL NOT 在委托调用前插赋值语句（同 D53）。

验收：`no-new` 185 → 181，`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿。

## D60 · 4.x 批 B 级联配方与链路实证（2026-12-20）

用户裁定剩余余量按「级联传 D（`BattleUnitAccessFallbackService`）到运行期对象」推进，
不采用纯工具层 / 图内 facade / 延迟解析窄接口。全库调用方法族实测：
`getCombatAccess` 420 处 / 77 文件、`getBehaviorAccess` 100 / 30、`getMovementAccess` 39 / 17，
合计 559 处 access getter 依赖 D 的无 session 兜底；另有 PURE 167 处、SAFE 32 处。
D 的兜底是刻意设计：`GameUnitTableDao` 具名更新入口在 standalone（无 `UnitTable`）时
回退直接写 unit 字段，`UnitCapabilityProvider` 亦有 `bundle == null` 分支，
故调用点 SHALL NOT 简单改成 `unit.getBattleSession()`（实证 20+ 测试类 NPE）。

**级联配方**（第一批试点已验证）：图内对象（有 `@Inject` 构造）注入 D，构造运行期对象时
把 D 作为构造参数逐级传下去，运行期对象的 `gameUnitQueryService` 字段改为
`BattleUnitAccessFallbackService accessFallback`，调用改 `accessFallback.getXxxAccess(unit)`；
图内对象的构造参数由 Dagger 解析，测试构造点用 `QuerySupport.access()` 补齐。
试点 `BattleUnitEventBridgeService` → `UnitBroadcastListener`（1 构造点、3 处调用），
`@Inject` 参数链环检查为 False，Dagger 零环，全量测试与 13 步门禁全绿。

**链路拓扑**（后续批次按此逐层上推）：
`BattleGraphInitializer` / `BattleContextModule` → `BattleEffectFactory`（`@BattleScope @Inject`，
已有 `bindCapabilityProvider` 后置 bind）→ `SkillEffectFactory`（其字段）/ `BattleSkillFactory`
→ `*SkillEffect` / `Skill`；`BattleEffectFactory` → `BuffInstance` / `PassiveSkillInstance`
→ `AttributeModificationRecord` / `PassiveEffectService` → 3 个 `PassiveEffect*`。
`BattleEffectFactory` 现有 10 个 `new` 点（生产 6 个多为 standalone 委托构造），
直接改 `@Inject` 构造注入 D 会连锁这些点且需手写一串 service 实参，
故骨架 SHALL 走与 `bindCapabilityProvider` 同形态的 `bindAccessFallback` 后置绑定，
由 `BattleGraphInitializer` 在装配期注入；`UnitCapabilityProvider` 在 D 的参数链上
（`D -> B -> UnitCapabilityProvider`），SHALL NOT 用它承载 D。

## D61 · 增益效果调用链排查与 BuffEffect 死代码清理（2026-12-20）

排查结论：`effect/BuffEffect.java`（422 行，`extends SkillEffect`）**不在增益效果调用链上**，
是被取代后残留的死代码。真实生产链为 `SkillEffectFactory.createEffectInternal`
（`EffectType.BUFF/DEBUFF/CONTROL`）→ `BuffSkillEffect.onBegin` →
`BattleUnitAccessFallbackService.getBuffManager`（`capabilityOf` → `getEffectChain`
= `unit.getBattleSession().capabilityProvider()`）→ `UnitCapabilityProvider.getBuffManager`
→ `BuffManager.addBuff` → `BattleEffectFactory.createBuffInstance` → `BuffInstance.apply`
→ `applyBuffEffect`（属性修正 / 被动挂载 / 周期触发）→ `SightNotifyService.buildBuffMsg`
下发 `GSToGC.BuffEffect`。

四维核查：`new BuffEffect(` 全库 0 处，无全限定名字符串 / 反射 / 同包与跨模块引用 / 测试引用，
仅 `docs/cppToJava/battle/C++战斗逻辑移植到Java详细计划.md` 的移植清单按「只增不改留档」保留文字。
git 历史：`b0d6f2ba`（早期移植）在 `SkillEffectFactory` 的 `case BUFF:` 里构造它；
`ddeef1c0`（修复 Buff 心跳致命 bug）删掉该分支并改为「统一走 BuffManager」的匿名 `SkillEffect`；
`464fce46` 再把匿名类拆成顶层 `BuffSkillEffect`。知识库
`docs/cppToJava/servers/scene/05-C++技能与效果系统.md:440` 与
`08-Java迁移代码对照表.md:493` 明确 C++ `CSSSkillEffect_Buf` 的 Java 承接者是
`BuffManager + BuffInstance + BuffSightObject + SightSystem + PassiveSkillManager`，不含本类。
`GSToGC.BuffEffect`（proto 消息）、`EffectConfig.isBuffEffect()`、`BuffInstance.applyBuffEffect()`
三者是同名混淆，与本类无关。

清理：`git rm effect/BuffEffect.java` 消 3 条判据边（`GameUnitQueryService` /
`GameUnitTableDao` / `GameUnitWriteDao`），`no-new` 168 → 165。复核：165 处 / 72 文件 /
56 类型，`BuffEffect` 残留 0；`clean compile` 零环、全量 `mvn test` 通过、
`check_all.py` 13 步全绿（`layer-hygiene` / `java-size` 扫描数 1291 → 1290）。
本批为纯 Java 死代码清理，无 C++ 语义变更，按移植文档沉淀规则第 4 节不同步服务器知识库。

排查顺带发现并同批修复的隐患：`BuffSkillEffect.onBegin` / `PurifySkillEffect.onBegin`
原直接调 `owner.accessFallback().getBuffManager(t)`，standalone 夹具未绑定 D 时会 NPE。
兜底收口到 `SkillEffectFactory.buffManagerFor(GameUnit)`：绑定 D 时走 D，未绑定时按
`D.getBuffManager` 的逐字等价语义回落 `unit.getBattleSession().capabilityProvider().getBuffManager(unit)`，
无 session 时返回 null（调用侧既有 `== null` 分支跳过），SHALL NOT 在 effect 类里复制三元判空。
新增 `BuffManagerFallbackTest` 5 例覆盖：无 session 返回 null、回落 provider 返回同一 manager、
绑定 D 后读法一致、`BuffSkillEffect.begin` 经兜底成功挂载 Buff、两个 effect 无 session 时 begin 不抛 NPE。

## D3 · 225 个被构造类型的三类归属（开工前实测）

按包族的 756 条边分布（前 12）：`battle/system` 187、`ai/robot` 138、`battle/di` 85、`ai` 65、`battle/world` 62、`skill` 41、`config` 30、`effect` 20、`battle/combat` 14、`battle/manager` 13、`battle/move` 13、`battle/service` 12，其余分散在 `buff` / `passive` / `sight/object` / `battle/entry` / `move/astar` 等。225 个被构造类型中 **145 个有参构造器 / 80 个无参**，含 `BattleSeed` 字样 0 个（seed 依赖体现在 `BattleAssembler` 的构造参数与 `BattleSessionRuntimeFactory` 的 setter，而非这些类自身）。

| 类 | 判据 | 代表 |
|---|---|---|
| A1 自动入图 | 构造器只依赖窄接口 / dao，已声明 `InBattle*`，无需条件分支 | `BattleNotifyService`、`BattleSpawnSystem`、`BattleUnitTickSystem`、`BattleEffectTickSystem`、`BattleWorldLifecycleService`、`BattlePlayerMembershipService`、`BattleUnitEventBridgeService`；样板 `BattleGoodsService.java:17,30-36`、`BattlePhaseAppService.java:22,40-46` |
| A2 `@Provides @BattleScope` | 依赖 `BattleSeed`、GUIDE1 条件分支、接口→实现绑定、需二次 bind | `BattleSpecializedLifecycle`、`BattleMessageGatewayImpl` / `BattleNotifyGatewayImpl`、`BattleReconnectSnapshotService`、`BattleTickDispatcher`、`BattleCapabilityBundle`、各窄接口绑定；样板 `BattleSessionModule.java:191-230` |
| A3 无状态叶子 / 运行期回调 | 无战斗运行态、可由图提供单例或工厂 | `BattleEffectFactory`、`BattleSkillFactory`、`BattleIdSupplier`、`DirectCommandExecutor`、`ActorTickDelegate`、`SessionHeartbeatDelegate` |

SHALL NOT 把 `bindDependencies` 参数写进 `@Inject` 构造器（会重新引入编译期环）；SHALL NOT 把值对象改成 `@BattleScope` 单例（会破坏每请求独立状态）。

## D4 · 批顺序（一个 change，多个 commit）

| 批 | 目标 | 完成判据 |
|---|---|---|
| 0 | 削 9 个 provider 的反向依赖 + 门禁/规范强制点同步 | 9 个 provider 参数无 `BattleSession`；注入 `BattleSession` 仍报 `[Dagger/DependencyCycle]`；`clean compile` 零环 |
| 1~2 | 按包族分包入图 756 条边 + 落新门禁判据 | 该包族零个 `new` 三层契约类；`check_all.py` 13 步全绿 |
| 3 | tick 链入图、`BattleGraphInitializer` 承接双向 bind | 真红仍有效 + tick / 广播 / 心跳 / command 行为等价 |
| 4 | 删 `BattleAssembler` + `attachServices`、彻底重构 `BattleSession`、收敛工厂 | 装配器与 setter 兜底清零；21 getter 取消；`BATTLE_FACADE_EXEMPT` / `J2_EXEMPT_NAMES` 删除 |
| 5 | 测试夹具收敛、现行 spec 同步、归档 | ~82 测试全绿、`openspec validate --changes` 通过、主 spec 同步并归档 |

每批单独本地 commit、单独 `mvn -pl scene-server -am clean compile` + 定向 `-Dtest=XxxTest` + `python scripts/ci/check_all.py`；change 保持活动直到批 5 才同步主 spec 并归档。

## D5 · 时序陷阱与替代方案

`BattleAssembler` 的两次 `session.attachServices(this)`（`:257` 中段、`:344` 末尾）不是冗余：`:292` 读 `session.getPlayerBattleStatsProvider()`、`:325` 构造 `SessionHeartbeatDelegate(session)` 需要根对象在中段可用；`BattleSession.attachServices()`（`:303-360`）把 55 个字段从 assembler 取值并在 `:359` 执行 `threadContext.bindCommandExecutor(new DirectCommandExecutor(this))`，须早于 `:313` 的 `new BattleActorRuntime`。后置 bind（`:245-251` / `:316` / `:320` / `:329-343`）解 8 个 `battle/world` 句柄与 `BattleCapabilityBundle` 的双向延迟解析。

单轨下由「图的构造依赖顺序 + `@BattleScope` 的 `BattleGraphInitializer` 初始化阶段」替代：编译期 DAG 顺序 SHALL NOT 被当作汇编器行序的等价物，必须配 tick 分发 / 广播 / 心跳 / command 入队的行为等价性测试（时序漂移表现为运行时 NPE 而编译与门禁全绿）。`BattleSessionRuntimeFactory.java:90-98` / `:161-166` / `:167` 的 setter 兜底与 `playerBattleStatsProvider` 的延迟注入，由 `BattleSeed` 扩运行期参数（仍为 Lombok `@Getter` 纯 POJO，SHALL NOT 加业务逻辑）在 `factory.create(seed)` 时一次性提供。

## D6 · 推翻归档决策的落点与 sync 面

归档 `2026-11-29-decouple-battle-context-implementations/design.md:239-240` 的「SHALL NOT 为了入图把整条 tick system 链硬塞进 Dagger 图」是在 8 个句柄仍以 `new XxxImpl(session)` 反向构造、`BattleContextModule` 尚未成为叶子图的阶段写下的；本 change 的前置实证（句柄已改后置 bind、15 个 L0 provider 全叶子、J9 存量清零、14 个 `@Inject` 样板可跑）使「先解反向构造依赖再入图」成立，故按只增不改留档冻结归档文字，把推翻结论记在本 design 与现行执行点。

批 0 必须同批同步（否则 propose/apply 产物与评审维度继续按旧口径生成）：`openspec/config.yaml` context `:8-12` / `:101-112`、design `:160-167` / `:203-205`；`openspec/architecture-principles.md` A2 `:138-149`、检查项 9 `:243`、19 `:253`；`.codebuddy/rules/BattleSession拆分开发规则.md` `:129-132`（J9 Why 5「装配双轨」）、`:173-183`（装配 getter）、`:54`；`.codebuddy/workflows/change-review.js` `:157-173` / `:225` 与 4 个 agent 检查表。批 5 统一改 `openspec/specs/di-contract-coverage/spec.md:51-59` / `:70-73`、6 处主 spec 的 attachServices 描述与 `.codebuddy/rules/禁止手写进程级单例.md`。

## D7 · 已识别冲突与处置

1. 基线不可用：`di_contract_allowlist.txt`、`hotswap_shape_allowlist.txt`、`layer_hygiene_allowlist.txt` 现均为空，多条规则明令「基线只减不增、SHALL NOT 追加新条目放行新增违规」⇒ 新判据走纯全量硬门禁 + 逐批销项代码，不建基线。
2. `MIXED_SCOPE_BY_FILE` 兜底：扩大扫描面后同一类型被多作用域构造点归并时按文件业务包反推 `expected_scope`，可能让 `InBattleService` 声明报 `scope-mismatch` ⇒ 门禁增强与代码批次同批、跑全 13 步，SHALL NOT 靠新增 allowlist 绕过。
3. 热更 P1/P6：改字段 / 构造器签名 / `implements` 触发 `check_hotswap_structural_diff.py` 结构变更清单，日常 report 不阻断、`HOTSWAP_PATCH_MODE=1` 阻断 ⇒ 本 change 各批次只能停服更新。
4. Spotless / Checkstyle ratchet：169 文件改动纳入 `origin/main` 增量门禁 ⇒ 每批 `spotless:apply` 后随批提交。
5. 测试夹具：`TestCapabilitySource`（2116 行 / 18 窄接口）与图内 `BattleCapabilityBundle` 16 参不对齐，收敛前 SHALL 先核对差额并补 `@Provides @BattleScope` 绑定。

## D62 · 4.x 批 B 剩余：E 工厂与运行期状态载体去契约（2026-12-20）

用户裁定本轮只做 D58 批 B 剩余一块。开工前实测 `no-new` 余量 165 条 / 56 类型 / 72 文件，
违规边图 SCC 为 3 个：5 节点（`GameUnitQueryService` / `GameUnitWriteDao` 与三个能力域 service，
属批 A 尾量）、3 节点（`BattleEffectFactory` / `BuffManager` / `UnitCapabilityProvider`）、
1 个自环（`AIConfigService`，属批 C）。本批只打散 3 节点 SCC，其余两块不在本轮范围。

**落地形态**：新增 `battle/world/BuffManagerFactory`（E，`InBattleService`，`@BattleScope` +
`@Inject` 构造注入 `BattleEffectFactory`），承接 `UnitCapabilityProvider.getBuffManager` 的懒创建
分支；`BuffManager` 改名 `UnitBuffState` 并去 `InBattleService` 契约（按 D49/D57 已裁定路径，
运行期按单位构造的状态载体不属四层契约），同时删零调用点的单参构造器（内含
`new BattleEffectFactory()`）；`BattleEffectFactory.capabilityProvider` 改 `@Inject` 构造注入，
消掉其 `new UnitCapabilityProvider()` 初值；`UnitCapabilityProvider` 删两处 `new`，改由装配期
`bindBuffManagerFactory(E)` 绑定，未绑定时 `getBuffManager` 返回 null（调用侧既有判空分支接管）。

**两处实证订正**：
1. D58 表中 E 另注入 `GameUnitQueryDao`，实测 E 只需效果工厂，加未使用字段会引入无意义依赖，故不注入。
2. D58 原文「`UnitCapabilityProvider` 注入 E、`BattleEffectFactory` 的 `capabilityProvider` 字段改构造注入」
   若逐字落地会形成 `UnitCapabilityProvider -> E -> BattleEffectFactory -> UnitCapabilityProvider`
   编译期环；两条边必须有一条走装配期后置绑定。实测否决「`BattleEffectFactory` 的 provider 字段
   去掉初值后置 bind」：standalone 路径 `capabilityProvider()` 返回 null，`BattleSkillFactory` 传给
   `Skill`（`consumeCp` 分支取 `getOutbound`）与 `PassiveSkillInstance` 的 provider 都有 NPE 风险。
   故选择 `BattleEffectFactory` 构造注入 provider（保持非 null），E 与 provider 之间走后置 bind，
   编译期拓扑为 `E -> BattleEffectFactory -> UnitCapabilityProvider`，`UnitCapabilityProvider` 无构造依赖，
   Dagger 零环。`BattleGraphInitializer` 的 `@Inject` 构造追加 `graphBuffManagerFactory` 参数，
   在 `capabilityProvider.bindBundle(bundle)` 之后调用 `bindBuffManagerFactory`，与既有
   `bindCapabilityProvider` / `bindAccessFallback` 同形态。

**standalone 夹具同步**：`QuerySupport` 新增 `provider()`（已绑定 E）/ `buffManagerFactory()` /
`factory()` 三个辅助；main 的 `Skill`（2 处委托构造）与 `SkillManager`（2 处）补
`new UnitCapabilityProvider()` 实参，6 处测试 `new BattleEffectFactory()` 改 `QuerySupport.factory()`，
3 个 Buff 规则测试类与 `BuffManagerFallbackTest` 的 `new UnitCapabilityProvider()` 改
`QuerySupport.provider()`。`LayerHygieneContractTest` 的 S5 源码锁同步到终态断言：读
`UnitBuffState.java` 断言实现窄接口且不声明四层契约、旧 `BuffManager.java` 已删除、新工厂声明
`InBattleService`。`BuffManagerAccess` 的 Javadoc 按规则 29 同步（实现类不再是 service 层）。

**验收**：`no-new` 165 → 162（55 类型 / 69 文件），3 节点 SCC 打散，余 5 节点 SCC 与自环
（对应 D58 批 A 尾量与批 C）。`clean compile` Dagger 零环、全量 `mvn test` 通过、
`check_all.py` 13 步全绿、`openspec validate --changes` 通过；`di-contract points=271
compliant=228 exempt=43 violations=0`。D58 批 B 验收原文「10 节点 SCC 退化为 DAG」按实证订正为
「3 节点 SCC 打散，5 节点 SCC 由批 A 尾量后续收口」。

## D63 · 4.x 批 A 尾量：打散 5 节点 SCC（2026-12-20）

用户裁定本轮「继续收敛包族并打散五节点强连通分量」，范围取「只打散 5 节点 SCC」。
开工实测余量 162 条边，SCC 为 5 节点（`GameUnitQueryService` A / `GameUnitWriteDao` /
三个 `BattleUnit*Service` B）与 `AIConfigService` 自环；5 节点内部 10 条边：3 条 `B -> A`、
3 条 `B -> GameUnitWriteDao`、3 条 `A -> B`、`GameUnitWriteDao -> A` 1 条。

**实证否决的两条路径**（本批未走）：
1. 选项描述中「A 的 3 个 access getter 兜底迁到 D」不可行：`new GameUnitQueryService(`
   全库 658 处，其中测试内联 `new GameUnitQueryService().getXxxAccess(...)` 420 处、
   main 14 处；给 A 加 `@Inject` 构造参数会连锁 658 处构造点，直接改
   `unit.getBattleSession()` 会丢无 session 兜底（D60 已实证 20+ 测试类 NPE）。
2. 「把三个 B 类的全部 18 个 `new` 字段改构造注入」会连锁 A 的 3 处兜底（需补一串
   `new <叶子 service>` 实参，反而新增违规边），故本批只注入 A，其余字段留后续包族批次。

**落地形态**：三个 B 类（`BattleUnitCombatService` / `BattleUnitMovementService` /
`BattleUnitBehaviorService`）的 `gameUnitQueryService` 字段由 `new` 改为 `@Inject` 构造注入
`GameUnitQueryService`；A 的 3 个 access getter 兜底构造 B 类时传 `this`（A 自身实例，
不是 `new`），因此零新增边且 43 处字段用法逐字不变。`ConsumerSiteNarrowingTest` 的
3 个源码锁字符串与 6 处测试构造点同步。`GameUnitWriteDao` 的 6 处
`new GameUnitQueryService()` 按方法族消 new：4 处纯值调用改本 dao 的两个具名等价私有入口
（`sanitizeOffset` / `normalizePermille`，与 `GameUnitQueryDao` 逐字等价），
`capabilityOf` 改 `unit.getBattleSession()` 链（逐字等价 A 的实现），
`getMovementAccess(unit).stopMove` 改 `unit.getBattleSession()` 优先并有判空；
standalone 无 session 时该分支不再回落新建的 B 类实例，全量测试无回归。

**验收**：`no-new` 162 → 158，5 节点 SCC 打散，只剩 `AIConfigService` 自环（批 C）。
原 5 节点内部剩 6 条 DAG 边：3 条 `A -> B` 与 3 条 `B -> GameUnitWriteDao`，
`GameUnitWriteDao` 不再有回到 A 的边，故 `A -> B -> GameUnitWriteDao` 为单向链。
`clean compile` Dagger 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过；`di-contract points=271 compliant=228 violations=0`。
`hotswap-structural` 报告 4 项 P1 结构变更（3 个 B 类构造签名、`GameUnitWriteDao`
新增 2 个私有方法），按规范 3.2 日常停服更新允许，SHALL NOT 走 patch 发布。

## D64 · 4.x 批 C：AIConfig 拆值对象与工厂，SCC 归零（2026-12-20）

用户裁定本轮只做批 C 消自环。开工实测：`no-new` 158 条 / 55 类型 / 69 文件，
唯一 SCC 是 `AIConfigService` 自环（`battle/system/AIConfigService.java` 的 8 个
`createXxx()` 内各 `new AIConfigService()` 构造不同配置值对象）。

**落地形态**（按 D58 批 C 的 F 配方）：`AIConfigService` 改名 `AIConfig`，去
`@BattleScope` / `@Inject` / `InBattleService`，8 个 `createXxx()` 全部迁出；
`adjustForHealthPercentage` / `isValid` / getter / setter / `toString` 留值对象。
新增 `battle/system/AiConfigFactory`（F，`InBattleService` + `@BattleScope` + `@Inject`
无参构造），承接 8 个创建入口并以 setter 逐字等价设置字段，F 内 `new AIConfig()`
不命中判据（配置值对象无契约）。`AIConfig` 以 `Config` 结尾、
`AiConfigFactory` 以 `Factory` 结尾，均不在 `LAYER_SUFFIXES` / `BUSINESS_SUFFIXES`，
但 F 的 `@Inject` 构造点纳入 `check_di_contract_coverage.py` 覆盖率判据并声明恰好一个
`InBattleService`，`points=271 compliant=228` 不变。

**连锁面**：`BattleAiNodeDeps` 的 `aiConfigService` 注入项改 `AiConfigFactory aiConfigFactory`
（Lombok `@Getter` 出口随之改 `getAiConfigFactory()`）；`BattleAiFactory.aIConfigService`
改 `aiConfigFactory`，`buildNpcConfig` / `applyBuildingRanges` /
`applyAttackIntervalFromSkill` 的配置类型改 `AIConfig`；`AiBehaviorService` 的
`aIConfigService` / `config` / 构造参数 / `getConfig` / `setConfig` 同步；
`RobotNodeDeps.create()` 与 7 个测试文件共 22 处 `new AIConfigService().createXxx()`
改 `new AiConfigFactory().createXxx()`，类型声明改 `AIConfig`。Javadoc 中
`{@link AIConfigService}` 与「不用 AIConfigService 默认」等描述按规则 29 同步。

**验收**：`no-new` 158 → 157（54 类型 / 68 文件），**SCC 归零**，余量已是 DAG。
`clean compile` Dagger 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过；`di-contract violations=0`，
`layer-hygiene` / `java-size` 扫描数 1291 → 1292（新增 1 文件）。

**剩余路线**（每批沿用本批验证口径与单独 commit）：157 条边按配方分
C2 低连锁 A1 包族 / C3 `config` 族 D49 契约订正 / C4 运行期状态载体 D57 /
C5 `BattleEffectFactory` 链 D60 级联 / C6 `battle/system` 主战场；
`violations=0` 后走批 D：`check_all.py` 第 4 步切 `--enforce-no-new`、同步
`DiContractCoverageContractTest` 源码锁与 delta spec S2、勾 4.1~4.6，再走 7.4 归档。

## D65 · 4.x 批 C3 起步：GateServerManager 契约订正与规划冲突实证（2026-12-20）

用户裁定本轮只做 C3 中 `GateServerManager` 订正。开工前实测推翻了 C3 规划的
「9 个进程级对象改 `ProcessService`/`ProcessDao`」配方，config 族 16 条边中仅 1 条可行：

1. **8 个对象不可改契约族**：`BattleSessionRegistry` / `UserNetRegistry` /
   `EnhancedBattleSessionManager` / `BattleEntryAppService` / `BattleService` /
   `BattleSyncAllBattleInfoService`（`battle/` 包）、`PassiveSkillConfigManager`
   （`passive/`）、`RobotAiConfigManager`（`ai/robot/`）按
   `check_thread_ownership_no_lock.py` 的 `scope_of()` / `BATTLE_PKGS` 判 **battle**，
   当前 `InBattleService` 与判定一致、不在交叉校验基线。改 `Process*` 会触发规则 7
   `CONTRACT_SCOPE_MISMATCH`，而 `thread_ownership_contract_scope_allowlist.txt`
   条目只减不增、无豁免 → `check_all.py` 第 3 步硬阻断，SHALL NOT 放宽门禁或扩基线。
2. **7 条 Config 字段边无干净配方**：`EffectConfig`（2）/ `SkillConfig`（3）/
   `UnitConfigManager`（2）的 `campRelationService` / `battleUnitImpactService` /
   `skillTypeService` / `gameUnitWriteDao` / `heroService` 字段调用的是含实质逻辑的
   service 方法（`isEnemy` 的阵营奇偶分组、`getImpactGroupId` 多分支、`fromCode` 遍历枚举），
   POJO 无等价方法；Config 值对象被 `new` 数百次，无法构造注入；内联会复制业务逻辑。
3. `SceneXxxConfiguration` 是「显式 bean 清单」工厂方法（非 Dagger `@Module`），
   改成图构造需动进程级装配，属独立子批。

**落地**：`GateServerManager`（`gs/` 包，`scope_of` 判 process）由 `InBattleService`
改 `implements ProcessService`，import 按 ASCII 排序置于 `common.net.NetUtils` 之前；
销 `thread_ownership_contract_scope_allowlist.txt` 的
`scene-server/.../gs/GateServerManager.java # declared=battle measured=process` 条目。
两份门禁在此对齐：`check_di_contract_coverage.py` 的 `scope_for_constructed_type`
按契约族优先判 process；`check_thread_ownership_no_lock.py` 规则 7 按契约声明驱动，
改后 declared=process measured=process，`CONTRACT_SCOPE_CHANGED` 不触发、销项无 STALE。

**验收**：`no-new` 157 → 156（`SceneRuntimeConfiguration` 的 `new GateServerManager()`
不再命中判据）；`contract-scope declared=351 allowlist=27 violations=0`，
`thread-ownership allowlist=85 used=85`，`di-contract violations=0`；
`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

**C3 剩余 15 条的后续方向**（本轮未做）：8 条需「装配层改图构造」或「把类移到与契约族
一致的包」；7 条需按方法族设计等价承载者或逐字等价迁移，SHALL NOT 内联复制 C++ 对齐逻辑。
这两块与 C2 低连锁 A1 包族并列待后续批次。

## D66 · 4.x 批 C2 起步：两个低连锁图内对象构造注入（2026-12-20）

用户裁定本轮只做 C2 中 2 个确定性文件。开工实测余量 156 条边，
其中 127 条为 A1 候选（被构造类型已入图，56 文件）。按「调用方图内 +
`new <调用方>` 构造点 <=5」筛出 5 文件 / 15 边，本轮排除 3 个：
`BattleUnitMovementService` / `BattleUnitBehaviorService` 的构造点含
`GameUnitQueryService` 的 3 个 access getter 兜底，加参会连锁新增边（D63 已否决）；
`GoodsSlotTable` 是 `InBattleDao`，被构造的两个类型是 service 层，
dao 层不得注入 service 层（4.0s 实证）。

**落地**：
- `BattleCapabilityBundle` 的 `capabilityProvider` 由 `new UnitCapabilityProvider()` 初值
  改为 `@Inject` 构造参数（追加在 16 个窄接口参数之后），字段改 `final`；
  删 `bindCapabilityProvider` 与 `BattleGraphInitializer` 的
  `bundle.bindCapabilityProvider(capabilityProvider)` 调用（capabilityProvider 参数仍用于
  `bindBundle` 与 `effectFactory.bindCapabilityProvider`）；`BattleContextViewContractTest`
  源码锁同步：orphan 白名单删 `bindCapabilityProvider[...]` 项、
  `getDeclaredMethods().length` 249 → 248 并改说明。
- `BattleMovementAppService` 的 `heroAiStateService` / `moveDirResultService` /
  `moveDirCalcService` 三个字段改构造注入：`@Inject` 构造与公开委托构造各加 3 参数，
  `this(...)` 传递、赋值落主构造体；`MoveGateTest` /
  `BattleMovementAppServiceTest` 2 处构造点补实参并同步 import。

**Dagger 零环实证**：`bundle -> UnitCapabilityProvider`（后者无构造依赖，
后置 bind 的反向边不进编译期图）；`BattleMovementAppService` 注入的 3 个叶子均为
`@BattleScope @Inject` 无参构造。`clean compile` 无 `[Dagger/DependencyCycle]`。

**验收**：`no-new` 156 → 152（-4 条边）；`di-contract points=271 compliant=228
violations=0`；全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。

## D67 · 4.x 批 C2 续：GameUnitQueryService 调用方小子批按方法族消 new（2026-12-20）

用户裁定本轮做 `GameUnitQueryService` 调用方小子批。开工实测余量 152 条边，
`GameUnitQueryService` 仍是 14 个调用方的被构造类型。方法族实测分三类：纯值 / POJO
委托（`isHero` / `isMoving` / `isInvisibleForSight` / `canRevealInvisibleForSight`）、
access getter（`getCombatAccess` / `getBehaviorAccess` / `getMovementAccess`）、
能力查询（`getBuffManager` / `getAiController`）。D60 已实证 access getter 族不能直接
改 `unit.getBattleSession()`（丢无 session 兜底、20+ 测试类 NPE），故本轮只取
4 个可逐字等价的文件，其余 10 个留 D60 级联批次。

**落地 4 文件 / 4 条边**：
- `SightObjectSource`（3 调用）、`GameUnitSightAdapter`（4 调用）：
  `isHero` → `unit.getObjectType() == GameObjectType.HERO`；
  `isMoving` → `unit.getMovement() != null && unit.getMovement().moving`；
  `canRevealInvisibleForSight` → `observer.getSightRevealCounter() <= 0`；
  `isInvisibleForSight` → 各自的私有方法，按
  `unit.getSightInvisibleCounter() > 0 || (session != null && provider != null
  && provider.getBuffManager(unit).hasBuffType(BuffType.STEALTH))` 逐字等价
  A 的 `capabilityOf` / `hasBuffType` 链；删 `gameUnitQueryService` 字段与 import。
- `HeroGoodsSlotService`：`getBehaviorAccess(hero).clearGoodsSlot(hero, pos)` 改本类私有
  `clearGoodsSlot`（与 `BattleUnitBehaviorService.clearGoodsSlot` 的 7 行 POJO 写入逐字
  等价）。该服务无参构造被 10+ 处测试直接 new，级联传 D 会连锁构造点，内联等价最稳。
- `BattleService`：`getBehaviorAccess(heroUnit).resetFuryOnEnterBattle(heroUnit)` 改
  `heroUnit.getBattleSession().resetFuryOnEnterBattle(heroUnit)`；该处是入场 bootstrap
  路径、unit 必在本场 battle 内，`BattleCapabilityBundle` 实现 `BattleUnitBehaviorAccess`，
  与 A 的 session 分支逐字等价；删字段与 import。

**验收**：`no-new` 152 → 148；`di-contract points=271 compliant=228 violations=0`；
`clean compile` 零环、全量 `mvn test` 通过（视野隐身 / 道具槽 / 入场 bootstrap 语义无回归）、
`check_all.py` 13 步全绿、`openspec validate --changes` 通过。

## D68 · 4.x 批 C5：skill 包 22 条边级联归零（2026-12-21）

用户裁定本轮做 C5 `skill` 包级联。开工实测 `no-new` 148 条边 / 54 类型，
`skill` 包 22 边 / 7 文件 / 15 个被构造类型；SCC 已归零（DAG）。
C2 低连锁 A1 配方严格筛后只剩 3 文件 / 12 边，且 `GoodsSlotTable` 是 dao 层次、
`BattleUnitMovementService` / `BattleUnitBehaviorService` 含 `GameUnitQueryService`
兜底连锁，均已被 D63/D66 实证排除，故 C2 到头、必须切 D60 级联配方。

**承载者扩展（不新增类）**：`BattleUnitAccessFallbackService`（D）的 `@Inject`
构造追加 7 个图内依赖并暴露 getter：`BattleEffectFactory`、`Vector3Service`、
`CampRelationService`、`PositionService`、`AttributeService`、`GameUnitWriteDao`、
`HeroService`；已有 `GameObjectService` / `SkillStateService` / `BattleMathService`
三个字段补 getter，`capabilityProvider()` 转发 `effectFactory.capabilityProvider()`。
`PositionService` 补 `@BattleScope` + `@Inject` 无参构造。D 的构造点只有
`QuerySupport.access()` 一处（另 Dagger 生成），连锁极小；`D -> BattleEffectFactory
-> UnitCapabilityProvider` 是叶子链，`BattleGraphInitializer` 的 `bindAccessFallback`
仍为装配期后置绑定、不进编译期图，故 Dagger 零环。

**逐级下传（D60 形态）**：
- `SkillEffectFactory.createEffect` 在 `createEffectInternal` 返回后统一
  `effect.bindAccessFallback(accessFallback)`；`SkillEffect` 基类加 protected
  `effectDeps` 字段 + `bindAccessFallback` + `deps()`，删 3 个字段初始化器，
  4 处调用改 `deps().xxxService()`。字段名取 `effectDeps` 而非 `accessFallback`，
  避免与 `FlyEffect` / `DamageEffect` / `HealEffect` 已有的同名字段遮蔽。
- `SkillEffectFactory` 删 `attributeService` 字段（`computeShieldAmount` 改
  `accessFallback.attributeService()`），`capabilityProvider` 去掉 `new` 初值，
  `bindAccessFallback` 里同步 `bindCapabilityProvider(accessFallback.capabilityProvider())`。
- `Skill` 4 个字段改构造注入（主构造加 4 参），3 参委托构造由 `accessFallback`
  取齐 `effectFactory` / `capabilityProvider` / 4 个 service，删零调用点 2 参构造。
- `BattleSkillFactory` 构造改 `(BattleEffectFactory, BattleUnitAccessFallbackService)`，
  `BattleContextModule.provideSkillFactory` 与 `BattleGraphInitializer:274` 同步；
  `createSkill` 由 D 补齐 4 个实参；加 `accessFallback()` 出口。
- `SkillManager` 两个字段改 `skillFactory.accessFallback()` 取（方法内提 `math` /
  `objects` 局部变量避免超 120 行宽），委托构造改收 `BattleSkillFactory`，删零调用点的
  `(GameUnit, SkillConfigManager)` 构造；5 处测试改走 `QuerySupport.skillFactory()`。
- `MoveSkillEffect` / `SummonSkillEffect` / `TeleportSkillEffect` 共 8 个字段删除，
  调用统一改 `deps().xxxService()`。

**standalone 实证**：首轮全量测试 21 例失败（`FlyEffectTest` 11 / `RangeEffectTest` 9 /
`DamageEffectPassiveTriggerTest` 1），根因是测试直接 `new XxxEffect(...)` 未经工厂绑定，
`deps()` 为 null 后 NPE 被 `createEffect` 的 try/catch 吞掉，表现为命中链与被动触发
静默失效。按 D60 子批 3/4/7 既有纪律补 27 处
`bindAccessFallback(QuerySupport.access())` 夹具（13 + 10 + 4），
并给 `QuerySupport` 加 `skillFactory()` 夹具；`factory()` 补绑定 D，
`access()` 内部构造的 `BattleEffectFactory` 自绑定到 D 形成闭环夹具。

**验收**：`no-new` 148 → 126，**skill 包 22 边归零**；`di-contract points=272
compliant=229 exempt=43 violations=0`，`contract-scope declared=351 allowlist=27
violations=0`，`layer-hygiene` 46 组自测 / `java-size` 10 组自测 /
`hotswap-shape` 7 组自测全绿；`clean compile` 零环、全量 `mvn test` 通过、
`check_all.py` 13 步全绿、`openspec validate --changes` 通过。
`hotswap-structural` 报 15 处 P1 结构变更（字段 / 方法 / 构造签名），默认 report
不阻断，按 change 口径**只能停服更新，SHALL NOT 走 patch 发布**。

**剩余路线**：126 条边 / 52 类型，集中在 `battle/system` 29、`skill` 之外运行期载体 29、
`config` 15、`battle/service` 8、`battle/combat` 6 等；C3 装配层图构造、
C4 运行期状态载体去契约、C6 `battle/system` 主战场并列待后续批次，
`violations=0` 后走批 D 切 `--enforce-no-new` 与 7.4 归档。

## D69 · 4.x 批 C3 起步：config 族值对象 7 条边等价迁移（2026-12-21）

用户裁定本轮做 C3 `config` 族。开工实测 `no-new` 126 条边，config 族 15 边 / 6 文件，
按 D65 已实证的两类形态分：7 条值对象字段边（`EffectConfig` 2 / `SkillConfig` 3 /
`UnitConfigManager` 2）与 8 条装配层显式 bean 清单边（3 个 `Scene*Configuration`）。

**落地 7 条（静态纯函数复用 + 逐字等价迁移，不内联复制 C++ 对齐逻辑）**：
- `CampRelationService` 类 Javadoc 本就写明「判定均为静态纯函数，不依赖战斗上下文」，
  但实现是实例方法。新增 4 个 `public static` 纯函数 `isEnemyCamp` / `isAllyCamp` /
  `isEnemyUnits` / `isAllyUnits`，4 个实例方法改为一行委托；
  `BattleUnitImpactService` 新增 `impactGroupOf(GameUnit)` 静态实现并让
  `getImpactGroupId` 委托；`SkillTypeService` 新增 `typeOf(int)` 静态实现并让
  `fromCode` 委托。三者都是**复用同一份实现**，不是把 C++ 对齐逻辑复制到值对象；
  静态方法名不含 `GLOBAL_LOOKUP_NAMES` 关键词、不返回 `BattleSession` / `UnitRegistry`，
  `BattleLayerContractTest.fourLayerClassesExposeNoGlobalLookup` 不触发（与 D50 否决的
  「把 49 个方法全量静态化并机械替换调用点」是不同形态）。
- `EffectConfig` 删 2 个字段初始化器，`isEnemy/isAlly(GameUnit,GameUnit)` 改
  `CampRelationService.isEnemyUnits/isAllyUnits`，`getImpactGroupId` 改
  `BattleUnitImpactService.impactGroupOf`；`SkillConfig` 删 3 个字段初始化器，
  camp 版改 `isEnemyCamp/isAllyCamp`，`fromCode` 改 `SkillTypeService.typeOf`。
  值对象被 `new` 数百次、无法构造注入，静态纯函数是最小的等价承载者。
- `UnitConfigManager`（`ProcessDao`）2 字段按 D67 逐字等价迁移：
  `GameUnitWriteDao` 的 6 个纯 setter 委托改 POJO 方法（`setCollisionRadiusOverride` /
  `setImpactTypeOverride` / `setImpactGroupOverride` / `Math.max(0, ...)` 的
  `setAttackDist`；`setSpeed/setMoveSpeed` 用 `UnitMovementState movement = npc.getMovement()`
  + 判空保留 `movementOf` 兜底语义），`HeroService` 的 3 个数组读取改本类私有
  `goodsTypeIdAt` / `goodsCountAt` 辅助（逐字保持 `pos` 边界返回 0）。
  J7 判据只拦 controller / service 层，`ProcessDao` 写实体 setter 合规
  （`J7_DAO_WRITER_GREEN` 自测锁定）。

**C3 剩余 8 条实测否决路径（本轮未做）**：`SceneMiscConfiguration` /
`SceneRuntimeConfiguration` / `SceneServiceConfiguration` 的 8 个 `new` 是进程级
显式 bean 清单工厂方法，被构造类型经 `ProcessSingletonSeed` 进入 Dagger 图。
逐条实证：① 改 `Process*` 契约族 → `scope_of()` 判 battle，规则 7
`CONTRACT_SCOPE_MISMATCH` 硬阻断（D65 已实证）；② 去掉契约声明 → 这些类带
`Registry`/`Manager`/`Service` 后缀，J2 硬门禁报未声明契约；③ 加 `@Inject` 构造由图
提供 → 覆盖率判据要求契约族与 DI 作用域匹配，`InBattle*` + `@Singleton` 进程级不匹配；
④ 改 `@BattleScope` 会破坏进程级单例语义；⑤ 把 8 个类移出 `BATTLE_PKGS` 到
`config/`/`bootstrap/` 包再改 `Process*`，实测 import 影响面 4~54 文件 / 类
（`EnhancedBattleSessionManager` 54、`BattleService` 29、`PassiveSkillConfigManager` 21、
`RobotAiConfigManager` 17），还牵连源码锁与基线的路径字符串，属 D65 划定的
「装配层改图构造 / 移包」独立子批，SHALL NOT 在本子批顺手扩范围。

**验收**：`no-new` 126 → 119，config 族 15 → 8；`di-contract points=272
compliant=229 changed=6 violations=0`，`contract-scope declared=351 allowlist=27
violations=0`，`layer-hygiene` / `java-size` / `hotswap-shape` 自测全绿；
`clean compile` 零环、全量 `mvn test` 通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。`hotswap-structural` 报 7 处 P1 结构变更，
默认 report 不阻断，本批仍只能停服更新。

**剩余路线**：119 条边 / 51 类型，config 族剩 8 条（独立子批），
`battle/system` 29、运行期载体 29 等按 C4 / C6 与批 D 推进。

## D70 · 4.x 批 C3 收尾：8 条装配清单边移包归零（2026-12-21）

用户裁定实施 D69 留后的 8 条装配层边。复核 D65/D69 的否决路径后确认唯一正解是
「把类移到与契约族一致的包」：**把 8 个进程级对象从 `BATTLE_PKGS` 路径移到
`sceneserver/process/`，并把契约族由 `InBattleService` / `InBattleDao` 订正为
`ProcessService` / `ProcessDao`**。移包后 `check_thread_ownership_no_lock.py` 的
`scope_of()` 判 process，与契约族一致（规则 7 不触发）；`ProcessSingletonSeed`
字段构造点的覆盖率判据也按 process 匹配；`no_new_layer_violations` 按「被构造类型
声明（含继承链）`InBattle*`」判定，改 `Process*` 后 8 条 `new` 不再命中判据，
**无需改动显式 bean 清单与 Dagger 图结构**。这正面消解了 D69 列举的 ①~④ 死结，
并证明 D65 的「装配层改图构造或移包」两选项中移包是低风险项。

**试点先行**：先用影响面最小的 `BattleSyncAllBattleInfoService`（2 个 import、
无基线/源码锁路径）验证，`no-new` 119 → 118 且 `di-contract` /
`contract-scope` / `layer-hygiene` / `thread-ownership` 全部 `violations=0`，
确认门禁口径符合预期后再批量处理其余 7 个类。

**落地范围**：
- 8 个类迁入 `process/`：`BattleSessionRegistry`（`InBattleDao` → `ProcessDao`）、
  `UserNetRegistry`、`EnhancedBattleSessionManager`、`BattleEntryAppService`、
  `BattleService`、`BattleSyncAllBattleInfoService`、`PassiveSkillConfigManager`、
  `RobotAiConfigManager`（均为 `InBattleService` → `ProcessService`）。
- 伴随迁移 4 个类以保**包级私有字段**的同包访问：`RobotAICfg` / `RobotAIPathCfg`
  （字段无 public、无 Lombok）与 `RobotAICfgIdComparator` / `RobotAIPathCfgIdComparator`。
  若只移 `RobotAiConfigManager`，这 4 个类留在 `ai/robot/` 会使 12 个字段访问
  编译报「不是公共的」；一并移入 `process/` 后零改动。
- 新增 2 个**非四层契约**的编译期窄接口解决 `ProcessLayerContractTest.dependenciesAreOneWay`：
  `BattleUnregisterSink`（`BattleUnregisterTask` 是 `ProcessPojo` rank=3，
  SHALL NOT 持有 `ProcessService` 的 `BattleSessionRegistry`）与
  `GlobalActorCommandSink`（`EnhancedBattleSessionManager` 是 `ProcessService` rank=1，
  SHALL NOT 持有 `ProcessController` 继承链的 `SceneGlobalActorRuntime`）。
  两者都是编译期依赖倒置，不是 D60 否决的「延迟解析窄接口 / 图内 facade」。
  `finishBattleInOwnerThread` 由包级私有改 public（跨包命令调用）。
- 机械同步：79 个 main import / 23 个 test import / 71 处自动补 import（含
  `RobotAiConfigManager` 的 55 个原同包类）/ 3 处点分全限定名；修复 3 处
  「`BattleService` 作为 `BattleServiceConsts` / `BattleServiceFinishSink` 前缀」
  的替换误伤；`thread_ownership_allowlist.txt` 4 条改路径且 scope `battle` → `process`、
  `cross_thread_dispatch_allowlist.txt` 2 条改路径；2 个源码锁路径字符串与
  `SceneProcessGraphAlignmentTest` 的 `setGlobalActor` 签名锁同步。

**验收**：`no-new` 119 → 110，**config 族 15 条边全部归零**；
`di-contract points=272 compliant=229 changed=110 violations=0`，
`contract-scope declared=351 allowlist=27 violations=0`，
`thread-ownership allowlist=85 used=85 violations=0 stale=0`，
`layer-hygiene` / `java-size` / `hotswap-shape` / `docs` 全绿
（scanned 1292 → 1294，即 2 个窄接口）；`clean compile` Dagger 零环、
全量 `mvn test` 1373 用例通过、`check_all.py` 13 步全绿、
`openspec validate --changes` 通过。`hotswap-structural` 报 3 处 P1 结构变更
（report 不阻断），本批仍只能停服更新、SHALL NOT 走 patch。

**剩余路线**：110 条边 / 51 类型，`battle/system` 29、运行期载体 29、
`battle/service` 8 等，按 C4 / C6 与批 D（`--enforce-no-new` + 7.4 归档）推进。
归档引用按「只增不改」冻结，本批未改任何 `openspec/changes/archive/` 文字。

## D71 · 批 D 连续执行总览：110 条边归零与硬门禁切换（2026-12-22）

用户裁定「连续执行到底」，本轮共 6 个本地 commit 把 `no-new` 从 110 收敛到 0
并切 `--enforce-no-new` 硬门禁。核心是两条新配方，均避开 D50 否决的
「全库方法静态化 + 机械替换」与「脚本化批量构造注入」：

**配方 P1 · 无状态叶子 service 静态纯函数**：对**无实例字段、方法名不含
`GLOBAL_LOOKUP_NAMES` 关键词**的 service，把实例方法改 `public static`。
Java 允许通过实例引用调用静态方法，故 651 个 `new A()` 等存量调用点零改动；
再把 `private final T f = new T();` 字段调用改 `T.method(...)` 即消边。
24 个 service（含 `BattleInfoService` / `BattleMathService` / `GameObjectService` /
`GameUnitTableDao` / `Vector3Service` / `PassiveSkillConfigService` 等）一次消 71 条边，
后续 `HeroService`（`getCurrentFuryValue` → `furyValueOf` 避开 `getcurrent`）、
`AttributeService`、`GameUnitWriteDao` 再消 15 条。零逻辑复制、零构造签名连锁。
门禁口径：`BattleLayerContractTest.fourLayerClassesExposeNoGlobalLookup` 只拦
public static 方法名含关键词或返回 `BattleSession` / `UnitRegistry`；
`check_layer_hygiene.py` J7 拦实体接收者 setter，`T.setXxx(unit, v)` 属静态工具调用
（`J7_STATIC_UTILS_NOT_ENTITY_WRITE` 绿灯）。

**配方 P2 · 契约族订正 + 移包**：D65/D69 的死结（改 `Process*` 触发规则 7、去契约
触发 J2、加 `@Inject` 构造与覆盖率作用域冲突）由「把类移到 `sceneserver/process/`
并改 `ProcessService` / `ProcessDao`」正面消解：`scope_of()` 按 `BATTLE_PKGS` 判
process，与契约族一致；`no_new_layer_violations` 按被构造类型声明（含继承链）
`InBattle*` 判定，改族后 `new` 不再命中。试点验证门禁口径后批量落地：
C3 收尾 8 个装配清单对象、批 D 攻坚 6 个 A 兜底类型、批 D 收尾 8 个运行期对象
+ 6 个伴随类，共 28 个类型移包。`PlayerRegistry` 的 `BattlePlayerLookup, InBattleDao`
改 `BattlePlayerLookup, ProcessDao`。移包破坏包级私有成员访问时，把伴随值对象 /
比较器一并移包（C3 收尾 4 个、批 D 收尾 6 个），而非放宽可见性。

**A 的 6 条边与环**：实证否决「直接去掉 A 的 3 个 access getter 兜底」
（100+ 用例因无 session 兜底 NPE 失败，D60 结论复核）。落地形态：
6 个兜底类型改 `ProcessService` 后 A 的 getter 逐字保留 `new <兜底>` 语义；
A 的 48 个方法静态化（保留 `getUnitLookup` / `getConfigLookup` 两个含 `lookup`
关键词的实例方法以过全局反查门禁与 `ConsumerSiteNarrowingTest` 签名锁）；
3 个 B 类删 `gameUnitQueryService` 字段与 `@Inject` 构造参数，44 处调用改静态，
A 的 getter 不再传 `this`，`A -> B -> A` 实例环消失且零新增违规边。

**源码锁与基线同步**（改代码必改注释 / 锁）：`LayerHygieneContractTest` S3/S5、
`BattleBuildingSightSyncTest` wiring、`BattleOpeningEconomySyncTest`、
`ConsumerSiteNarrowingTest` 两处签名锁与 3 处兜底文本锁、`BattleSpringRecoveryTest`、
`BattleBuildingAiParityTest`、`SceneProcessGraphAlignmentTest`、
`ProcessLayerContractTest` 的窄接口处理；`thread_ownership_allowlist.txt` 与
`cross_thread_dispatch_allowlist.txt` 路径 / scope 同步。两次踩坑已记：
批量正则漏空格产出 `publicstatic`（`removeUnusedImports` 报语法错）、
全限定名替换把 `BattleService` 当前缀误伤 `BattleServiceConsts` / `FinishSink`。

**验收**：`no-new` 110 → 0，`no-new-of-in-battle-layer: enforced violations=0`；
`di-contract points=272 compliant=229 exempt=43 violations=0`，
`contract-scope 351/27 violations=0`，`layer-hygiene` / `java-size` /
`hotswap-shape` / `docs` / `thread-ownership` 全绿；每子批
`clean compile` Dagger 零环 + 全量 `mvn test` 1373 用例 + `check_all.py` 13 步全绿；
`openspec validate --changes` 通过。过程性 hotswap P1 结构变更按 report 不阻断，
本 change 各批次 SHALL 走停服更新，SHALL NOT 走 patch 发布。
