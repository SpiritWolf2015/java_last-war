# single-track-di-gate Specification

## Purpose

约定三族 DI 单轨门禁的可判定性：Process*/TcpSession* 的 controller/service/dao 手写 new 构造边由全库扫描检出，扣除两个有限具名例外集合后任何命中即阻断（无基线、无销项分支的纯全量硬门禁）。

## Requirements

### Requirement: 三族手写 new 构造边 SHALL 可判定并纯全量硬阻断

`check_di_single_track.py` SHALL 按 implements 识别 `Process*` / `TcpSession*` 的 controller / service / dao 六类契约并全库检出 `new <Type>(` 构造边；存量基线已删除，判据 SHALL 对任何未被有限具名例外放行的构造边直接报 `VIOLATION UNDECLARED_DI_NEW`，SHALL NOT 追加新违规放行。

#### Scenario: S12 单轨判据 SHALL 具名真红

- **WHEN** 运行 `--self-test` 并人为制造未登记构造边，或回添基线读取 / 销项分支
- **THEN** 具名真红用例与 `DiSingleTrackContractTest` 形态锁 SHALL 检出违规，恢复后 GREEN

### Requirement: 按运行期形态选择的显式装配工厂 SHALL 走有限具名例外

`check_di_single_track.py` SHALL 提供有限具名的 `NAMED_ASSEMBLY_FACTORIES` 例外集合，仅精确登记「按运行期部署形态 if/else 选择实现」的显式装配工厂文件与被构造类型；集合 SHALL 只减不增、SHALL NOT 扩成可扩充豁免清单，形态由 `DiSingleTrackContractTest` 锁定。

#### Scenario: S13 有限具名例外 SHALL 可回归

- **WHEN** 人为向例外集合追加新文件或新类型
- **THEN** 语义锁与第 18 步 SHALL 同时 FAIL

### Requirement: seed 过渡态 SHALL 退场为 `@Inject` 构造

由启动壳显式 `new` 后经 `XxxSingletonSeed` / `@Provides` 转发进编译期图的进程级契约实例，SHALL 改为由 `@Inject` 构造器 + `@Singleton` 构造，seed 字段与转发 `@Provides` SHALL 删除，启动壳 / 图入口 SHALL 从图根组件 provision 方法取实例；SHALL NOT 靠扩有限具名例外集合绕过。运行期值（数据源、配置值、角色专属连接管理器）SHALL 经 `@BindsInstance` 提供。

#### Scenario: S14 seed 转发 SHALL 可回归

- **WHEN** 扫描 central / scene 的显式工厂与图入口
- **THEN** 三族 controller / service / dao 源码 SHALL 无手写 `new <契约类型>(`

### Requirement: 其余模块装配期构造边 SHALL 按 M2-4 销项

M2-4 处理的 5 个模块无参构造边 SHALL 由编译期子图的 `@Inject` 构造提供，装配文件 SHALL 只做 provision 转发；对应只减不增基线条目 SHALL 销项。

#### Scenario: S15 其余模块 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 5 个模块的这些装配文件 SHALL 无手写 `new <契约类型>(`

### Requirement: 手写启动壳的 common 启动对象 SHALL 由子图构造

7 个 `*Application.java` SHALL 由 `StartupComponent` 的 provision 方法取得`ServerStartup` / `DeploymentModeFactory` / `ServerConfigXml`，SHALL NOT 手写 `new` 构造；对应只减不增基线条目 SHALL 销项。

#### Scenario: S16 启动壳 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 7 个 `*Application.java` SHALL 无手写 `new <契约类型>(`

### Requirement: common 侧局部配置读取器 SHALL 由子图构造

common 侧 6 处局部 `ServerConfigXml` SHALL 由 `StartupComponent` provision 取得，生产零引用且与 `DeploymentModeFactory` 重复的 `DataAccessConfig` SHALL 按 A9 删除；对应只减不增基线条目 SHALL 销项。

#### Scenario: S17 common 运行期例外 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 这些 common 源码 SHALL 无手写 `new <契约类型>(`

### Requirement: 非 central 装配期构造边 SHALL 由编译期子图或 @Inject 构造收口

