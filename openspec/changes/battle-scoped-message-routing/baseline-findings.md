# 基线核实报告（任务 2.1 ~ 2.4 产物）

核实范围：`scene-server/src/main` 与 `scene-server/src/test`，全库 grep，未切片。

## 2.1 `BattleMessageProcessor` 装配链路调用点（完整清单）

| 文件:行 | 调用 | 是否测试 |
|---|---|---|
| `battle/config/BattleProcessorInitializer.java:24` | `enhancedBattleSessionManager.setBattleMessageProcessor(virtualThreadBattleMessageProcessor)` | 否（Spring 装配期，主链路起点） |
| `battle/manager/EnhancedBattleSessionManager.java:506` | 定义 `setBattleMessageProcessor(BattleMessageProcessor)` | 否 |
| `battle/manager/EnhancedBattleSessionManager.java:509` | `sessionRegistry.getBattleSessions().forEach(s -> s.setBattleMessageProcessor(processor))` | 否（广播给所有已存在 session） |
| `battle/manager/BattleSessionRuntimeFactory.java:115` | `new BattleSeed(...)` | 否 |
| `battle/manager/BattleSessionRuntimeFactory.java:209` | `battleSession.setBattleMessageProcessor(...)` | 否 |
| `battle/manager/BattleSession.java:366` | `new BattleSeed(...)`（standalone 构造器） | 否（被单测直接 `new BattleSession(...)` 触发） |
| `battle/manager/BattleSession.java:1284` | 定义 `setBattleMessageProcessor(...)` | 否 |
| `battle/di/BattleSeed.java:76` | `getBattleMessageProcessor()` | 否 |
| `battle/manager/BattleActorRuntimeTest.java:81,110,138` | `session.setBattleMessageProcessor(lambda)` ×3 | 是 |
| `battle/manager/BattleSessions.java:62` | `new BattleSeed(...)` | 是（测试辅助） |
| `battle/di/BattleDiSmokeTest.java:74` | `new BattleSeed(...)` | 是 |

**design 未覆盖的部分**：`BattleProcessorInitializer` → `EnhancedBattleSessionManager` 的进程级 setter 广播链路，以及 `BattleSession.java:366` standalone 构造路径。需在 D5 / tasks 5.4 中补充。

## 2.2 旧 switch case → 新 handler 映射表

`VirtualThreadBattleMessageProcessor.process()` 共 **22 个 case**（非 25+），分布在 `:44-91`：

| # | msgId 常量 | 现有 handleXxx | 委托目标 |
|---|---|---|---|
| 1 | `eMsgToGSToSSFromGC_AskEnterBattle` | `handleAskEnterBattle` | `handleAskEnterBattle` + 回包 |
| 2 | `AskMoveDir` | `handleAskMoveDir` | `handlePlayerMove` |
| 3 | `AskStopMove` | （直接）`handleStopMove` | — |
| 4 | `AskBuyGoods` | `handleBuyGoods` | `handleBuyGoods` |
| 5 | `AskUseGoods` | `handleUseGoods` | `handleUseGoods` |
| 6 | `AskSellGoods` | `handleSellGoods` | `handleSellGoods` |
| 7 | `AskMoveGoods` | `handleMoveGoods` | `handleMoveGoods` |
| 8 | `AskBuyRebornHero` | `handleBuyRebornHero` | `handleBuyRebornHero` |
| 9 | `AskTrySelectHero` | `handleTrySelectHero` | `handleTrySelectHero` |
| 10 | `AskSelectHero` | `handleSelectHero` | `handleSelectHero` |
| 11 | `AskSelectRunePage` | `handleSelectRunePage` | `handleSelectRunePage` |
| 12 | `ReportLoadBattleComplete` | `handleLoadComplete` | `handleLoadBattleComplete` |
| 13 | `AskAbsorbMonster` | `handleAbsorbMonster` | `handleAbsorbMonster` |
| 14 | `AskMovePos` | `handleMovePos` | `handleMoveToPosition` |
| 15 | `AskLockTarget` | `handleLockTarget` | `handleLockTarget` |
| 16 | `AskUseSkill` | `handleUseSkill` | `handlePlayerAttack` |
| 17 | `eMsgToSSFromGS_AskQuickBattleEnd` | （直接）`handleQuickBattleEnd` | — |
| 18 | `AskGuideStepComp` | `handleGuideStepComp` | `handleGuideStepComp` |
| 19 | `AskGasExplosion` | `handleGasExplosion` | `handleGasExplosion` |
| 20 | `ReportAltarStrawSolder` | `handleReportAltarStrawSolder` | `handleReportAltarStrawSolder` |
| 21 | `AskAttack` | （直接）`handlePlayerAttack` | — |
| 22 | `AskAutoAttack` | （直接）`handlePlayerAttack` | — |

