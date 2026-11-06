## Context

battle 内消息处理是两段式链路：

1. **进程级 Spring 入口**：`BattleMessageRoutingService` / `ReportGCMsgHandler` 等经 `BattleMessageParser` 提取 userId / battleId，由 `EnhancedBattleSessionManager` 按 battleId 定位战斗，投递到 `BattleSession.submitMessage` → `BattleInbox`。
2. **战斗内 actor 分发**：每场战斗的单虚拟线程从 `BattleInbox` 取消息，`BattleSession.processBattleMessage()`（`BattleSession.java:843`）调用内部接口 `BattleMessageProcessor.process(playerId, msgId, bytes, ctx)`（`BattleSession.java:112-114`），落到 `VirtualThreadBattleMessageProcessor.process()` 的 25+ `case` 大 switch（`VirtualThreadBattleMessageProcessor.java:44-91`）。

三个 switch 分散在两处：`VirtualThreadBattleMessageProcessor` 的分发 switch，以及 `BattleMessageParser` 的 `extractUserIdFromMessage` / `extractBattleIdFromMessage`（各只覆盖 3~4 个 msgId，未命中仅记日志或返回 null）。`VirtualThreadBattleMessageProcessor` 一个类里还混着约 20 个 protobuf 反序列化 `handleXxx` 与 6 个回包 `sendXxx`，共 404 行。

基线核实（`baseline-findings.md`）实测修正：该 switch 共 **22 个 case**（非 25+），**全部**来自 `GCToSS.MsgNum`；`VirtualThreadBattleMessageHandler` 内共 **12 处** `EnhancedBattleSessionManager` 按 playerId 反查战斗。

**战斗内 DI 现状（Dagger 2，非 Spring）**：`BattleRootComponent`（`@Singleton`，`SpringBridgeModule`，进程级）→ `BattleComponent`（`@BattleScope`，`@Subcomponent`，`BattleSessionModule`，每场战斗一份）→ `create(@BindsInstance BattleSeed)`。`BattleSessionModule.provideBattleSession()` 只装配 `BattleSession` 一个出口；40+ 战斗级 service 由 `BattleAssembler` 手动 `new`；`BattleSessionRuntimeFactory.createStartedRuntime()` 还有第三处 setter 装配（`setFinishRules` / `setMoveRejectStateSyncService` / `setMovementAppService` 等），`configureSession()` 再把 `battleMessageProcessor` 设进 session。

**改动面实测**：`VirtualThreadBattleMessageHandler` 是 Spring `@Component("virtualThreadBattleMessageHandler")` **进程级单例**，617 行 / 8 个 `@Autowired` / 33 个 public 方法，`handleXxx(playerId, ...)` 内部按 playerId 反查战斗状态。现有 switch 混用了 `GCToSS.MsgNum.*` 与 `GSToSS.MsgNum.*`（如 `eMsgToSSFromGS_AskQuickBattleEnd_VALUE`），两个命名空间的 msgId 数值段可能重叠。`BattleInfo.BattleType` 有 FREE / ROOM / MATCH / GUIDE1 / GUIDE2 五种，当前仅 `GUIDE1` 在 `BattleSessionModule.java:51` 走 `GuideBattleSession` 特化。

已归档 `2026-11-05-refactor-battle-object-graph-composition` 明确「战斗根对象保留消息路由、线程门禁与生命周期编排，不再承担装配职责」；`2026-11-06-refine-battle-context-contracts` 完成 9 组窄接口收窄。本 change 接着该线推进，不推翻既有结论。

**用户已拍板的四项决策**（本轮）：① 本 change 就做干净，不留过渡态；② `BattleMessageParser` 两个 switch 一并纳入收敛；③ 25+ handler 全迁、按 battleType 差异化 handler 集合、薄 handler 的委托目标走 `SpringBridgeModule`；④ 新建四个层次契约标记接口，战斗内类按所属层次实现，接口当前为空、后续渐进填充。

## Goals / Non-Goals

**Goals:**