4 个 `XxxRuntimeBootstrap`、`NacosServiceWatcher` / `RobotClientManager`、`InMemoryGateTokenService` 与 `ServerManager` SHALL 由编译期子图经 `@Inject` 构造 provision 转发；运行期值 SHALL 经装配期具名入口注入，零引用空壳 SHALL 按 A9 删除；对应只减不增基线条目 SHALL 销项。

#### Scenario: S18 非 central 装配期构造边 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 这些源码 SHALL 无手写 `new <契约类型>(`

### Requirement: 运行期动态实例 SHALL 由具名承载者按主键创建并走有限具名例外

`check_di_single_track.py` SHALL 提供有限具名的 `RUNTIME_OWNER_CREATIONS` 例外集合，精确登记「框架自身线程模型骨架 / 每 TCP 连接会话 / 每模块独立 owner 通道」的具名承载者文件与被构造类型；集合 SHALL 按子批实证论证逐批增补，每次增补 SHALL 同步 `DiSingleTrackContractTest` 计数锁与 `--self-test` 具名真红，封版后 SHALL 只减不增、SHALL NOT 扩成可扩充豁免清单，未经论证的追加 SHALL 触发语义锁与第 18 步 FAIL。装配期显式集合入口与 S14 要求 `@BindsInstance` 的角色专属连接管理器 SHALL NOT 混入本集合。

#### Scenario: S19 有限具名例外 SHALL 可回归

- **WHEN** 人为向例外集合追加新文件或新类型而未同步计数锁
- **THEN** 语义锁与第 18 步 SHALL 同时 FAIL

### Requirement: 手写启动壳 SHALL 由模块子图 provision 取得装配入口

7 个 `*Application.java` SHALL 由各模块 `XxxRuntimeComponent` 的 provision 方法取得 `XxxRuntimeBootstrap`，SHALL NOT 手写 `new` 构造；装配入口 SHALL 由 `@Inject` 构造器 + `@Singleton` 构造，运行期配置快照 SHALL 经启动期具名入口注入；对应只减不增基线条目 SHALL 销项。

#### Scenario: S20 启动壳装配入口 SHALL 可回归

- **WHEN** 运行第 18 步门禁
- **THEN** 7 个 `*Application.java` SHALL 无手写 `new <契约类型>(`

### Requirement: 装配期显式集合入口 SHALL 由 @BindsInstance 子图构造

`ExplicitCollectionConfig` 的 `MessageHandlerRegistry` / `MessageDeserializerScanner` SHALL 由 `@Component.Builder` 的 `@BindsInstance` 绑定构造期集合值对象，经编译期子图 provision 取得；两个注册表 SHALL 保持 final 字段与发布后只读语义，原 `Collection` 构造器 SHALL 保留供历史调用点使用；唯一显式装配点与每次调用返回独立实例的语义 SHALL NOT 变化。

#### Scenario: S21 显式集合子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一显式集合手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN

### Requirement: 角色专属连接管理器 SHALL 经 @BindsInstance 子图构造

3 个 `XxxConnectionManagerConfig` SHALL 由 `ConnectionManagerComponent` 的 `@Component.Builder` 以 `@BindsInstance` 绑定角色名与进程级共享事件循环组，经编译期子图 provision 取得 `ServerConnectionManager`；`ServerConnectionManager` 的既有 `(String, EventLoopGroup)` 构造器 SHALL 标 `@Inject`，`()` 兼容构造与构造逻辑 SHALL NOT 变化；角色专属连接管理器 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS` 有限具名例外集合。

#### Scenario: S22 角色专属连接管理器 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一角色专属手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION` 并 FAIL，字节级恢复后 GREEN

### Requirement: 场景侧按主键创建的运行期实例 SHALL 由 dao / 工厂具名承载者构造并走有限例外

`UnitRegistry` 按 `objGuid` 创建的 `SkillManager` / `StatusEffectManager` 与 `MapFileNavMapLoader` 按 `mapId` 创建的 `GridNavMap` SHALL 由具名承载者按主键构造并登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外；`@Singleton` / `@BattleScope` 类的兜底 new、无状态服务的一次性 new 与构造期工厂兜底 SHALL NOT 混入该集合，逐类论证结论 SHALL 由子 change 的 `design.md` 沉淀。

#### Scenario: S23 场景侧具名承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并向例外集合追加非按主键创建的兜底构造边
- **THEN** 语义锁计数锁与第 18 步 SHALL 同时 FAIL