`default` 分支仅 `LOGGER.debug` 静默丢弃。

## 2.3 peer 命名空间核对（**修正 design D1 的事实错误**）

对 `VirtualThreadBattleMessageProcessor.java` 全部 case 前缀统计：

```
22 GCToSS.MsgNum
```

**22 个 case 全部来自 `GCToSS.MsgNum`，不存在 `GSToSS.MsgNum` 的 case**。design D1 中「现有 switch 混用 `GCToSS` 与 `GSToSS` 两个数值段」的表述不成立。

- `eMsgToSSFromGS_AskQuickBattleEnd` 虽名称含 `FromGS`，但常量定义在 `GCToSS.MsgNum` 中。
- 按 A5 保留 `(namespace, msgId)` 维度仍是必要的：进程级 `message-peer-routing` spec 已记录 16387 在 `GCToSS` / `GSToSS` 间重叠，且 GS 来源消息未来可能进入 battle。
- **结论**：peer 分表保留为扩展点，但本 change 只有 GC 表有实际绑定，GS 表为空预留。design D1 / tasks 2.3 的表述需按此修正，不得把"两个数值段重叠"当作已核实事实。

## 2.4 `VirtualThreadBattleMessageHandler` 依赖与方法分类

规模：617 行 / 8 个 `@Autowired` / 25 个 `handleXxx` public 方法（`:92-510`）/ 1 个结果内部类。

**8 个 `@Autowired` 依赖逐一核实 —— 全部是 Spring 进程级 bean**（类上注解实测）：

| 字段 | 类型 | 注解 | 作用域 |
|---|---|---|---|
| `battleService` | `BattleService` | `@Service` | 进程级 |
| `enhancedBattleSessionManager` | `EnhancedBattleSessionManager` | `@Component` | 进程级 |
| `battleGoodsService` | `BattleGoodsService` | `@Service` | 进程级 |
| `battleRecoveryAppService` | `BattleRecoveryAppService` | `@Service` | 进程级 |
| `battleSpecialActionAppService` | `BattleSpecialActionAppService` | `@Service` | 进程级 |
| `battleCombatAppService` | `BattleCombatAppService` | `@Service` | 进程级 |
| `battleEntryAppService` | `BattleEntryAppService` | `@Service` | 进程级 |
| `battlePhaseAppService` | `BattlePhaseAppService` | `@Service` | 进程级 |

**playerId 反查路径共 12 处**（`enhancedBattleSessionManager.getBattleSession(...)`）：`:126, 145, 177, 221, 253, 279, 323, 355, 492, 530, 544`，另 `resolveBattleSession()` 经 `battleService.getUserBattle(userId)` 间接反查。

**design D3 假设的「8 个依赖按进程级 / 战斗级分流」不成立**：实测没有战斗级依赖，8 个全是 `@Service`/`@Component` 进程级 bean。这与用户「委托目标走 SpringBridgeModule」的字面要求一致（8 个 bean 经桥接注入），但与用户确认的「handler 与委托目标均为 `@BattleScope` 战斗级实例」解读存在张力——需要决策，见下节。

## 实施中发现、需决策的设计张力

**F-A（委托目标作用域）· 已定稿为方案 B**：8 个委托目标保持进程级 Spring bean，经 `SpringBridgeModule` 注入；`VirtualThreadBattleMessageHandler` 改为 `@BattleScope` 并构造注入本场 `BattleSession`，`resolveBattleSession(userId)` 直接返回本场 session，删除全部 12 处 `EnhancedBattleSessionManager.getBattleSession(...)` 反查。不把 8 个 AppService 改成 `@BattleScope`，避免波及它们的其它注入点；它们自身的反查与签名不在本 change 范围。

**F-B（peer 表）**：见 2.3，GS 表本 change 为空预留。

**F-C（装配链路）**：见 2.1，需补 `BattleProcessorInitializer` / `EnhancedBattleSessionManager` 两个文件。

以上三项均不改变「四层契约 + per-battle 路由 + 做干净无 switch」的方向，属于事实修正与范围补充；按 fluid workflow 回写 artifacts 后继续实施。

## 4.1 实施中新增的连带发现

