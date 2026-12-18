# Tasks

> 所有 `mvn` 命令前置：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。
> **一个 change、多个本地 commit**（不 push）：批 0 = 削环 + 强制点同步；批 1 = 新门禁判据 + `battle/world` 样板；批 2 = 按包族分批入图；批 3 = tick 链入图与后置 bind 收口；批 4 = 删装配器与根对象重构；批 5 = 测试夹具 + 现行 spec 同步 + 归档。
> 每批独立回归（`mvn -pl scene-server -am clean compile` + 定向 `-Dtest=XxxTest` + `python scripts/ci/check_all.py`），change 保持活动直到批 5 才同步主 spec 并归档。
> 口径：禁的是「`new` 的类型声明 `InBattleController` / `InBattleService` / `InBattleDao`（含继承链）」，值对象 / POJO / JDK 类型的 `new` 不在范围。

## 1. 前置实测与 change 建立

- [x] 1.1 实测 282 个三层契约类、756 条违规 `new` 边 / 169 源 / 225 个被构造类型，按包族与构造器形态分类（design.md D3）。
- [x] 1.2 实测 `BattleSessionModule` 9 个 `@Provides(BattleSession)`、`BattleAssembler` 两次 `attachServices` 时序、`BattleContextGraphAcyclicTest` 静态锁范围（design.md D2 / D5）。
- [x] 1.3 建立唯一 change `2026-12-16-battle-single-track-di` 与 proposal / design / tasks / delta spec。

## 2. 批 0 · 削环 + 强制点同步

- [x] 2.1 批 0 削环切片：`BattleSessionModule.java` 的 3 个窄接口 provider（`provideCommandAccess` / `provideNotifyGateway` / `providePlayerIntentLookup`）参数由 `BattleSession` 改为 `BattleCapabilityBundle`；`clean compile` 零环通过。
- [x] 2.2 `BattleContextGraphAcyclicTest.java` 新增 `sessionModuleNarrowProvidersDependOnBundle`，对已削的 3 个 provider 断言参数含 `BattleCapabilityBundle` 且 `assertNoReverseDependency` 通过；定向测试通过。
- [x] 2.3 `scripts/ci/check_di_contract_coverage.py` 的 `build_fixture()` 补 `@Inject` 构造器 fixture、`run_self_test()` 补 `INJECT_CTOR_CAPTURED` 具名真红（16 组 0 失败）。`Assembler` 豁免与 `BATTLE_FACADE_EXEMPT` 的删除按实证订正移至批 4（与 `BattleSession` 重构同批，否则门禁提前报红）。
- [x] 2.4 同步现行执行点：`openspec/config.yaml` context / design rules、`openspec/architecture-principles.md` A2 与检查项 9、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.1、`.codebuddy/workflows/change-review.js` 与 4 个 agent 检查表。
- [x] 2.5 验证：`clean compile` 零环、`BattleContextGraphAcyclicTest`、`check_all.py` 13 步全绿；单独本地 commit。
- [ ] 2.6 其余 6 个 `@Provides(BattleSession)`（`provideCapabilityBundle` / `provideGoodsRuleService` / `provideNotifyService` / `provideSpawnSystem` / `provideGuideEventService` / `provideMovementAppService`）随批 2 / 批 3 的 service 入图逐步削除，`enableGuideBattleEventRule()` 移入初始化阶段。

## 3. 批 1 · 新增门禁判据 + battle/world 样板

