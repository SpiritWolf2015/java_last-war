## `VirtualThreadBattleMessageHandler` 第一阶段实施清单

### 文档目标
本清单用于把 `VirtualThreadBattleMessageHandler` 的拆分方案进一步落到**第一阶段可执行项**，直接回答三件事：
- **先新建哪些类**
- **哪些方法先迁过去**
- **对应要跑哪些测试**

本清单与同目录下的 `VirtualThreadBattleMessageHandler拆分方案.md` 配套使用：
- 方案文档回答“为什么拆、总体怎么拆”
- 本文档回答“第一刀先怎么动、动哪些文件、如何回归”

---

### 第一阶段结论
#### 第一阶段只拆 `goods` 子域，不先拆 `move`

第一阶段建议聚焦：
- `AskBuyGoods`
- `AskSellGoods`
- `AskMoveGoods`
- `goods` 相关私有 helper

`AskUseGoods` 不建议作为第一提交一起迁完，而是作为**第一阶段收尾项**处理。

#### 为什么第一阶段先拆 `goods`
- **边界最完整**：`559~1141` 基本已经形成独立业务块。
- **现有回归最集中**：`VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 已覆盖买/卖/移/用物品的大部分关键语义。
- **风险低于 `move`**：`move` 已经跨 `A*`、`MovementSyncSystem`、AOI、技能态回显、路径缓存，多系统耦合明显更高。
- **更符合现有 battle 包演进方向**：当前 `battle` 包已经有 `effect`、`world`、`system`、`space` 子域，补一个 `goods` 子域比继续把逻辑留在 `handler` 更自然。

---

### 第一阶段范围定义

#### 纳入本阶段的内容
- `handleBuyGoods(...)`
- `handleSellGoods(...)`
- `handleMoveGoods(...)`
- `GoodsDecreaseReason`
- 所有 `goods` 领域 helper
- `goods` 相关规则的 service 下沉
- handler 到新 service 的委托改造
- 对应单测与路由回归

#### 本阶段收尾项
- `handleUseGoods(...)`

说明：
`handleUseGoods(...)` 虽然也属于 `goods`，但它当前直接调用 `handlePlayerAttack(uid, 0L, skillId)`，与 combat 入口存在横向耦合。建议做法是：
- **提交 1**：先迁 `buy/sell/move + helper`
- **提交 2**：在第一批回归通过后，再迁 `useGoods`

这样仍然属于“第一阶段”，但可以避免第一次提交就把 `goods` 和 `combat` 一起搅动。

#### 明确不纳入本阶段的内容
- `handleAbsorbMonster(...)`
- `handleGasExplosion(...)`
- `handleMoveToPosition(...)`
- `handlePlayerMove(...)`
- `handleStopMove(...)`
- `resolveAttackTargetObjGuid(...)`
- `getHateLevel(...)`
- `sendSkillStateSnapshotNow(...)`
- `sendFreeStateSnapshotNow(...)`
- `buildReconnectInfo(...)`

---

### 推荐新增 package 与类

#### 新建 package
- `scene-server/.../battle/goods/`

推荐完整路径：
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/goods/`

#### 为什么新建 `battle.goods`
- 与已有 `battle.effect`、`battle.world`、`battle.system` 风格一致。
- 这批逻辑是 **battle runtime 语义**，不应回落到通用 `sceneserver.goods`。
- 可以避免与已有的通用物品设施混淆：
  - `sceneserver/goods/GoodsManager.java`
  - `sceneserver/goods/GoodsUseSystem.java`

当前 handler 中的 `goods` 逻辑依赖：
- `BattleSession`
- `Hero` 槽位运行态
- `PassiveSkillManager`
- `notifyCurCp / notifyGoodsInfoChanged / notifyHeroInfoChanged`

因此更适合落在 `battle.goods`，而不是已有通用 goods 包。

---

### 第一阶段建议新建的类

#### 1. `BattleGoodsService`
建议路径：
- `battle/goods/BattleGoodsService.java`

建议职责：
- 作为 **goods 子域应用服务**
- 对外承接 handler 的 buy/sell/move/use 请求
- 负责：
  - 定位 hero
  - 提交 battle command 后的业务编排
  - 调用 `BattleGoodsRuleService`
  - 调用 `BattleSession` 的通知 facade

建议承接的方法：
- `buyGoods(long userId, int typeId)`
- `sellGoods(long userId, int goodsPos)`
- `moveGoods(long userId, int fromPos, int toPos)`
- `useGoods(long userId, int goodsPos)`（作为第一阶段收尾项）

