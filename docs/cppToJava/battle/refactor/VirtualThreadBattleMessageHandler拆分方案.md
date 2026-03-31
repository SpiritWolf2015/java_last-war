## `VirtualThreadBattleMessageHandler` 拆分方案

### 背景
当前 `scene-server` 的战斗接入链路已经形成如下闭环：
- `ReportGCMsgHandler`
- `VirtualThreadBattleMessageProcessor`
- `VirtualThreadBattleMessageHandler`
- `BattleSession.submitCommand(...)`

其中 `VirtualThreadBattleMessageHandler` 已膨胀到 **2261 行**，并且随着 C++ `SceneServer` 战斗逻辑继续向 Java 迁移，后续还会继续接入更多消息、更多战斗规则和更多协议拼包逻辑。

这已经不是单纯的“代码过长”问题，而是 **职责边界失控**：当前类同时承担了消息接入、battle command 投递、战斗流程编排、领域规则实现、寻路基础设施、通知构包与重连快照拼装等多类职责。

如果继续按当前方式承接 C++ 迁移，`VirtualThreadBattleMessageHandler` 会逐步演变成新的“超级类”，并与已经在收敛中的 `BattleSession` 再次形成双核心，增加维护成本和回归风险。

---

### 目标
本方案的目标不是机械地把 2261 行拆成多个文件，而是把 `VirtualThreadBattleMessageHandler` 收敛为：

- **入站消息适配层**：解析 GC 入参、做最小前置校验。
- **battle command 分发层**：将写操作统一提交到 `BattleSession` 单线程内执行。
- **应用服务入口层**：将不同业务域委托给独立的 app service / domain service / facade。

拆分完成后的目标形态：
- `VirtualThreadBattleMessageHandler` 只保留薄适配职责，建议控制在 **300~500 行**。
- 持续增长的 C++ 迁移逻辑落到独立服务，而不是继续堆到 handler。
- `BattleSession` 继续维持“battle 线程边界 + facade”定位，不与 handler 重叠承载核心业务实现。

### 当前迁移进展（2026-03-30）
- `goods` 子域已完成第一阶段下沉：`BattleGoodsService` + `BattleGoodsRuleService` 已接管 `buy/sell/move/use` 主流程。
- `useGoods` 已不再反向依赖 `handler` 主体实现，而是通过 bridge 直接衔接 `BattleCombatAppService`。
- `combat/target` 第一刀已完成：`handlePlayerAttack(...)`、`handleLockTarget(...)` 从 `handler` 迁到 `BattleCombatAppService`，`resolveAttackTargetObjGuid(...)` / `getHateLevel(...)` 已下沉到 `TargetSelectionService` + `DefaultHatePolicy`，`RobotAcquireTargetAction` 也已复用同一套规则源。
- `recovery/special action` 继续收口：`handleBuyRebornHero(...)`、`handleAbsorbMonster(...)` 已改成薄委托，实际 battle 语义由 `BattleRecoveryAppService`、`BattleSpecialActionAppService` 承载；`gasExplosion(...)` 入口也已归入 special action 子域。
- `movement` 第三刀已继续推进：`MoveRejectStateSyncService` 已接管拒绝移动后的状态回显；`NavigationService` + `BattlePathCacheService` 已从 `handler` 抽出 `MoveTar` 的 A* 寻路、动态阻挡收集与路径缓存复用；本轮再新增 `BattleMovementAppService`，把 `handleMoveToPosition(...)` 的剩余门禁/heroRuntime 写入以及 `handleStopMove(...)` 的停移动作编排统一从 `handler` 收口。





---


### 现状诊断：当前类的职责分布

结合 `VirtualThreadBattleMessageHandler.java` 当前方法分布，可以大致划分为以下几块。

#### 1. 进入战斗 / 重连编排
- `118~225`：`handleAskEnterBattle(...)`
- `2047~2082`：`buildReconnectInfo(...)`