- [x] 3.1 在 `check_di_contract_coverage.py` 落 `no-new-of-in-battle-layer` 判据（`declared_layer_families` 沿 extends 链 + `no_new_layer_violations` 全量扫 `NEW_EXPR_RE`）；无基线、无豁免清单、无销项分支。
- [x] 3.2 `--self-test` 增三组具名真红/绿灯：`NEW_OF_INBATTLE_SERVICE_TRUE_RED` / `NEW_OF_POJO_GREEN` / `INHERITED_CONTRACT_TRUE_RED`（19 组 0 失败）；`--no-new-report` 独立清单、`--enforce-no-new` 末批转硬。
- [x] 3.3 样板改为 `battle/combat/BattleCombatAppService`（已在图内）：5 个字段由 `new` 改构造器注入，5 个被注入类型加 `@BattleScope` + `@Inject` 无参构造器；验证 A1 自动入图与图内 service 注入子域 service / dao 路径可跑通。
- [x] 3.4 验证：`clean compile` 零环、`BattleCombatAppServiceTargetingTest` 与 `BattleContextGraphAcyclicTest` 定向测试、`check_all.py` 13 步全绿；门禁报告 583 → 578；单独本地 commit。

## 4. 批 2 · 按包族分批入图（756 条边主体）

- [x] 4.0 批 2 首切片：A2 路径验证——`BattleCombatAppService` 剩余 3 个字段改注入；`HeroAutoAttackService` / `HeroSkillChaseService` / `DefaultHatePolicy` 加 `@BattleScope` + `@Inject`；`TargetSelectionService` 由 `@Inject` 构造器入图、`BattleSessionModule` 以 `provideHatePolicy` 绑定接口（SHALL NOT 在 `@Provides` 里 `new` 三层契约类）；测试构造点同步。门禁报告 578 → 576，`check_all.py` 13 步全绿。
- [x] 4.0b 批 2 第二切片（图内类配方批量应用）：6 个高频无状态类型（`AbsorbFpChangeService` / `HeroService` / `GameUnitTableDao` / `GameObjectService` / `BattleUserInfoService` / `MoveDirCalcService`）加 `@BattleScope` + `@Inject` 无参构造器；5 个已在图内的 service（共 14 个字段）改构造器注入；同步 1 个 `BattleAssembler` 与 6 个测试构造点。门禁报告 576 → 566，`check_all.py` 13 步全绿。
- [x] 4.0c 批 2 第三切片（`BattleContextModule` 纯化）：`UnitTable` / `PlayerBindingTable` / `RobotSkillMemory` / `BattleDataSource` 改 `@BattleScope` + `@Inject` 构造器入图，删 4 个 `@Provides`；`BattleContextGraphAcyclicTest` 静态锁同步改为断言 `@Inject` 形态；`check_di_contract_coverage.py` 订正 `@Inject` 锚点作用域按契约族（`scope_for_constructed_type`）。门禁报告 566 → 562，13 步全绿。
- [x] 4.0d 批 2 第四切片（承载者入图 + 绑定型 provider）：`BattleConfigLookupImpl` / `BattleIdentityAccessImpl` / `BattlePlayerRuntimeService` / `BattleRobotSkillMemoryAccessImpl` 改 `@Inject` 入图；删 4 个 `new` 型 provider，其中 3 个返回接口的改为「参数是实现类、返回接口」的绑定型 provider（修正 `[Dagger/MissingBinding]`）；静态锁测试改用 `assertInjectOnly`。门禁报告 562 → 558，13 步全绿。
- [x] 4.0e 批 2 第五切片（`BattleContextModule` 最后两个 new 型 provider）：`UnitRegistry` 加 `@Inject` 构造器、`BattleRuntimeContext` 新增 `@Inject(BattleSeed)` 构造器委托原构造器；`LongSupplier` 由 `provideBattleIdSupplier` 绑定，删 `provideUnitRegistry` / `provideRuntimeContext`；静态锁测试同步。门禁报告 558 → 556，13 步全绿。
- [ ] 4.1 `battle/system` 包族（187 条）收敛。
- [ ] 4.2 `ai/robot` + `ai` + `ai/factory` 包族（207 条）收敛。
- [ ] 4.3 `battle/di` + `battle/manager` 包族（98 条）收敛。
- [ ] 4.4 `skill` + `effect` + `buff` + `passive` + `config` 包族（109 条）收敛。
- [ ] 4.5 `battle/combat|move|service|entry|effect` + `sight` + `move` + `attribute` 等剩余包族收敛。
- [ ] 4.6 每包族单独 `clean compile` + 定向 `*Test` + `check_all.py` 13 步，单独本地 commit；全部完成后新门禁 `violations=0` 且值对象 `new` 保持绿灯。