- **F-D（handler 的消费者链）**：`VirtualThreadBattleMessageHandler` 的 Spring 注入点共 2 处——`VirtualThreadBattleMessageProcessor`（真实使用）与 `handler/AskEnterBattleHandler.java`（字段从未被调用，死代码）。另 7 个 `VirtualThreadBattleMessageHandler*Test` 用 `new ...()` 无参构造 + `ReflectionTestUtils.setField` 注入 mock。去掉 `@Component` 后这些点全部需要适配，故 4.1 连带把 processor 也改为 `@BattleScope`、删除 `BattleProcessorInitializer`（其唯一职责是把进程级 processor 广播给所有 session，已由 factory 的 per-battle 设置取代）、清理死字段、批量适配 7 个测试。
- **F-E（Dagger 约束）**：`SpringBridgeModule.provideEnhancedBattleSessionManager()` 原带 `@Nullable`，被 processor 的非空构造参数注入时 Dagger 编译期报 `[Dagger/Nullable]`。已去掉该 provider 的 `@Nullable`；字段 / setter 的 `@Nullable` 保留（描述 Spring 装配期可能尚未填充，战斗创建时已填充）。
- **F-F（测试 stub 归属）**：批量脚本删除 `enhancedBattleSessionManager.getBattleSession(101L)` stub 时，GoodsAbsorb / Reborn 两个测试报错（`No argument value was captured`）——该 stub 是 `BattleCommandExecutor` 取 session 所需，与 handler 反查无关。已恢复这两处；其余 5 个测试的同类 stub 确实不再被使用，保持删除。55 个定向测试全绿。

## 4.2 实施记录

- **实际 case 数为 22**（非 25+）。22 个独立 `*MessageHandler` 已建于 `battle/processor/handler/`，全部 `implements BattleMessageHandler`（该接口继承 `InBattleController`，故自动声明 controller 层），以 `@Inject` 构造注入本场 `VirtualThreadBattleMessageHandler`。旧 `handleXxx` 的 try/catch 错误日志改由 `BattleSession.processBattleMessage` 统一捕获记录（行为等价），业务级 warn / info 日志保留在对应 handler。
- **`@IntKey` 全部登记到 `@NormalGcMessages`**：`eMsgToSSFromGS_AskQuickBattleEnd_VALUE` 名称虽含 FromGS，但常量定义在 `GCToSS.MsgNum`，与其余 21 个同属 GC 表；故 4.3 无独立 GS 绑定，GS / 引导战表保持 `@Multibinds` 空预留。
- **出站回包工具落点修正**：`BattleMessageOutbound` 建于 `battle/processor/`（而非 design 初稿的 `battle/world/`），理由是它实现 `InBattleController`、属 controller 层出站协议适配，按 §4.1 映射 controller ≈ `battle/processor`。`broadcastHeroFreeStateSnapshot` 经全库核实为零调用死代码，不迁移、由 5.2 随旧 processor 删除。
- **编译期修正**：`AskMoveDir` 的 `getX()/getZ()` 返回 `float`，原代码先赋给 `double` 局部变量再装箱为 `Double`；直接传参会报 `float 无法转换为 Double`，已照抄原写法。
- **当前为中间态（有意为之）**：22 个绑定已进入 `BattleMessageRouter` 的 GC 表，但 `BattleSession` 仍走 `VirtualThreadBattleMessageProcessor` 的 switch（旧路径），router 尚未接线。两条路径在 5.1 / 5.2 切换，切换前系统行为不变，55 个定向测试全绿。394 主 + 206 测试源文件编译通过，Dagger 生成 22 个 `*_Factory`。

## 4.5 验证记录（重复整数键）

- **探针**：在 `BattleMessageRoutingModule` 临时增加 `@Binds @IntoMap @NormalGcMessages @IntKey(eMsgToGSToSSFromGC_AskStopMove_VALUE)` 的 `bindDuplicateProbe(AskAttackMessageHandler)`，与既有 `bindAskStopMove` 复用同一 key 16388。
- **结果**：`mvn -pl scene-server compile -DskipTests` **编译失败**（EXIT=1），Dagger 报
  `[Dagger/MapKeys] The same map key is bound more than once for @NormalGcMessages java.util.Map<Integer, BattleMessageHandler>`，
  并在错误信息中同时列出 `bindAskStopMove(...)` 与 `bindDuplicateProbe(...)` 两个绑定，以及
  `BattleMessageRouter(seed, gcNormalHandlers, ...)` ← `BattleComponent.battleMessageRouter()` 的完整注入链。