这一段不仅处理“进入战斗”请求，还承担了：
- battle 查询与修正
- 玩家加入 / 重连判定
- `HeroList`、`BattleStateChange`、`NotifyReconnectInfo` 等协议构包
- 进入战斗返回值封装

这说明当前类已经越过“消息处理器”边界，侵入了：
- **BattleEntry 应用服务**
- **重连快照组装层**
- **协议输出适配层**

#### 2. phase 接入与引导/祭坛桥接
- `232~552`
  - `handlePlayerMove(...)`
  - `handleSelectCharacter(...)`
  - `handleTrySelectHero(...)`
  - `handleSelectHero(...)`
  - `handleSelectRunePage(...)`
  - `handleLoadBattleComplete(...)`
  - `handleReportAltarStrawSolder(...)`
  - `handleGuideStepComp(...)`

这部分方法大多数已经带有“桥接”特征：
- 定位 battle/session
- 调用 `session.submitCommand(...)`
- 把逻辑转发给 `BattleService` 或 `BattleSession`

这一块本身并不是当前最大的风险点，但它说明类中已经同时混合了：
- **薄桥接方法**
- **重业务方法**

二者放在同一个类里，会让后续新增逻辑天然倾向继续写进来。

#### 3. 物品系统完整领域实现
- `559~1141`
  - `handleBuyGoods(...)`
  - `handleUseGoods(...)`
  - `handleSellGoods(...)`
  - `handleMoveGoods(...)`
  - `resolveBuyGoodsInsertSlot(...)`
  - `insertBoughtGoods(...)`
  - `applyGoodsRuntimeOnInsert(...)`
  - `applyGoodsEffects(...)`
  - `decreaseGoodsInSlot(...)`
  - `tryAutoUseBoughtGoods(...)`

这一段已经不是简单路由，而是几乎完整的 **Goods Domain Service**，包括：
- 唯一限制
- 叠堆规则
- 合成升级/降级计划
- 自动使用
- 销毁与回退
- 属性增减
- goods passive 挂载/卸载
- 物品通知同步

这也是当前类最明显、最稳定、最适合优先拆出的职责块。

#### 4. 复活 / 特殊动作处理
- `1151~1346`
  - `handleBuyRebornHero(...)`
  - `sendNotifyHeroReborn(...)`
  - `sendBuyRebornSuccess(...)`
  - `handleAbsorbMonster(...)`
  - `handleGasExplosion(...)`

这一段的特点是：
- 业务语义完整
- 消息下行强相关
- 和资源扣减、英雄状态恢复、广播同步耦合

它更像：
- **BattleRecoveryAppService**
- **BattleSpecialActionAppService**
- **BattleNotificationFacade**

而不是一个 handler 私有方法合集。

#### 5. 战斗输入 / 选敌 / 锁敌
- `1347~1495`
  - `handlePlayerAttack(...)`
  - `handleLockTarget(...)`
  - `resolveAttackTargetObjGuid(...)`
  - `getHateLevel(...)`

这部分已经开始承载：
- 攻击目标解析
- 目标优先级 / 仇恨判定
- 锁定目标写入

随着 C++ 战斗逻辑继续迁移，这一块后续非常容易继续增长，例如：
- 建筑优先级
- 召唤物优先级
- observer / AI / 特殊单位过滤
- 技能目标类型差异化选择

因此这里天然适合抽成独立的 **TargetSelectionService / HatePolicy**。

#### 6. 移动、寻路、同步快照
- `1496~1916`
  - `handleMoveToPosition(...)`
  - `buildMoveRejectStateThrottleKey(...)`
  - `sendSkillStateSnapshotNow(...)`
  - `sendFreeStateSnapshotNow(...)`
  - `handleStopMove(...)`

这一段同时包含：
- 移动合法性校验
- 技能释放打断判断
- A* 寻路
- 动态阻挡收集
- 路径缓存
- 移动拒绝节流
- 技能态 / 自由态 protobuf 拼包与 AOI 广播