### Requirement: 中心服原生 JDBC 仓储 SHALL 由 @BindsInstance 运行期数据源子图构造

`CentralRuntimeBootstrap` 的 10 个 `Jdbc*Repository` 装配期构造边 SHALL 由
`CentralRepositoryComponent` 编译期子图 provision：`@Component.Builder` 以 `@BindsInstance`
绑定运行期 `DataSource`，10 个 `ProcessDao` 实现类的 `@Inject` 构造器接收 `DataSource`
并在 dao 内部构造 `JdbcTemplate`；运行期值类型 SHALL NOT 以无契约的 `JdbcTemplate`
作为 DI 锚点，装配入口 SHALL NOT 手写 `new` 构造第二套实例。

#### Scenario: S24 中心服仓储子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一中心服仓储手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，子图 provision 恢复后 GREEN

### Requirement: 中心服业务服务 SHALL 由运行期值绑定的编译期子图构造

`CentralBusinessComponent` SHALL 以 `@BindsInstance` 绑定 11 个仓储 / 缓存接口、`String` 配置值与两个带 `@Named` 的 `int` 配置值，provision 10 个 `ProcessService` 业务对象；service 的构造器参数 SHALL 保持 dao 接口类型，SHALL NOT 改成具体 dao 实现，SHALL NOT 用 `@Provides` 转发后在装配入口手写 `new`；Lombok 生成的构造器改为显式 `@Inject` 时签名 SHALL 不变。依赖图初始化后才产生的 `DispatchCommandSink` 桥接执行器 SHALL NOT 混入本子图。

#### Scenario: S25 中心服业务子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一中心服业务服务手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，子图 provision 恢复后 GREEN

### Requirement: 中心服剩余运行期构造边 SHALL 由编译期图注入或根组件 @Provides 转发收口

`AchievementManager` SHALL 由 `@Inject` 无参构造经 `BattleAchievementFacade` 的 `@Inject` 构造器注入，SHALL NOT 在门面字段上 `new` 第二套实例；`DispatchCommandSink` SHALL 由 `CentralSingletonModule` 的 `@Provides @Singleton` 从 `CentralGlobalActorRuntime` 派生，`CentralActorExecutor` SHALL 由根组件图经 `@Inject` 构造并 provision，命令通道与桥接执行器 SHALL 经同一单例 binding 保持同源；这两条 SHALL NOT 增补进 `RUNTIME_OWNER_CREATIONS` 有限具名例外集合。

#### Scenario: S26 中心服剩余构造边 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复门面字段初始化或图入口的手写 `new`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，图 provision 恢复后 GREEN

### Requirement: 导航管理器依赖与按 owner 创建的 AI 控制器 SHALL 分别走图注入与有限具名例外

`NavMapManager` 的 `@Inject` 构造器 SHALL 接收 `MapFileNavMapLoader` 与 `GridNavMapFactory`，SHALL NOT 在字段初始化或构造器内 `new` 这两个 `ProcessService`；`BattleAiFactory.createForUnit(GameUnit owner)` 按 owner 创建的 `AiBehaviorService` SHALL 登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外（20 → 21），并同步计数锁与具名真红，`@Singleton` / `@BattleScope` 类的兜底 `new` 与角色专属运行期值 SHALL NOT 混入该集合。

#### Scenario: S27 导航依赖与 AI 承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复导航管理器字段初始化，或向例外集合追加未经论证的构造边
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或语义锁计数锁 FAIL，图注入恢复后 GREEN

### Requirement: 只读寻路器 SHALL 走图注入、测试专用静态工厂 SHALL 按 A9 迁出，且 SHALL NOT 新增跨族字段绕过 J10

`AStarPathFinder` SHALL 补 `@Inject` 无参构造并注入 `NavigationService`，`NavigationService` SHALL NOT 保留「5 参 `@Inject` 委托 6 参」的双构造形态；`SceneFunctionSwitchManager.allEnabled()` 作为生产链不得调用的测试专用静态工厂 SHALL 按 A9 迁到单测夹具。以新增跨契约族字段或构造参数消除手写 `new` 会触发第 14 步 `UNDECLARED_CROSS_SCOPE_TARGET` / `REFS_INCREASE`，SHALL NOT 追加只减不增基线条目、抬高计数或增补 `RUNTIME_OWNER_CREATIONS`（仍 21 条）。