- 建立战斗内 controller / service / dao / pojo 四层契约（四个标记接口 + 层次声明 + 单向依赖），本 change 触及的战斗内类全部补齐层次声明。
- 在 `BattleComponent`（`@BattleScope`）内建立 per-battle 消息路由注册表，按 `(peer, msgId)` 唯一绑定处理器；按 battleType 选择差异化 handler 集合。
- 三个 switch 全部收敛，25+ 个 case 全迁；新增消息只需新增一个绑定，不改分发函数（OCP）。
- **做干净**：`VirtualThreadBattleMessageHandler` 及其依赖全部 per-battle 化，消除按 playerId 反查；不留「handler 仍进程级」的过渡态。
- 未注册 msgId 与重复绑定 SHALL 显式失败并可定位（A5）。
- 职责拆分：入站解析 / 分发 / 反序列化 / 回包各自独立；`BattleSession` 只保留门禁与单行委托（A1）。
- 保持全部消息语义、协议、数值、线格式、ID 分配与 C++ 对齐结论不变。

**Non-Goals:**

- 不改 `GameObject` → `GameUnit` → `Hero` / `NPC` 继承体系（Change 3 贫血 POJO，pojo 层）。
- 不引入内存状态仓储 / 变更入口收口（Change 2，dao 层），不引入持久化 DAO。
- 不重构 `BattleAssembler` 手动装配的 40+ 战斗级 service（仅把它们作为委托目标接入图）。
- 进程级 Spring 入口（`service/BattleMessageRoutingService.java`、`util/BattleMessageParser.java`）不纳入战斗内四层契约，只做解析收敛。
- 不引入新虚拟线程、不改 Nacos / 线格式 / 外部源码只读约束；不引入 feature flag 或兼容桥接。

## Decisions

### D1 · 用 Dagger `@IntoMap` + `@IntKey` multibinding 建注册表，按 peer 分表

新增 `BattleMessageRoutingModule`（`@Module`），为每个 msgId 声明一个 `@Provides @IntoMap @IntKey(msgId)` 绑定；`BattleMessageRouter` 构造注入 `Map<Integer, BattleMessageHandler>` 并做查表分发。

**为什么按 peer 分表**：A5 要求 `(namespace, msgId)` 唯一归属。基线核实（`baseline-findings.md` 2.3）修正了初稿的事实假设：现有 22 个 case **全部**来自 `GCToSS.MsgNum`，不存在 `GSToSS` case；`eMsgToSSFromGS_AskQuickBattleEnd` 名称含 `FromGS` 但常量定义在 `GCToSS.MsgNum`。因此**本 change 只有 GC 表有实际绑定，GS 表为空预留**。保留 namespace 维度仍必要：进程级 `message-peer-routing` spec 已记录 16387 在 `GCToSS` / `GSToSS` 间重叠，且 GS 来源消息未来可能进入 battle。方案用 **4 个独立** Dagger `@Qualifier`（`@NormalGcMessages` / `@NormalGsMessages` / `@GuideGcMessages` / `@GuideGsMessages`）分出 4 张 `@IntKey` map，路由时按 battleType 与 peer 选定表再按 msgId 查。**实施修正**：初稿为「两个维度叠加 qualifier」，但 Dagger 编译期明确禁止单个依赖请求使用多个 `@Qualifier`（`A single dependency request may not use more than one @Qualifier`），故改为一张表一个 qualifier。

**备选与否决理由**：

| 备选 | 否决理由 |
|---|---|
| 复用 `common` 的 `MessageHandlerManager` + Spring 扫描 | 进程级、按 serverType 扫描，无法表达 per-battle 状态，也不能按 battleType 差异化；用户已明确排除 |
| 复合 `@MapKey(peer, msgId)` 单表 | Dagger 复杂 map key 需 `@AutoAnnotation`（来自 auto-value），项目未引入该依赖，不值得为本 change 增加 |
| 手写 `Map` + 在 `BattleAssembler` 里逐个 `put` | 注册与装配分离；重复 key 只能运行时发现；新增消息仍要改装配器，OCP 未彻底解决 |
| **Dagger multibinding（选中）** | 重复 `@IntKey` 在同一 map 内**编译期即失败**，强于运行时 `checkNoConflict`；声明式注册；与既有编译期对象图一致，不新增依赖。**4.5 已以重复键探针实测**（`[Dagger/MapKeys] The same map key is bound more than once`），结论由推断升级为实证 |

