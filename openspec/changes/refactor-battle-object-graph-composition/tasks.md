## 1. 窄接口收窄（前置）

- [x] 1.1 统计运行时对象用到的战斗能力并分组（实测 191 处：单位表 51、通知 26、效果链 25、
      随机与 ID 18、玩家意图 13、门禁 13、空间 12、被动 9、身份 7、配置 5、视野 5、受击 3）
- [x] 1.2 定义 `battle/world/BattleUnitLookup.java`（只读：getUnit / getAllUnits / getSkillManager /
      getStatusEffectManager），由 `UnitRegistry`（权威实现）与 `BattleSession`（门面转发）共同实现
- [x] 1.2a `BattleUnitTickSystem` 已持有 `unitRegistry`，4 处单位查询改为不再绕道 session
- [x] 1.2b 3 个只依赖单位表的行为树条件节点（`RobotHeroNumLowerCondition` /
      `RobotNoEnemyCondition` / `RobotNoEnemyHeroCondition`）局部变量类型收窄为 `BattleUnitLookup`
- [x] 1.2c 定义 `battle/world/BattlePlayerLookup.java`（只读：`getPlayerHeroObjGuid` /
      `resolvePlayerGuidByHeroObjGuid` / `isPlayerObserver` / `getPlayerToHeroObjGuidMap`），
      由 `PlayerRegistry`（权威实现）与 `BattleSession`（门面转发）共同实现
- [x] 1.2d `RobotBtUtil.playerGuidOf` 改为优先直读 `hero.getUserId()`（对齐 C++ `CSSHero` 持有所属玩家），
      签名去掉 session 参数；26 处调用点随之简化
- [x] 1.2e 行为树节点累计 17 个收窄为 `BattleUnitLookup`
- [ ] 1.2f 【已转出，本 change 不实施】图内 service 收敛玩家查找句柄：实证复核确认
      `SightSystem` / `BattleSpawnSystem` / `sight/object/*` 仍有 23 处 `session.getPlayerRegistry()` /
      `ctx.getPlayerRegistry()` 拿句柄，且全库 0 处把 `BattlePlayerLookup` 作为构造参数注入；
      根因是 5.0 把 `BattleUnitContext` 扩成含 `getPlayerRegistry()` 的大接口，service 依赖它反而保留了句柄形态。
      缺口另开 change `align-battle-service-player-lookup` 跟踪，本条保持未勾选、不静默放过。
- [x] 1.3 `gameobject/unit/GameUnit.java`、`ai/AIController.java` 持有的战斗根对象类型改为窄接口
      （由 5.0 落地：`GameUnit.getSession()` 返回 `BattleUnitContext`、`battleSession` 字段同类型；
      `AIController` 不持有根对象字段，6 处局部 `BattleUnitContext session = owner.getSession()`，无 `BattleSession` 字样）
- [x] 1.4 `skill/` 与 `effect/` 下持有战斗根对象的类改为窄接口
      （由 5.3/5.4 落地：两目录下 `BattleSession` 类型引用清零，仅剩 2 处过时 Javadoc；
      `Skill` / `SkillEffect` / `SkillManager` / 7 个 `Effect` 子类均引用 `BattleUnitContext`；
      `buff/` / `passive/` 同步收窄）

## 2. 依赖引入与骨架

- [x] 2.1 `scene-server/pom.xml`：引入编译期 DI 依赖与注解处理器，在 `annotationProcessorPaths` 显式登记
      （dagger 2.51.1 + javax.inject 1；`dagger.version` / `javax.inject.version` 集中在根 pom，
      dependencyManagement 统一管版本）
- [x] 2.1a APT 顺序已实测：lombok 必须排在 dagger-compiler 之前；
      新增 `di/AnnotationProcessorOrderTest` 作为构建配置回归守卫，并已反向验证
      （颠倒顺序时报 `[Dagger/MissingBinding] ... without an @Inject constructor`）