#### 2. `BattleGoodsRuleService`
建议路径：
- `battle/goods/BattleGoodsRuleService.java`

建议职责：
- 作为 **goods 规则服务**
- 负责纯规则、纯槽位、纯 runtime 变化
- 不负责 battle/session 查找
- 不负责 processor 路由

建议承接的方法：
- CP 扣减 / 返还
- 唯一限制校验
- 插槽选择
- 合成消耗
- 叠堆插入
- passive 挂载 / 卸载
- 属性效果增减
- 槽位扣减 / 销毁
- 自动使用逻辑

#### 3. 可选但不建议第一提交就建的类
以下类在第一阶段有价值，但不建议第一次提交就拆太细：
- `BattleGoodsNotificationFacade`
- `BattleGoodsEffectRegistry`
- `BattleGoodsUseBridge`

建议等第一阶段主干稳定后再继续细化。

---

### 第一阶段建议修改的现有文件

#### 需要修改的生产代码文件
- `battle/handler/VirtualThreadBattleMessageHandler.java`
  - 从“完整 goods 实现”改为“goods 委托入口”
- `battle/processor/VirtualThreadBattleMessageProcessor.java`
  - **原则上无需改路由逻辑**
  - 仅在必要时调整注释或补充说明

#### 需要新增的测试文件
- `battle/goods/BattleGoodsServiceTest.java`
- `battle/goods/BattleGoodsRuleServiceTest.java`

#### 需要修改的现有测试文件
- `battle/processor/VirtualThreadBattleMessageProcessorRoutingTest.java`
  - 建议补齐 `SellGoods/MoveGoods` 路由 case

---

### 方法迁移清单

下面按“方法当前位置 -> 新落点”列出第一阶段建议。

#### 一、迁到 `BattleGoodsService`
来源范围：`VirtualThreadBattleMessageHandler.java 559~790`

- `handleBuyGoods(Long userId, Integer typeId)`
- `handleSellGoods(Long userId, Integer goodsPos)`
- `handleMoveGoods(Long userId, Integer fromPos, Integer toPos)`

#### handler 保留方式
`VirtualThreadBattleMessageHandler` 中保留同名公开入口，改为：
- 参数空值校验
- 查 `BattleInfo`
- 查 `BattleSession`
- 单行委托到 `battleGoodsService`

即：
- `handleBuyGoods(...)` 仍保留公开签名
- `handleSellGoods(...)` 仍保留公开签名
- `handleMoveGoods(...)` 仍保留公开签名

但内部不再保留完整业务细节。

#### 二、迁到 `BattleGoodsRuleService`
来源范围：`VirtualThreadBattleMessageHandler.java 792~1141`

- `GoodsDecreaseReason`
- `consumeBuyGoodsCp(...)`
- `grantGoodsCp(...)`
- `hasGoodsUniqueConflict(...)`
- `resolveBuyGoodsInsertSlot(...)`
- `getProjectedGoodsCount(...)`
- `resolveGoodsSpecialFlag(...)`
- `resolveBoughtGoodsCount(...)`
- `resolveGoodsSkillId(...)`
- `insertBoughtGoods(...)`
- `applyGoodsRuntimeOnInsert(...)`
- `mountGoodsPassiveSkills(...)`
- `unmountGoodsPassiveSkills(...)`
- `hasRemainingGoodsPassive(...)`
- `applyGoodsEffects(...)`
- `resolveGoodsRateDelta(...)`
- `signedGoodsEffectDelta(...)`
- `decreaseGoodsInSlot(...)`
- `tryAutoUseBoughtGoods(...)`

#### 三、暂缓迁移的方法
来源范围：`VirtualThreadBattleMessageHandler.java 641~685`

- `handleUseGoods(Long userId, Integer goodsPos)`

#### 暂缓原因
它内部当前直接依赖：
- `decreaseGoodsInSlot(...)`
- `handlePlayerAttack(uid, 0L, skillId)`

也就是说，`useGoods` 目前横跨：
- goods 规则
- skill/combat 入口

若强行和 `buy/sell/move` 一次性迁走，第一刀会把 goods 与 combat 同时撬动，风险偏高。

---

### 第一阶段实施步骤

#### 步骤 1：创建 `battle.goods` 子域
新增目录：
- `battle/goods/`

新增文件：
- `BattleGoodsService.java`
- `BattleGoodsRuleService.java`