## 5. 批 3 · tick 链入图与后置 bind 收口

- [x] 5.0 批 3 起步（能力域链条入图）：14 个能力域类加 `@Inject` 构造能力；新增 `BattleCapabilityModule`（9 个窄接口绑定 provider）并接入 `BattleComponent`；删 `provideCapabilityBundle`、3 个窄接口 provider 改「参数实现类」形态；`BattleLookupGatewayImpl` 加 `@Inject(BattleSeed)` 委托构造器；`provideBattleSession` 与 `BattleAssembler` 构造参数接收图构造的 15 个对象、删除对应 `new`（`forStandalone` 同步）；5 个历史源码锁同步；`check_di_contract_coverage.py` 的 `contract_families` 先剥注释修 Javadoc 误匹配。`clean compile` 零环、全量 1367 测试通过、`check_all.py` 13 步全绿。
- [x] 5.1a 批 3 剩余（tick 链入图）：18 个 tick 链类加 `@Inject` 构造能力（`BattleThreadContext` / `BattleReconnectSnapshotService` 用 `@Inject(BattleSeed)` 委托构造器解基本类型 / `LongFunction` 参数；`BattleActorRuntime` 补 `InBattleService`、`BattleThreadContext` 补 `InBattleDao`，4 个静态常量按 J1 迁 `BattleActorRuntimeConsts`）；新增 `PlayerRegistry` 绑定 provider、删 `provideSpawnSystem`；`provideBattleSession` 与 `BattleAssembler` 构造参数接收图构造的 18 个对象（参数名加 `graph` 前缀避免遮蔽字段），装配器删对应 `new` 并对 standalone 路径保留 null 兜底。`clean compile` 零环、全量 1367 测试通过、13 步全绿。
- [x] 5.1 新建 `@BattleScope` + `@Inject` 的 `BattleGraphInitializer`，`initialize(BattleAssembler, BattleSession)` 集中承接装配器末尾 11 组后置 bind；装配器删对应 bind，`provideBattleSession` 注入初始化器并在 `attachServices` 前调用。中段 5 处 bundle 构造期 bind 保持原位（时序敏感）。
- [x] 5.2 `bindCommandExecutor` / `BattleActorRuntime` 的先后语义由图构造顺序 + 初始化阶段保证；`BattleGraphInitializer` SHALL NOT 注入 `BattleSession`（会形成编译期环），session 仅作 `initialize` 方法参数供心跳委托。
- [x] 5.3 standalone 测试路径（`forStandalone`，`RecordingSession` 等直接 new 的 session 必经）无图，改为 `new BattleGraphInitializer(...).initialize(standalone, session)` 执行同一套 bind；实测漏掉会使 109 个测试因 `commandAccess.worldLifecycleService` 为 null 失败。`clean compile` 零环、全量 1367 测试通过、13 步全绿；单独本地 commit。

## 6. 批 4 · 删装配器、重构根对象、收敛工厂