- **恢复**：移除探针后 `BUILD SUCCESS`（EXIT=0），`grep bindDuplicateProbe` 无残留。
- **结论**：A5 的「同一 (namespace, msgId) 唯一归属」由 **Dagger 编译期**强校验，比 spec 措辞的「装配期失败」更早、更强；不依赖运行时 `checkNoConflict`，也不会静默覆盖。
- **对测试的影响**：编译期失败无法由 JUnit 用例覆盖（构建失败时测试不会运行），故 7.1 中该 scenario 以本探针记录为准，不写伪单测。

## 4.6 验证记录（battleType 差异化）

- **实现**：`GuideBattleMessageRoutingModule`（`@Module`）登记 `@Binds @IntoMap @GuideGcMessages @IntKey(16540)` → `GuideStepCompGuideMessageHandler`；`BattleComponent` 的 `modules` 扩为 3 个。引导战覆盖 handler 委托同一 `service.handleGuideStepComp` 并加一条 DEBUG 日志，**业务语义不变**——当前覆盖项只用于验证差异化机制，具体引导战业务差异留后续 change。
- **跨 module 共存**：`BattleMessageRoutingModule` 的 `@Multibinds @GuideGcMessages`（空表声明）与 `GuideBattleMessageRoutingModule` 的 `@IntoMap @GuideGcMessages`（1 个元素）跨 module 共存，Dagger 编译通过并正确合并；无需删除 `@Multibinds`。
- **Dagger 生成物实证**：`guideGcMessagesMapOfIntegerAndBattleMessageHandlerProvider = MapFactory.<Integer, BattleMessageHandler>builder(1).put(16540, guideStepCompGuideMessageHandlerProvider).build()`；`BattleMessageRouter_Factory.create(seed, normalGcMap, emptyMap, guideGcMap, emptyMap)` —— router 拿到 4 张表，guide GC 表 1 项、GS 表为空。
- **测试**：新增 `BattleMessageRouterTest` 6 个用例（GUIDE1 / GUIDE2 命中覆盖、MATCH 命中通用、引导战未覆盖回落、未注册 `IllegalArgumentException`、GC/GS 歧义 `IllegalStateException`）。与既有 55 个合计 **61 个全绿**。未注册用例打印的 ERROR 日志是预期行为（A5 显式失败）。
- **注意**：`BattleMessageRouterTest` 用手工构造的 map 验证 router 逻辑；Dagger 图内绑定由上面的生成物实证单独确认，两者互补。

## 5.1 / 5.2 验证记录（消息链路收口）

- **改动**：`BattleSession.processBattleMessage()` 改为 `battleMessageRouter.route(...)` 单行委托（含 null 校验与 try/catch 门禁）；新增 `setBattleMessageRouter(...)`，由 `BattleSessionRuntimeFactory` 从 `BattleComponent.battleMessageRouter()` 装配。删除 `VirtualThreadBattleMessageProcessor.java`、`BattleComponent.battleMessageProcessor()` 出口、2 个旧 switch 路径测试（18 用例）；`BattleActorRuntimeTest` 3 个用例改接 `setBattleMessageRouter`（用真实 router + 注册自定义 msgId 的 lambda handler，保持 actor 驱动/内联执行语义）。
- **删除 processor 的依据**：其 switch（22 case）、22 个 `handleXxx`、5 个 `sendXxx`、零调用 `broadcastHeroFreeStateSnapshot` 已分别由 22 个 `*MessageHandler`、`BattleMessageRouter`、`BattleMessageOutbound` 承接；保留空壳即零调用死代码。全库 grep 确认删除后无残留引用。旧路径测试的 18 个用例覆盖由 7.1 为 22 个 handler 补语义回归，**不假装仍被覆盖**。
- **暴露并修复的 4.1 遗留缺口**：`BattleSessionRuntimeFactoryTest` 直接 `new factory` 不走 Spring，8 个进程级 `@Provides` 字段为 null；而 `battleMessageRouter()` 会经 `MapFactory.get` eager 创建 22 个 handler → service → 需要这些 bean，报 `Cannot return null from a non-@Nullable @Provides method`（`SpringBridgeModule_ProvideBattleServiceFactory`）。已加 `newFactory()` helper 模拟 9 个 setter 注入（8 个新 provider + `EnhancedBattleSessionManager`）。生产链路走 Spring，不受影响。
- **验证**：395 主 + 205 测试源文件编译通过；**62 个定向测试全绿**（router 6 / 7 个 handler 测试 32 / actor 5 / factory 3 / DI smoke 4 / 生命周期 4+3+1 / AnnotationProcessorOrder 1 / DuplicateBattle 1 等）；`openspec validate --strict` 通过。
- **未清理残留（明确留给 5.4）**：`BattleSession.BattleMessageProcessor` 接口、`battleMessageProcessor` 字段与 setter、`EnhancedBattleSessionManager` 同名字段与广播、`createStartedRuntime` 的 processor 入参、`BattleSeed.battleMessageProcessor` 字段。它们已不参与消息链路，删除需同步改多处构造签名，故按阶段边界留到 5.4 统一处理。