#### Scenario: S28 寻路器图注入与测试夹具 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复委托构造里的 `new AStarPathFinder()`，或把测试专用静态工厂放回生产类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，图注入与夹具迁出恢复后 GREEN

#### Scenario: S29 跨族注入绕过 SHALL 被第 14 步阻断

- **WHEN** 给 `HeroAutoAttackService` 注入 `HeroSkillChaseService`、给 `GoodsSlotTable` 注入 `HeroGoodsSlotService`
- **THEN** 第 14 步 SHALL 报 `VIOLATION REFS_INCREASE HeroSkillChaseService declared=4 measured=6` 与 `VIOLATION UNDECLARED_CROSS_SCOPE_TARGET HeroGoodsSlotService refs=2` 并 FAIL，回退后 GREEN

### Requirement: 同族无容器兜底 SHALL 由调用方提供、默认网格工厂 SHALL 按 S19 登记

`SkillManager` SHALL NOT 保留「2 参构造委托 4 参并传 null」的兼容形态，4 参构造 SHALL 直接接收调用方提供的 `SkillConfigManager`；`PassiveSkillManager` 构造 SHALL NOT 在 `BattleConfigLookup` 取不到配置表时 `new PassiveSkillConfigManager()`。两者 SHALL NOT 新增跨契约族字段或构造参数。`GridNavMapFactory.createDefaultBattleMap()` 按固定兜底地图参数创建的只读 `GridNavMap` SHALL 登记为 `RUNTIME_OWNER_CREATIONS` 有限具名例外（21 → 22），并同步计数锁与具名真红。

#### Scenario: S30 同族兜底与默认网格承载者 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处兜底 `new`，或把默认网格工厂的构造边移出有限具名例外集合
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或语义锁计数锁 FAIL，调用方提供与具名例外恢复后 GREEN

### Requirement: 跨族注入目标 SHALL 先按 J10 只读化再注入

`HeroSkillChaseService` 与 `GridNavMapFactory` SHALL 为 `final` 类、无字段与无写入方法，`HeroAutoAttackService` / `BattleMapNpcManager` / `BattleUnitSpaceLookupImpl` 的 `@Inject` 构造 SHALL 直接接收它们，SHALL NOT 保留手写 `new`。只读化后 `HeroSkillChaseService` SHALL 从 `cross_scope_dependency_allowlist.txt` 销项（46 → 45），未登记的只读目标由第 14 步豁免覆盖；有 `public void setGoodsSlot` 的 `HeroGoodsSlotService` SHALL NOT 以只读化冒充。

#### Scenario: S31 只读目标注入 SHALL 可回归

- **WHEN** 运行第 14 / 18 步门禁并恢复任一处手写 `new`，或把只读目标改回非 final 类 / 追加写入方法
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW`、`UNDECLARED_CROSS_SCOPE_TARGET` 或 `READONLY_TARGET_REGISTERED` 并 FAIL，只读化与图注入恢复后 GREEN

### Requirement: 角色专属连接器与配置同步服务 SHALL 经 @BindsInstance 子图构造

`GateServerConnector` 与 `SceneCfgSyncService` 的既有有参构造 SHALL 补 `@Inject`，角色专属连接管理器与启动期配置值 SHALL 由 `@Component.Builder` 的 `@BindsInstance` 提供；同类 `int` / `String` 参数 SHALL 以 `@Named` 在构造器与 Builder 方法上对称声明。`GateServerConfiguration` 与 `SceneRuntimeBootstrap` SHALL 只做子图 provision 转发，SHALL NOT 手写 `new`，这两条 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S32 连接器子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处装配入口手写 `new`，移除 `@Named` 限定符导致 Dagger 绑定歧义，或把 `binds@` 锚点的窄接口改回无契约具体类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` / `no-layer-contract` 或编译期图构建失败，子图 provision 与窄接口恢复后 GREEN

### Requirement: 战斗消息服务装配边 SHALL 逐工厂方法经 @BindsInstance 子图构造