- [x] 2.2 定义战斗作用域注解（已落地 battle/di/BattleScope.java：javax.inject.Scope，RUNTIME）
- [x] 2.3 定义根组件与战斗子组件；战斗子组件暴露战斗根对象为唯一出口（已落地 BattleRootComponent / BattleComponent / BattleSessionModule；子组件仅暴露 battleSession()）
- [x] 2.4 定义桥接模块：接收 Spring 的 10 个配置管理器 + `NavigationService` + `EnhancedBattleSessionManager` + `BattleFinishProtectConfig`（已落地 SpringBridgeModule：桥接 10 个配置管理器 + NavMapManager + 4 个 setter 单例，可空者标 @Nullable）
- [x] 2.5 `battle/manager/BattleSessionRuntimeFactory.java`：退化为持有图工厂的薄壳，6 个每场入参改由创建时传入（已落地：工厂仅持有 SpringBridgeModule 与 BattleComponent.Factory；每场入参打包为 BattleSeed 经 @BindsInstance 绑定，GUIDE1 分支随之迁入图内）

## 3. 抽取三个解环对象

- [x] 3.1 `battle/manager/`：抽取战斗级线程上下文对象，`BattleThreadGateHelper` 与 `BattleSession` 都改为依赖它（已落地 BattleThreadContext：inbox/线程/运行状态/统一写入入口；actor 与 gateHelper 都改为依赖它，actor 去掉 BattleSession 字段）
- [x] 3.2 `battle/manager/`：抽取 tick 分发对象（持有各 phase 系统），`BattleActorRuntime` 与 `BattleSession` 都改为依赖它（已落地 BattleTickDispatcher：持有 6 个 phase 系统，actor 以其为 tick 入口，BattleSession 的 6 个 phase facade 委托它）
- [x] 3.3 `battle/manager/`：抽取战斗生命周期状态对象，`BattleLifecycleCoordinator` 改为依赖它（已落地 BattleLifecycleState：状态机/tick 计数/调试节流；coordinator 改为依赖它）
- [x] 3.4 `battle/move/BattleMovementAppService.java`：改为注入线程上下文 + 玩家运行态 + `NavigationService`，不再持有战斗根对象（已落地：service 字段改为线程上下文 + 单位表窄接口 + 玩家运行态 + 回显 + NavigationService + 玩家统计，不再持有战斗根对象字段）
- [x] 3.5 `battle/effect/BattleEffectChainFacade.java`：改为注入线程上下文 + 效果链服务（已落地：facade 只依赖线程上下文 + 效果链服务；4 参覆写兼容反射回迁 BattleSession 对外入口）

## 4. 战斗级 service 逐个改造为构造器声明依赖

> 按 design R4 分阶段推进：每完成一批 service 的构造器改造即跑定向测试，禁止一次性全量改造后统一验证。
> 全库 session.* 调用实测 656 处 / 134 个方法 / 106 个文件；运行时动态对象（effect / passive）与第 5 章工厂耦合。

- [x] 4.1 叶子层：`UnitRegistry`、`BattleEffectManager`、`PassiveSkillManager`、`RobotAiSystem`、`SightSystem`
  - [x] 4.1a 首批：UnitRegistry 注入 SkillConfigManager + battleId 供应器、RobotAiSystem 注入
        PlayerRegistry + UnitRegistry，两者不再以字段持有 BattleSession；BattleSession 装配改为显式传依赖
        （18 个定向测试 + scene-server 全量 1049 + 全模块 mvn test 通过）
  - [x] 4.1b 剩余三项已收窄为 BattleUnitContext：BattleEffectManager / PassiveSkillManager / SightSystem
        的字段与构造参数不再声明 BattleSession（PassiveSkillManager 于 5.0 先行完成）
  - [x] 4.1c 建成出站/通知能力窄接口 BattleOutboundGateway（BattleSession 实现，声明出站原语与通知方法）；
        SightNotifyService 去掉 BattleSession 字段，改注入窄接口 + SightSystem（25 处调用收窄）
- [x] 4.2 同步层：`ActionStateSyncSystem`、`SkillStateSyncSystem`、`MovementSyncSystem`、`BattleNotifyService`
  - [x] 4.2a BattleNotifyService 去掉 BattleSession 字段，改注入 BattleOutboundGateway +
        UnitRegistry + UnitConfigManager + PlayerRegistry（46 处调用收窄，13 处测试构造同步）