## 5.3 验证记录（入站解析表驱动）

- **调用链实证**：`CreateBattleHandler`（`CSToSS.CreateBattle`）→ `BattleMessageRoutingService.routeCreateBattleMessage` → `BattleMessageParser.extractUserIdFromMessage` → `BattleMessageService.handleCreateBattle`。即 parser **只处理 CreateBattle**，`extractBattleIdFromMessage` 全库零调用，原 switch 里 3 个 GC case 永不命中，`extractUserIdFromBattleMessage` / `extractBattleIdFromBattleMessage` 的「读前 8/16 字节」是占位实现。
- **收敛结果**：两张 `Map<Integer, Resolver>`（userId / battleId）表驱动；CreateBattle 保留真实 protobuf 解析，22 个 `GCToSS.MsgNum` 常量全部登记为统一 resolver（载荷不含 ID → null 属预期结果，battleId 经 `EnhancedBattleSessionManager.getUserBattleInfo(userId)` 反查）；未登记 msgId 由 `LOGGER.error` 改 `LOGGER.debug`。代码中已无 `switch` 关键字（仅 Javadoc 描述原实现），`LOGGER.error` 只剩 CreateBattle 解析异常的真实路径。
- **service 清理**：`BattleMessageRoutingService` 删除 2 个零调用字段（`enhancedBattleSessionManager`、`virtualThreadServerFramework`）及其 import；`routeCreateBattleMessage` 逻辑不变。
- **验证**：新增 `BattleMessageParserTest` 4 用例；395 主 + 206 测试源文件编译通过；**68 个定向测试全绿**；`openspec validate --strict` 通过。

## 5.4 验证记录（进程级 processor 残留清理）

- **删除清单**：`BattleSession.BattleMessageProcessor`（`@FunctionalInterface`）、`battleMessageProcessor` 字段、`setBattleMessageProcessor(...)`；`EnhancedBattleSessionManager` 同名字段、`setBattleMessageProcessor(...)` 及 `sessionRegistry.getBattleSessions().forEach(...)` 广播；`BattleSessionRuntimeFactory.createStartedRuntime` 的 `BattleMessageProcessor` 入参；`BattleSeed` 的 `battleMessageProcessor` 字段 / 构造参数 / getter / import / Javadoc。`BattleProcessorInitializer.java` 已于 4.1 删除。
- **签名收敛**：`BattleSeed` 构造 7 参 → 6 参（去掉 `battleMessageProcessor`）；`createStartedRuntime` 7 参 → 6 参。同步 6 处 `new BattleSeed(...)`（2 主 + 4 测试）、3 处 `createStartedRuntime(...)` 调用、`EnhancedBattleSessionManager.createBattleWithId` 调用点、2 处 `EnhancedBattleSessionManagerDuplicateBattleTest` 的 mockito `verify` 匹配参数。
- **验收**：全库 grep `BattleMessageProcessor|battleMessageProcessor|setBattleMessageProcessor` **零残留**；无进程级 processor 广播；无 `// removed` 式残留注释。395 主 + 206 测试源文件编译通过；**68 个定向测试全绿**；`openspec validate --strict` 通过。
- **6.1 / 6.2 的实质验收**已随前序任务达成（`BattleMessageRouter` 未注册显式失败 + 测试；`BattleMessageProcessor` 接口与 playerId 反查均已清除），其勾选在 6.x 阶段统一核销。

## 6.1~6.4 核销记录（2026-11-06）