`BattleMessageService` 与 `BattleMessageRoutingService` 的有参构造 SHALL 补 `@Inject`，其运行期依赖 SHALL 由各自 `@Component.Builder` 的 `@BindsInstance` 提供；`SceneServiceConfiguration` 的两个工厂方法 SHALL 保持原签名并只做子图 provision 转发，`SceneRuntimeBootstrap` 调用链 SHALL 零改动。逐工厂独立子图 SHALL NOT 合并成绑定全部参数的大组件，也不 SHALL 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S33 消息服务子图 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处工厂方法手写 `new`，或让子图另造第二套 `BattleMessageService`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或编译期图构建失败，逐工厂子图 provision 恢复后 GREEN

### Requirement: 剩余 scene 装配边 SHALL 逐工厂子图化，无契约参数 SHALL 抽窄接口

`EnhancedBattleSessionManager` / `BattleService` / `BattleEntryAppService` 的有参构造 SHALL 补 `@Inject`，其运行期依赖 SHALL 由各自 `@Component.Builder` 的 `@BindsInstance` 提供；`BattleHeroTypeAssigner` 作为唯一无契约且不匹配装配豁免的参数 SHALL 经 `BattleHeroTypeAssignAccess` 窄接口绑定，`Factory` / `Assembler` 装配类锚点按第 4 步 `is_assembly()` 豁免。三个工厂方法 SHALL 保持原签名，`SceneRuntimeBootstrap` 调用链 SHALL 零改动。

#### Scenario: S34 剩余装配边与窄接口 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处工厂方法手写 `new`，或把窄接口改回无契约具体类
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或第 4 步 `no-layer-contract` 并 FAIL，逐工厂子图与窄接口恢复后 GREEN

### Requirement: 无状态规则 / 算法服务的一次性 new SHALL 归一为静态调用