这已经覆盖了三个不同层次：
- **BattleMovementAppService**
- **NavigationService / PathfindingService**
- **BattleStateSnapshot / NotificationFacade**

继续把 C++ 移动、追击、阻挡、寻敌、跟随等能力往这里迁，只会让它继续膨胀。

#### 7. 断线与战斗结束控制
- `1979~2108`
  - `handlePlayerDisconnect(...)`
  - `handleQuickBattleEnd(...)`
  - `EnterBattleResult` 内部返回结构

这里虽然体量不如前面几个大块，但同样混合了：
- 断线流程控制
- battle 状态广播
- handler 返回模型定义

这部分适合进一步收敛到专门的 app service / dto 中。

---

### 当前类的核心问题

#### 1. 接入层、应用层、领域层、基础设施层混杂
当前类至少同时承担了以下层次：
- **接入层**：解析消息、处理参数
- **应用层**：进入战斗、复活、移动、战斗输入的流程编排
- **领域层**：物品规则、目标解析、仇恨规则
- **基础设施层**：A* 寻路、路径缓存、protobuf 构包、AOI 广播

这会带来一个明显后果：
**任何新需求都很容易继续直接往 handler 里加方法。**

#### 2. “桥接方法”和“重业务方法”混在一起
类里有一部分方法只是薄转发，例如：
- `handleSelectRunePage(...)`
- `handleGuideStepComp(...)`
- `handleReportAltarStrawSolder(...)`

但同时也有大量完整的领域实现，例如：
- `handleBuyGoods(...)`
- `handleMoveToPosition(...)`
- `handlePlayerAttack(...)`

这种混搭会让类的角色定义越来越模糊，评审时也很难形成明确的边界约束。

#### 3. 后续 C++ 迁移会天然推高复杂度
当前已经能看到明显的“膨胀入口”：
- 物品效果种类继续增加
- goods passive / runtime 继续补语义
- 选敌逻辑继续对齐 C++
- 移动 / 追击 / 寻路继续补规则
- 技能状态同步继续补协议细节

如果不提前拆分，后续新增逻辑的默认落点仍会是 `VirtualThreadBattleMessageHandler`。

#### 4. 与 `BattleSession` 的职责边界容易再次纠缠
项目已经明确要求：`BattleSession` 应维持“线程边界 + 系统装配 + facade”角色，不回退为超级类。

如果 `VirtualThreadBattleMessageHandler` 不收敛，它就会演变成另一种形式的超级类：
- 外部协议逻辑越来越多地塞到 handler
- 业务实现越来越多地写在 handler
- `BattleSession` 与 handler 双方都掌握一部分核心流程

最终导致：
- 规则难以查找
- 测试粒度变粗
- 迁移落点不统一

---

### 拆分目标结构

推荐把当前职责拆成四层。

#### 第一层：入站适配层
保留：`VirtualThreadBattleMessageHandler`

职责仅包括：
- 解析入参
- 找 battle / session
- 做最小前置校验
- 构造 command / dto
- 调用 app service

不再承担：
- 领域规则细节
- protobuf 组包细节
- 寻路实现
- 复杂选敌逻辑

#### 第二层：应用服务层
建议新增以下 app service：

- `BattleEntryAppService`
  - 负责进入战斗、断线重连、世界恢复触发
- `BattlePhaseAppService`
  - 负责选英雄、符文页、加载完成等 phase 入口桥接
- `BattleGoodsAppService`
  - 负责买、卖、用、移动物品的应用流程
- `BattleRecoveryAppService`
  - 负责购买复活、复活后通知
- `BattleCombatAppService`
  - 负责攻击、锁敌、目标解析入口
- `BattleMovementAppService`
  - 负责点地移动、停移动作、移动拒绝反馈
- `BattleSpecialActionAppService`
  - 负责吸怪、毒气爆炸、祭坛/引导类特殊动作