要求：
- 先不改外部调用方
- 先把类骨架建出来
- 命名与现有 `BattleNotifyService`、`BattleSpaceService`、`BattleHurtRuleService` 风格保持一致

#### 步骤 2：迁移纯规则方法到 `BattleGoodsRuleService`
优先迁移：
- `GoodsDecreaseReason`
- CP 处理
- unique 校验
- 槽位计算
- 插入/扣减/效果回退
- passive 挂卸

要求：
- 先保证新类方法能被现有 handler 调用
- 此时 handler 仍可保留原公开入口
- 先做“实现下沉”，不急着进一步切 facade

#### 步骤 3：迁移 `buy/sell/move` 编排到 `BattleGoodsService`
优先迁移：
- `handleBuyGoods(...)`
- `handleSellGoods(...)`
- `handleMoveGoods(...)`

要求：
- handler 公开方法签名不变
- `VirtualThreadBattleMessageProcessor` 无需感知变化
- battle 写路径仍统一通过 `session.submitCommand(...)`

#### 步骤 4：让 handler 收缩为委托层
目标形态：
- `handleBuyGoods(...)` 只做 battle/session 查找与委托
- `handleSellGoods(...)` 只做 battle/session 查找与委托
- `handleMoveGoods(...)` 只做 battle/session 查找与委托

此步骤完成后，`VirtualThreadBattleMessageHandler` 中 `goods` 代码量应明显下降。

#### 步骤 5：回归通过后，再处理 `handleUseGoods(...)`
建议作为第一阶段第二次提交：
- 新增一个 `useGoods` 薄桥接
- 避免 `BattleGoodsService` 反向依赖 handler
- 建议通过“技能释放回调”或“combat bridge”衔接 `handlePlayerAttack(...)`

在没有这层桥之前，不建议第一次提交直接硬拆 `handleUseGoods(...)`。

---

### 第一阶段建议的类职责草图

#### `BattleGoodsService`
建议承担：
- battle/session 已就绪后的 goods 动作编排
- 调用 `BattleGoodsRuleService`
- 调用：
  - `session.notifyCurCp(...)`
  - `session.notifyGoodsInfoChanged(...)`
  - `session.notifyHeroInfoChanged(...)`

不建议承担：
- `effect attrType` 分发表
- protobuf 构包
- 复杂技能释放语义
- processor 路由

#### `BattleGoodsRuleService`
建议承担：
- 纯 goods 规则与 hero 槽位运行态变化
- 可在 battle command 内直接调用
- 不做外层 battle/session 查询

不建议承担：
- 查 battle/session
- 广播发送
- `BattleInfo` 生命周期处理
- 进入战斗 / phase / 重连逻辑

---

### 与现有代码风格的对齐建议

#### 命名风格
建议使用：
- `BattleGoodsService`
- `BattleGoodsRuleService`

不建议第一阶段直接落为：
- `BattleGoodsAppService`
- `GoodsDomainService`

原因：
当前仓库里已有明确风格：
- `BattleNotifyService`
- `BattleSpaceService`
- `BattleHurtRuleService`
- `BattleWorldLifecycleService`

第一阶段最好**顺着现有命名体系走**，减少理解成本。

#### 线程边界风格
必须保持：
- 所有 battle 写操作仍通过 `BattleSession.submitCommand(...)`
- 新建 service 只是承接逻辑，不改变 battle 单线程语义

#### 依赖注入风格
第一阶段可以接受：
- `VirtualThreadBattleMessageHandler` 注入 `BattleGoodsService`
- `BattleGoodsService` 注入 `BattleGoodsRuleService`

若当前 handler 仍是字段注入，本阶段不强制同时改成构造器注入，但新类建议优先使用更清晰的依赖注入方式。

---

### 第一阶段必跑测试

#### 1. `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`
这是第一阶段最核心的现有基线。

建议重点关注以下用例：
- `buyGoodsShouldConsumeRealCpAndUpdateGoodsSlotInBattleCommand`
- `buyGoodsShouldApplyGoodsEffectsAndMountGoodsPassive`
- `goodsPassiveShouldDeduplicateAndOnlyRemoveOnLastGoods`
- `buyGoodsShouldConsumeComposeMaterialsAndUpgradeToParentGoods`
- `buyGoodsShouldRejectWhenUniqueTypeAlreadyOwned`
- `sellGoodsShouldRefundHalfCpAndNotify`
- `moveGoodsShouldSwapFullGoodsRuntime`

同时保留整类执行，因为它还能顺带帮你观察：
- `useGoods`
- `absorbMonster`
- `gasExplosion`

