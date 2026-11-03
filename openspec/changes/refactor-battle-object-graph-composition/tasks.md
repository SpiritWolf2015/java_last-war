## 1. 窄接口收窄（前置）

- [ ] 1.1 统计运行时对象（单位 / AI / 技能 / 效果 / buff / 被动）实际用到的战斗能力，按用途分组
- [ ] 1.2 在 `gameobject/api/` 或 `battle/world/` 定义窄接口，由 `BattleSession` 实现
- [ ] 1.3 `gameobject/unit/GameUnit.java`、`ai/AIController.java` 持有的战斗根对象类型改为窄接口
- [ ] 1.4 `skill/` 与 `effect/` 下持有战斗根对象的类改为窄接口

## 2. 依赖引入与骨架

- [ ] 2.1 `scene-server/pom.xml`：引入编译期 DI 依赖与注解处理器，在 `annotationProcessorPaths` 显式登记
- [ ] 2.2 定义战斗作用域注解
- [ ] 2.3 定义根组件与战斗子组件；战斗子组件暴露战斗根对象为唯一出口
- [ ] 2.4 定义桥接模块：接收 Spring 的 10 个配置管理器 + `NavigationService` + `EnhancedBattleSessionManager` + `BattleFinishProtectConfig`
- [ ] 2.5 `battle/manager/BattleSessionRuntimeFactory.java`：退化为持有图工厂的薄壳，6 个每场入参改由创建时传入

## 3. 抽取三个解环对象

- [ ] 3.1 `battle/manager/`：抽取战斗级线程上下文对象，`BattleThreadGateHelper` 与 `BattleSession` 都改为依赖它
- [ ] 3.2 `battle/manager/`：抽取 tick 分发对象（持有各 phase 系统），`BattleActorRuntime` 与 `BattleSession` 都改为依赖它
- [ ] 3.3 `battle/manager/`：抽取战斗生命周期状态对象，`BattleLifecycleCoordinator` 改为依赖它
- [ ] 3.4 `battle/move/BattleMovementAppService.java`：改为注入线程上下文 + 玩家运行态 + `NavigationService`，不再持有战斗根对象
- [ ] 3.5 `battle/effect/BattleEffectChainFacade.java`：改为注入线程上下文 + 效果链服务

## 4. 战斗级 service 逐个改造为构造器声明依赖

- [ ] 4.1 叶子层：`UnitRegistry`、`BattleEffectManager`、`PassiveSkillManager`、`RobotAiSystem`、`SightSystem`
- [ ] 4.2 同步层：`ActionStateSyncSystem`、`SkillStateSyncSystem`、`MovementSyncSystem`、`BattleNotifyService`
- [ ] 4.3 编排层：`BattleWorldLifecycleService`、`BattleUnitTickSystem`、`BattleMapNpcManager`、`BattleUnitEventBridgeService`
- [ ] 4.4 其余 tick 系统与 service：`BattlePassiveTickSystem`、`BattleSightTickSystem`、`BattleEffectTickSystem`、`BattleRobotAiTickSystem`、`BattleSpawnSystem`、`BattleSpaceService`、`BattleGoodsRuleService`、`BattleHurtRuleService`、`BattleGuideEventService`、`BattleEffectChainService`
- [ ] 4.5 `battle/manager/BattleSession.java`：删除全部 `new XxxService(this)` 字段初始化与 10 个配置兜底字段

## 5. 战斗级工厂（运行时动态对象）

- [ ] 5.1 单位工厂：承接 `Hero` / 小兵 / 野怪的创建，依赖由图提供
- [ ] 5.2 AI 工厂：承接 `AIController` 的创建
- [ ] 5.3 技能工厂与效果工厂：承接 `Skill` 与各 effect 的创建
- [ ] 5.4 调用点改为走工厂，不再直接 new 并把战斗根对象传入

## 6. 测试与收尾

- [ ] 6.1 提供测试侧统一入口，收口现有约 203 处 `new BattleSession(battleId, name)`（74 个测试文件）
- [ ] 6.2 同步更新受影响的单元测试
- [ ] 6.3 确认无 `getInstance()`、无手写单例、无新增裸虚拟线程

## 7. 验证

- [ ] 7.1 先 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`
- [ ] 7.2 每批 service 改造后跑：`mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`
- [ ] 7.3 触达 effect 链时加跑：`mvn -pl scene-server "-Dtest=BattleEffectChainServiceTest,RangeEffectTest,PassiveSkillSystemTest" test`
- [ ] 7.4 `mvn -pl scene-server spotless:apply` -> `spotless:check` 通过
- [ ] 7.5 `mvn -pl scene-server test` 全量通过
- [ ] 7.6 多场战斗并发与战斗结束后回收的回归确认
- [ ] 7.7 `npx openspec validate --changes` 通过