这些 app service 的职责是：
- 组织一次用户动作的完整用例
- 统一拿 session、提交 command、处理前后通知
- 把纯规则判断继续委托给 domain service

#### 第三层：领域服务 / 策略层
建议新增或抽取以下服务：

- `GoodsDomainService`
  - 物品买卖用核心规则
- `GoodsEffectApplierRegistry`
  - 管理不同 `effectCate` 对应的处理器
- `TargetSelectionService`
  - 统一处理攻击目标选择
- `HatePolicy`
  - 抽离仇恨等级计算与优先级策略
- `NavigationService`
  - 负责寻路与路径回退策略
- `MoveRejectStateSyncService`
  - 负责移动拒绝节流与状态回显

这层的目标是把“持续增长的规则块”从 handler 中拆出去，并形成可独立测试的边界。

#### 第四层：通知 / 组装 / 基础设施层
建议新增：
- `BattleNotificationFacade`
  - 统一承载 HeroReborn、RebornSuccess、技能态、自由态、battle 广播
- `BattleReconnectAssembler`
  - 构造 `NotifyReconnectInfo`
- `BattleStateSnapshotAssembler`
  - 负责技能状态 / 自由状态 protobuf 组包
- `BattlePathCacheService`
  - 若路径缓存后续继续增长，可独立收口

这层的目标是避免：
- 领域逻辑直接操作 protobuf
- 业务规则和消息构包耦合在一个方法里

---

### 推荐使用的设计模式

#### 1. Command 模式
这是最值得优先使用的模式。

当前类大量方法已经有如下结构：
- 找到 `BattleSession`
- 调用 `session.submitCommand(...)`
- 在 battle 线程中写状态

说明项目已经具备命令化执行的基础。建议继续规范化：
- `BuyGoodsCommand`
- `UseGoodsCommand`
- `SellGoodsCommand`
- `MoveGoodsCommand`
- `MoveToPositionCommand`
- `AttackCommand`
- `BuyRebornCommand`
- `AbsorbMonsterCommand`

这样做的收益：
- battle 单线程语义不变
- 每个动作的输入模型更清晰
- 新增 C++ 迁移动作时，不再默认往 handler 堆 `handleXxx(...)`
- 定向测试可以按命令处理器维度建立

#### 2. Strategy 模式
适合抽离“会持续膨胀的规则集合”。

最适合使用 Strategy 的地方：

- **物品效果应用**
  - 当前 `applyGoodsEffects(...)` 会随着 `effectCate` 增长而继续扩张
  - 建议拆为 `Map<Integer, GoodsEffectApplier>`

- **目标选择 / 仇恨规则**
  - `resolveAttackTargetObjGuid(...)` + `getHateLevel(...)`
  - 建议拆为 `TargetSelectionStrategy` + `HatePolicy`

- **寻路与回退策略**
  - 直线移动、A*、动态阻挡、缓存、失败回退
  - 建议拆为 `NavigationStrategy` / `PathfindingService`

#### 3. Facade 模式
适合把“外部依赖点多、消息下行多”的逻辑统一收口。

建议优先抽两个 facade：

- `BattleNotificationFacade`
  - `sendNotifyHeroReborn(...)`
  - `sendBuyRebornSuccess(...)`
  - `sendSkillStateSnapshotNow(...)`
  - `sendFreeStateSnapshotNow(...)`

- `BattleCommandExecutor` 或 `BattleSessionCommandFacade`
  - 统一处理 battle/session 查询
  - 统一处理 `submitCommand(...)`
  - 消除大量重复样板代码

#### 4. Assembler / Builder 模式
适合承接协议构包。

建议迁出：
- `buildReconnectInfo(...)`
- EnterBattle 场景中的 `HeroList` / `BattleStateChange` 组装
- 技能状态、自由状态、重连世界恢复的消息组装

