# Tasks

> 通用前置：每条 `mvn` 命令前 SHALL 先执行
> `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`（默认 JDK 11 会编译失败）。
> 每一批 SHALL 独立跑定向回归、独立做一次本地 `git commit`（**不 push**），
> 回归失败 SHALL 就地修复或 `git revert` 该批 commit，SHALL NOT 带着失败进入下一批。
> 不引入功能开关、兼容桥接或双轨入口；**Spring Boot 启动壳 SHALL 保留**（复用其
> `application*.yml` / profile 配置加载与 Spring Cloud Alibaba Nacos 服务发现封装），
> 但 SHALL NOT 持有、扫描或注入业务 bean（见 `design.md` D4 的壳与图边界表）。

## 0. 规则文本与评审口径先行（必须先于代码批次）

- [x] 0.1 修订 `openspec/architecture-principles.md` 的 A2 条目（第 8 节）：把「进程级单例只由 Spring 容器持有」改为「进程级业务单例由编译期 DI 图持有，Spring Boot 保留为启动壳但不持有业务 bean」，保留「禁止 `static INSTANCE` / `getInstance()` / 容器反查桥接」的禁止项；**不**整体禁用 `@Value` / `@PostConstruct` / `@PreDestroy` 等启动壳能力；验证：`grep -n 'A2' openspec/architecture-principles.md` 措辞已更新且禁止项仍在。
- [x] 0.2 修订 `.codebuddy/rules/禁止手写进程级单例.md` 全文（规则 1-5 与 Why / How to apply）：把「写成 Spring bean / `@Component` + 注入」改为「由编译期 DI 图根组件构造并注入」，注明 Spring Boot 启动壳保留但不持有业务单例，保留「SHALL NOT 出现第二套单例入口」；验证：规则文件内不再有「必须写成 Spring bean」的旧要求，且 Shell / Nacos 集成说明未被删除。
- [x] 0.3 修订 `openspec/config.yaml` 的 `context`（第 3 节 A 约束摘要）与 `rules.design`（`singletons must be Spring beans` 那条）、`rules.tasks`：改为「业务单例由图持有、壳不持有业务 bean」口径，保留「Architecture Principles Compliance」与「不得违反 A1-A9」规则，并注明启动壳配置 / 生命周期注解仍可用；验证：`openspec instructions design --change "scene-global-actor-and-di-migration" --json` 输出中不再含 `must be Spring beans`。
- [x] 0.4 修订 `.codebuddy/workflows/change-review.js` 的 `architecture-principles` 维度说明与 `.codebuddy/agents/architecture-reviewer.md` 检查表第 9 项：按「业务单例单一入口由图持有、壳不反查容器、壳不持有业务 bean」判定，而非「必须是 Spring bean」；验证：`architecture-reviewer.md` 第 9 项口径与 A2 新文本一致。
- [x] 0.5 本批验证与提交：`openspec validate scene-global-actor-and-di-migration --type change --strict` 通过（含本 change 的 8 个 delta spec）；全库 `openspec validate --changes` 因既有活动 change `fix-hero-auto-attack-and-relive` 的 MODIFIED 块缺 scenario 而失败，与本批无关，已在下方 Workflow follow-up 显式登记为另开 change 处理（不静默放过）。`git add` 上述 5 个规则/配置文件与 change 目录后单独 `git commit`（不 push）；验证：`git log -1 --oneline` 显示本批 commit。

## 1. 进程全局 actor 骨架（落点 `scene-server/src/main/java/.../sceneserver/global/`）

- [x] 1.1 新增 `SceneGlobalActorRuntime`、`SceneGlobalInbox`、`SceneGlobalCommand` 于 `sceneserver/global/`：复用 `BattleActorRuntime` 的长期线程形态（属 `virtual-thread-usage` 框架例外），SHALL 显式命名、`try/catch` 记业务日志、提供 init/shutdown 关闭路径；命令队列为唯一保留的并发结构，注册表容器用普通 `HashMap`；SHALL NOT 实现 `InBattle*` 契约。验证：`mvn -pl scene-server -am clean compile -DskipTests` 通过。
- [x] 1.2 在 Spring Boot 启动壳（`sceneserver/SceneServerApplication.java` / `SceneNettyServer.java`）中接线全局线程的 start 与 shutdown（只加两处调用，启动壳本身不改动）；验证：启动日志出现具名全局线程且关闭时线程退出。
- [x] 1.3 新增定向测试 `scene-server/src/test/java/.../sceneserver/global/SceneGlobalActorRuntimeTest.java`：覆盖命令串行执行、队列满显式失败、异常兜底后线程继续、shutdown 后拒收；验证：`-Dtest=SceneGlobalActorRuntimeTest` 通过。
- [x] 1.4 本批回归与提交：`mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleConcurrentLifecycleTest,BattleDiSmokeTest,SceneGlobalActorRuntimeTest" test` 全绿后单独 `git commit`（不 push）。

## 1.5 进程级与 TCP 会话四层契约（补充批次，用户追加约束）

- [x] 1.5.1 新增 8 个空标记接口于 `common/layer/process/` 与 `common/layer/tcpsession/`；验证：`ProcessLayerContractTest.contractsAreEmptyMarkers` 通过（0 方法 / 0 字段 / 0 父接口）。
- [x] 1.5.2 新增 `scene-server/src/test/java/.../sceneserver/layer/ProcessLayerContractTest.java`：扫描 common 与 sceneserver 包，检查恰好一个契约、三套作用域互斥、依赖单向，声明即自动纳入；验证：`-Dtest=ProcessLayerContractTest` 通过（4 项）。
- [x] 1.5.3 给批次 1 的 `SceneGlobalActorRuntime` / `SceneGlobalInbox` / `SceneGlobalCommand` 补 `ProcessController` / `ProcessDao` / `ProcessPojo`；验证：`git diff` 核对三个文件仅新增 import 与 implements/extends，行尾保持 CRLF。
- [x] 1.5.4 同步规则执行点：`openspec/config.yaml` 的 `rules.design`、`.codebuddy/rules/BattleSession拆分开发规则.md` 4.2、`.codebuddy/agents/architecture-reviewer.md`、`.codebuddy/workflows/change-review.js`、`openspec/architecture-principles.md`；验证：`openspec instructions design --json` 的 rules 含新契约要求。
- [x] 1.5.5 本批回归与提交：`mvn -pl scene-server -am "-Dtest=ProcessLayerContractTest,SceneGlobalActorRuntimeTest,BattleActorRuntimeTest,BattleConcurrentLifecycleTest,BattleDiSmokeTest" -Dsurefire.failIfNoSpecifiedTests=false test` 全绿后单独 `git commit`（不 push）；验证：`git log -1 --oneline` 显示本批 commit。

