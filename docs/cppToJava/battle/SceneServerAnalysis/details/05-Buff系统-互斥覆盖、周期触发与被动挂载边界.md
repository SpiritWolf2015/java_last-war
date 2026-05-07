## 背景与范围

这篇文档专门解释 **C++ SceneServer 中 Buff 不是“一个简单的属性修改”，而是位于“效果链 → 持续运行态 → 视野同步 / 被动挂载 / 净化移除”之间的中层容器** 这件事。

它重点覆盖：

- `CSSSkillEffect_Buf` 在 `Begin / Update / End` 三个阶段里到底负责什么
- `RejectId / ReplaceId / ReplaceType` 三套规则如何共同决定“新 buff 失效 / 旧 buff 过期 / 同模型叠层”
- `asSkillStartModelList / asSkillIntervalModelList / asSkillEndModelList` 如何把 Buff 变成一个“持续触发的效果壳”
- `eEffectCAte_PassitiveSkill` 为什么会把 Buff 再挂成 `PassiveSkill`
- Buff 作为 `ChildSightObject` 如何对已有 watcher 和迟到 watcher 同步
- Java `BuffManager / BuffInstance / SightSystem / PassiveSkillManager` 的对应承载点与最新对齐结论


本文不展开：

- 伤害公式与最终扣血（见 `03-伤害结算-公式层与最终扣血链.md`）
- 被动技能本身的 ChildSight 补发细节（见 `05-被动技能-ChildSight与视野补发.md`）
- 其它复杂效果（`FLY / RANGE / LEADING / LINK`）的内部算法

---

## 结论摘要

- **Buff 在 C++ 里不是“改完属性就结束”，而是一个会持续 Update、会触发 start/interval/end 子效果、还能挂出被动技能的运行时效果对象。**
- **`CSSSkillEffect_Buf::Begin()` 先扫描目标当前 `GetBufArr()`，再分三类处理：互斥组 `RejectId`、覆盖组 `ReplaceId`、同模型 `ReplaceType`。** 这三类判断不能混成一个“stackable”开关。
- **`ReplaceType_Reset` 的真实语义是“旧实例尝试加层 + 一定刷新持续时间 + 新实例失效”。** 它不是“删除旧实例再创建新实例”，也不是“重置后连 DOT 节奏一起重算”。
- **Buff 的 interval 首跳语义被故意设计成“尽快触发”。** C++ 用 `m_tBeginDotMilsec = now - interval`，Java `BuffInstance` 也对齐成 `lastTickTime = startTime - interval`。
- **被动类 Buff 不是自己实现一套被动逻辑，而是在 `AddBuffEffect` 里转手挂 `PassiveSkill`。** 因此它和被动系统之间是“Buff 生命周期托管 passive”的关系。
- **Buff 自身也是 target 的 `ChildSightObject`。** C++ 依赖 `SSightMgr` 的 `childSet` 让已有 watcher 收到实时 `BuffEffect`，迟到 watcher 在 `OnAppearInSight` 时也能补到已有 Buff；Java 现已收口为 `BuffSightObject + SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject` 的显式 child object 链路。
- **`GSToGC.BuffEffect.time` 的口径应视为“剩余时间 remainingMs”，而不是已流逝时间。** Java 当前无论是 buff 注册/刷新后的可见性切换发送，还是迟到 watcher catch-up，最终都经 `BuffSightObject -> SightNotifyService.sendBuffAppear/sendBuffDisappear` 按 `buff.getRemainingTimeMsInt(nowMillis)` 发包；客户端也按 `pMsg.time / 1000.0f` 当作剩余时长消费。

- **`CSSEffectMgr::DirectAddBuff(...)` 说明 Buff 不一定要从完整技能状态机进来。** 它也可能被 battle/effect 层直接安上去，因此把 Buff 视为“技能状态机附属物”会低估它的独立运行态。
- **Java 主链与关键死亡清理边界现已对齐。** 当前 `BuffInstance.update(...)` 已补上与 C++ `非英雄施法者死亡则移除`、`目标死亡且 bIfClearAtDie=true 则移除` 对等的运行时清理语义；同时 `SkillConfigManager.parseSkillModelBufCfg(...)` 已把 C++ 二进制 Buff 配置里的 `bIfClearAtDie` 映射到 Java `EffectConfig.clearAtDie`。


---

## 关键类与职责

### 1. `CSSSkillEffect_Buf` / Java `BuffInstance`

这是 Buff 运行时本体。