- [x] 6.1 删 `BattleAssembler.java`：把装配器的 45 个图参数构造能力、`forStandalone` 与后置 bind 全部迁入 `BattleGraphInitializer`（`@Inject` 构造器由图注入 45 个对象）；`BattleSession.attachServices` 参数改为 `BattleGraphInitializer`；`provideBattleSession` 简化为「注入初始化器 + `initialize(session)`」；11 个源码锁的路径断言同步。`clean compile` 零环、全量 1367 测试通过、13 步全绿。
- [x] 6.1b 删 `BattleSession.attachServices`：54 个字段赋值内联进新 4 参构造器 `(battleId, battleName, miniBattleObjNum, BattleGraphInitializer)`，参数由图构造的初始化阶段承载；`initialize(session)` 不再做字段注入，只保留 11 组 bind；`(long, String, long)` 构造器与 `GuideBattleSession` 同步走 4 参构造器；`forStandalone(BattleSeed)` 只构造初始化阶段。`clean compile` 零环、全量 1367 测试通过、13 步全绿。
- [x] 6.2a 取消 `check_layer_hygiene.py` 的 `J2_EXEMPT_NAMES = {"BattleSession"}`（改为空集合），全库 `check_layer_hygiene.py --all` 仍 `violations=0`、46 组自测全绿。
- [x] 6.2b 实证核查 `BATTLE_FACADE_EXEMPT` 取消的可行性：给 `BattleSession` 声明 `InBattleController` 后 `di-contract` 归零，但 8 个既有测试失败（v3 终态「根对象 SHALL NOT implements 任何能力接口」+ `upperLayersDoNotBypassServiceBoundary` 的 `unitRegistry` 字段），与既有归档结论互斥。按项目惯例作实证订正：保留 `BATTLE_FACADE_EXEMPT`（含 `BattleSession` 与 `BattleGraphInitializer`），自测锁改回并注明 v3 终态；design 记 D15。
- [x] 6.2c-1 收敛 `getGoodsRuleService`：删 `BattleSession` 的 getter / 字段 / 构造赋值与 `BattleSessionModule.provideGoodsRuleService` 转发；`BattleGoodsRuleService` 与 `GoodsSlotTable` 加 `@BattleScope` + `@Inject` 构造器入图；`BattleGraphInitializer` 从图参数接收；`GoodsAbsorbTest` 删 mock 断言。门禁报告 558 → 556，全量 1367 测试通过、13 步全绿。
- [x] 6.2c-2 收敛 `hurtRuleService`：`BattleHurtRuleService` 加 `@Inject` 入图、`BattleComponent` 加 `hurtRuleService()` 出口、`BattleRuntime` 携带该 service；4 处测试调用改为从组件出口 / runtime getter 注入；删 `BattleSession` 的 `hurtRuleService()` / `getHurtRuleService()` / 字段 / 构造赋值 / 无调用的 `allowGuideBuildingBeHurt`；`setObjCanBeHurtChecker` 改委托 `partialGateway`；4 个历史源码锁同步。全量 1367 测试通过、13 步全绿。
- [x] 6.2c-3 收敛 `notifyService`：`BattleNotifyService` 加 `@Inject` 入图；删 `BattleSessionModule.provideNotifyService` 与 `BattleSession` 的 `notifyService()` / `getNotifyService()` / 字段 / 构造赋值，3 处 facade 转发改走 `getCapabilityBundle().getNotifyService()`；4 处测试调用改为注入 / bundle 委托，2 个源码锁同步。**顺带修复上一轮遗留缺陷**：`BattleGraphInitializer` 的 14 个三元表达式引用的是同名字段而非 `graphXxx` 参数，图构造实例从未被使用，导致 8 个 Sight/Range 行为测试失败；改为使用参数后恢复。全量 1367 测试通过、13 步全绿。
- [x] 6.2c-4 收敛 `specializedLifecycle()`（3 处 / 6 文件）：`GuideSpecializedLifecycle` / `DefaultSpecializedLifecycle` 加 `@BattleScope` + `@Inject` 无参构造器；`BattleSessionModule.provideSpecializedLifecycle(BattleSeed, Guide, Default)` 按 `battleType` 条件返回；`BattleComponent` 加出口；initializer 从 `graphSpecializedLifecycle` 参数接收（standalone 保留条件 new 兜底）；删 `BattleSession` 字段/getter/构造赋值与 2 个孤立 Javadoc；3 处测试改走 `component.specializedLifecycle()`。全量 1367 测试通过、13 步全绿。
- [ ] 6.2c 取消其余 service getter、把图外调用者改为注入对应子域。**范围裁定（批 4 收尾）**：剩余 getter 与批 5 测试夹具收敛耦合，SHALL 统一在批 5 处理，SHALL NOT 在批 4 单独改 16+ 个测试后批 5 再改一次 —— `configLookup()` 45 处 / 16 文件已并入 7.2；`getEffectManager` 121 / `getSightSystem` 198 / `getUnitRegistry` 175 / `getCapabilityBundle` 1771 处同批 5 处理。
- [x] 6.3 `BattleSeed` 扩 6 个运行期参数（`mapId` / `battleInfo` / `randomSeed` / `navMap` / `playerBattleStatsProvider` / `heartbeatTickDelegate`，保留 6 参构造器供测试夹具）；`BattleSessionRuntimeFactory` 全参绑定 seed 并删除 `configureSession` 的 10 处 setter 兜底（只剩 3 处业务初始化）；`BattleGraphInitializer.applyRuntimeParameters` 由图入参统一注入；`BattleFinishRulesService` 由 `BattleSessionModule` 绑定型 provider 提供。实测 `BattleGraphInitializer` 注入 `BattleMessageRouter` 会形成 Dagger 环，故该接线仍留在 factory 从组件出口取。`clean compile` 零环、全量 1367 测试通过、13 步全绿。
- [x] 6.4 批 4 收尾验证：`mvn -pl scene-server -am clean compile` 零环、全量 1367 测试通过、`python scripts/ci/check_all.py` 13 步全绿、`openspec validate --changes` 通过；`di-contract points=238 compliant=195 exempt=43 violations=0`、门禁报告 556。