### D2 · 路由表绑定在 `@BattleScope`，不是进程级

`BattleComponent` 的 `modules` 增加 `BattleMessageRoutingModule`；`BattleMessageRouter` 带 `@BattleScope`，每场战斗一份，跨战斗不共享。消息仍先由进程级入口按 battleId 定位战斗，再进入该战斗的路由表——两段串联，归属唯一，不产生 A5 歧义。

per-battle 的实质价值由本 change 直接兑现（非仅扩展点）：handler 与 `VirtualThreadBattleMessageHandler` 均注入本场战斗对象，消除 playerId 反查；引导战按 battleType 注册差异化 handler 集合（D7）。

### D3 · 本 change 做干净：handler 全部 per-battle 化，消除 playerId 反查

不采用「25+ 薄 handler 委托进程级 Spring bean」的过渡态。做法：

1. `VirtualThreadBattleMessageHandler` 去掉 `@Component`，改为 `@BattleScope` 战斗级组件；其 8 个 `@Autowired` 依赖**实测全部为 Spring 进程级 bean**（`BattleService` / `EnhancedBattleSessionManager` / `BattleGoodsService` / `BattleRecoveryAppService` / `BattleSpecialActionAppService` / `BattleCombatAppService` / `BattleEntryAppService` / `BattlePhaseAppService`，均标注 `@Service` 或 `@Component`），不存在战斗级依赖可分流。**按 F-A 定稿（方案 B）**：这些依赖保持进程级 Spring bean，经 `SpringBridgeModule` 的 `@Provides` 注入；handler 构造注入本场 `BattleSession`，`resolveBattleSession(userId)` 直接返回本场 session（保留 userId 归属校验），12 处反查全部删除。8 个 AppService 不改成 `@BattleScope`，其自身反查与签名不在本 change 改造范围。
2. 删除 `EnhancedBattleSessionManager.getUserBattleInfo(playerId)` 之类的反查路径：组件已持有本场 `BattleSession` / 窄接口，直接访问本场状态。
3. 33 个 public 方法按职责归属保留为战斗级 `InBattleService` 类（先整体迁入一个战斗级类，不强行拆分；后续 change 再按 SRP 细分），**22 个**薄 `InBattleController` handler 只做反序列化 + 单行委托（4.2 已落地，经 `@Binds @IntoMap @IntKey` 登记）。
4. `VirtualThreadBattleMessageProcessor` 退化为「按 battleId 定位 → 取本场 router → 查表」，其 `handleXxx` / `sendXxx` 分别迁入 handler 与出站工具。

**验收口径**：改造后 `battle/` 包内的消息处理链路上不再出现「按 playerId 反查其它战斗」；每个 handler 与其委托目标都是本场战斗实例。这是本 change 的完成条件之一，不得以「后续 change 再下沉」收尾。

### D4 · 四层契约标记接口

新增四个空标记接口，落点 `battle/layer/`：

| 接口 | 目标包 / 文件 | 职责（类级 Javadoc 说明） |
|---|---|---|
| `InBattleController` | `battle/layer/InBattleController.java` | 标识战斗内入站消息入口 / 分发 / 协议适配类 |
| `InBattleService` | `battle/layer/InBattleService.java` | 标识战斗内非 tick 业务编排类 |
| `InBattleDao` | `battle/layer/InBattleDao.java` | 标识战斗内状态访问 / 仓储类 |
| `InBattlePojo` | `battle/layer/InBattlePojo.java` | 标识战斗内纯数据载体类 |