这样可以避免：
- 领域逻辑直接依赖 protobuf 细节
- handler 里不断新增 `GSToGC.*.newBuilder()` 大片代码

---

### Spring Boot 落地建议

#### 1. 用 Spring Bean 管理拆出的 handler/service/strategy
推荐把拆出的服务都交给 Spring 管理：
- `@Service`：app service / domain service / facade
- `@Component`：strategy / applier / policy

这样可以做到：
- handler 依赖通过构造器注入
- 策略实现按 Bean 自动装配
- 新增能力时不需要继续扩张单类 switch

#### 2. 统一改为构造器注入
拆分后建议逐步替换字段注入：
- 更清晰的依赖边界
- 更易单测
- 更容易发现循环依赖和职责问题

#### 3. 使用 `Map<String, Bean>` 或 `List<Bean>` 自动装配策略
例如：
- `Map<Integer, GoodsEffectApplier>`
- `List<TargetSelectionStrategy>`
- `List<BattleSpecialActionHandler>`

这样可以把“新增一种规则”变成“新增一个 Bean”，而不是继续改主类。

#### 4. 使用 `@ConfigurationProperties` 提取移动/寻路相关参数
当前这类参数不适合继续硬编码在 handler 或静态常量中：
- 默认移动速度
- 单位半径
- 动态阻挡近距阈值
- 路径缓存容量
- A* 参数
- 移动拒绝同步节流时间

建议拆成：
- `BattleMovementProperties`
- `BattlePathfindingProperties`

好处：
- 便于调优
- 避免业务代码与参数配置耦合
- 更贴近线上调参需求

#### 5. Spring Event 只用于外围副作用，不用于 battle 核心写路径
可以用事件的地方：
- 埋点
- 审计日志
- 非核心统计
- 非关键旁路通知

不建议事件化的地方：
- 伤害结算
- 物品增删
- 技能释放
- 移动写入
- 锁定目标
- battle 世界状态修改

原因很明确：
当前 battle 的正确性依赖 `BattleSession.submitCommand(...)` 提供的单线程时序保证。不要把核心写路径改成异步事件链。

#### 6. 不建议把 battle 核心逻辑放到 `@Async`
拆分类 != 并发化类。

拆分的目的应该是：
- 更清晰的职责边界
- 更好的可测试性
- 更稳定的迁移承载点

而不是让核心 battle 状态写入跑到 Spring 异步线程中。

---

### 推荐的模块映射

#### 第一优先级：物品系统先拆
原因：
- 体量已经足够大
- 最近持续在补 C++ 物品语义
- 规则相对聚合
- 最容易继续膨胀

建议迁移关系：
- `handleBuyGoods(...)` -> `BattleGoodsAppService.buyGoods(...)`
- `handleUseGoods(...)` -> `BattleGoodsAppService.useGoods(...)`
- `handleSellGoods(...)` -> `BattleGoodsAppService.sellGoods(...)`
- `handleMoveGoods(...)` -> `BattleGoodsAppService.moveGoods(...)`
- `resolveBuyGoodsInsertSlot(...)` / `insertBoughtGoods(...)` / `decreaseGoodsInSlot(...)` -> `GoodsDomainService`
- `applyGoodsEffects(...)` -> `GoodsEffectApplierRegistry`
- `tryAutoUseBoughtGoods(...)` -> `GoodsAutoUseService` 或 `GoodsDomainService`

#### 第二优先级：移动与寻路拆分
原因：
- A* 与动态阻挡逻辑复杂
- 后续 C++ 移动类逻辑还会继续迁入
- 与协议同步、拒绝节流混杂在一起

