> 前置：本仓库默认 `JAVA_HOME` 指向 JDK 11，所有 `mvn` 命令前必须先
> `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。
> 所有路径相对 `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/`（任务中另注明的除外）。

## 1. 四层契约接口与规则文档同步

- [x] 1.1 新建四个空标记接口 `InBattleController` / `InBattleService` / `InBattleDao` / `InBattlePojo`，各带类级 Javadoc 说明职责。落点 `battle/layer/`（新增「层次契约」包，design D4）；新增 `battle/layer/InBattleController.java`、`InBattleService.java`、`InBattleDao.java`、`InBattlePojo.java`。验收：四个接口均无任何方法声明，符合 `Java代码格式规范.md` 的类级 Javadoc 与命名要求。
- [x] 1.2 建立「层 → 现有/新增类」映射表（design D4），标明本 change 需 `implements` 的类与后续 change 覆盖的类。产物写入 `openspec/changes/battle-scoped-message-routing/`；触及 `openspec/changes/battle-scoped-message-routing/design.md`。验收：controller / service / dao / pojo 四层均有明确类清单，边界个案（BattleSeed / GuideBattleSession）按 Open Question 2 定稿。
- [x] 1.3 同步修订 `.codebuddy/rules/BattleSession拆分开发规则.md`：新增「四层契约」小节与「四层 → 现有目录」映射，并逐处核对三处执行点（`openspec/config.yaml` 的 design rules、`.codebuddy/workflows/change-review.js`、`.codebuddy/agents/architecture-reviewer.md`）。触及上述四个文件；落点为仓库规则与工作流配置。验收：四层词汇已进规则文档且至少一个执行点引用它，change-review 不再按旧落点判违规。
- [ ] 1.4 本 change 触及的战斗内类补齐 `implements` 对应层次接口（controller：`BattleMessageRouter` 与 25+ handler；service：改造后的战斗级 handler 组件；pojo：`BattleInboundMessage` / `BattleSeed`）。触及 `battle/processor/`、`battle/processor/handler/`、`battle/handler/`、`battle/di/`、`battle/model/`；落点同 design D4 映射表。验收：本 change 新增或改动的每个战斗内类都恰好实现一个层次接口，进程级 Spring 入口类不纳入。

## 2. 基线核实与映射

- [x] 2.1 全库（含 `src/test`）核实 `new BattleSeed(...)`、`setBattleMessageProcessor(...)`、`getBattleMessageProcessor()` 的全部调用点，输出改动清单。触及 `battle/di/BattleSeed.java`、`battle/manager/BattleSession.java`、`battle/manager/BattleSessionRuntimeFactory.java`；落点 `battle/di`、`battle/manager`。验收：清单无遗漏，且注明各调用点是否为测试构造。
- [x] 2.2 建立「旧 switch case → 新 handler」映射表（25+ 条），逐条记录 msgId、来源命名空间（GC / GS）、原 `handleXxx` 委托目标、原回包方式。产物写入 `openspec/changes/battle-scoped-message-routing/`；触及 `battle/processor/VirtualThreadBattleMessageProcessor.java`。验收：25+ 个 case 全部有对应条目，无 `default` 遗漏。
- [x] 2.3 逐一核对现有 switch 中 `GCToSS.MsgNum.*` 与 `GSToSS.MsgNum.*` 的数值是否存在同值跨命名空间，确认 D1 的两张 peer 表划分正确。触及 `battle/processor/VirtualThreadBattleMessageProcessor.java`；落点 `battle/processor`。
- [x] 2.4 核实 `VirtualThreadBattleMessageHandler` 的 8 个 `@Autowired` 依赖与 33 个 public 方法，逐个标注「进程级 / 战斗级」与「是否按 playerId 反查」。触及 `battle/handler/VirtualThreadBattleMessageHandler.java`；落点 `battle/handler`。验收：分类清单无遗漏，反查路径全部列出，作为 D3 改造依据。

## 3. 战斗内路由框架（Dagger @BattleScope）

- [x] 3.1 新增 `BattleMessageHandler` 单方法契约与 `BattleMessageRouter`（按 battleType / peer 选表、按 msgId 查表、未注册时报错）。落点 `battle/processor/`（facade 层，design D4）；新增 `battle/processor/BattleMessageHandler.java`、`battle/processor/BattleMessageRouter.java`。验收：路由无任何战斗业务逻辑，不含 switch；实现 `InBattleController`。
- [x] 3.2 新增两个 peer `@Qualifier`（GC / GS）、两个 battleType `@Qualifier`（通用 / 引导战）与 `BattleMessageRoutingModule`，声明 `@Provides @IntoMap @IntKey(msgId)` 绑定；将 module 挂到 `BattleComponent` 的 `modules`。落点 `battle/di/`；新增 `battle/di/BattleMessageRoutingModule.java` 及 qualifier，修改 `battle/di/BattleComponent.java`。验收：`BattleMessageRouter` 由 `@BattleScope` 组件提供，跨战斗实例不同。
- [x] 3.3 已定稿并入任务 4.1 实施（F-A 方案 B）：8 个委托目标保持进程级 Spring bean，经 `SpringBridgeModule` 的 `@Provides` 注入改造后的 `@BattleScope` handler。当前无消费者，故不提前添加 provider（避免无调用点代码），在 4.1 中一并改 `battle/di/SpringBridgeModule.java`。落点 `battle/di`。验收：符合 A2，无 `getInstance()`、无第二套进程级单例、无 static 上下文反向取 bean。
- [x] 3.4 编译验证 Dagger 图：`mvn -pl scene-server -am clean compile -DskipTests`（注意 `-DskipTests` 会连带跳过测试代码编译，仅用于验证主代码装配）。验收：编译通过，生成的 `DaggerBattleRootComponent` 包含新 module。

## 4. handler 全迁与 per-battle 化（做干净）

- [x] 4.1 把 `VirtualThreadBattleMessageHandler` 从 Spring `@Component` 改为 `@BattleScope` 战斗级组件（按 F-A 方案 B）：8 个注入依赖按 2.4 清单**全部保持进程级 Spring bean**、经 `SpringBridgeModule` 注入；构造注入本场 `BattleSession`，`resolveBattleSession(userId)` 直接返回本场 session，删除全部 12 处 `EnhancedBattleSessionManager.getBattleSession(...)` 反查。触及 `battle/handler/VirtualThreadBattleMessageHandler.java`；落点 `battle/handler`（service 层）。验收：33 个 public 方法语义与签名保持；类实现 `InBattleService`；全类无按 playerId 反查其它战斗的调用。
- [x] 4.2 按 1.2 映射表迁移 GC 命名空间全部消息（进战斗、移动方向、停止移动、买/用/卖/移道具、复活、选英雄、符文页、加载完成、吸收怪、移动坐标、锁定目标、使用技能、普攻、自动攻击、引导步骤、气爆、祭坛稻草人等）为 25+ 独立 handler，并**全部迁完**。落点 `battle/processor/handler/`（controller 层）；每个只做 protobuf 反序列化 + 单行委托到战斗级 service。验收：每个类约 30 行内、实现 `InBattleController`，逻辑与旧 `handleXxx` 一致，旧 switch 无残留 case。
- [x] 4.3 经基线核实（`baseline-findings.md` 2.3）：22 个 case 的常量**全部**定义在 `GCToSS.MsgNum`（含名称带 FromGS 的 `eMsgToSSFromGS_AskQuickBattleEnd_VALUE`），不存在独立 GS 命名空间 case。故 `AskQuickBattleEndMessageHandler` 与其它 21 个一并登记到 `@NormalGcMessages` 表，`@NormalGsMessages` / `@GuideGsMessages` 保持 `@Multibinds` 空预留。触及 `battle/di/BattleMessageRoutingModule.java`；落点 `battle/di`。验收：A5 的 namespace 维度仍由 4 张表结构保留，GS 表无实际绑定。
- [x] 4.4 把 `VirtualThreadBattleMessageProcessor` 中的 `sendXxx` 回包工具拆为独立出站工具。落点 `battle/processor/BattleMessageOutbound.java`（4.2 提前建好，controller 层出站协议适配，见 design D4）；`broadcastHeroFreeStateSnapshot` 经核实为零调用死代码，不迁移。5.2 已删除整个旧 processor，其 `sendXxx` 私有方法与死代码一并移除，验收「processor 不再持有回包构造逻辑」达成。
- [x] 4.5 在 `BattleMessageRoutingModule` 中登记全部 handler，并用「故意重复 `@IntKey`」的临时编译验证 Dagger 编译期冲突检测生效（验证后移除）。触及 `battle/di/BattleMessageRoutingModule.java`。**已实证**：临时插入复用 `AskStopMove`(16388) 的 `bindDuplicateProbe` 后，`mvn -pl scene-server compile -DskipTests` 报 `[Dagger/MapKeys] The same map key is bound more than once for @NormalGcMessages Map<Integer, BattleMessageHandler>`，并列出冲突双方（`bindAskStopMove` / `bindDuplicateProbe`）与注入链；移除探针后 `BUILD SUCCESS`，全库 grep 无探针残留。冲突在**编译期**即失败（早于 specs 措辞的「装配期」），强于要求。
- [x] 4.6 实现按 battleType 差异化 handler 集合：新增 `GuideBattleMessageRoutingModule`，只登记引导战专属 / 覆盖 handler；`BattleMessageRouter` 按 `(battleType, peer, msgId)` 三级查表，引导战表未命中回落通用表。落点 `battle/di/`（新 module）与 `battle/processor/`（router）；触及 `battle/di/BattleComponent.java`（安装第 3 个 module）、`battle/di/BattleMessageRoutingModule.java`、`battle/processor/BattleMessageRouter.java`。**已实证**：以 `AskGuideStepComp`(16540) 作为可观测覆盖（`GuideStepCompGuideMessageHandler` 委托同一 service + DEBUG 日志，业务语义不变）；新建 `BattleMessageRouterTest` 6 个用例覆盖 GUIDE1 / GUIDE2 命中覆盖 handler、MATCH 命中通用 handler、引导战未覆盖 msgId 回落、未注册显式失败、GC/GS 归属歧义显式失败，61 个定向测试全绿；Dagger 生成物确认 `guideGcMessagesMap... = MapFactory.builder(1).put(16540, ...)` 且 router 注入 4 张表。回落逻辑无 switch。

## 5. 入口切换与解析收敛

- [x] 5.1 把 `BattleSession.processBattleMessage()` 改为「参数校验 + 线程门禁 + 单行委托到 `BattleMessageRouter.route(...)`」。触及 `battle/manager/BattleSession.java`；落点 `battle/manager`（A1：战斗根对象只做门禁与 facade）。验收：该方法不含任何业务分支、不新增字段或状态容器。**已落地**：新增 `battleMessageRouter` 字段 + `setBattleMessageRouter(...)`，由 `BattleSessionRuntimeFactory` 从 `BattleComponent.battleMessageRouter()` 装配；`processBattleMessage` 为「null 校验 + try/catch 门禁 + `route(...)` 单行委托」。原 `BattleMessageProcessor` 接口 / `battleMessageProcessor` 字段 / `setBattleMessageProcessor(...)` 暂留，由 5.4 统一清理。
- [x] 5.2 删除 `VirtualThreadBattleMessageProcessor` 的分发 switch、`handleXxx`、`sendXxx`，使其只保留「按 battleId 投递到对应战斗 + 取本场 router 查表」。触及 `battle/processor/VirtualThreadBattleMessageProcessor.java`；落点 `battle/processor`。验收：文件内无 `switch`、无 protobuf `parseFrom`，实现 `InBattleController`。**实施决定（已回写 design / baseline）**：核实该 processor 的全部职责已被 22 个 `*MessageHandler` + `BattleMessageRouter` + `BattleMessageOutbound` 取代，保留一个空适配层将成为零调用死代码，故按项目「不照抄/不留无调用点代码」原则**删除文件**，无 switch / 无 parseFrom 以删除方式达成。连带：`BattleComponent` 删 `battleMessageProcessor()` 出口；`BattleMessageOutbound` 修正注释；删除 2 个只测旧 switch 路径的测试文件（18 用例，其覆盖由 7.1 为 22 个 handler 补语义回归）；`BattleActorRuntimeTest` 3 个用例改接 `setBattleMessageRouter`。
- [x] 5.3 把 `BattleMessageParser` 的 `extractUserIdFromMessage` / `extractBattleIdFromMessage` 两个 switch 收敛为按 msgId 表驱动的统一入站解析契约，替换「未命中即 `LOGGER.error` + 返回 null」的腐化分支。触及 `util/BattleMessageParser.java`、`service/BattleMessageRoutingService.java`；落点 `util/` 与 `service/`（进程级入口，不进战斗对象图、不纳入四层契约）。验收：两个 switch 消失，全部已登记 msgId 均可解析。**已落地**：`BattleMessageParser` 改为两张 `Map<Integer, Resolver>` 表驱动（CreateBattle 走真实 protobuf 解析；22 个战斗内 GC 消息统一登记为「载荷不含 userId、由 ctx/路由层提供」，battleId 按 userId 从 manager 反查）；未登记 msgId 改 `LOGGER.debug` 而非 error；删除「读前 8/16 字节」的占位解析。`BattleMessageRoutingService` 清理 2 个零调用字段（`enhancedBattleSessionManager`、`virtualThreadServerFramework`）。新增 `BattleMessageParserTest` 4 用例（CreateBattle 真实解析 / 22 个 GC msgId 全覆盖 / battleId 反查 / 未知 msgId 不抛异常）。68 个定向测试全绿。
- [x] 5.4 改由 `battleComponentFactory.create(seed).battleMessageRouter()` 取得本场路由，移除 `configureSession()` 的 `setBattleMessageProcessor(...)`，并从 `BattleSeed` 移除 `battleMessageProcessor` 字段；**一并改造基线核实补充的链路** `battle/config/BattleProcessorInitializer.java:24` 与 `battle/manager/EnhancedBattleSessionManager.java:506-509`（进程级 processor 广播），以及 `BattleSession.java:366` standalone 构造器与 3 处测试 lambda。触及 `battle/manager/BattleSessionRuntimeFactory.java`、`battle/di/BattleSeed.java`、`battle/config/BattleProcessorInitializer.java`、`battle/manager/EnhancedBattleSessionManager.java`；落点 `battle/manager`、`battle/di`、`battle/config`。验收：按 2.1 清单同步全部构造调用点（含测试侧统一入口），无残留 setter、无进程级 processor 广播。**已落地**：删除 `BattleSession.BattleMessageProcessor` 接口 / `battleMessageProcessor` 字段 / `setBattleMessageProcessor(...)`、`EnhancedBattleSessionManager` 同名字段与广播 setter、`createStartedRuntime` 的 processor 入参、`BattleSeed.battleMessageProcessor` 字段（构造 7 参 → 6 参）；`BattleProcessorInitializer` 已于 4.1 删除。同步 6 处 `new BattleSeed(...)`、3 处 `createStartedRuntime(...)` 调用、2 处 mockito `verify` 参数。全库 grep `BattleMessageProcessor|battleMessageProcessor|setBattleMessageProcessor` 零残留；68 个定向测试全绿。

## 6. 行为约束、清理与定稿

- [ ] 6.1 未注册 msgId 显式失败并给出可定位信息（含 battleId、peer、msgId），替换 `default -> LOGGER.debug` 静默丢弃。触及 `battle/processor/BattleMessageRouter.java`；落点 `battle/processor`。验收：符合 A5 与 specs「未登记消息显式失败」。
- [ ] 6.2 删除不再使用的 `BattleMessageProcessor` 内部接口及相关字段 / 方法、清理 playerId 反查残留。触及 `battle/manager/BattleSession.java`、`battle/handler/VirtualThreadBattleMessageHandler.java`；落点 `battle/manager`、`battle/handler`。验收：全库零引用（含反射与测试），无 `// removed` 式残留注释。
- [ ] 6.3 在 design 的 Open Questions 中补记待确认三项的实施定稿（33 个方法是否先整体迁入、pojo 层边界个案、规则文档修订范围），并核对「已定稿」五项全部落地。触及 `openspec/changes/battle-scoped-message-routing/design.md`。验收：不把未定稿项写成「已完成」，不把过渡态写成「已消除」以外的结论。
- [ ] 6.4 按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，在 change 说明中注明「纯重构、不涉及 C++ 语义，不适用 SceneServerAnalysis 回写」。触及 `openspec/changes/battle-scoped-message-routing/proposal.md`（Impact 已含，核对即可）。