## 7. 批 5 · 测试夹具、现行 spec 同步与归档

- [x] 7.1 实证核对：图内 bundle 的 16 个构造参数与 `TestCapabilitySource` 的 implements 列表**完全一致**（历史记载的「18 窄接口」已随 B3 收敛为 16），且 16 个接口均有 `@Provides @BattleScope` 绑定型 provider（`BattleCapabilityModule` 9 个 / `BattleContextModule` 4 个 / `BattleSessionModule` 3 个），**无差额需补**。详见 design D21。
- [x] 7.2a 第一批逐类替换（2 个类，验证配方）：`RobotSelfNoTargetSkillChainTest`（1 方法）与 `RobotConfigDrivenBehaviorTreeTest`（3 方法 + 1 辅助方法）；新增 `BattleComponent.configLookupImpl()` 出口供测试注入配置。实测 `TestCapabilitySource` 使用文件 84 → 82、`extends BattleSession` 子类文件 20 → 18、`configLookup()` 调用 45 → 43；全量 1367 测试通过、13 步全绿。配方见 design D22。
- [x] 7.2b 机器人包第二批（2 个类）：`RobotSkillSelectionTest`（5 方法）与 `RobotBuyItemAbsorbPrepareSkillTest`（12 构造点 / 784 行）；后者需给 `RecordingGateway` 持有 `BattleSession` 引用以回查 `getLockedTarget`（配方补充见 D23）。实测 `TestCapabilitySource` 使用文件 82 → 80、`extends BattleSession` 文件 18 → 16、`TestBundles.from` 543 → 519、`configLookup()` 调用 43 → 26；robot 包只剩 `RobotHighFreqNodesSemanticTest`。全量 1367 测试通过、13 步全绿。
- [x] 7.2c 机器人包收尾：`RobotHighFreqNodesSemanticTest`（1391 行 / 39 构造点 / 68 处 `TestBundles.from`）；删空壳 `TestSession extends BattleSession`，34 个 `TestSession` 与 5 个 `RecordingSession` 构造点全部改走 `createComponent`，`RecordingGateway` 无需持有 session 引用。实测 `TestCapabilitySource` 使用文件 80 → 79、`extends BattleSession` 文件 16 → 15、`TestBundles.from` 519 → 451、`configLookup()` 调用 26 → 21；**robot 包 `extends BattleSession` 归零**。全量 1367 测试通过、13 步全绿。配方补充见 D24。
- [x] 7.2d effect 包第一批（2 个类，新配方）：`SwitchEffectTest`、`DamageEffectPassiveTriggerTest`。effect 包 `RecordingSession` 靠覆写 `addEffectsFromCfg` + spy `BattleEffectChainFacade` 录制，D22/D23/D24 不直接适用；改用「图构造 session + spy 图内 facade + 独立录制容器」（D25）。实测 `TestCapabilitySource` 使用文件 79 → 77、`extends BattleSession` 文件 15 → 13、`TestBundles.from` 451 → 444；effect 包剩 4 个。全量 1367 测试通过、13 步全绿。
- [x] 7.2e 按 D25 改造 `LinkEffectTest`（5 构造点 / 10 处 `TestBundles.from`）：5 个 `RecordingSession` 构造点改 `createComponent` + 局部 `List<List<Integer>>` 录制容器 + spy facade bind。`TestCapabilitySource` 使用文件 77 → 76、`extends BattleSession` 文件 13 → 12、`TestBundles.from` 444 → 434；effect 包剩 3 个（`FlyEffectTest` / `LeadingEffectTest` / `RangeEffectTest`）。全量 1367 测试通过、13 步全绿。
- [x] 7.2f 按 D25 改造 `LeadingEffectTest`（8 构造点）与 `RangeEffectTest`（10 构造点 / 22 处 `TestBundles.from`）；后者多一层 `BattleNotifyGatewayImpl` spy 与 5 个录制容器，改用「静态 `Recording` 承载者」模式避免 10 处内联重复（D27）。实测 `TestCapabilitySource` 使用文件 76 → 74、`extends BattleSession` 文件 12 → 10、`TestBundles.from` 434 → 397；effect 包只剩 `FlyEffectTest`。全量 1367 测试通过、13 步全绿。
- [x] 7.2g 按 D28 实施 `FlyEffectTest`：删 `RecordingSession` 全部 4 个 workaround（反射拷贝字段 / 覆写 `getCapabilityBundle` / 覆写 `addEffect` / 覆写效果链录制），改用 D27 静态 `Recording` 承载者 + facade spy 两个 `doAnswer`；13 个构造点与 20 处录制字段同步；`SkillEffectChainNarrowingTest` 的 `effect.bindBattleContext` 计数源码锁由 2 改为 0（能力视图绑定回归根对象原生 `addEffect`）。定向 `FlyEffectTest` 13 用例通过、全量 1367 测试通过、13 步全绿。实测 `TestCapabilitySource` 使用文件 74 → 73、`extends BattleSession` 文件 10 → 9、`TestBundles.from` 397 → 396、**effect 包 `extends BattleSession` 归零**。
- [x] 7.2h 按 D27 的 notify spy 分支改造 `SkillEffectCooldownTimingTest`（2 构造点 / 1 处 `TestBundles.from`）：`RecordingSession extends BattleSession` 改静态 `Recording` 承载者，`spy(session.getNotifyGateway())` 录 `notifySkillInfoChanged` 并 `bindNotifyGateway`；`createHero` 的能力视图改走 `session.getCapabilityBundle()`。实测 `TestCapabilitySource` 使用文件 73 → 72、`extends BattleSession` 文件 9 → 8、`TestBundles.from` 396 → 395；skill 包剩 `SkillManagerTest` / `SkillMasterRemapTest`。定向 2 用例通过、全量 1367 测试通过、13 步全绿。配方判定见 design D30。
- [x] 7.2i skill 包收尾（2 个类）：`SkillMasterRemapTest`（3 构造点，`BattleEffectManager` spy + `bindEffectManager` 第三类形态）与 `SkillManagerTest`（1357 行 / 17 个 `BattleSessions.create` / 15 处 `TestBundles.from` / 2 处 `configLookup()`），均按 D27/D30 建静态 `Recording` 承载者；2 个 gas-skill 方法改走 `createComponent` + `component.configLookupImpl().setUnitConfig(...)` 出口，其余 15 个 `create` 保持。实测 `TestCapabilitySource` 使用文件 72 → 70、`extends BattleSession` 文件 8 → 6、`TestBundles.from` 395 → 379、`configLookup()` 调用 21 → 19；**skill 包 `extends BattleSession` 归零**。定向 3 + 39 用例通过、全量 1367 测试通过、13 步全绿。配方见 design D31。
- [x] 7.2j 按 D31 配方复跑 `BattleEffectChainServiceTest`（2 构造点 / 0 `TestBundles.from`）：`BattleEffectManager` spy 录两个容器，改静态 `Recording` 承载者；根对象 facade 方法不变。实测 `extends BattleSession` 文件 6 → 5。定向 2 用例通过、全量 1367 测试通过、13 步全绿。配方库稳定性见 design D32。
- [x] 7.2k 按 D24 + D22 第 3 步改造 `AbsorbTargetEnemyCheckTest`（202 行 / 空壳 `TestSession` / 2 处 `TestBundles.from` / 3 处 `TestCapabilitySource`）：删空壳子类，`newSession()` 改走 `BattleSessions.create(...)`，Hero / NPC 能力视图参数改 `session.getCapabilityBundle()`，`new NPC(...) { }` 匿名内部类按 D23 保持原样。实测 `extends BattleSession` 文件 5 → 4、`TestCapabilitySource` 使用文件 70 → 69、`TestBundles.from` 379 → 377；**battle/space 包夹具归零**。定向 7 用例通过、全量 1367 测试通过、13 步全绿。配方判定见 design D33。
- [x] 7.2l 按 D24 + D31 改造 `BattleCombatAppServiceTargetingTest`（415 行 / 9 用例 / 空壳 `ImmediateBattleSession`）：删空壳子类，`prepareSession` 改走 `BattleSessions.create(...)`，反射取 `runtimeState` 字段改 `session.runtimeState()` facade；`new BattleCombatAppService(...)` 显式构造被测对象保持不变。实测 `extends BattleSession` 文件 4 → 3（`TestCapabilitySource` 69 / `TestBundles.from` 377 不变，本类无这两类调用）；**battle/combat 包子类归零**。定向 9 用例通过、全量 1367 测试通过、13 步全绿。配方补充见 design D34。
- [ ] 7.2 测试统一收敛到 `BattleSessions.createComponent(new BattleSeed(...))`，按 D22/D23/D24/D25/D27/D28/D30/D31/D32/D33/D34 配方逐类替换剩余约 70 个测试，最后删 `TestBundles` / `TestCapabilitySource`。**含 6.2c 并入的 `configLookup()` 45 处 / 16 文件**：全是 `session.configLookup().setXxx(...)` 测试注入（23 `setRobotAiConfig` / 12 `setUnitConfig` / 4 `setMapBaseConfig` / 4 `setAltarBornNpcConfig` / 2 `setMapObjConfig`），SHALL 在夹具收敛时改走 `BattleComponent` 的 `BattleConfigLookupImpl configLookupImpl()` 出口（现有 `configLookup()` 出口只返回只读接口 `BattleConfigLookup`，无 Lombok setter），并删 `BattleSession` 的 `configLookup()` / `getConfigLookup()` / 字段 / 构造赋值、同步 `QueryGetterMigrationTest` 的 accessor 源码锁。
- [ ] 7.3 统一改 `openspec/specs/di-contract-coverage/spec.md:51-59`/`:70-73`、6 处主 spec 的 attachServices 描述、`.codebuddy/rules/禁止手写进程级单例.md` 措辞。
- [ ] 7.4 收尾验证：全量 `mvn test`、`python scripts/ci/check_all.py`、`openspec validate --changes`；同步主 spec 并归档唯一 change；本地 commit（不 push）。