- [x] 4.3 编排层：`BattleWorldLifecycleService`、`BattleUnitTickSystem`、`BattleMapNpcManager`、`BattleUnitEventBridgeService`
- [x] 4.4 其余 tick 系统与 service：`BattlePassiveTickSystem`、`BattleSightTickSystem`、`BattleEffectTickSystem`、`BattleRobotAiTickSystem`、`BattleSpawnSystem`、`BattleSpaceService`、`BattleGoodsRuleService`、`BattleHurtRuleService`、`BattleGuideEventService`、`BattleEffectChainService`
- [x] 4.5 BattleSession.java：删除全部 new XxxService(this) 字段初始化与 10 个配置兜底字段
  - [x] 4.5a 装配迁入 BattleComponent：新增 BattleAssembler（集中承接 45 个对象创建）与
        BattleSessionModule provider（注入 BattleSeed + 10 个进程级配置，Dagger 编译期校验），
        BattleSession 字段改非 final、经 attachServices 接收；构造器保留 forStandalone 默认装配
        以兼容 203 处单测直接 new BattleSession（6.1 测试侧统一入口待收口）；GuideBattleSession 的
        guide rule 在组件装配后重触发，避免被第二次装配覆盖
        （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）

## 5. 战斗级工厂（运行时动态对象）

- [x] 5.0 前置：GameUnit.getSession() 返回类型由 BattleSession 收窄为 BattleUnitContext
      （继承 BattleUnitLookup / BattlePlayerLookup / BattleOutboundGateway，声明运行时对象实际需要的方法集合）；
      25 个运行时对象文件、ai/robot 行为树节点、索敌/仇恨策略同步改为依赖接口，BattleSession 实现该接口
      （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）

- [x] 5.1 单位工厂：新增 BattleUnitFactory（per-battle，构造注入 BattleUnitContext），
      承接 Hero / NPC 的创建；BattleSession 持有并在 BattleUnitContext 暴露 getUnitFactory()；
      主代码 7 处 new NPC + 1 处 new ...Hero 全部改为走工厂，不再直接传战斗根对象
      （NPC 保留匿名子类语义；Hero 保持 9 参构造以不改变上下文绑定语义；
      3 个 mock-session 测试补 getUnitFactory stub；工厂暂由 BattleSession 持有，4.5 迁入 Dagger 图）
      （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）
- [x] 5.2 AI 工厂：新增 ai/factory/BattleAiFactory（per-battle），把 AIController.createForUnit
      与按 NPC 类型装配 AIConfig 的 buildNpcConfig 逻辑迁入工厂；BattleSession 持有并在
      BattleUnitContext 暴露 getAiFactory()；BattleWorldLifecycleService 改走工厂，
      AIController 静态入口删除（Hero 的 HeroAiController / HeroRobotAiController 由 Hero 内部持有、
      构造时无战斗上下文，暂不收口；工厂暂由 BattleSession 持有，4.5 迁入 Dagger 图）
      （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）
- [x] 5.3 技能工厂与效果工厂：新增 skill/factory/BattleSkillFactory 与
      effect/factory/BattleEffectFactory（per-battle，BattleSession 持有，BattleUnitContext 暴露
      getSkillFactory / getEffectFactory）；SkillManager 经 UnitRegistry 构造注入技能工厂，
      收口 1 处 new Skill；BattleEffectChainService 2 处、PassiveSkillManager 1 处改走效果工厂，
      createPassiveSkillInstance 由工厂直接创建
      （阶段性：createEffect 仍委托 SkillEffectFactory 静态实现；Skill.java 2 处 effect 创建、
      BuffManager 1 处 new BuffInstance、测试 3 处静态调用留 5.4 收口；
      工厂暂由 BattleSession 持有，4.5 迁入 Dagger 图）
      （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）