## 7. 测试与验证

- [ ] 7.1 新增定向单测覆盖两个 capability 的 requirements：唯一归属路由、不同 peer 同数值 msgId 共存、未注册显式失败、重复登记编译期失败（以 4.5 编译探针记录为准，JUnit 无法覆盖构建失败，不写伪单测）、跨战斗隔离、battleType 差异化与回落、22 个 msgId 语义回归、四层声明与单向依赖的静态检查、handler 与委托目标均为本场实例（无 playerId 反查）。落点 `scene-server/src/test/java/.../battle/processor/` 与 `.../battle/layer/`；新增 `BattleMessageRouterTest`、`BattleLayerContractTest` 等。验收：每个 scenario 至少一个测试对应。
- [ ] 7.2 跑新增与既有消息链路定向测试：
  `mvn -pl scene-server "-Dtest=BattleMessageRouterTest,BattleLayerContractTest,VirtualThreadBattleMessageProcessorRoutingTest,VirtualThreadBattleMessageProcessorGuideStepTest,VirtualThreadBattleMessageHandlerMoveGateTest,VirtualThreadBattleMessageHandlerEnterBattleTest,ReportGCMsgHandlerRoutingTest" test`。
  验收：全绿，日志无未注册 msgId 静默丢弃。
- [ ] 7.3 跑全部 `VirtualThreadBattleMessageHandler*Test`（8 个既有类）与 DI / 生命周期回归：
  `mvn -pl scene-server "-Dtest=VirtualThreadBattleMessageHandlerAltarTest,VirtualThreadBattleMessageHandlerEnterBattleTest,VirtualThreadBattleMessageHandlerGoodsAbsorbTest,VirtualThreadBattleMessageHandlerGuideStepTest,VirtualThreadBattleMessageHandlerMoveGateTest,VirtualThreadBattleMessageHandlerPhaseBridgeTest,VirtualThreadBattleMessageHandlerRebornTest,BattleDiSmokeTest,AnnotationProcessorOrderTest,BattleConcurrentLifecycleTest,BattleLifecycleCoordinatorTest" test`。
  验收：全绿，per-battle 化未改变任一 handler 方法语义，跨战斗隔离未被破坏。
- [ ] 7.4 按 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 7 节跑最小回归集：
  `mvn -pl scene-server "-Dtest=BattleActorRuntimeTest,BattleLifecycleCoordinatorTest,BattlePlayerMembershipServiceTest" test`，
  并按触达范围追加 spawn / effect chain 相关测试。验收：全绿。
- [ ] 7.5 全量编译与 openspec 校验：`mvn -pl scene-server -am clean install -DskipTests` 与 `openspec validate "battle-scoped-message-routing" --strict`。验收：编译通过、两个 spec delta 校验通过、无 A1-A9 违规（可用 architecture-reviewer / rule-compliance-reviewer 只读复核）。