## 2. 建战与结束旁路收口（D5，落点 `sceneserver/service/`、`battle/manager/`）

- [x] 2.1 改 `scene-server/src/main/java/.../sceneserver/service/BattleMessageService.java`（`handleCreateBattle:77-86,128`）与 `battle/manager/EnhancedBattleSessionManager.java`（`createBattleWithId`）：把状态 / deadline 初始化与 `addPlayerToBattle` 全部并入 `battleSession.start()` **之前**（`BattleSessionRuntimeFactory.java:194`），靠线程启动发布边保证可见性；`BattleInfo.java` 保持普通 `HashMap`。验证：`BattleMessageServicePhaseDeadlineTest` 与 `BattleMessageServiceDuplicateCreateBattleTest` 通过。
- [x] 2.2 拆分 `battle/manager/EnhancedBattleSessionManager.java` 的 `endBattle:389-426`：终态与战斗内状态写留在 owner 线程，`sessionRegistry.unregisterBattle` 改为向全局线程投递销毁回调 command（`sceneserver/global/`）；SHALL NOT 由非 owner 线程就地写终态。验证：`BattleLifecycleCoordinatorTest` 通过。
- [x] 2.3 清理直写 fallback：`battle/entry/BattleEntryAppService.java:129` 与 `battle/service/BattlePlayerStateMessageService.java:287` 在 `session == null` 时改为投递全局线程或丢弃，SHALL NOT 就地调 `handlePlayerDisconnection`；验证：`Grep` 核对两文件只剩 command 路径。
- [x] 2.4 本批回归与提交：`mvn -pl scene-server "-Dtest=BattleMessageServicePhaseDeadlineTest,BattleMessageServiceDuplicateCreateBattleTest,BattleSessionRuntimeFactoryTest,BattleLifecycleCoordinatorTest,BattleWorldLifecycleServiceTest" test` 全绿后单独 `git commit`（不 push）。

## 3. 心跳内聚到 owner 线程（D2，落点 `battle/system/`、`battle/manager/`）

- [x] 3.1 新增 `battle/system/BattleHeartbeatTickSystem.java`（`InBattleService`，service 层）：承接 `BattleService.java:395-407` 的 `processBattlePhaseTick` 阶段推进与超时判定，逻辑逐句不变；验证：类恰好实现一个层次契约，`BattleLayerContractTest` 通过。
- [x] 3.2 改 `battle/manager/BattleActorRuntime.java`（`processBattleLogicLoop:152-182`）与 `BattleTickDispatcher.java`：由 50ms tick 累计到 100ms 触发一次心跳分发（对齐 C++ 节拍），`BattleSession.java` 只加参数校验 + 单行委托；验证：`BattleUnitTickSystemTickTest`、`BattleSightTickSystemTickTest` 通过。
- [x] 3.3 删除 `battle/heartbeat/BattleHeartbeatManager.java`、`BattleService.processBattleHeartbeat`（`:373-387`）、`EnhancedBattleSessionManager.onHeartbeat`（`:511-521`）与 `checkTimeoutBattles`（`:526-545`）；SHALL NOT 保留 `scene-battle-heartbeat` 调度器；验证：全库 `Grep` 核对三类关键字无生产残留（不用 bash BRE 交替）。
- [x] 3.4 删除 / 迁移对应测试，并新增 `battle/system/BattleHeartbeatTickSystemTest.java` 覆盖选人 / 选符文 / 加载超时与终态回调；验证：`-Dtest=BattleHeartbeatTickSystemTest` 通过。
- [x] 3.5 本批回归与提交：`mvn -pl scene-server "-Dtest=BattleServiceSelectRunePhaseTest,BattlePhaseDurationConfigTest,PhaseBridgeTest,BattleHeartbeatTickSystemTest,BattleActorRuntimeTest" test` 全绿后单独 `git commit`（不 push）。

## 4. 缓存归属改造（D3，落点 `move/astar/`、`battle/move/`）

- [x] 4.1 新增 `move/astar/NavMapSnapshot.java`（`InBattlePojo`，pojo 层，构造后只读）并改 `move/astar/NavMapManager.java`：启动期预加载全部地图、发布不可变集合，删除 `ConcurrentHashMap` / `newKeySet()` 与 `computeIfAbsent` 懒加载，缺失告警只在启动阶段记录一次；验证：`NavMapFallbackCoverageTest` 通过且 `NavMapManager.java` 无 `ConcurrentHashMap`。
- [x] 4.2 改 `battle/move/BattlePathCacheService.java` 与 `battle/move/NavigationService.java`：从进程级单例改为 `@BattleScope` 每战斗一份（随 `BattleComponent` 装配），容器退化为普通 `LinkedHashMap` / `HashMap`，删除 3 处 `synchronized`；验证：`NavigationServiceTest` 通过且 `BattleLayerContractTest` 层次声明仍合规。
- [x] 4.3 本批回归与提交：`mvn -pl scene-server "-Dtest=NavMapFallbackCoverageTest,NavigationServiceTest,BattleLayerContractTest" test` 全绿后单独 `git commit`（不 push）。

## 5. 战斗内冗余锁清理（D6，落点 `battle/system/`、`gameobject/unit/`）