- **C++ `CSSSkillEffect_Buf`** 负责：
  - 判断目标/阵营/类型是否合法
  - 扫描旧 buff 并做互斥 / 覆盖 / 叠层决策
  - 维护持续时间、interval 起点、重复层数
  - 在 Begin/Update/End 触发 start/interval/end 子效果
  - 必要时把 `EffectCate=PassitiveSkill` 变成真正的 `PassiveSkill`
  - 作为 `ISSightObject` 给 watcher 发 `BuffEffect`
- **Java `BuffInstance`** 负责：
  - 保存 `startTime / endTime / lastTickTime / currentStacks`
  - 承接刷新持续时间、SetExpired、interval 触发
  - 在 Begin/End 时挂载 / 卸载被动技能
  - 通过 `triggerIntervalNextEffects(...) / triggerEndNextEffects(...)` 对齐 C++ 子效果链

### 2. `CSSGameUnit` / Java `BuffManager`

这是“目标单位身上的 Buff 容器”。

- **C++ `CSSGameUnit`** 持有 `GetBufArr()`，里面存的其实是 **effect uniqueId**，真正的 Buff 实例要回到 `EffectMgr.GetEffect(uniqueId)` 反查。
- **Java `BuffManager`** 持有：
  - `allBuffs`：全部实例
  - `buffs / debuffs`：按类型分组的索引
  - `heartBeat(...)`：统一推进所有 Buff 并回收过期实例

### 3. `CSSEffectMgr` / Java `SkillEffectFactory + BuffManager`

这是 Buff 的上游入口层。

- **常规入口**：`CSSSkill -> CSSEffectMgr::AddEffectsFromCfg(...) -> AddEffect(...) -> CSSSkillEffect_Buf::Begin()`
- **绕过技能状态机的入口**：`CSSEffectMgr::DirectAddBuff(...)`
- **Java 对应**：`SkillEffectFactory` 的 `BUFF / DEBUFF` 分支最终落到 `target.getBuffManager().addBuff(...)`

### 4. `CSSBattle + CSSightMgr` / Java `SightSystem + SightNotifyService`

这层负责 Buff 的对外表现同步。

- **C++**：
  - `AddChildSightObject(target, buff)` 把 Buff 绑到 target 的 childSet
  - `SSightMgr` 在对象 appear/disappear、child bind/unbind、新 watcher 入场时调用 `OnAppearInSight/OnDisappearInSight`
  - `CSSSkillEffect_Buf::OnAppearInSight/OnDisappearInSight` 发送 `GSToGC::BuffEffect`
- **Java**：
  - 运行时 add/remove/refresh：`BuffManager -> SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject`
  - 新 watcher / 可见性切换：`SightSystem.sendAppear/sendDisappear(...)` 走 registry-first 分发，`BuffSightObject.onAppearInSight/onDisappearInSight` 再委托 `SightNotifyService.sendBuffAppear/sendBuffDisappear(...)`
  - 与被动技能 child-sight 共享同一套显式 child object 机制，只是协议分别为 `BuffEffect` 与 `NotifyPassitiveSkillLoad/UnLoad`


### 5. `CSSPassiveSkillMgr` / Java `PassiveSkillManager`

这层负责“被动类 Buff”挂出来的被动实例。

- **C++**：`AddPassiveSkill(target, passiveSkillId)` / `RevmovePassiveSkill(uniqueId)`
- **Java**：`addPassiveSkill(target, passiveSkillId, startTime)` / `removePassiveSkill(uniqueId)`

---

## 核心函数与调用链

### 1. 常规技能链进入 Buff

- **C++**
  - `CSSSkill::MakeSkillEffect(...)`
  - `CSSEffectMgr::AddEffectsFromCfg(...)`
  - `CSSEffectMgr::AddEffect(...)`
  - `CSSSkillEffect_Buf::Begin()`
- **Java**
  - `SkillEffectFactory` 命中 `BUFF/DEBUFF`
  - `target.getBuffManager().addBuff(config, caster, currentTime, startSkillUnit, sourceSkill)`
  - `BuffInstance.apply()` / `update()` / `remove()`

### 2. 直接入口：不经过技能状态机

- **C++**：`CSSEffectMgr::DirectAddBuff(...)`
  - 直接 `CreateSkillEffect(buffEffectId)`
  - 检查效果类型必须是 `eSkillEffectType_Buf`
  - 重新注入 `master / target / pos / dir / uniqueId / battle`
  - 如果 releaser 是召唤物/士兵且存在父英雄，会先重映射到父英雄
- **Java**：没有单独叫 `DirectAddBuff` 的 API，但 battle 内最终统一落到 `BuffManager.addBuff(...)`

### 3. 运行时主链

- **C++**
  - `Begin()`：
    - 做三类关系判断
    - `AddBuffEffect(FALSE)`
    - `target.AddBuf(uniqueId)`
    - `battle.AddChildSightObject(target, this)`
    - 触发 `asSkillStartModelList`
  - `Update()`：
    - 过期 / 到时 / 运行态失效则结束
    - 到 interval 点触发 `asSkillIntervalModelList`
  - `End()`：
    - 先触发 `asSkillEndModelList`
    - 再卸载属性或被动技能
    - 最后 `RemoveBuf + RemoveChildSightObject`
- **Java**
  - `BuffManager.addBuff(...)`：做互斥/覆盖/叠层决策
  - `BuffInstance.apply()`：真正挂属性/控制/被动
  - `BuffInstance.update()`：处理到期与 interval
  - `BuffManager.removeBuff(...)`：先发移除协议，再 `buff.remove(currentTime)` 做 end-list 与卸载

---

## 算法语义 / 技术细节

### 1. 三类关系不是一回事

#### 1.1 `RejectId`：互斥组

- 若新 buff 的 `RejectId != 0`，且目标身上已有 buff 的 `RejectId` 相同：
  - **C++**：当前新 buff 直接 `return eEC_EffectEnd`
  - **Java**：`BuffManager.addBuff(...)` 直接 `return false`
- 这类关系的语义是：**新实例根本不成立**，不是“删旧留新”。

#### 1.2 `ReplaceId`：覆盖组

- 若命中覆盖组：
  - **C++**：只保留一个 `pReplaceBuf` 指针，调用 `SetExpired()`，让旧实例在下一次 `Update()` 正常结束
  - **Java**：在快照里选择一个“最新实例”做 `setExpired(currentTime)`，同样不是立刻硬删
- 关键点：**覆盖并不等于同步 remove**。旧实例还要走正常 End 路径，才能触发 end-list、属性回退、被动卸载、BuffEffect End 消息。

#### 1.3 `ReplaceType`：同模型 buff 的堆叠策略

- `FORBIT`：同模型存在即拒绝新实例
- `RESET`：
  - 旧实例若层数未满则 `AddRepeatEffect`
  - **无论是否加层，都一定 `ResetTime / refresh`**
  - 新实例失效
- `SINGLE_CALCULATE`：
  - 允许多个同模型并存
  - `replaceTimes > 0` 时最多并存这么多实例

这里最容易误判的是：

- `ReplaceId` 是“覆盖另一个组”的规则
- `ReplaceType` 是“同模型如何处理”的规则
- 这两者是两个维度，不是同一个 `stackable` 开关

### 2. `RESET` 只刷新持续时间，不重置 interval 节奏

C++ 在 Begin 里把：

- `m_tBeginDotMilsec = now - interval`
- `m_tBeginMilsec = now`

而 `ResetTime()` 只改：

- `m_tBeginMilsec = now`

它**不会重写 `m_tBeginDotMilsec`**。

所以 `RESET` 的真实含义是：

- **刷新持续时间上限**
- **不打乱原有 DOT 节拍基准**

Java `BuffInstance.refresh(...)` 也显式写了：

- 只改 `startTime/endTime`
- 不改 `lastTickTime`

这正是对齐 C++ 的关键点之一。

### 3. 首跳 interval 为什么会“很快触发”

C++ 在构造运行态时故意把：

- `m_tBeginDotMilsec = now - interval`

这样下一次 `Update()` 很容易直接满足：

- `m_tBeginDotMilsec + interval <= currentTime`

Java `BuffInstance` 对齐成：

- `lastTickTime = startTime - interval`

这意味着：**Buff 的 DOT 并不是必须先完整等一个 interval 才出第一次效果**，而是为了尽量贴近 C++ 的“上身后尽快进入节拍”。

### 4. Buff 的 start / interval / end 三段子效果链

#### 4.1 Start

- **C++**：`asSkillStartModelList`
- **Java**：在 Buff 建立时已经完成主效果挂载，start-list 更多保留在上游效果链展开里；当前文档重点是 interval/end 的显式对齐

#### 4.2 Interval

- **C++**：`Update()` 到点后 `AddEffectsFromCfg(asSkillIntervalModelList, ...)`
- **Java**：
  - 若配置已有 `intervalNextEffects/Ids`，则由 `triggerIntervalNextEffects(...)` 走效果链
  - 若没有 intervalNext 链，才允许走 HOT/DOT 的 baseValue 兜底
- 这一步的关键是：**已有 interval 链时不能再额外用 baseValue 兜底，否则会双触发。**

#### 4.3 End

- **C++**：`End()` 一开始就触发 `asSkillEndModelList`
- **Java**：`BuffInstance.remove(currentTime)` 也先 `triggerEndNextEffects(currentTime)`，然后才做属性恢复 / 被动卸载

### 5. 被动类 Buff：不是自己实现被动，而是托管被动实例

#### 5.1 Begin 时挂 passive

- **C++**：`eEffectCAte_PassitiveSkill` 时，`AddBuffEffect(FALSE)` 内调用 `PassiveSkillMgr.AddPassiveSkill(target, passiveSkillId)`
- **Java**：`tryMountPassiveSkillFromBuff(repeatApply)` 内调用 `PassiveSkillManager.addPassiveSkill(target, passiveSkillId, startTime)`

#### 5.2 Repeat 不重复挂 passive

- **C++**：注释直接写明“被动只能添加一次”
- **Java**：`repeatApply=true` 时直接返回，且 `passiveSkillUniqueId > 0` 时不重复挂载

#### 5.3 End 时对称卸载

- **C++**：`RevmovePassiveSkill(m_passitiveSkillID)`
- **Java**：`removePassiveSkill(passiveSkillUniqueId)`

这说明“被动类 Buff”的本质是：

- Buff 负责生命周期
- Passive 负责触发逻辑与长时 effect
- 两者不是重复实现，而是层层托管

### 6. Buff 的可见性不是普通广播，而是 ChildSight 跟随 target

#### 6.1 C++：Buff 自己就是 target 的 child

- Begin：`battle.AddChildSightObject(target, this)`
- End：`battle.RemoveChildSightObject(target, this)`
- `SSightMgr` 在下面几类场景都会调 child 的 `OnAppearInSight/OnDisappearInSight`：
  - parent 初次进入某个 sight
  - 新 watcher 加入时
  - child bind/unbind 时
  - parent 离开 sight 时

所以 C++ 的语义不是“Buff 变化时广播一下就完”，而是：

- **Buff 的运行态可见性跟随 target 的视野可见性持续存在**

#### 6.2 Java：Buff 已收口到显式 child object 链

- **运行时 add/remove/refresh**：`BuffManager -> SightSystem.registerBuffSightObject/refreshBuffSightObject/unregisterBuffSightObject`
- **新 watcher / 可见性切换**：`SightSystem.sendAppear/sendDisappear(...) -> BuffSightObject.onAppearInSight/onDisappearInSight -> SightNotifyService.sendBuffAppear/sendBuffDisappear(...)`
- **回归测试**：`SightBuffSyncTest`

这一步很重要，因为它和被动技能 child object 共享的是**同一套 parent-child 视野机制**，只是协议不同：

- Buff 的 child-sight 事件：发 `BuffEffect`
- 被动的 child-sight 事件：发 `NotifyPassitiveSkillLoad/UnLoad`


### 7. 净化为什么一定要理解 Buff 运行态

`CSSSkillEffect_Purification` / Java `BuffManager.purify(...)` 都不是“直接改配置”，而是从 **当前活跃 Buff 实例集合** 里筛掉目标：

- `BY_TYPE`
- `BY_ID`
- `BY_EFFECT`

这说明：

- 净化操作的对象不是“技能配置”，而是 **运行中的 BuffInstance / CSSSkillEffect_Buf**
- 只有把 Buff 理解为独立运行时对象，才能正确理解 Purify 的边界

---

## 为什么这样设计

### 1. 把 Buff 做成效果系统里的中层容器，能显著提高配置复用度

如果 Buff 只是“一次性改属性”：

- interval DOT/HOT 要另写系统
- end-list 要另写系统
- 被动挂载要另写系统
- watcher 同步也要另写系统

把 Buff 做成 `SkillEffect` 子类后：

- 统一复用 `EffectMgr` 的 Begin/Update/End 生命周期
- 统一复用效果链展开
- 统一复用 uniqueId 与视野对象机制

### 2. 覆盖旧实例不立即 delete，是为了让副作用有机会走完整收尾链

`ReplaceId` 命中后只 `SetExpired()`，而不立刻移除，收益是：

- end-list 还能触发
- 属性回退不会丢
- 被动卸载不会漏
- watcher 会收到正确的 End

### 3. ChildSightObject 让 Buff 表现天然跟随 target 的可见性

这比“每次手动遍历 watcher 广播”稳定得多：

- parent appear 时 child 一起补发
- parent disappear 时 child 一起收回
- 新 watcher 迟到进来时也能自动看到已有 child

---

## 优点 / 局限 / 坑点

### 优点

- **配置驱动能力强**：start / interval / end 都能继续挂效果链
- **运行态表达完整**：可以独立过期、被覆盖、被净化、被视野补发
- **跨系统耦合可控**：被动、视野、净化都通过运行态实例衔接，而不是散落在技能入口里

### 局限

- **调用链长**：技能入口、效果链、Buff、Passive、Sight 分散在多个模块
- **同模型 / 覆盖组 / 互斥组容易混淆**：迁移时一不小心就把 `ReplaceId` 和 `ReplaceType` 写混
- **视觉同步有两套“child”概念**：Buff child-sight 与 Passive child-sight 很像，但消息和承载点不同

### 坑点

- **`RESET` 不是删旧建新**，而是旧实例加层/刷新，新实例失效
- **刷新持续时间不等于重置 interval 节拍**
- **`SetExpired` 是“尽快在下一次 update 结束”，不是立刻删实例**
- **被动类 Buff 只应挂一次被动实例**，重复叠层不能重复挂 passive
- **Buff 快照补发与 Passive 快照补发是两条链**，不能因为都属于 ChildSight 就合并实现

---

## Java 迁移提示

- **必须保住三类关系的区分**：`RejectId`、`ReplaceId`、`ReplaceType` 不是一个概念。
- **`ReplaceId` 命中时不要立刻 remove 旧实例**，应保留“先置过期、下一次 tick 正常结束”的收尾语义。
- **`RESET` 刷新时不要重置 interval 基线**，否则 DOT/HOT 节拍会与 C++ 跑偏。
- **Buff 的运行时 add/remove 与迟到 watcher 快照都要有**；只做挂载时即时同步不够，只做父对象 appear 时的 child 补发也不够。

- **被动类 Buff 要把 passive mount/unmount 当作 Buff 生命周期的一部分**，而不是独立旁路逻辑。
- **直接安 Buff 的入口也要保持 master 语义正确**；尤其召唤物/士兵来源的 Buff，不能丢掉父英雄归属。
- **本轮 Java 已补齐的关键长尾点有两个**：
  - `BuffInstance.update(...)` 已补上与 C++ “非英雄施法者死亡则移除” 对等的清理
  - `SkillConfigManager.parseSkillModelBufCfg(...) + EffectConfig.clearAtDie` 已补上与 C++ `bIfClearAtDie` 对等的“目标死亡按配置移除 buff”运行态边界
- **回归覆盖**：`BuffRuleTest` 覆盖死亡清理分支，`SkillConfigManagerBuffCfgParseTest` 覆盖 `bIfClearAtDie` 二进制配置映射

---

## 源码定位

### C++

- `SceneServer/SSBattleMgr/SSSkillEffect_Buf.cpp`
  - `Begin()`
  - `Update(...)`
  - `End()`
  - `AddBuffEffect(...)`
  - `AddRepeatEffect()`
  - `ResetTime()`
  - `SetExpired()`
  - `OnAppearInSight(...)`
  - `OnDisappearInSight(...)`
- `SceneServer/SSBattleMgr/SSEffectMgr.cpp`
  - `DirectAddBuff(...)`
- `SceneServer/SSBattleMgr/SSightMgr.cpp`
  - `AddChildSightObject(...)`
  - `RemoveChildSightObject(...)`
  - `CheckObjectInSight(...)`
- `SceneServer/SSBattleMgr/SSSkillEffect_Purification.cpp`
- `SceneServer/SSBattleMgr/SSPassiveSkillMgr.cpp`

### Java

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/buff/BuffManager.java`
  - `addBuff(...)`
  - `removeBuff(...)`
  - `heartBeat(...)`
  - `purify(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/buff/BuffInstance.java`
  - `apply()`
  - `update(...)`
  - `remove(...)`
  - `addRepeatEffect(...)`
  - `refresh(...)`
  - `setExpired(...)`
  - `triggerIntervalNextEffects(...)`
  - `triggerEndNextEffects(...)`
  - `tryMountPassiveSkillFromBuff(...)`
  - `tryUnmountPassiveSkillFromBuff()`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SightSystem.java`
  - `sendAppear(...)`
  - `sendBuffSnapshotForUnit(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleNotifyService.java`
  - `notifyBuffEffect(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/passive/PassiveSkillManager.java`
- `java_last-war/scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/buff/BuffRuleTest.java`
- `java_last-war/scene-server/src/test/java/com/gzc/just/play/last/war/sceneserver/battle/system/SightBuffSyncTest.java`