- **6.1 发现并补齐一处实质缺口**：核销时对照 `specs/battle-message-routing/spec.md:29`（未登记错误信息「至少包含战斗标识、来源命名空间与 msgId」），发现 `BattleMessageRouter.route()` 的 detail 原仅含 `battleId` / `msgId`，缺来源命名空间。本轮补为 `namespaces=[GC,GS]`——未登记消息无法判定本该归属哪个命名空间，故列出已检索的全部来源命名空间以保证可定位、不误导。`BattleMessageRouterTest.unregisteredMsgIdFails` 由「仅断言抛异常」增强为断言 detail 含 `battleId` / `msgId` / `namespaces` 三项。日志实测：`Unregistered battle message: battleId=101 msgId=999999 namespaces=[GC,GS]`。主体行为（`LOGGER.error` + `throw IllegalArgumentException`，非 debug 静默丢弃）在 3.1 已落地。
- **6.2 精确复核**：全库（含 `src/test`）grep `BattleMessageProcessor|setBattleMessageProcessor|battleMessageProcessor` 零命中；`VirtualThreadBattleMessageHandler` 内 `EnhancedBattleSessionManager` / `getBattleSession` 零命中。`resolveBattleSession(userId)` 保留但语义已变：校验后 `return battleSession`（本场实例，`:155`）；其中 `battleService.getUserBattle(userId)` 仅作「玩家是否在战斗中」的 `BattleInfo` 校验，非跨战斗 session 反查，按 4.1「33 方法语义不变」刻意保留，不算残留。全库注释形态 grep 仅命中 `SightSystem.java:90` 一条与本 change 无关的存量历史注释，无本次删除留下的 `// removed` 式残留。
- **6.3 定稿如实分层**：design Open Questions 三项补实施定稿、六项已定稿逐项核对；明确标注「渐进填充」与任务 1.4（`implements` 补齐，尤其 `BattleSeed` 的 pojo 声明）仍未完成，未写成「已完成」。
- **6.4 核对**：`proposal.md:40` 已含「纯重构、不涉及 C++ 语义，不适用 SceneServerAnalysis 回写，归档说明中注明」，与 Impact 的 A6 条目一致；归档时再次注明。
- **验证**：68 个定向测试全绿（含增强后的 `BattleMessageRouterTest` 6 用例）；`openspec validate --strict` 通过。

## 1.4 与 7.x 验证记录（2026-11-06，收尾）

- **1.4 唯一实质缺口**：`BattleSeed` 未声明层次，本轮补 `implements InBattlePojo`（含中文类级 Javadoc）。`BattleInboundMessage` 全库 Glob 零结果、无调用点，按「不留零调用代码」不新建；design D4 表格与 `layer-class-mapping.md` 已同步修正（移除 5.2 已删除的 `VirtualThreadBattleMessageProcessor`、把不存在的 `BattleInboundMessage` 标为不新建）。
- **7.1 新增 36 个用例**：`BattleMessageHandlerDispatchTest` 22 个参数化用例（每个 msgId 验证 protobuf 解析 → 委托到正确 service 方法；`MoveDir` / `MoveTar` 构造带嵌套字段的合法载荷，其余用空载荷；`AskEnterBattle` / `AskMoveDir` 的返回值用 mock 兜底）；`BattleLayerContractTest` 6 用例（反射静态检查恰好一个层次契约、controller 唯一声明、契约为空标记且无全局反查、pojo 不反向依赖、controller 不持有状态容器 / service 无 playerId 反查、两场战斗 pojo 状态隔离）；`BattleMessageRouterTest` 6 → 8 用例。
- **实施中修的坑**：`verify(...).handle(any(), any(), any(), any())` 中 `any()` 对 `long` / `int` 基本类型返回 null，触发 NPE 并污染 Mockito matcher 栈，连带 2 个既有测试报 `UnfinishedVerificationException` / `InvalidUseOfMatchersException`。改用 `anyLong()` / `anyInt()` 后恢复全绿。
- **7.2 / 7.3 命令实证修正**：原列的 2 个 `VirtualThreadBattleMessageProcessor*Test` 已在 5.2 删除（MISSING），替换为 `BattleMessageHandlerDispatchTest` / `BattleMessageParserTest`；「8 个 handler 测试」实测为 7 个，已修正。
- **验证**：395 主 + 208 测试源文件编译通过；**109 个定向测试全绿**；`mvn -pl scene-server -am clean install -DskipTests` 三模块 BUILD SUCCESS；`openspec validate --strict` 通过；40 个新增/改动 Java 文件无 BOM / 全 UTF-8 / 全 CRLF；A1-A9 静态复核无违规。
- **文档**：本 change 为纯重构、不涉及 C++ 语义，按 `移植文档沉淀规则.md` 第 4 节不适用 `SceneServerAnalysis` 回写（6.4 已核对），归档说明中注明。