- [x] 5.1 开工前先全量复核调用链：用 `Grep` 工具核对 `recordDamageTakenForRobotAi` / `clearRecentDamageTakenRecords` / `sumDamageTakenForRobotAi` / `getRecent*AttackerObjGuids*` 的全部生产调用点，确认无 inbox 之外入口；若发现新入口 SHALL 先按 D5 收口为 command 再继续；验证：`git status --short` + grep 结果记入本批 commit message。
- [x] 5.2 删除 `battle/system/BattleUnitBehaviorService.java:60,73,450,479,507` 的 5 处 `synchronized`、`battle/system/BattleHurtRuleService.java:46` 的 DCL，以及 `gameobject/unit/GameUnit.java:390` 的 `hurtRecordLock` 字段；SHALL NOT 以「将来可能跨线程」为由保留；验证：编译通过且 `BattleUnitBehaviorService` 无 `synchronized`。
- [x] 5.3 删除 `battle/manager/EnhancedBattleSessionManager.java:111-138` 无生产调用点的引导预留方法（`ensureGuideBattleEventRule` / `setGuideHeroInvincible` / `allowGuideBuildingBeHurt` 的进程级入口），保留战斗内路径；验证：全库 grep 确认无生产调用点后删除，测试无编译失败。
- [x] 5.4 本批回归与提交：`mvn -pl scene-server "-Dtest=BattleUnitEventBridgeServiceTest,BattleHurtRuleServiceTest,GuideBattleEventRuleTest,BattleGuideEventServiceTest,CxxDamageConsistencyTest,ObjCanBeHurtHookTest" test` 全绿后单独 `git commit`（不 push）。

## 6. DI 迁移 · 消息注册机制（D4，落点 `common/registry/`、`common/scanner/`）

- [x] 6.1 新增 `common/registry/MessageHandlerRegistry.java`（`ProcessDao`，构造期接收显式集合、按 serverType 分组只读发布）与 `common/di/CommonHandlerModule` + `CommonHandlerComponent`（common 三个心跳 handler 的 `@IntoSet` 显式绑定模板、编译期门禁）；`MessageHandlerScanner` 去掉 `@Autowired ApplicationContext` 与 `getBeansOfType(...)` 反查，改由 registry 提供集合；保留 `(namespace, msgId)` 唯一归属判定与 `auditPeerOverlaps()` 自检（A5）。本批按用户裁定「建机制不铺全量」：common 接入 Dagger 依赖与 APT，各模块 handler 显式化留 8.2；验证：`MessageHandlerConflictTest`、`MessageHandlerManagerPeerCandidateTest`、`MessagePeerAnnotationTest`、`CommonHandlerComponentTest` 通过。

> 原 6.2（各模块 `*DeserializerConfig` 与 `checkMissingDeserializers()` 显式化）按用户裁定并入批次 8.2，本批不做。

- [x] 6.3 本批回归与提交：`mvn -pl common "-Dtest=MessageHandlerConflictTest,MessageHandlerManagerPeerCandidateTest,MessagePeerAnnotationTest,MessagePeerOverlapTest,ServerMessageRoutingTest,GenericProtobufDeserializerTest,CommonHandlerComponentTest" test` 全绿后单独 `git commit`（不 push）。

## 7. DI 迁移 · scene-server 试点（D4，落点 `battle/di/`、`sceneserver/bootstrap/`）

- [x] 7.1 删除 `battle/di/SpringBridgeModule.java`；按用户裁定「试点收窄」改为 `ProcessSingletonSeed`（进程级单例显式集合，21 个具名字段，无 Spring 类型）+ `ProcessSingletonModule`（`@Provides @Singleton` 逐条转发）+ `BattleRootComponent` 用 `@BindsInstance singletonSeed(...)` 在构造期一次性接收；`BattleComponent` 的 `@BattleScope` 装配保持不变。实证发现 `SkillConfigManager` / `UnitConfigManager` 等带 `@Autowired` 构造器，故不由图直接 `new`，全部由启动壳集合传入，同时破开 `EnhancedBattleSessionManager ↔ factory` 的构造循环；验证：`BattleDiSmokeTest` 通过且编译期无缺失绑定报错。
- [x] 7.2 改 `battle/manager/BattleSessionRuntimeFactory.java`：删除 12 个 setter 注入、删 `@Value` 与 `bridge` 字段；构造器只接收 `SceneProcessConfig`（启动壳配置类，`@Value` 上移），新增 `initialize(BattleComponent.Factory, ProcessSingletonSeed)` 由启动壳接线；14 处 `bridge.provideXxx()` 改为从显式集合取；SHALL NOT 残留字段初始化兜底或构造器循环；验证：`BattleSessionRuntimeFactoryTest` 通过。
- [x] 7.3 新增 `sceneserver/bootstrap/ProcessGraphEntry.java`（启动壳图入口）与 `SceneProcessConfig`：`@PostConstruct` 构造 `ProcessSingletonSeed` → 构建 `DaggerBattleRootComponent` → 把组件工厂与集合接线到战斗工厂；**保留** `SceneServerApplication` 的 `@SpringBootApplication`、Spring Cloud Alibaba Nacos 依赖与启动壳生命周期回调；TCP bind / Nacos 注册 / 全局 actor 仍由 `VirtualThreadNettyServer` / `SceneNettyServer` 既有流程承担，本类不重复拉起；SHALL NOT 向图传入 `ApplicationContext`、无容器反查。**试点收窄**：85 个业务类的 `@Component` / `@Service` / `@Autowired` / `@Value` 清除并入 8.2 按同一模板铺开（与批次 6 对称）；验证：`Grep` 核对壳内无 `getBeansOfType` / `ApplicationContext` 反查、`git diff` 逐文件审阅。
- [x] 7.4 本批回归与提交：`mvn -pl scene-server -am clean compile -DskipTests` 与 `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest,BattleLayerContractTest,BattleConcurrentLifecycleTest" test` 全绿后单独 `git commit`（不 push）。

## 8. DI 迁移 · 其余模块与各服全局线程（D4 / D7，落点各模块 `bootstrap/`、`di/`）

> 批次 8 补充（用户本轮点名「依赖迁移 与验证」）：本轮按 8.1 + 8.4 落地——把 Dagger 依赖与 APT
> 铺到其余模块并跑通回归。8.2 实测涉及约 180+ 个业务类注解清除（gate / login / central / robot /
> scene-server 等）与显式集合 / 各服图入口 / `TcpSession*` 门禁，8.3 涉及 central 调度器收敛，
> 两者与「依赖迁移」不是同一工作块，**顺延为后续子批**；本轮不动业务类注解与调度器。

- [x] 8.1 在 root `pom.xml` 的 `maven-compiler-plugin` `annotationProcessorPaths` 补 `dagger-compiler`（排在 lombok 之后，复用 `:58-73` 顺序约束），版本沿用既有 `dependencyManagement`（`dagger` / `dagger-compiler` / `javax.inject` 与 `${dagger.version}=2.51.1` 早已登记，本轮未改）；为 `gate-server / login-server / central-server / balance-server / robot-client / integration-test / all-in-one` 7 个模块各补 `dagger` / `javax.inject` / `dagger-compiler(provided)` 三个无版本依赖；验证：`mvn clean install -DskipTests` 九模块全部编译通过（BUILD SUCCESS），8 个 pom 均为 CRLF、`CR == LF` 无行尾噪音。
- [ ] 8.2 按用户裁定「拆子批、本轮只做一块」拆为 8.2a~8.2d 四个子批推进（父项保持未勾选，直到四个子批全部完成）；各子批独立跑定向回归、独立本地 commit、不 push。

- [x] 8.2a 反序列化器显式化（本轮，D4 / 原 6.2 的 deserializer 半侧）：新增 `common/serializer/DeserializerConfigSource` 空标记接口，7 个 `*DeserializerConfig` 实现它作为构造期显式集合；`MessageDeserializerScanner` 改 `ProcessDao` 只读注册表——删除 `@Autowired ApplicationContext`、`@PostConstruct scanAndRegister()`、两处 `getBeansOfType`（含 `Object.class` 全 bean 扫描）与实证为零 Spring bean 的「传统方式」死路径，构造期生成 `Map.copyOf` 不可变索引并保留「模块优先 + 全局回退」取用语义；`git rm` `AutoMessageDeserializerFactory` / `SceneMessageDeserializerFactory`（静态 `sharedScanner` 去掉后零生产调用点），`ServerSession` / `ClientSession` 改由 `VirtualThreadServerFramework` / `VirtualThreadPerClientHandler` 构造期注入注册表；`VirtualThreadNettyServer` 删 `ensureMessageDeserializersRegistered()` 并把 scanner 传给 framework，robot-client 三层构造链同步接线；`checkMissingDeserializers()` 收集缺失项后抛 `IllegalStateException`（运行日志实证当前无 `[CONFIG ERROR]`）。验证：新增 `MessageDeserializerScannerTest` 7 tests 全绿、`mvn clean install -DskipTests` 九模块 BUILD SUCCESS、全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [ ] 8.2b 按用户裁定拆为 8.2b-1 / 8.2b-2 两个子批（父项保持未勾选，直到两个子批完成）：

- [x] 8.2b-1 各服 handler 注册去容器反查（本轮）：实证确认只有 gate-server 有真实反查（`initializeHandlers()` 4 处 `getBean` + `registerGcForwarders()` 1 处 `getBeansWithAnnotation(GcForward.class)`），其余 4 服的 `@Autowired ApplicationContext` 是零使用死字段，`CreateBattleHandler` 是唯一不带 `@Component` 的 `@MessageHandler` 类。gate 改走 `messageHandlerScanner.registerHandlersForServerType(GATE_SERVER, framework)`，`@GcForward` 的额外 msgId 映射从 `getHandlersForServerType` 显式集合过滤；5 个 `*NettyServer` 删除死字段与随之未使用的 `@Autowired` import；同步修正「GateServer 不走注解扫描」过时注释；`MessageHandlerRegistry` 保留一处 Spring 类型注入过渡态。验证：新增 `GateHandlerRegistrationTest` 4 tests 全绿、`mvn clean install -DskipTests` 九模块 BUILD SUCCESS、全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [ ] 8.2b-2 显式集合换图（顺延到 8.2c 建图之后）：72 个 `@MessageHandler` 按 `CommonHandlerModule` 的 `@IntoSet` 模板逐模块接入（需先处理 `CreateBattleHandler` 无 `@Component` 的例外）；`MessageHandlerRegistry` 与 `MessageDeserializerScanner` 的集合来源由 Spring 按类型注入换为图提供（D4「只需替换这一处来源」）。依赖各模块 Dagger 根组件（8.2c），SHALL NOT 在本轮子批提前半截建图。验证：每模块 `mvn -pl <模块> -am clean compile -DskipTests` 依次通过，启动日志无 `[CONFIG ERROR]`。

- [ ] 8.2c 各模块 `bootstrap/` 图入口与全局线程（D7）按用户裁定「按层拆」拆为 8.2c-0~8.2c-8（父项保持未勾选，直到 8.2c-1~8 全部完成）；8.2c-0 前置复核已完成，结论见 `design.md` D7.1~D7.4。各层子批 SHALL 独立跑回归、独立本地 commit、不 push；SHALL NOT 假定各服与 SceneServer 的 N+1 同构。

- [x] 8.2c-0 前置复核（已完成）：按 D7「开工前逐个复核」要求，以只读方式复核 `cpp_lastwar` 六服的入口与线程创建全集，结论见 `design.md` D7.1~D7.4。核心：只有 SceneServer 是 N+1（CPU 核数个 actor、每战斗 100ms 心跳），其余 5 服都是单主线程 `while(true)` tick；心跳语义逐服不同（gate 全局 100ms / central 每 tick / balance·login·robot 无独立 timer）；网络 I/O 线程为各服共用基础设施。`LogServer` / `GSConsole` 为独立进程、Java 侧无对应项，属范围外。

- [x] 8.2c-1 【层1·common 骨架】把 `SceneGlobalActorRuntime` 的「单虚拟线程 + 命令队列 + start/shutdown/submit」抽象为 common 的 `ProcessGlobalActorRuntime`（`ProcessController`），补**逐服可配的 tick / 心跳节拍**能力（对齐 C++ 各服 `while(true){ Update(); Sleep(1); }` 主循环，D7.3 判定 2），并补 `ProcessLayerContractTest` 静态门禁；`scene-server` 现有骨架改用该基类且行为不变。SHALL NOT 引入 actor 池 / per-battle actor（D7.3 判定 1）。落地：`common/actor/` 新增 `ProcessGlobalCommand`（`ProcessPojo`）/ `ProcessGlobalInbox`（`ProcessDao`）/ `ProcessGlobalActorRuntime`（`ProcessController`，`tickIntervalMillis` + `LongConsumer` 成对提供逐服可配节拍，无 tick 时保持 50ms 轮询的纯命令队列行为）；`SceneGlobalActorRuntime` 改为继承基类、保留类名与 `@Component`，删除 scene 侧 `SceneGlobalInbox` / `SceneGlobalCommand`，测试改用 common 类型。验证：新增 `ProcessGlobalActorRuntimeTest` 8 tests 全绿（tick 周期 / tick 期间命令及时执行 / tick 异常兜底 / 参数配对校验）、`SceneGlobalActorRuntimeTest` 4 tests + `ProcessLayerContractTest` 4 tests 全绿（新类声明即自动纳入四层门禁）、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [x] 8.2c-2 【层2·试点】balance-server：按 `ProcessGraphEntry` / `ProcessSingletonSeed` 模板建 `bootstrap/` 图入口 + Dagger 根组件 + 一条全局线程；C++ BalanceServer 无独立 timer（全靠主循环 `Update()`），故全局线程只跑命令队列、不额外配心跳；壳 SHALL NOT 持有业务 bean 或反查容器。选它作试点因实测最简（线程创建计数 0、无心跳、Spring 注解仅 22 处）。落地：`BalanceGlobalActorRuntime`（继承 8.2c-1 基类、无 tick、不带 `@Component`）/`BalanceProcessSingletonSeed`（`ServerManager` + `ServiceDiscovery` 具名字段）/`BalanceSingletonModule`（`@Provides @Singleton` 转发 + 提供 actor）/`BalanceRootComponent`（`@BindsInstance`）/`BalanceProcessGraphEntry`（`@PostConstruct` 建图并启动 actor、`@PreDestroy` 关停）；沿用批次 7 的 seed 过渡态，现有业务类注解零改动（8.2d 再清），balance pom 未动。验证：新增 `BalanceProcessGraphSmokeTest` 3 tests 全绿（根组件单例绑定 / 无 tick / 图入口启停 / 命令执行）、现有 `BalanceLoginHandlerExecutorTest` 2 tests 不回退、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS（Dagger APT 生成根组件实现）、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [x] 8.2c-3 【层2】login-server：同 8.2c-2 模板。C++ LoginServer 为单主线程 + 1 条 SDK 异步 I/O 线程（curl+asio，回调经队列回主线程）、无独立心跳 timer；Java 侧 `login-sdk` executor 按 D7.3 判定 3 收进全局线程或保留为纯 I/O 回调，SHALL NOT 持有业务状态。落地：按模板新增 `LoginGlobalActorRuntime`（无 tick）/`LoginProcessSingletonSeed`（`SDKConfig` + `ServiceDiscovery` + `AuthService`）/`LoginSingletonModule` / `LoginRootComponent`（`@BindsInstance`）/`LoginProcessGraphEntry`（`@PostConstruct` 建图启停）；**执行器归属裁定（用户拍板「保留为纯 I/O 回调」）**：`login-sdk` 与 `login-bsaddr` 均不收进全局线程（C++ 原型本就有独立 I/O 线程；BS 地址下发等 Nacos 最长 60s，串行化会停摆单线程主循环），两者代码零改动，边界由图入口 Javadoc 与定向测试静态断言锁定；`SDKConnector` 全库零生产调用点登记 follow-up。验证：新增 `LoginProcessGraphSmokeTest` 4 tests 全绿（单例绑定 / 无 tick / 图入口启停 / 命令执行 / 裁定边界）、现有 `LoginMessageHandlerExecutorTest` 3 tests 不回退、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [x] 8.2c-4 【层2】robot-client：同 8.2c-2 模板。C++ Robot 为单主线程 + 时间驱动 `Update(curTime, delta)` 遍历每个 robot 的 `OnHeartBeat`，按此配全局线程节拍；Java 侧 `robot-client-scheduler` 与每机器人 `asyncExecutor` 收敛进全局线程。落地：按模板新增 `RobotGlobalActorRuntime`（**首个启用 8.2c-1 tick 能力**，50ms 节拍 + 轻量计数探针，`this(new AtomicLong())` 委托构造避免 super 中引用 this）/`RobotProcessSingletonSeed`（`RobotClientProperties` + `NacosServiceWatcher` + `RobotClientManager`）/`RobotSingletonModule` / `RobotRootComponent`（`@BindsInstance`）/`RobotProcessGraphEntry`（`@PostConstruct` 建图启停，禁用时跳过）。**执行器归属裁定（用户拍板「裁定收敛、本轮只建带 tick 骨架」）**：三类执行器（`robot-client-scheduler` 30/60/30s 定时、`robot-client` 异步重连、每机器人 `asyncExecutor` 的 5s `Thread.sleep` 心跳循环）按 D7.3 判定 3 SHALL 收敛为全局 actor 的 tick 驱动，且长期 sleep 循环 SHALL NOT 直接塞进单线程命令队列；本轮按「试点收窄」只建带 50ms tick 的骨架，三类执行器代码零改动，收敛改写顺延后续子批（见 follow-up），tasks 原文「收敛进全局线程」口径据此调整。验证：新增 `RobotProcessGraphSmokeTest` 5 tests 全绿（单例绑定 / 50ms tick 探针递增 / tick 期间命令及时执行 / 图入口启停 / 裁定边界）、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [x] 8.2c-5 【层2】gate-server：同 8.2c-2 模板。C++ GateServer 为单主线程 + **全局 100ms** `OnHeartBeat`（CheckCSConnect / CheckSSConnect / ChechUserToken / ReportGsInfo），Java 全局线程 SHALL 按 100ms 配心跳，SHALL NOT 复制 scene 的每战斗 100ms；`GSKernel_UIThread.cpp` 为死代码、`GSConsole` 为独立进程，Java 侧无对应项。落地：按模板新增 `GateGlobalActorRuntime`（**100ms 全局心跳** + 轻量计数探针）/`GateProcessSingletonSeed`（`ServerConnectionManager` + `GateServerConnector`，`@Qualifier` 显式构造器）/`GateSingletonModule` / `GateRootComponent`（`@BindsInstance`）/`GateProcessGraphEntry`（`@PostConstruct` 建图启停）。**线程归属裁定（用户拍板「保留基础设施线程 + 新增 100ms tick 骨架」）**：Netty boss/worker、每连接 `ServerSession` 虚拟线程、`ServerConnectionManager` 的 30s `server-conn-scheduler` 与共享 `EventLoopGroup`、`GateServerConnector` 都对齐 C++ 的网络/连接线程分工，SHALL NOT 收进全局 actor 单线程命令队列；100ms tick 是**新增主循环心跳**、不替代它们，四项 `OnHeartBeat` 语义收敛顺延后续子批（见 follow-up）。现有线程/基础设施类代码零改动。验证：新增 `GateProcessGraphSmokeTest` 5 tests 全绿（单例绑定 / 100ms tick 探针递增 / tick 期间命令及时执行 / 图入口启停 / 裁定边界）、`GateHandlerRegistrationTest` 4 tests + `AskPingSSHandlerTest` 2 tests 不回退、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [ ] 8.2c-6 【层2】central-server：按用户裁定「按层拆 3 子批 + 8.3 归并」拆为 8.2c-6a~6c（父项保持未勾选，直到三个子批全部完成）；前置实测与三项偏差裁定见 `design.md` 批次 8.2c-6 补充段。各子批独立跑定向回归、独立本地 commit、不 push。

- [x] 8.2c-6a 【层2·骨架】按 8.2c-2 模板建 `bootstrap/` 图入口 + Dagger 根组件 + 一条全局 actor。C++ CentralServer 是单主线程 `CCSKernel::MainLoop()`（每 tick `OnHeartBeatImmediately()` + `m_BattleTimer.Run()` + `Sleep(1)`），全局 actor 配基线 tick 作为主循环驱动时钟（SHALL NOT 与 C++ `c_matcherDelay=100` 的匹配节拍混淆；各业务定时任务的触发间隔由 6b 按裁定①保持现有语义）；本子批 6 个调度器代码零改动。落地：按模板新增 `CentralGlobalActorRuntime`（**50ms 基线驱动 tick** + 轻量计数探针）/`CentralProcessSingletonSeed`（`CentralServerConfig` + `@Qualifier("centralConnectionManager")` 的 `ServerConnectionManager` + `MatchmakingService` + `BattleManager` 4 个具名字段）/`CentralSingletonModule` / `CentralRootComponent`（`@BindsInstance`）/`CentralProcessGraphEntry`（`@PostConstruct` 建图启停）；沿用批次 7 seed 过渡态，central pom 未动。三项裁定边界由图入口 Javadoc 与 `CentralProcessGraphSmokeTest` 静态断言锁定（图入口 SHALL NOT 持有 `ExecutorService` / `ScheduledExecutorService`；6 个调度器字段与 `BattleManager` 死字段仍各自存在）。验证：新增 `CentralProcessGraphSmokeTest` 5 tests 全绿（单例绑定 / 50ms tick 探针递增 / tick 期间命令及时执行 / 图入口启停 / 零改动边界）、6b 回归基线关键用例 12 tests 全绿、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [x] 8.2c-6b 【层2·定时收敛，与 8.3 合并】把 `MatchmakingService`（`processMatching` 2000ms + `matchMgr.update()` 1000ms）与 `BattleManager`（`cleanupExpiredBattles` 60000ms）两个 `newVirtualScheduledExecutor` 收进本服全局 actor 的 tick 按时间判断触发，**保持现有触发间隔语义不变**（裁定①，SHALL NOT 对齐 C++ 100ms，10 倍偏差另开 change）；`BattleManager` 死字段按裁定③另开 change、本子批不删。落地：`CentralGlobalActorRuntime` 扩展为定时注册表（私有静态 `TickState` 承载 `state::onTick` 方法引用避免 `super(...)` 引用 `this`，`CopyOnWriteArrayList<PeriodicTask>` 存任务，首次 tick 立即触发对齐 `initialDelay=0`，单任务异常独立兜底），`CentralProcessGraphEntry.initializeGraph()` 在 `start()` 前注册 3 个任务并以 `MATCHING_INTERVAL_MILLIS`(2000) / `MATCH_MGR_UPDATE_INTERVAL_MILLIS`(1000) / `BATTLE_CLEANUP_INTERVAL_MILLIS`(60000) 常量锁定间隔；`MatchmakingService` 删 `scheduler` / `matchingTask` / 两个 `scheduleAtFixedRate` / `@PreDestroy destroy()`，`@PostConstruct init()` 只保留 `matchMgr.setMatchedHandler(this)`，新增 `public updateMatchMgr()` 暴露 `matchMgr.update()`（唯一生产入口）；`BattleManager` 删 `scheduler` / `cleanupTask` / `@PostConstruct init()`，`@PreDestroy destroy()` 保留业务清理遍历与裁定③死字段 `asyncGuardTask.cancel`；三个业务方法体（`processMatching` / `cleanupExpiredBattles` / 清理遍历）零改动。验证：`cpp-match-mgr` / `match-ai-fill-wait` 相关 **13 个测试类 / 49 个 @Test 全绿**（另新增 `CentralPeriodicTaskTest` 5 tests、更新 `CentralProcessGraphSmokeTest` 5 tests，定向共 59 tests 全绿）、全库两个独立调度器名与两个业务类 `ScheduledExecutorService` 字段零残留、`mvn clean install -DskipTests` 与全量 `mvn test` 九模块 BUILD SUCCESS、本批 `openspec validate --strict` 通过后单独 `git commit`（不 push）。

- [ ] 8.2c-6c 【层2·异步收敛，与 8.3 合并】把 `GuildManager`（5 处）/ `InventoryManager`（1 处）/ `QuestManager`（2 处）共 8 处 `CompletableFuture.runAsync(..., executorService)` 短异步从独立 `newVirtualPerTaskExecutor` 改由全局 actor 命令队列串行执行（C++ 原型本就是主线程同步串行，方向对齐）；需确认调用方不依赖异步返回时序。`AsyncPersistenceManager` 的 10 条长期消费循环按裁定②**保留为独立 I/O 消费者、不在本子批收敛范围**。验证：三个 Manager 定向测试 + central 全量回归通过，且除持久化消费者外无残留独立业务 executor。

- [ ] 8.2c-7 【层2】scene-server 骨架对齐：现有 `SceneGlobalActorRuntime` / `ProcessGraphEntry` / `BattleRootComponent` 改用 8.2c-1 的 common 基类，保持「每场战斗一个 `BattleActorRuntime`」不变（D7.3 判定 4 的有意差异，SHALL NOT 记为「已完整对齐」）；按 D7.1 保留每战斗 100ms 心跳。验证：scene-server 全量定向回归 + `ProcessLayerContractTest` 通过。

- [ ] 8.2c-8 【层3·编排】all-in-one：`@ComponentScan` 收窄到启动壳配置包、按 `ServerDependencyGraph` 顺序显式构造五个图入口，SHALL NOT 扫描业务包；Nacos「bind 成功后注册并携带 `tcpReady=true`」时序与仪表盘不回退。**与批次 9.1~9.3 同步勾选**，依赖 8.2c-2~7 全部完成。验证：`mvn -pl all-in-one -am clean compile -DskipTests` 通过，冒烟启动日志无 `[CONFIG ERROR]`。

- [ ] 8.2d 业务类注解清除与四层契约铺开：按 `ProcessSingletonSeed` / `ProcessGraphEntry` 模板完成约 180+ 个业务类的 `@Component` / `@Service` / `@Autowired` / `@Value` 清除与 `@Inject` 构造改造（含 scene-server 约 85 个），把进程级单例逐步改为由图直接构造；清掉 `ApplicationContextProvider.getBean(...)` 反查（`BattleMapNpcManager:143`）；给 `ServerSession` / `ClientSession` 及其每连接链补 `TcpSession*` 契约，并在各服模块按 `ProcessLayerContractTest` 模板补本模块静态门禁（D8）。验证：每模块编译与定向测试通过、启动日志无 `[CONFIG ERROR]`。
- [ ] 8.3 收敛 `central-server` 独立调度器进本服全局线程：本条目的收敛工作已**归并到 8.2c-6b（定时调度器）与 8.2c-6c（短异步 executor）**，随两者同步勾选，不再单列实施；验收口径按裁定②收紧为「无残留独立**业务调度器**持有本服状态」（`AsyncPersistenceManager` 的 10 条 JDBC I/O 消费循环属范围外，另行登记）。验证：`cpp-match-mgr` 与 `match-ai-fill-wait` 相关定向测试由 8.2c-6b 承载通过。
- [x] 8.4 本批回归与提交：`mvn -pl common,gate-server,login-server,central-server,balance-server,robot-client test` 全绿（BUILD SUCCESS，central 130 / balance 2 等全过）；补跑 `mvn -pl scene-server -am "-Dtest=BattleDiSmokeTest,BattleLayerContractTest,ProcessLayerContractTest,BattleActorRuntimeTest,BattleSessionRuntimeFactoryTest,CommonHandlerComponentTest" -Dsurefire.failIfNoSpecifiedTests=false test`（30 tests 全绿）确认 root APT 顺序改动未破坏既有 DI 门禁；`openspec validate scene-global-actor-and-di-migration --type change --strict` 通过后单独 `git commit`（不 push）。

## 9. all-in-one 启动壳编排（D4，落点 `all-in-one/src/main/java/.../allinone/`）

- [ ] 9.1 改 `allinone/AllInOneApplication.java:41,51,63-87` 与 `orchestration/{ServerDependencyGraph,ServerStateManager,ServerHealthChecker}.java`：**保留** Spring Boot 启动壳、`@Import` 与 `@Bean`（用于图入口 / 编排器）、`config/DataSourceConfig.java` 的 SQLite 与 profile 配置；把 `@ComponentScan` 收窄到启动壳配置包、SHALL NOT 扫描业务包；按 `ServerDependencyGraph` 顺序显式构造五个图入口；验证：`mvn -pl all-in-one -am clean compile -DskipTests` 通过，且 `Grep` 核对无业务包被扫入。
- [ ] 9.2 冒烟：按 `CODEBUDDY.md` 的 `dev-all-in-one` profile 启动，确认 Spring Cloud Nacos 注册时序（bind 成功后注册、携带 `tcpReady=true`）与仪表盘可用；验证：启动日志无 `[CONFIG ERROR]`、五个端口按 `application-dev-all-in-one.yml` 就绪，缺 Nacos 时显式失败而非静默降级。
- [ ] 9.3 本批回归与提交：`mvn test`（全量）全绿后单独 `git commit`（不 push）。

## 10. 集成验证与移植结论回写

- [ ] 10.1 全量回归：`export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH" && mvn clean install -DskipTests && mvn test` 全绿；验证：九模块构建与测试均无失败。
- [ ] 10.2 `openspec validate --changes` 通过，并核对 8 个 delta spec 的 MODIFIED / REMOVED 块与主 spec 一致；验证：`openspec status --change "scene-global-actor-and-di-migration"` 四个产物均为 `done`。
- [ ] 10.3 按 `.codebuddy/rules/移植文档沉淀规则.md` 派 `doc-syncer` 回写 `docs/cppToJava/battle/SceneServerAnalysis/`：新增 / 补充 `details/` 模块笔记、`details/00-索引与写作约定.md` 登记、`08-Java迁移代码对照表.md` 对齐状态、01-07 主文档末尾追加小节；同步本 change 的 `design.md` 结论与 C++ 行号（以绝对路径引用）；验证：文档文件存在且索引已登记。
- [ ] 10.4 主 agent 复核 `git status --short` 与 `git diff`，确认文档改动已提交后单独 `git commit`（不 push）；验证：`git log -1 --oneline` 显示文档 commit，且未出现任何 `git push`。

## Workflow follow-up

- 全部批次完成后由用户决定是否归档；归档动作 `openspec archive` 与同步主 spec 由主 agent 单点执行，可与最后一批文档改动同一批 commit。
- 归档后核对 `openspec/specs/` 主 spec 已吸收 8 个 delta（尤其 `battle-thread-ownership` 的共享结构 requirement 与 `scene-config-spring-beans` 的 REMOVED 项）。
- **【既有缺口，需另开 change 处理】** `fix-hero-auto-attack-and-relive` 的 `hero-skill-cast-switch/spec.md` MODIFIED 块遗漏主 spec 仍有的 scenario「不可打断的技能在跑时 SHALL 拒绝本次请求并留下日志」，导致全库 `openspec validate --changes` 失败（批次 0 实测：14 通过 / 1 失败）。本 change 未修改该活动 change（不在批次 0 授权范围），按 `移植文档沉淀规则.md` 第 5 条显式登记，不静默放过；处理前不得声称全库校验通过。
- 批次 8 SHALL 给 `common/handler/ServerSession` / `ClientSession` 及其每连接处理链补 `TcpSession*` 契约，并在各服模块按 `ProcessLayerContractTest` 模板补本模块静态门禁（D8）。
- 批次 8 已完成 8.1 / 8.4、8.2a、8.2b-1、8.2c-0~8.2c-5、8.2c-6a（central 骨架 + 50ms 驱动时钟）与 8.2c-6b（3 个定时调度器收敛进全局 actor tick、49 项回归全绿）；8.2c-6 已拆为 8.2c-6a~6c，8.2c-6c（短异步收敛，与 8.3 合并）、8.2c-7、8.2c-8 顺延；8.3 归并到 8.2c-6b/6c 同步勾选，本批仅 6b 完成、6c 未完成，故 8.3 保持未勾选。8.2b-2（显式集合换图，依赖 8.2c-7 建图）、8.2d（业务类注解清除与 `TcpSession*` 契约铺开）与批次 9（all-in-one 编排，与 8.2c-8 同步）须在后续「继续批次八」指令下推进；此前不得声称批次 8 整体完成。
- **【另一套静态 SPI，需另开 change 处理】** `common/serializer/MessageDeserializerFactory` 与 `MessageDeserializerRegistry` 仍是静态全局注册表，`gate-server / login-server / central-server / balance-server / robot-client` 各有 `META-INF/services/...MessageDeserializerFactory` 文件；`registerFactory` / `getFactory` / `discoverFactories` 全库零生产调用点。本轮（8.2a）只收口 `MessageDeserializerScanner` 链路，未动这套 SPI，按 `移植文档沉淀规则.md` 第 5 条显式登记，不静默放过。
- **【死代码，需另开 change 处理】** `login-server` 的 `SDKConnector`（含 `login-sdk` executor）全库零生产调用点，仅自身文件内互相引用；它对齐 C++ `SDKAsynHandler` 的 1 条 SDK 异步 I/O 线程但尚未接线。批次 8.2c-3 按用户裁定「保留为纯 I/O 回调」未删未接，显式登记，不静默放过。
- **【收敛改写顺延，需后续子批】** `robot-client` 三类执行器（`robot-client-scheduler` 30/60/30s 定时、`robot-client` 异步重连、每机器人 `asyncExecutor` 的 5s sleep 心跳循环）按批次 8.2c-4 裁定 SHALL 收敛为全局 actor 的 tick 驱动（去掉 `Thread.sleep` 循环、定时任务改按时间判断），但本轮只建骨架、代码零改动；收敛改写涉及 `RobotClientManager` / `NettyRobotClient` 行为改造，须在后续子批配合 robot 状态机定向回归推进，SHALL NOT 直接把 sleep 循环塞进单线程命令队列（会停摆整条线程）。
- **【四项 OnHeartBeat 语义收敛顺延，需后续子批】** gate-server 的 `CheckCSConnect` / `CheckSSConnect` / `ChechUserToken` / `ReportGsInfo` 按批次 8.2c-5 裁定留后续子批，对齐 C++ 全局 100ms 心跳语义；涉及 common `ServerConnectionManager`（30s 心跳改 tick 判断）与 `GateTokenService`（token 惰性检查改 tick 检查）等行为改造，须配合 gate 定向回归推进，SHALL NOT 直接把连接 I/O / 阻塞等待塞进单线程命令队列。`GSKernel_UIThread.cpp` 为注释掉的死代码、`GSConsole` 为独立进程，Java 侧无对应项，不在迁移范围。
- **【C++ 语义偏差，需另开 change 处理】** `CentralServer/CSBattleMgr/CSUserDBDataStruct.h:604` 的 `c_matcherDelay = 100` 使 C++ `CCSMatchMgr::Update` 每 100ms 跑一次，而 Java `MatchmakingService` 的 `matchMgr.update()` 是 1000ms（另有 2000ms `processMatching`），存在 10 倍节拍偏差。批次 8.2c-6 按用户裁定①「保持现有节拍、偏差另开 change」：收敛只换调度来源，SHALL NOT 在本 change 内对齐 100ms（会改变匹配时序并牵动 `match-ai-fill-wait`）。需另开 change 做 C++ 语义对抗验证后再决定是否对齐，不静默放过。
- **【收敛范围外，需另开 change 或后续对抗验证】** `AsyncPersistenceManager` 的 10 条 `while(running) userUpdateQueue.poll(1s)` 长期消费循环 + JDBC 阻塞落库按裁定②保留为独立 I/O 消费者（代码零改动），不进 8.2c-6b/6c 收敛范围；理由：长期阻塞循环与阻塞 I/O 直接塞进单线程全局 actor 会停摆整条线程，且与 C++ `CCSUser::CheckDbSaveTimer`（每用户主线程 timer）是否等价尚未对抗验证。8.3 验收口径据此收紧为「无残留独立**业务调度器**持有本服状态」。
- **【死代码，需另开 change 处理】** `BattleManager.asyncGuardTask`（`:71`）与 `ASYNC_GUARD_INTERVAL_MILLIS = 5000`（`:80`）全库零注册 / 零赋值，仅 `destroy()` 里 cancel，属残留死字段。批次 8.2c-6 按用户裁定③「登记 follow-up、本轮不删」，避免 DI 迁移批次混入无关清理，显式登记不静默放过。
- 所有 commit 仅本地，推送一律由用户手动执行（`.codebuddy/rules/Git操作边界规则.md`）。