`HeroGoodsSlotService` 与 `AStarPathFinder` SHALL 以静态方法承载全部规则 / 算法入口，`GoodsSlotTable` 与 `BattleUnitMovementService` SHALL NOT 为其手写 `new` 或持有实例字段；有 `public void setGoodsSlot` 的目标 SHALL NOT 以 J10 只读化冒充。`NavigationService` 的图注入形态与 `GameUnitQueryService` 的兜底构造链 SHALL 保持零改动，两条 SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`。

#### Scenario: S35 静态归一 SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复任一处一次性 `new`，或把静态方法改回实例方法后不注入
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 并 FAIL，静态调用恢复后 GREEN

### Requirement: 运行期效果对象的伤害服务 SHALL 经逐级 bind 下传

`DamageService` SHALL 补 `@Inject` 无参构造，由 `BattleGraphInitializer` 的 `@Inject` 构造接收并在 `initialize()` 中经 `BattleEffectFactory.bindDamageService(...)` 下传给 `SkillEffectFactory`，再由 `createEffectInternal` 传入 `DamageEffect` 构造；`BattleEffectFactory` SHALL 只以方法参数转发，SHALL NOT 新增跨族字段。`GameUnitQueryService` 的 6 条静态兜底 SHALL 在测试夹具先行迁移前保持现状，SHALL NOT 靠造平行能力域实现或扩具名例外绕过。

#### Scenario: S36 伤害服务级联 bind SHALL 可回归

- **WHEN** 运行第 18 步门禁并恢复 `DamageEffect` 字段初始化，或让 `BattleEffectFactory` 以字段持有 `DamageService`
- **THEN** 门禁 SHALL 报 `VIOLATION UNDECLARED_DI_NEW` 或第 14 步跨族违规并 FAIL，逐级 bind 恢复后 GREEN

### Requirement: 单位能力域静态兜底 SHALL 经夹具先行迁移后收口

`QuerySupport.unitQuery()` SHALL 作为测试夹具唯一创建入口并绑定 `BattleUnitAccessFallbackService`；`GameUnitQueryService` SHALL 提供后置 `bindAccessFallback(...)`，由 `BattleGraphInitializer` 在构造期绑定图内回退服务。3 个静态能力域入口的 6 个 `new` 兜底 SHALL 在夹具迁移完成后再收口，SHALL NOT 在夹具未就绪时先删兜底，SHALL NOT 靠造平行无契约能力域实现或扩 `RUNTIME_OWNER_CREATIONS` 绕过。

#### Scenario: S37 夹具迁移 SHALL 可回归

- **WHEN** 让测试重新直接 `new GameUnitQueryService()` 而不绑定回退服务，或在夹具未就绪时提前删除静态兜底 `new`
- **THEN** 第 18 步 SHALL 报 `STALE` 或全库测试 SHALL 报无 session 能力域 NPE，夹具迁移与后置 bind 恢复后 GREEN

### Requirement: 44 处能力域静态调用点 SHALL 有合规实例可达路径

`GameUnitQueryService` 的 3 个能力域入口 SHALL 改实例方法委托 `BattleUnitAccessFallbackService`，6 个 `new` 兜底 SHALL 退场。44 处静态形式调用点 SHALL 按宿主契约分层建立可达路径：`InBattleDao` 的 `GoodsSlotTable` SHALL 只以方法参数接收能力域窄接口，SHALL NOT 以字段或构造参数持有 `InBattleService` 或隐性上层窄接口；`ProcessService` 三宿主 SHALL 经同族静态路由与同族字段 / 后置 bind 取 fallback，SHALL NOT 注入跨族 InBattle 类型；无契约运行期值对象 SHALL 沿 `BattleEffectFactory` 的 `accessFallback` 逐级下传。新路径 SHALL NOT 新增第 14 步跨族引用计数、SHALL NOT 混入 `RUNTIME_OWNER_CREATIONS`、SHALL NOT 靠造平行无契约能力域实现绕过。

#### Scenario: S38 实例可达路径 SHALL 可回归

- **WHEN** 恢复 6 个静态兜底 `new` 中任一处，或把 `GoodsSlotTable` 的窄接口参数改回 dao 字段、`ProcessService` 改回跨族字段注入
- **THEN** 第 18 步 SHALL 报 `UNDECLARED_DI_NEW` / `STALE`，或第 11 步报 `J5`、第 14 步报 `REFS_INCREASE` / `UNDECLARED_CROSS_SCOPE_TARGET`、`BattleLayerContractTest.daoDoesNotDependOnUpperLayers` FAIL，合规可达路径恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 剩余 4 条运行期兜底 SHALL 归位编译期图

`RobotBtUtil` 两个配置管理器 `new` 兜底、`SightSystem new SightNotifyService` 与
`BattlePlayerRuntimeService new PlayerRegistry` SHALL 全部退场，改由 `@BattleScope`
编译期图经 `@Inject` 构造提供，双向依赖经后置 bind 解环。行为树节点 SHALL 经
`BattleAiNodeDeps` 下传的 `BattleConfigLookup` 取配置，SHALL NOT 凭空 `new`
进程级配置管理器，SHALL NOT 新增第 14 步跨族引用计数或扩具名例外集合。

#### Scenario: S39 剩余 4 条 SHALL 可回归

- **WHEN** 恢复任一处手写 `new`，或把节点配置访问改回静态兜底、
  `SightNotifyService` / `PlayerRegistry` 改回手工构造
- **THEN** 第 18 步 SHALL 报 `VIOLATION UNDECLARED_DI_NEW`，
  或第 14 步报 `REFS_INCREASE`、编译期图报 `[Dagger/DependencyCycle]`，
  归位形态恢复后 GREEN
- **AND** `RUNTIME_OWNER_CREATIONS`（22 条）与 `NAMED_ASSEMBLY_FACTORIES`（4 条）
  SHALL 零变化，`cross_scope_dependency_allowlist.txt` 计数 SHALL NOT 被抬高，
  仅未接入编译期图的单测夹具允许配置承载者不可达
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

### Requirement: 单轨门禁 SHALL 为无基线的纯全量硬门禁

`check_di_single_track.py` SHALL 不读取基线文件、SHALL NOT 保留销项分支；
`evaluate(hits)` SHALL 对 `measure()` 检出的每条构造边直接报
`VIOLATION UNDECLARED_DI_NEW`。`DiSingleTrackContractTest` 与 `--self-test`
SHALL 以源码形态锁和具名真红锁定该形态，SHALL NOT 回添可扩充豁免清单。

#### Scenario: S40 纯全量硬门禁 SHALL 可回归

- **WHEN** 回添基线读取或销项分支、恢复基线文件，或人为制造未被有限具名例外
  放行的构造边
- **THEN** `DiSingleTrackContractTest` 的形态锁或第 18 步 SHALL FAIL，
  纯全量硬门禁形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿
