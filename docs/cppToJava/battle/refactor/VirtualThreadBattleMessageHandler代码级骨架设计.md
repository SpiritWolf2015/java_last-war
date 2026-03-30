## `VirtualThreadBattleMessageHandler` 代码级骨架设计

### 文档目标
本文是 `VirtualThreadBattleMessageHandler拆分方案.md` 与 `VirtualThreadBattleMessageHandler第一阶段实施清单.md` 的继续下沉稿，目标不是再讨论“要不要拆”，而是直接回答三件事：
- **两个新类到底怎么落**
- **字段和方法签名具体长什么样**
- **`handler` 与 `BattleSession` 改造后的目标结构是什么**

本文聚焦第一阶段主干：**先完成 `buy/sell/move + goods helper` 下沉**；`useGoods` 仍按上一份实施清单，作为第一阶段收尾项处理。

---

### 设计结论

#### 结论 1：`BattleGoodsService` 应作为 Spring 入口编排服务
原因：
- 当前 `VirtualThreadBattleMessageHandler` 本身是 Spring 管理对象。
- `goods` 请求入口仍然来自 `handler`，需要先按 `userId -> BattleInfo -> BattleSession` 定位 battle 上下文。
- 这层逻辑和现有 `BattleService` / `EnhancedBattleSessionManager` 的依赖方式一致，更适合做成 Spring `@Service`。

因此：
- `BattleGoodsService` 负责 **battle 定位、command 提交、hero 解析、通知回写**。
- 不负责细粒度的 `goods` 规则实现。

#### 结论 2：`BattleGoodsRuleService` 应作为 `BattleSession` 内的 session 级规则对象
原因：
- battle 现有子域对象已经采用 **session 内部持有** 的模式，例如：
  - `BattleSpaceService`
  - `BattleNotifyService`
  - `BattleHurtRuleService`
- `goods` 规则天然依赖 battle 运行态：
  - `PassiveSkillManager`
  - `SkillManager`
  - `Hero` 槽位运行态
  - battle 内通知 facade
- 若把规则层也做成 Spring Bean，会导致 battle 线程边界、session 上下文与运行态访问混在一起，反而不利于后续继续拆分。

因此：
- `BattleGoodsRuleService` 负责 **buy/sell/move 的规则执行与 runtime 变更**。
- 通过 `BattleSession` 暴露 getter 使用。
- 不负责 processor 路由，也不负责 `userId -> battle` 定位。

#### 结论 3：第一提交不要把 `handleUseGoods(...)` 一起完全迁走
原因：
- 它当前直接复用 `handlePlayerAttack(uid, 0L, skillId)`，属于 `goods -> combat` 的横向桥接点。
- 第一刀如果同时改 `goods` 和 `combat`，会把风险从“子域抽取”升级成“跨子域耦合重组”。

因此建议：
- **提交 1**：`buy/sell/move + goods helper` 完整下沉。
- **提交 2**：`useGoods` 再切到 `BattleGoodsService`，必要时再补一个 `GoodsUseBridge` 或函数式桥接接口。

---

### 文件与包落点

#### 新增文件
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsService.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/goods/BattleGoodsRuleService.java`

#### 修改文件
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/handler/VirtualThreadBattleMessageHandler.java`
- `scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`

#### 暂不新增但后续可能需要的对象
- `GoodsMutationResult`：建议先做成 `BattleGoodsRuleService` 内部 `record`
- `GoodsUseDecision`：仅在迁 `useGoods` 时再决定是否引入
- `BattleGoodsUseBridge`：仅在 `useGoods` 横跨 `combat` 时再决定是否引入

---

### 一、`BattleGoodsService` 骨架设计

#### 角色定位
`BattleGoodsService` 是 **Spring 入口编排层**，职责边界如下：
- 接收来自 `handler` 的 `buy/sell/move` 调用
- 根据 `userId` 定位 `BattleInfo` 与 `BattleSession`
- 把执行逻辑放进 `session.submitCommand(...)`
- 在 battle 线程内解析 `Hero`
- 调用 `session.getGoodsRuleService()` 执行规则
- 根据结果统一做 `notifyCurCp / notifyGoodsInfoChanged / notifyHeroInfoChanged`

它**不负责**：
- `goods` 纯规则
- CP 计算细节
- passive 挂卸细节
- 物品效果加减细节

#### 推荐字段
建议保持和现有 `handler` / `BattleService` 一致的依赖风格：

```java
package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.function.Consumer;

@Service
public class BattleGoodsService {

    @Autowired
    private BattleService battleService;

    @Autowired
    private EnhancedBattleSessionManager enhancedBattleSessionManager;
}
```

#### 推荐公开方法签名
第一阶段主干先保留 3 个公开入口；`useGoods` 作为预留签名即可。

```java
public class BattleGoodsService {

    public void buyGoods(long userId, int typeId) {
    }

    public void sellGoods(long userId, int goodsPos) {
    }

    public void moveGoods(long userId, int fromPos, int toPos) {
    }

    /** 第一阶段收尾项，提交 1 可先不接入 handler。 */
    public void useGoods(long userId, int goodsPos) {
    }
}
```

#### 推荐私有辅助方法签名
建议把 battle 定位、hero 解析、通知回写收成固定模板，避免 3 个公开方法重复复制：

```java
private void executeInBattle(long userId, Consumer<BattleSession> action) {
}

private Hero resolveHero(BattleSession session, long userId) {
    return null;
}

private void syncMutation(BattleSession session,
                          Hero hero,
                          BattleGoodsRuleService.GoodsMutationResult result) {
}
```

#### 推荐实现结构
建议 `buy/sell/move` 三个公开方法都采用同一模板：

```java
public void buyGoods(long userId, int typeId) {
    executeInBattle(userId, session -> {
        Hero hero = resolveHero(session, userId);
        if (hero == null) {
            return;
        }

        BattleGoodsRuleService.GoodsMutationResult result =
                session.getGoodsRuleService().buyGoods(hero, typeId);
        syncMutation(session, hero, result);
    });
}
```

其中：
- `executeInBattle(...)` 负责查 battle、查 session、`submitCommand(...)`
- `resolveHero(...)` 负责 `userId -> heroObjGuid -> Hero`
- `syncMutation(...)` 负责根据 `GoodsMutationResult` 决定是否发：
  - `notifyCurCp(...)`
  - `notifyGoodsInfoChanged(...)`
  - `notifyHeroInfoChanged(...)`

#### 为什么推荐 `void` 返回值
当前 `VirtualThreadBattleMessageHandler` 的 `goods` 入口本身就是 fire-and-forget 风格：
- 无同步回包结构
- 结果通过 battle 内 notify 体现

因此第一阶段不建议把 `buy/sell/move` 改成有返回值，否则会额外牵动 processor/协议侧语义。

---

### 二、`BattleGoodsRuleService` 骨架设计

#### 角色定位
`BattleGoodsRuleService` 是 **BattleSession 内的 goods 规则对象**，职责边界如下：
- 负责 buy/sell/move 的规则执行
- 负责 CP 扣减/返还
- 负责唯一限制校验
- 负责插槽选择与叠堆
- 负责 passive 挂载/卸载
- 负责属性效果增减
- 负责槽位扣减/销毁
- 负责自动使用（沿用当前实现）

它**不负责**：
- `userId -> battle` 定位
- processor 路由
- handler 参数空值校验

#### 推荐字段
按 battle 现有模式，先只持有 `BattleSession` 即可；其他依赖都可通过 `session` 或单例配置读取。

```java
package com.gzc.just.play.last.war.sceneserver.battle.goods;

import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.config.UnitConfigManager;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

import java.util.Set;

public class BattleGoodsRuleService {

    private final BattleSession session;

    public BattleGoodsRuleService(BattleSession session) {
        this.session = session;
    }
}
```

#### 推荐公开方法签名
第一阶段只暴露 3 个主动作即可：

```java
public class BattleGoodsRuleService {

    public GoodsMutationResult buyGoods(Hero hero, int itemTypeId) {
        return GoodsMutationResult.noop();
    }

    public GoodsMutationResult sellGoods(Hero hero, int goodsPos) {
        return GoodsMutationResult.noop();
    }

    public GoodsMutationResult moveGoods(Hero hero, int fromPos, int toPos) {
        return GoodsMutationResult.noop();
    }
}
```

#### 推荐返回对象
为了让上层明确知道“是否需要同步 CP / Goods / Hero”，建议把结果做成内部 `record`，不要把通知判断逻辑散落在 service 外层。

```java
public record GoodsMutationResult(
        boolean success,
        boolean cpChanged,
        boolean goodsChanged,
        boolean heroChanged) {

    public static GoodsMutationResult noop() {
        return new GoodsMutationResult(false, false, false, false);
    }

    public static GoodsMutationResult changed(boolean cpChanged,
                                              boolean goodsChanged,
                                              boolean heroChanged) {
        return new GoodsMutationResult(true, cpChanged, goodsChanged, heroChanged);
    }
}
```

#### 推荐内部枚举
当前 `handler` 里的 `GoodsDecreaseReason` 建议原样迁到规则服务内部：

```java
enum GoodsDecreaseReason {
    USE,
    SELL,
    COMPOSE
}
```

#### 推荐私有方法签名
以下方法基本就是从 `handler` 原样下沉，按“公开主动作 + 私有 helper”组织：

```java
private boolean consumeBuyGoodsCp(Hero hero,
                                  UnitConfigManager.GoodsCostType costType,
                                  int cost) {
    return false;
}

private boolean grantGoodsCp(Hero hero,
                             UnitConfigManager.GoodsCostType costType,
                             int amount) {
    return false;
}

private boolean hasGoodsUniqueConflict(Hero hero,
                                       UnitConfigManager.GoodsBuyConfig finalGoods,
                                       Set<Integer> consumeSlots) {
    return false;
}

private int resolveBuyGoodsInsertSlot(Hero hero,
                                      UnitConfigManager.GoodsBuyConfig finalGoods,
                                      Set<Integer> consumeSlots) {
    return -1;
}

private int getProjectedGoodsCount(Hero hero, int slot, Set<Integer> consumeSlots) {
    return 0;
}

private int resolveGoodsSpecialFlag(UnitConfigManager.GoodsBuyConfig goodsCfg) {
    return 0;
}

private int resolveBoughtGoodsCount(UnitConfigManager.GoodsBuyConfig goodsCfg) {
    return 0;
}

private int resolveGoodsSkillId(UnitConfigManager.GoodsBuyConfig goodsCfg) {
    return 0;
}

private void insertBoughtGoods(Hero hero,
                               int slot,
                               UnitConfigManager.GoodsBuyConfig goodsCfg,
                               boolean composed) {
}

private void applyGoodsRuntimeOnInsert(Hero hero,
                                       UnitConfigManager.GoodsBuyConfig goodsCfg) {
}

private void mountGoodsPassiveSkills(Hero hero,
                                     UnitConfigManager.GoodsBuyConfig goodsCfg) {
}

private void unmountGoodsPassiveSkills(Hero hero,
                                       UnitConfigManager.GoodsBuyConfig goodsCfg) {
}

private boolean hasRemainingGoodsPassive(Hero hero, int passiveSkillId) {
    return false;
}

private void applyGoodsEffects(Hero hero,
                               UnitConfigManager.GoodsBuyConfig goodsCfg,
                               boolean add) {
}

private int resolveGoodsRateDelta(UnitConfigManager.GoodsEffectConfig effectCfg) {
    return 0;
}

private int signedGoodsEffectDelta(int delta, boolean add) {
    return 0;
}

private void decreaseGoodsInSlot(Hero hero,
                                 int slot,
                                 GoodsDecreaseReason reason) {
}

private boolean tryAutoUseBoughtGoods(Hero hero,
                                      UnitConfigManager.GoodsBuyConfig goodsCfg) {
    return false;
}
```

#### 为什么这些 helper 不再显式传 `BattleSession session`
因为 `BattleGoodsRuleService` 本身就是 session 级对象，持有 `private final BattleSession session;`，所以：
- `mountGoodsPassiveSkills(...)`
- `unmountGoodsPassiveSkills(...)`
- `tryAutoUseBoughtGoods(...)`

都可以直接用 `this.session` 访问：
- `session.getPassiveSkillManager()`
- `session.getSkillManager(hero.getObjectId())`
- `session.notify*`（如后续确实需要）

这样比继续在每个 helper 间层层传 `BattleSession` 更符合当前 battle 子域对象的写法。

---

### 三、`BattleSession` 配套改造骨架

#### 目标
`BattleGoodsRuleService` 既然是 session 级规则对象，就应当和 `BattleSpaceService` / `BattleHurtRuleService` 一样，挂到 `BattleSession` 内部。

#### 推荐新增字段

```java
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsRuleService;

private final BattleGoodsRuleService goodsRuleService = new BattleGoodsRuleService(this);
```

#### 推荐新增 getter

```java
public BattleGoodsRuleService getGoodsRuleService() {
    return goodsRuleService;
}
```

#### 放置位置建议
建议把它放在这些 battle 子域对象附近：
- `spaceService`
- `notifyService`
- `hurtRuleService`

也就是作为另一个明确的 battle 子域组件，而不是塞进 `VirtualThreadBattleMessageHandler` 内部当私有工具类。

---

### 四、`VirtualThreadBattleMessageHandler` 改造后的目标结构

#### 改造目标
`handler` 在第一阶段完成后，应从“完整 goods 业务实现者”退化为“public 入口 + 参数校验 + 单行委托”。

它仍然保留 `public handle*` 方法签名，原因是：
- processor 路由无需改动
- 现有测试路由点不变
- 外部调用方感知最小

#### 推荐新增字段

```java
@Autowired
private com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService battleGoodsService;
```

#### 提交 1 的目标结构
在第一提交中，`buy/sell/move` 先切走，`useGoods` 暂时保留原实现。

```java
public void handleBuyGoods(Long userId, Integer typeId) {
    if (userId == null || userId <= 0 || typeId == null || typeId <= 0) {
        return;
    }
    battleGoodsService.buyGoods(userId, typeId);
}

public void handleSellGoods(Long userId, Integer goodsPos) {
    if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
        return;
    }
    battleGoodsService.sellGoods(userId, goodsPos);
}

public void handleMoveGoods(Long userId, Integer fromPos, Integer toPos) {
    if (userId == null || userId <= 0 || fromPos == null || fromPos < 0 || toPos == null || toPos < 0) {
        return;
    }
    battleGoodsService.moveGoods(userId, fromPos, toPos);
}

public void handleUseGoods(Long userId, Integer goodsPos) {
    // 提交 1 先保留原实现
}
```

#### 第一阶段结束时的目标结构
在第一阶段收尾提交里，再把 `useGoods` 也改成委托：

```java
public void handleUseGoods(Long userId, Integer goodsPos) {
    if (userId == null || userId <= 0 || goodsPos == null || goodsPos < 0) {
        return;
    }
    battleGoodsService.useGoods(userId, goodsPos);
}
```

#### 第一阶段结束后，`handler` 中应当删除的内容
当 `buy/sell/move/use + helper` 都迁完之后，`VirtualThreadBattleMessageHandler` 中这批内容应被移除：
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

`handler` 中保留的只是：
- `public handleBuyGoods(...)`
- `public handleSellGoods(...)`
- `public handleMoveGoods(...)`
- `public handleUseGoods(...)`

以及其他非 `goods` 子域逻辑。

---

### 五、推荐的实际落地顺序

#### 第一步：先把 `BattleGoodsRuleService` 放进 `BattleSession`
这是为了先建立 battle 子域对象的正确归属，后面 `BattleGoodsService` 才有稳定调用点。

建议顺序：
1. 新建 `BattleGoodsRuleService.java`
2. 在 `BattleSession` 里新增 `goodsRuleService` 字段与 getter
3. 先不改 `handler`

#### 第二步：把 helper 从 `handler` 下沉到 `BattleGoodsRuleService`
这一步的目标是：
- 方法实现换位置
- 行为不变
- 调用链暂时仍可由旧 `handler` 进入

建议先迁：
- `GoodsDecreaseReason`
- CP / unique / slot / effect / passive / decrease / autoUse 全部 helper

#### 第三步：新建 `BattleGoodsService`
此时它只负责：
- 定位 session
- `submitCommand(...)`
- 解析 hero
- 调 `session.getGoodsRuleService()`
- 做通知回写

#### 第四步：把 `handler` 的 `buy/sell/move` 改成单行委托
此时原有 `goods` 大段实现就可以从 `handler` 删除。

#### 第五步：最后再迁 `useGoods`
只有当前四步全部通过测试后，才建议把 `useGoods` 接到 `BattleGoodsService`。

---

### 六、测试改造影响

#### 直接受影响的测试
- `VirtualThreadBattleMessageHandlerGoodsAbsorbTest`
- `VirtualThreadBattleMessageProcessorRoutingTest`

#### 变化点 1：`handler` 测试将需要注入 `battleGoodsService`
当前很多测试是：
- `new VirtualThreadBattleMessageHandler()`
- 再用 `ReflectionTestUtils.setField(...)` 注入依赖

新增 `battleGoodsService` 后，相关 `handler` 单测也要补这一字段注入。

#### 变化点 2：行为测试应逐步从 `handler` 迁到新类
建议拆成两层：
- **`VirtualThreadBattleMessageHandler*Test`**：只验证参数校验与委托发生
- **`BattleGoodsServiceTest` / `BattleGoodsRuleServiceTest`**：验证买卖移动的真实行为语义

这样能让 `handler` 从“行为承载测试”退回“路由入口测试”，与重构目标一致。

---

### 七、最终建议

如果只追求**第一刀最稳**，建议就按下面的最小骨架落：
- `BattleGoodsService`：Spring `@Service`，只放 `buy/sell/move` 三个公开入口 + `executeInBattle/resolveHero/syncMutation`
- `BattleGoodsRuleService`：session 级对象，先承接当前 `handler` 里全部 `goods helper` 与 `buy/sell/move` 规则实现
- `BattleSession`：新增 `goodsRuleService` 字段与 getter
- `VirtualThreadBattleMessageHandler`：`buy/sell/move` 改为单行委托，`useGoods` 暂留本地

这样做的优点是：
- **边界清楚**：入口编排与规则执行分层明确
- **改动集中**：只新增 2 个类 + 改 2 个现有文件
- **风险可控**：第一提交不碰 `goods -> combat` 交叉点
- **便于后续继续拆**：第二阶段再把 `useGoods`、通知 facade、effect registry 继续拆细即可