- [x] 5.4 调用点改为走工厂：SkillEffectFactory 的 5 个 static 方法改实例方法，
      BattleEffectFactory 成为唯一效果工厂入口（委托实例 + 新增 createBuffInstance）；
      Skill.java 2 处 effect 创建经 Skill 注入的 effectFactory（Skill 加 3 参构造、2 参构造委托供 46 处测试）；
      BuffManager 1 处 new BuffInstance 改走工厂（GameUnit 按上下文装配，英雄无上下文时临时实例）；
      测试 3 处静态调用改实例工厂；BattleSkillFactory 构造注入 effectFactory 并传给 Skill
      （Hero 的 HeroAiController / HeroRobotAiController 由 Hero 内部持有、创建只传 Hero 自身，
      不涉及战斗根对象传入，保留现状；主代码已无直接 new 运行时对象并传战斗根对象）
      （scene-server 全量 1049 + 全模块 mvn test 9 模块全 SUCCESS）

## 6. 测试与收尾

- [x] 6.1 提供测试侧统一入口：新增 BattleSessions（走 BattleComponent 组件装配，与生产路径一致），
      收口 203 处 new BattleSession(id, name) 与 3 处 new GuideBattleSession(id, name) 共 206 处 / 74 文件；
      Guide 走 GUIDE1 种子、普通战斗走 MATCH 种子；测试全量 1049 通过
- [x] 6.2 同步更新受影响的单元测试：逐章（3.x/4.x/5.x/6.1）已同步构造器与 mock，
      本轮统一复核——74 个测试文件全部走 BattleSessions.create 统一入口、测试残留直接构造 0 处、
      可疑旧装配形态仅 BattleDiSmokeTest / BattleSessions 两处（均为设计内）、
      mock(BattleSession.class) 14 个文件均为窄接口单测；全模块 mvn test BUILD SUCCESS（scene-server 1052）
- [x] 6.3 确认无 `getInstance()`、无手写单例、无新增裸虚拟线程：全库 main 扫描 `getInstance(` 0 处、
      `static final X INSTANCE = new` / `static getInstance` 0 处；裸虚拟线程命中全部落在
      「虚拟线程使用规则」第 6 节例外清单（common/thread 基础设施、ClientSession/ServerSession
      processingThread、RobotClientApplication 关闭钩子、BattleActorRuntime 长期线程），本 change 未新增；
      BattleActorRuntime 的 ofVirtual 已显式命名 BattleSession-<battleId>

## 7. 验证

- [x] 7.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（每批命令均前置 JDK21 覆盖）
- [x] 7.2 每批 service 改造后跑：`mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`（本批已跑 actor/lifecycle/movement/effect 定向 48 个，scene-server 全量 1049 通过）
- [x] 7.3 触达 effect 链时加跑：`mvn -pl scene-server "-Dtest=BattleEffectChainServiceTest,RangeEffectTest,PassiveSkillSystemTest" test`（本批已跑 BattleEffectChainServiceTest/RangeEffectTest/PassiveSkillSystemTest 定向）
- [x] 7.4 `mvn -pl scene-server spotless:apply` -> `spotless:check` 通过（已通过：spotless:apply 8 文件，check 0 violations）
- [x] 7.5 `mvn -pl scene-server test` 全量通过（已通过：scene-server 1049 测试 0 失败；全模块 mvn test 9 模块全 SUCCESS，0 error）
- [x] 7.6 多场战斗并发与战斗结束后回收的回归确认：新增 BattleConcurrentLifecycleTest（3 个用例）——
      以 4 并发度创建 8 场，按 IdentityHashMap 断言战斗根对象与 UnitRegistry /
      PlayerRuntimeService / SightSystem / 4 个工厂共 7 类战斗级对象跨场互不共享；
      对照断言进程级 SkillConfigManager 经桥接共享；同场内重复取复用同一实例（@BattleScope）；
      结束后 registry.unregisterBattle 解绑，索引与元数据引用均清零、对象图本身保持完整；
      定向 3/3 + 全模块 mvn test BUILD SUCCESS（scene-server 1052）
- [x] 7.7 `npx openspec validate --changes` 通过（已通过：13 passed, 0 failed）