即使这些方法暂未拆，也能帮忙发现 handler 结构改造是否误伤其他逻辑。

#### 2. `VirtualThreadBattleMessageProcessorRoutingTest`
第一阶段必须跑。

原因：
- 第一阶段虽然不改 processor 路由逻辑，但 handler 委托结构变了
- 需要确认 `AskBuyGoods/AskUseGoods/AskSellGoods/AskMoveGoods` 入口仍然稳定

#### 3. `RobotBuyItemAbsorbPrepareSkillTest`
建议作为 smoke 回归执行。

原因：
- 它从更高层覆盖了机器人 `AskBuyGoods` 行为
- 可以发现 handler/service 调整后是否影响 AI 发包语义

#### 4. `BattleNotifyServiceTest`
建议顺带跑一次。

原因：
- goods 买卖会触发 `notifyGoodsInfoChanged(...) / notifyHeroInfoChanged(...)`
- 这类通知语义如果被误改，`BattleNotifyServiceTest` 能提供一层额外保护

---

### 第一阶段建议补的新测试

#### 新增 1：`BattleGoodsRuleServiceTest`
建议路径：
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsRuleServiceTest.java`

建议覆盖：
- `composeShouldConsumeMaterialsAndInsertParentGoods`
- `uniqueTypeConflictShouldRejectPurchase`
- `goodsPassiveShouldDeduplicateAndRemoveOnLastOwnedGoods`
- `infiniteUseGoodsShouldNotDecreaseSlot`
- `invalidButNotDestroyGoodsShouldNotConsume`

#### 新增 2：`BattleGoodsServiceTest`
建议路径：
- `scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsServiceTest.java`

建议覆盖：
- `buyGoodsShouldSubmitBattleCommandAndNotify`
- `sellGoodsShouldRefundHalfCpAndNotify`
- `moveGoodsShouldSwapFullGoodsRuntime`
- `useGoodsShouldTriggerSkillCastInsideBattleCommand`（在第一阶段收尾提交时加入）

#### 新增 3：补强 `VirtualThreadBattleMessageProcessorRoutingTest`
建议直接在现有类中新增：
- `shouldRouteSellGoodsToHandler`
- `shouldRouteMoveGoodsToHandler`

说明：
当前 `processor` 生产代码已经有：
- `handleSellGoods(...)`
- `handleMoveGoods(...)`

但路由测试尚未把这两条入口单独锁住，第一阶段正好顺手补齐。

---

### 第一阶段建议执行的最小回归命令

若按最小集合执行，建议至少覆盖：
- `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`
- `VirtualThreadBattleMessageProcessorRoutingTest`
- `RobotBuyItemAbsorbPrepareSkillTest`
- `BattleNotifyServiceTest`

如果后续第一阶段收尾把 `useGoods` 一并迁走，再额外确保：
- `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 中 `AskUseGoods` 相关用例全部通过

---

### 第一阶段完成标准

当满足以下条件时，可认为第一阶段完成：

#### 代码结构
- `battle.goods` 子域已建立
- `BattleGoodsService` 已承接 `buy/sell/move`
- `BattleGoodsRuleService` 已承接 goods helper
- `VirtualThreadBattleMessageHandler` 中 `goods` 逻辑明显收缩
- `VirtualThreadBattleMessageProcessor` 路由保持不变

#### 行为保持
- 买物品仍能正确：
  - 扣 CP
  - 合成升级
  - unique 限制
  - passive 挂载
  - 属性效果生效
- 卖物品仍能正确：
  - 半价返还
  - 属性回退
  - passive 卸载
- 移动物品仍能正确：
  - 交换完整 runtime
  - 不丢 composed/state/specialFlag

#### 回归要求
- `VirtualThreadBattleMessageHandlerGoodsAbsorbTest` 通过
- `VirtualThreadBattleMessageProcessorRoutingTest` 通过
- `RobotBuyItemAbsorbPrepareSkillTest` 通过
- 新增的 `BattleGoodsServiceTest`、`BattleGoodsRuleServiceTest` 通过

---

### 第一阶段后的下一步
当第一阶段稳定后，建议按以下顺序进入下一轮：
1. 完成 `handleUseGoods(...)` 的 service 化桥接
2. 再进入 `move` 子域拆分
3. 然后处理 `combat/targeting`
4. 最后收口 `reconnect/notify/assembler`

也就是说，第一阶段的核心目标不是“一次性把 goods 全拆完”，而是**建立一个新的、可持续承载 battle 子域规则的默认落点**。