当前落地状态：
- 第一刀已完成“移动拒绝节流 + 状态回显”下沉：`MoveRejectStateSyncService` 已从 `handler` 抽出，`handleStopMove(...)` 已切到统一快照服务。
- 第二刀已完成 `handleMoveToPosition(...)` 内导航主体下沉：A*、动态阻挡、路径缓存已迁往 `NavigationService / BattlePathCacheService`，并补了独立导航测试与 handler 委托测试。
- 本轮已继续完成 movement 高层编排收口：`BattleMovementAppService` 已统一接管 `MoveDir/MoveTar/StopMove` 的 battle-command 编排、持续移动意图、门禁拒绝与状态回显协调；`VirtualThreadBattleMessageHandler` 的对应入口已收缩为参数校验 + app service 委托。
- 横向模板收口也已落地：新增 `BattleCommandExecutor`，并接入 `movement/goods/recovery/action/combat`，统一 battle/session 查询与 `submitCommand(...)` 壳层。



建议迁移关系：

- `handlePlayerMove(...)` -> `BattleMovementAppService.moveByDirection(...)`
- `handleMoveToPosition(...)` -> `BattleMovementAppService.moveTo(...)`
- 路径计算 -> `NavigationService`
- 路径缓存 -> `BattlePathCacheService`
- 移动拒绝节流 -> `MoveRejectStateSyncService`
- `handleStopMove(...)` -> `BattleMovementAppService.stopMove(...)`

- `sendFreeStateSnapshotNow(...)` -> `BattleNotificationFacade`

#### 第三优先级：攻击与选敌拆分
原因：
- 规则会持续增长
- 后续对齐 C++ 时最容易出现大量分支

建议迁移关系：
- `handlePlayerAttack(...)` -> `BattleCombatAppService.attack(...)`
- `handleLockTarget(...)` -> `BattleCombatAppService.lockTarget(...)`
- `resolveAttackTargetObjGuid(...)` -> `TargetSelectionService`
- `getHateLevel(...)` -> `HatePolicy`
- `sendSkillStateSnapshotNow(...)` -> `BattleNotificationFacade`

#### 第四优先级：复活、重连、通知收口
原因：
- 这部分横跨 battle 生命周期
- 和消息构包耦合高
- 非常适合抽 facade / assembler

建议迁移关系：
- `handleAskEnterBattle(...)` -> `BattleEntryAppService.enterBattle(...)`
- `buildReconnectInfo(...)` -> `BattleReconnectAssembler`
- `handleBuyRebornHero(...)` -> `BattleRecoveryAppService.buyRebornHero(...)`
- `sendNotifyHeroReborn(...)` / `sendBuyRebornSuccess(...)` -> `BattleNotificationFacade`

#### 第五优先级：phase 桥接与特殊动作整理
建议迁移关系：
- `handleSelectHero(...)` / `handleSelectRunePage(...)` / `handleLoadBattleComplete(...)` -> `BattlePhaseAppService`
- `handleGuideStepComp(...)` / `handleReportAltarStrawSolder(...)` / `handleAbsorbMonster(...)` / `handleGasExplosion(...)` -> `BattleSpecialActionAppService`

---

### 分阶段实施方案

#### 阶段一：先抽服务，不改入口签名
目标：
- `VirtualThreadBattleMessageHandler` 的公开 `handleXxx(...)` 方法名先不动
- 仅把重业务逻辑下沉到新 service
- 现有调用方与 processor 路由保持不变

适合先做的块：
- 物品系统
- 移动系统

收益：
- 改动面最小
- 风险可控
- 可逐步回归

#### 阶段二：统一 session/command 执行模板
抽出统一 helper，例如：
- 取 battleId
- 取 `BattleSession`
- 统一空值保护
- 统一 `submitCommand(...)`

目标是消掉 handler 中大量重复模板，让剩余代码更接近“命令路由表”。

#### 阶段三：规则块改为 Strategy 注册表
优先对以下部分做策略化：
- goods effect
- target selection
- hate policy
- pathfinding fallback

此阶段完成后，新增规则的默认落点将不再是 handler 主类。

#### 阶段四：迁出 protobuf 构包与通知发送
把：
- 重连消息
- 技能态同步
- 自由态同步
- 复活通知
- 进入战斗回包拼装