- **四个接口当前均为空**（无方法声明），仅作标记；按用户要求，重构完成后再按各层实际需要往接口里补充方法。空接口符合 ISP：不强迫任何类实现它用不到的方法。
- **落点理由**：`battle/layer/` 是新增的「层次契约」包，承接的是跨层元数据而非业务类。对照 `.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节，它属于「无法归类时先补一层独立契约」；同节 `model / world / system / service / facade` 是**类的落点**，本包是**契约的落点**，两者不冲突但需在规则文档中显式映射（见 Risks）。
- **层次 → 类映射（渐进，本 change 触及的先 implements）**：

| 层 | 本 change `implements` 的类 | 后续 change 覆盖 |
|---|---|---|
| controller | `BattleMessageRouter`、`BattleMessageOutbound`、22 个 `*MessageHandler` + 1 个引导战覆盖 handler（均经 `BattleMessageHandler` 继承 `InBattleController`） | — |
| service | 改造后的战斗级 `VirtualThreadBattleMessageHandler`（或其拆分类） | 各 `*AppService` / `*Service` / `*System`（Change 2 及后续） |
| dao | 本 change 不触及（接口先建好） | `UnitRegistry` / `PlayerRegistry` / 状态仓储（Change 2） |
| pojo | `BattleSeed`（已 `implements InBattlePojo`）；`BattleInboundMessage` 经核实不存在且无调用点，按「不留零调用代码」不新建 | `BattleInfo` / `BattleUserInfo` / `GameObject` 继承体系（Change 3） |

- **1.4 已核销（任务 1.4）**：`BattleSeed` 补 `implements InBattlePojo`；22 个通用 handler + 1 个引导战覆盖 handler 经 `BattleMessageHandler extends InBattleController` 声明 controller 层；`BattleMessageRouter` / `BattleMessageOutbound` 直接 `implements InBattleController`；`VirtualThreadBattleMessageHandler` 实现 `InBattleService`。进程级 Spring 入口（`BattleMessageParser` / `BattleMessageRoutingService`）与装配元数据（`BattleComponent` / 各 module / qualifier）按边界个案不纳入。`VirtualThreadBattleMessageProcessor` 已在 5.2 删除，不再列为待实现类。`BattleLayerContractTest` 用反射静态固化「恰好一个层次契约」与单向依赖。

- **规则文档同步**：`.codebuddy/rules/BattleSession拆分开发规则.md` 第 4 节只有 `model / world / system / service / facade`，需新增「四层契约」小节并给出「四层 → 现有目录」映射（controller ≈ `battle/processor` + `battle/handler`；service ≈ `battle/system/*Service` + `*AppService` + `battle/world/*Service`；dao ≈ `battle/world/*Registry` + Change 2 仓储；pojo ≈ `battle/model` + `gameobject/`），并挂到既有执行点（`openspec/config.yaml` design rules、`change-review.js` 的 architecture-principles 维度、`architecture-reviewer.md` 检查表）。否则评审仍按旧词汇判违规——这正是本仓库「规范文档不挂执行点即失效」的既有教训。

### D5 · 三处装配共存与委托路径（SpringBridgeModule）

- `BattleSessionModule.provideBattleSession()` **不变**，仍只装配根对象。
- `BattleAssembler` 手动 `new` 的 40+ service **不动**，作为战斗级委托目标复用。
- **委托目标走 `SpringBridgeModule`**：薄 handler 及其委托的战斗级组件所需的**进程级依赖**由 `SpringBridgeModule` 增加对应 `@Provides` 暴露给 Dagger 图；**战斗级依赖**由 `@BattleScope` 组件提供。不新增第二套单例入口（A2），不在 static 上下文反向取容器 bean。
- `BattleSessionRuntimeFactory`：由 `battleComponentFactory.create(seed).battleMessageRouter()` 取本场路由，替换 `configureSession()` 里的 `setBattleMessageProcessor(...)`；`BattleSeed` 的 `battleMessageProcessor` 字段移除（构造签名变化见 Risks）。
- **基线核实补充的装配链路**（`baseline-findings.md` 2.1）：`BattleProcessorInitializer.java:24` 在 Spring 装配期调 `EnhancedBattleSessionManager.setBattleMessageProcessor(...)`，后者（`:506-509`）广播给所有已存在的 session。本 change SHALL 一并改造这两个文件，改为从对应战斗的 `BattleComponent` 取 router，删除进程级 processor 广播；`BattleSession.java:366` 的 standalone 构造器与 3 处测试 lambda 也需同步。
- **4.1 实施连带（已落地）**：`VirtualThreadBattleMessageProcessor` 一并改为 `@BattleScope`——它是 handler 的唯一消费者，若保持进程级单例则 Spring 找不到已非 bean 的 handler，且无法持有本场实例；由 `BattleComponent.battleMessageProcessor()` 暴露，并在 `BattleSessionRuntimeFactory.createStartedRuntime()` 设进本场 session。`battle/config/BattleProcessorInitializer.java` 已删除（进程级 processor 广播被取代）；`handler/AskEnterBattleHandler.java` 中从未被调用的 handler 字段一并清理。7 个 `VirtualThreadBattleMessageHandler*Test` 以「8 参构造 + `ReflectionTestUtils.setField`」适配。handler 构造器为「本场 `BattleSession` + 7 个进程级 bean」，`EnhancedBattleSessionManager` 随 12 处反查删除不再进入 handler（仍由桥接模块提供给 processor）。`EnhancedBattleSessionManager.setBattleMessageProcessor` 广播方法与 `createStartedRuntime` 的 processor 入参暂留，由任务 5.4 收尾清理。
- `BattleMessageParser` 的两个 switch 属**进程级入口**（`scene-server/service/` + `util/`），不在 `BattleComponent` 图内，但按用户决策**一并纳入本 change**收敛为按 msgId 表驱动的统一入站解析契约。

### D5.1 · 5.1 / 5.2 实施决定（消息链路收口）

- **5.1**：`BattleSession` 新增 `battleMessageRouter` 字段与 `setBattleMessageRouter(...)`，`processBattleMessage()` 收口为「null 校验 + try/catch 门禁 + `route(...)` 单行委托」；`BattleSessionRuntimeFactory` 从 `BattleComponent.battleMessageRouter()` 装配。中间态结束——`BattleSession` 不再经过旧 switch。
- **5.2 删除而非保留空适配层**：核实 `VirtualThreadBattleMessageProcessor` 的 switch / 22 个 `handleXxx` / 5 个 `sendXxx` / 1 个零调用 `broadcastHeroFreeStateSnapshot` 已分别由 22 个 `*MessageHandler`、`BattleMessageRouter`、`BattleMessageOutbound` 取代；保留一个只做转发的空壳会成为零调用死代码，故按项目原则删除文件与 `BattleComponent.battleMessageProcessor()` 出口。2 个只测旧 switch 的测试文件（18 用例）随之删除，其覆盖由任务 7.1 为 22 个 handler 补语义回归。
- **5.4 已清理上述全部残留**：`BattleSession.BattleMessageProcessor` 内部接口、`battleMessageProcessor` 字段与 `setBattleMessageProcessor(...)`、`EnhancedBattleSessionManager` 同名字段与广播 setter、`createStartedRuntime` 的 processor 入参、`BattleSeed.battleMessageProcessor` 字段（含构造参数与 getter）均已删除；`BattleSeed` 构造由 7 参收敛为 6 参，同步 6 处 `new BattleSeed`、3 处 `createStartedRuntime` 调用与 2 处 mockito `verify`。全库 grep 零残留，进程级 processor 广播链路彻底移除。
- **测试装配缺口（4.1 引入，本轮修复）**：`BattleSessionRuntimeFactoryTest` 直接 `new factory` 不走 Spring，8 个进程级 provider 未填充，导致 `battleMessageRouter()` eager 创建 22 个 handler 时 NPE。已在测试中加 `newFactory()` helper 模拟 9 个 setter 注入。
- **5.3 入站解析契约**：基线核实 `BattleMessageParser` 只被 `CreateBattleHandler → BattleMessageRoutingService` 用于 CreateBattle，`extractBattleIdFromMessage` 零调用，3 个 GC case 与「读载荷前 8/16 字节」是永不命中的占位实现。故按真实用途收敛为两张 `Map<Integer, Resolver>` 表：CreateBattle 真实 protobuf 解析，22 个战斗内 GC 消息统一登记（载荷不含 ID、battleId 按 userId 反查），未登记改 debug 不刷 error。两个 switch 消失，`service/BattleMessageRoutingService` 清理 2 个零调用字段。该 parser 属进程级入口，**不进战斗对象图、不纳入四层契约**。

### D6 · 未注册 / 冲突 / 与进程级表的关系

- 未注册 msgId：记录并抛出可定位信息（含 battleId、peer、msgId），替换现有 `default -> LOGGER.debug` 静默丢弃。
- 重复注册：Dagger 编译期失败（D1）。
- 与 `message-peer-routing` 的关系：进程级表按 `(peer, msgId)` 登记服务间 / GC 消息，battle 内表按同一维度登记战斗内消息；一条消息先按 battleId 定位战斗、再按 msgId 定位 handler，归属唯一，不构成 A2 的「两套单例入口」。

### D7 · 按 battleType 差异化 handler 集合

`BattleType` 有 5 种，当前仅 `GUIDE1` 需要特化。方案：

- 4 张 `@IntKey` map 各由 D1 的一个独立 qualifier 限定（Dagger 禁止单依赖叠加多个 qualifier，故不采用维度组合写法；每张表内 key 唯一，编译期校验保留）。
- 新增 `GuideBattleMessageRoutingModule`，只登记引导战专属 / 覆盖的 handler；通用 handler 不重复登记。
- `BattleMessageRouter` 按 `(battleType, peer, msgId)` 三级查表：引导战表命中则用之，未命中回落通用表。回落判定集中在 router 一处，靠表查找而非 switch。
- **OCP**：新增 battleType = 新增一张表 + 一个 module，不改分发函数；新增消息 = 新增一个绑定。
- **4.6 已落地并实证**：`GuideBattleMessageRoutingModule` 已安装到 `BattleComponent`（第 3 个 module），以 `AskGuideStepComp`(16540) 作可观测覆盖；Dagger 生成物确认 `@GuideGcMessages` 表为 `MapFactory.builder(1).put(16540, ...)` 并注入 router。`BattleMessageRouterTest` 6 个用例验证差异化、回落与 A5 行为，61 个定向测试全绿。当前覆盖项仅作机制验证，引导战专属业务差异由后续 change 填充。
- **Trade-off**：回落引入一次运行时判定，但集中且可测；相比「给每个 handler 打 battleType 标签后过滤」，本方案保留编译期 key 唯一性，且不把 battleType 分支散进每个 handler。

## Risks / Trade-offs

- **[617 行 handler 下沉改动面大]** → 先整体迁入一个 `@BattleScope` 组件（保留 33 个方法签名与语义），再按 1.2 映射表逐个切委托；每步跑 `VirtualThreadBattleMessageHandler*Test` 定向回归，不做一次性重写。
- **[8 个 `@Autowired` 依赖作用域分类可能出错]** → 实施前按 2.4 输出分类清单，逐个确认「进程级 / 战斗级」；误分类会导致跨战斗状态串扰，用 `BattleDiSmokeTest` 与跨战斗隔离测试兜底。
- **[四层词汇与 `BattleSession拆分开发规则.md` 冲突]** → 按 D4 同步修订规则文档并挂执行点；不修订则该规范成为孤岛，且 change-review 会按旧落点判违规。
- **[「做干净」与「委托目标走 SpringBridgeModule」的解读]** → F-A 已按方案 B 定稿：handler 改为 `@BattleScope`、构造注入本场 `BattleSession`、删除 12 处 playerId 反查；8 个委托目标保持进程级 Spring bean 经 `SpringBridgeModule` 注入。风险点转为「12 处反查是否替换干净」，用全库 grep 核实 + 定向测试兜底。
- **[25+ 个 handler 类使文件数上升]** → 每类控制在约 30 行内，SRP 与 OCP 收益大于文件数成本。
- **[按 peer × battleType 分 4 张表，维度增加]** → 维度固定（peer 2 类、battleType 2 类），新增维度仍靠加表 + 加 module，不改分发函数；回落逻辑单点可测。
- **[`BattleSeed` 构造签名变化影响单测]** → 已归档对象图 change 记录现有约 203 处 `new BattleSession(...)` / 74 个测试文件；本 change 移除 `battleMessageProcessor` 字段前须先全库核实 `new BattleSeed(...)` 调用点，并在测试侧统一入口收口，不以兼容桥接绕过。
- **[消息语义回归]** → 25+ 个 msgId 逐一建立「旧 case → 新 handler」映射表，逐个补定向测试；不改协议 / 数值 / 线格式。
- **[Dagger 注解处理器与现有编译链]** → `scene-server/pom.xml` 的 `annotationProcessorPaths` 已登记 Dagger，本 change 只增加 module，不新增依赖。

## Migration Plan

1. 建四个层次契约接口与「层 → 类」映射表；同步修订 `BattleSession拆分开发规则.md` 并挂执行点。
2. 建 `BattleMessageRoutingModule`、`BattleMessageHandler`、`BattleMessageRouter`、peer / battleType qualifier，挂到 `BattleComponent`；`SpringBridgeModule` 补齐进程级依赖 provider。
3. 把 `VirtualThreadBattleMessageHandler` 改为 `@BattleScope` 战斗级组件，删除 playerId 反查，逐方法接入本场依赖。
4. 按 1.2 映射表把 25+ 个 `case` 全迁为 handler（GC + GS），拆出回包工具，建 `GuideBattleMessageRoutingModule` 与差异化表。
5. 切换 `BattleSession.processBattleMessage()` 到 router；收敛 `BattleMessageParser` 两个 switch；清理 `BattleSeed` / `BattleSessionRuntimeFactory` 旧装配。
6. 本 change 触及的战斗内类补齐 `implements` 对应层次接口；删除旧 switch、`BattleMessageProcessor` 内部接口与反查路径，补映射表与定向测试。

不做灰度开关；切换与清理在同一批提交内完成，回滚手段为本地 `git revert`（提交不 push）。

## Open Questions

**已定稿（本轮用户拍板）**：① 本 change 做干净，不留过渡态；② `BattleMessageParser` 两个 switch 一并收敛；③ 25+ handler 全迁、按 battleType 差异化 handler 集合、委托目标走 `SpringBridgeModule`；④ 新建四个空标记接口，渐进填充；⑤ `BattleSeed.battleMessageProcessor` 字段移除（由图提供 router）；⑥ **F-A 委托目标作用域按方案 B**：8 个 AppService 保持进程级 Spring bean 经 `SpringBridgeModule` 注入，handler 改 `@BattleScope` 并注入本场 `BattleSession` 以消除反查。

**原「待实施前确认」三项 · 实施定稿（任务 6.3 核销）**：

1. **33 个 public 方法的承载** → 定稿为「先整体迁入一个 `@BattleScope` 战斗级 `InBattleService` 类」。实际落地：`VirtualThreadBattleMessageHandler` 改 `@BattleScope` + `implements InBattleService`，33 个方法签名与语义保持不变，本 change 不按职责拆分。与建议一致，拆分留后续 change 以降低回归风险。
2. **pojo 层与战斗根对象的边界个案** → 判定按 `layer-class-mapping.md` 第 45-50 行定稿：`BattleSeed` 判为 pojo 层、`GuideBattleSession` 属战斗根对象（facade）不单独声明层次、进程级入口与装配元数据不纳入四层契约。**后续落地（任务 1.4）**：`BattleSeed` 已补 `implements InBattlePojo`；`BattleInboundMessage` 全库核实不存在、无调用点，按「不留零调用代码」不新建。6.3 核销时该项尚属 1.4 未完成，此处按最终状态更新。
3. **规则文档修订范围** → 定稿为四处：`.codebuddy/rules/BattleSession拆分开发规则.md` 新增 §4.1 四层契约与「四层 → 目录」映射，三处执行点（`openspec/config.yaml` design rules、`.codebuddy/workflows/change-review.js`、`.codebuddy/agents/architecture-reviewer.md`）同步引用。已由任务 1.3 落地并勾选。

**「已定稿」六项落地核对（任务 6.3）**：① 做干净无过渡态——handler 与 processor 均 `@BattleScope`、无 playerId→session 反查、无进程级 processor 广播（5.4 清零），达成；② `BattleMessageParser` 两处 switch 收敛为表驱动（5.3），达成；③ 22 个 case 全迁 + `GuideBattleMessageRoutingModule` 差异化 + 8 个委托目标经 `SpringBridgeModule` 注入（4.1 / 4.2 / 4.6），达成；④ 四个空标记接口已建（1.1），`implements` 补齐由任务 1.4 完成（6.3 核销时尚未完成，此处按最终状态更新），达成；⑤ `BattleSeed.battleMessageProcessor` 字段移除、构造 7 参 → 6 参（5.4），达成；⑥ F-A 方案 B（4.1），达成。

（F-A 已定稿为方案 B，见上方「已定稿」第 ⑥ 项与 `baseline-findings.md`，不再列为待确认。）

## Architecture Principles Compliance

对照 `openspec/architecture-principles.md` 检查表逐条：

| # | 检查项 | 判定 |
|---|---|---|
| 1 | SRP · 类 / 方法只做一件事 | **触及并满足**：404 行 processor 拆为「投递 / 分发 / 反序列化 / 回包」；四层契约划清职责；25+ 薄 handler 各只做一件事 |
| 2 | OCP · 扩展而非修改 | **触及并满足**：新增消息 = 新增一个 `@IntoMap` 绑定；新增 battleType = 新增一张表 + 一个 module；均不改分发函数与三个 switch |
| 3 | LSP · 子类可安全替换父类 | 不适用：不涉及继承体系变更（`GuideBattleSession` 行为不变） |
| 4 | DIP · 依赖抽象 | **触及并满足**：handler 依赖 `BattleMessageHandler` 契约与 `BattleUnitContext` 窄接口；进程级依赖经 `SpringBridgeModule`、战斗级经 `@BattleScope` 注入，不新增对 `BattleSession` 具体类的反向引用 |
| 5 | ISP · 接口精简 | **触及并满足**：四个层次契约为空标记接口，不强迫类实现用不到的方法；`BattleMessageHandler` 单方法契约；沿用已收窄的 9 组窄接口，不扩张聚合契约 |
| 6 | LoD · 最少知道 | **触及并满足**：删除 `EnhancedBattleSessionManager` 按 playerId 反查战斗状态的穿透路径；handler 只与本场战斗的直接依赖交互 |
| 7 | CARP · 组合优于继承 | 不适用：不新增继承层次；路由表与层次契约均用组合 / 实现接口 |
| 8 | A1 · `BattleSession` 只门禁 + 单行委托 | **触及并满足**：`processBattleMessage()` 仅参数校验、线程门禁、`router.route(...)` 单行委托；不新增业务状态容器 / 算法 / 长链路分支 |
| 9 | A2 · 无 `static INSTANCE` / `getInstance()` | **满足**：不引入手写单例；进程级 bean 仍由 Spring 持有，战斗级实例由 `@BattleScope` 持有；层次契约不提供全局反查入口 |
| 10 | A3 · 虚拟线程走 `VirtualExecutors` | 不适用：不新建虚拟线程；沿用每战斗既有 actor 线程 |
| 11 | A4 · Nacos 无本地兜底 | 不适用：不触碰服务发现 |
| 12 | A5 · 路由按 `(namespace, msgId)` 唯一归属、歧义报错 | **触及并满足**：按 peer 分表 + `@IntKey` 编译期唯一性；未注册显式失败，替换静默 `LOGGER.debug`；battleType 维度不改变归属唯一性 |
| 13 | A6 · 完整复刻 C++ 语义、不照抄死代码 | **满足**：纯 Java 架构重构，不改战斗语义 / 数值 / C++ 对齐结论；不新增无调用点代码 |
| 14 | A7 · GUID 与客户端实体标识一致 | 不适用：不触碰 ID 分配 |
| 15 | A8 · 线格式不混用、不升级 | 不适用：两种线格式与 proto 解析方式均不变，`handleXxx` 的 `parseFrom` 逻辑原样迁移 |
| 16 | A9 · 外部源码只读 | 不适用：不改 `cpp_lastwar` / `unity_lastwar`；本 change 不引用 C++ 行号作为结论 |

**文档**：按 `.codebuddy/rules/移植文档沉淀规则.md` 第 4 节，纯重构、不涉及 C++ 语义，不适用 `SceneServerAnalysis` 回写，归档说明中注明。