统一迁到 facade / assembler。

#### 阶段五：把 `VirtualThreadBattleMessageHandler` 收缩成薄适配层
最终目标：
- 一个 `handleXxx(...)` 方法只做 3~10 行逻辑
- 只负责参数解析、校验、委托
- 复杂逻辑全部在 service/strategy/facade 中承载

---

### 与 C++ 场景服迁移的关系

这次拆分不是独立于迁移工作的“纯工程重构”，而是为了给后续 C++ 迁移提供稳定承载点。

如果不拆：
- 新迁移的物品、移动、选敌、特殊协议逻辑还会继续进入 handler
- 当前类会越来越像 Java 版 `SSBattleMgr_GCMsg.cpp + Battle_AskHandler + 部分战斗逻辑` 的混合体

如果按本方案拆：
- handler 只承担“Java 版消息入口适配器”角色
- 具体战斗语义落到 app service / domain service
- 更符合 Java `scene-server` 当前的分层方向
- 更容易与 `BattleSession` 拆分规则保持一致

换句话说，这份方案的意义不只是“把一个大类拆小”，而是给后续战斗迁移建立明确的**默认落点规则**。

---

### 建议的边界约束（后续长期执行）

建议对 `VirtualThreadBattleMessageHandler` 设立如下白名单：

#### 允许继续写入的内容
- 参数解析
- battle/session 定位
- 最小参数校验
- command / dto 构造
- app service 委托
- 极薄兼容桥接

#### 禁止继续写入的内容
- 复杂领域规则
- 大段 protobuf 构包
- 寻路 / 缓存 / 动态阻挡算法
- 目标优先级 / 仇恨策略实现
- 物品效果与 runtime 细节
- 大段 if/switch 形式的业务策略

一旦新增逻辑无法归类，优先新建 service/facade/strategy，再由 handler 单行委托。

---

### 风险点与控制措施

#### 风险 1：拆分后 battle 时序被破坏
控制措施：
- 所有 battle 写操作继续通过 `BattleSession.submitCommand(...)` 收口
- app service 可以拆，但不能绕开 battle 线程边界

#### 风险 2：一次性拆太多，改动面过大
控制措施：
- 先按业务块拆，不做全量重构
- 优先拆物品与移动
- 每阶段都保持 handler 外部签名稳定

#### 风险 3：拆分后变成“更多类，但边界仍然模糊”
控制措施：
- 以“应用服务 / 领域服务 / facade / strategy”四层为固定落点
- 新类命名直接体现职责
- 避免只按行数机械切文件

#### 风险 4：过度使用 Spring 异步/事件导致链路难跟踪
控制措施：
- battle 核心写路径坚持同步命令化
- 事件只用于外围副作用
- 不把核心状态修改转交给 `@Async`

---

### 最终结论

`VirtualThreadBattleMessageHandler` **完全可以拆，而且应该尽快开始拆**。

最合理的方向不是“把 2261 行拆成几个文件”，而是把它收敛为：
- **薄适配层**：`VirtualThreadBattleMessageHandler`
- **应用服务层**：承载用户动作流程
- **领域服务 / 策略层**：承载持续增长的规则
- **通知 / 组装层**：承载 protobuf 与 AOI 下行细节

推荐优先顺序：
1. **先拆物品系统**
2. **再拆移动/寻路**
3. **再拆攻击/选敌**
4. **最后收口重连/复活/通知构包**

这样既能控制风险，也能让后续 C++ 场景服逻辑迁移不再继续把复杂度堆回 `VirtualThreadBattleMessageHandler`。

---

### 建议下一步
若后续需要继续落地实现，建议直接进入“实施设计稿”阶段，输出：
- 方法到新类的逐项迁移表
- 第一阶段的目标文件清单
- 每一阶段对应的最小回归测试集合
- handler 收缩后的目标骨架
