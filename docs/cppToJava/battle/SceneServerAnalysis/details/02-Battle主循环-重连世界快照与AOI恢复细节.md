## 背景与范围

这篇文档专门解释 **C++ SceneServer 中“玩家断线后重新加载战场时，世界快照为什么能恢复、AOI 为什么要重建、哪些协议属于公共世界快照、哪些属于英雄私有快照”** 这一条链路。

它重点覆盖：

- `LoadBattleComplete` 之后的重连恢复入口
- `CSSBattle::UserReconnectToBattleSS(...)` / `BattleSession.sendReconnectWorldSnapshots(...)` 的主时序
- watcher 可见集为什么要先清理再重建
- self `GOAppear`、AOI diff、`BroadcastBattleHeroInfo`、死亡态补发、英雄私有快照之间的先后关系
- ChildSight / buff / passive 在重连恢复里如何跟着父对象一起补发

本文不展开：

- 首次进入战场（非重连）的完整流程
- 普通非重连场景下的 AOI 增量心跳细节（详见 `07-视野系统-AOI与Watcher补发机制.md`）
- 所有私有协议字段的逐字段解释

---

## 结论摘要

- **C++ 的重连恢复不是“重新创建 battle”，而是“在 battle 已经持续运行的前提下，给该玩家重建 watcher 可见集并补发当前世界状态”。**
- **`UserReconnectToBattleSS(...)` 的关键顺序是：先补 battle 时序快照，再清理旧 sight 关系，先把自己英雄重新 appear 给自己，然后再把 watcher 挂回 AOI 做全量重扫。**
- **公共世界快照与私有英雄快照在 C++ 中是分层发送的。** 前者包括 `BattleStateChange/BattleDelayTime/BattleSpanTime/GOAppear/HeroInfo/State/BroadcastBattleHeroInfo`，后者主要由 `UserAskReconnect()` 补 `GoodsInfo/SkillInfo/Fury/Absorb`。
- **AOI 恢复的本质不是“重发所有对象”，而是“把该 watcher 当作新加入视野的观察者处理一次”。** 因此 `AddWatcherAndCheck(...)` / Java `tick(...)` 都会触发“新 watcher 全量检查”。
- **ChildSight 语义在重连时仍然成立。** C++ 通过 `childSet` 跟随父对象 appear/disappear；Java 当前则通过 `GameUnitSightAdapter -> SightNotifyService.sendUnitsAppear/sendUnitsDisappear -> notifyBoundChildAppearForWatcher/notifyBoundChildDisappearForWatcher` 触发显式 child object 事件，继续补发 buff / passive / 其它 child snapshot。

- **Java 当前主链已经基本对齐 C++：** `BattleDelayTime/BattleSpanTime -> rebuildWatcherVisibilityForReconnect -> BroadcastBattleHeroInfo -> 死亡态 RebornTimes -> 私有快照`。
- **当前剩余差异不在“有没有快照”，而在 watcher 清理时机。** C++ 在 `OnUserOffline(...)` 会立即 `RemoveISSUserToSight(...)`；Java 当前主要依赖 offline 标记、`onPlayerRemoved(...)` 与重连时 `rebuildWatcherVisibilityForReconnect(...)` 清理旧可见集，断线当帧的清理强度略弱。

---

## 关键类与职责

### 1. C++ `CSSBattleMgr` / `CSSBattle`

- `CSSBattleMgr::OnMsgFromGC_LoadBattleComplete(...)`：客户端加载完成后的真正恢复入口。
- `CSSBattle::UserReconnectToBattleSS(CSSUser *piUser)`：战场内重连恢复主函数，负责 battle 状态快照、AOI 恢复、榜单补发与私有快照衔接。
- `CSSBattle::OnUserOffline(...)` / `OnUserOnline(...)`：负责离线标记、重连标记与 sight 关系清理的前置状态维护。

### 2. C++ `CSSHero`

- `OnAppearInSight(...)`：英雄对象进入 watcher 视野时补 `HeroInfo` 等附加快照。
- `UserAskReconnect()`：重连后补发英雄私有协议，如 `GoodsInfo/SkillInfo/FuryValue/FuryState/AbsorbRes`。
- 死亡态相关状态也会在重连后补发，例如 `NotifyHeroRebornTimes`。

### 3. C++ `CSSightMgr` / `CSSight`

- `AddWatcherAndCheck(...)`：把 watcher 挂回某个 sight 后，对所有 object 做一次全量“是否在视野中”检查。
- `CheckObjectInSight(...)`：决定 appear/disappear，并把 child objects 一并补发。
- `CSSight::AddWatcher(...)` / `IsInSight(...)`：底层 watcher 集与距离/Light 规则。

### 4. Java `VirtualThreadBattleMessageHandler` / `BattlePhaseAppService`

- `handleLoadBattleComplete(...)` / `markPlayerLoadComplete(...)`：承接 `LoadBattleComplete`，在 battle 已经 `IN_PROGRESS` 且玩家带 `reconnected` 标记时，触发 world snapshot replay。
- 这里的职责相当于 C++ `OnMsgFromGC_LoadBattleComplete(...)` 的 Java phase/handler 拆分版。

### 5. Java `BattleSession`

- `sendReconnectWorldSnapshots(long playerGuid)`：Java 重连世界快照主函数。
- `sendReconnectHeroPrivateSnapshots(long playerGuid)`：Java 私有快照补发收口。
- `broadcastBattleHeroInfoSnapshot()`：把当前 `BattleUserInfo/Hero` 统计回放给重连客户端。

### 6. Java `SightSystem` / `CssSightMgr`

- `rebuildWatcherVisibilityForReconnect(...)`：清理旧可见集、重放 self appear、再做 watcher 全量可见性重建。
- `sendAppear(...)` / `sendDisappear(...)`：真正把 `GOAppear/HeroInfo/Buff/Passive/State/SummonLife/AltarIcon` 等快照发出去。
- `CssSightMgr.tick(...)`：统一计算 watcher 新可见对象与消失对象，并扩展 child objects。

### 7. Java `BattleNotifyService` / `BattleReconnectAssembler`

- `BattleNotifyService`：承接具体协议构包与下行路由。
- `BattleReconnectAssembler`：承接 `HeroList/BattleStateChange/NotifyReconnectInfo` 等战斗外层组包。

---

## 核心函数与调用链

### 1. C++ 重连恢复入口主链

`CSSBattleMgr::OnMsgFromGC_LoadBattleComplete(...)`
→ `pInfo->bIfLoadComplete = TRUE`
→ 若 battle 已经 `Playing`
→ `CSSBattle::UserReconnectToBattleSS(m_pMsgUser)`

这里要注意：

- 客户端“加载完成”只是一个闸门。
- 真正的恢复逻辑不在 Gate/Msg 层，而在 battle 运行时内部。

### 2. C++ `UserReconnectToBattleSS(...)` 的关键时序

主干顺序可以概括为：

1. 单播 `BattleStateChange`
2. 单播 `SyncBattleDelayTime`
3. 单播 `SyncBattleSpanTime`
4. `RemoveISSUserToSight(...)`，先清掉旧 watcher 关系
5. 对自己的 hero 执行 `OnAppearInSight(...)`，先把 self appear 给自己
6. `AddISSUserToSight(...)`，把 watcher 重新挂回 battle sight
7. 广播/单播 `PostMsgToGC_BattleHeroInfo(...)`
8. `SyncState(...)`，把对象状态补齐
9. 若 hero 已死亡，则补 `RebornTimes`
10. `pHero->UserAskReconnect()`，补英雄私有快照

这条顺序的关键设计点是：

- **先清旧可见关系，再重建新关系**，避免客户端沿用陈旧 visible set。
- **先保证自己英雄对自己可见**，再让 watcher 做全量对象扫描。
- **公共世界快照先于私有运行态快照**，这样客户端能先拿到“此刻世界是什么样”，再拿到“我自己包里/技能栏/怒气槽是什么样”。

### 3. C++ AOI 恢复为什么要复用 `AddWatcherAndCheck(...)`

`AddISSUserToSight(...)` 最终会落到 `CSSightMgr::AddWatcherAndCheck(...)` 一类逻辑：

- 把 watcher 挂进对应 sight
- 遍历当前 sight 中的 object
- 对每个 object 执行 `CheckObjectInSight(...)`
- 对新进入可见集的对象触发 `OnAppearInSight(...)`
- 若对象挂了 childSet（buff、passive、link/range 类 child sight 对象等），child 也一并跟着补发

这意味着 C++ 的恢复方式本质上是：

> **把重连 watcher 当成“刚刚重新进入这个 sight 的新观察者”，而不是单独写一套重连专用快照遍历逻辑。**

### 4. Java 重连恢复入口主链

Java 侧主链已经拆分成 handler/phase/session 三层：

`handleLoadBattleComplete(...)`
→ `battleService.markPlayerLoadComplete(uid)`
→ 若 `reconnected=true` 且 battle 已 `IN_PROGRESS`
→ `BattleSession.sendReconnectWorldSnapshots(uid)`

当前仓库里这一语义同时能在 `VirtualThreadBattleMessageHandler` 与 `BattlePhaseAppService` 看到收口后的桥接痕迹。

### 5. Java `sendReconnectWorldSnapshots(...)` 的主顺序

`BattleSession.sendReconnectWorldSnapshots(long playerGuid)` 的核心顺序是：

1. `sendReconnectBattleTimingSnapshots(playerGuid)`
   - 补 `BattleDelayTime(235)` / `BattleSpanTime(129)`
2. `sightSystem.rebuildWatcherVisibilityForReconnect(...)`
   - 清理旧 visible 集并重放世界对象 snapshot
3. `broadcastBattleHeroInfoSnapshot()`
   - 回放 `BroadcastBattleHeroInfo(55)`
4. 若玩家英雄当前处于死亡态
   - 补单播 `NotifyHeroRebornTimes(53)`
5. `sendReconnectHeroPrivateSnapshots(playerGuid)`
   - 补 `GoodsInfo/SkillInfo/FuryValue/FuryState/AbsorbRes`

可以看出，Java 现在已经明确按“世界快照层”和“私有运行态层”拆开，不再把所有重连内容糊在一个函数里。

### 6. Java `rebuildWatcherVisibilityForReconnect(...)` 的核心动作

`SightSystem.rebuildWatcherVisibilityForReconnect(...)` 的关键步骤是：

1. `clearWatcherVisibility(watcherGuid, false)`，清旧 visible cache，但保留当前 sight override 上下文
2. 读取该玩家当前对应的 hero object
3. 先对 self hero 做一次 `sendAppear(...)`
4. 再通过 `CssSightMgr.tick(...)` / diff 逻辑重建该 watcher 对其它对象的可见集
5. 对新增可见对象走统一 `sendAppear(...)`
6. 对已不可见对象走统一 `sendDisappear(...)`

这个顺序与 C++ 的“先 self appear，再 AddWatcherAndCheck”意图是一致的。

### 7. `sendAppear(...)` / `sendDisappear(...)` 真正补了什么

Java 当前 `SightSystem.sendAppear(...)` 已经不只是一个 `GOAppear`：

- `GOAppear`
- buff snapshot
- `HeroInfo`
- `SummonLife`
- `State`
- `AltarIcon`
- passive snapshot（对齐 `hasStartEffect` 被动）

而 `sendDisappear(...)` 也不是只发 `DisappearInfo`：

- 先对 child buff / passive 做 unload/disappear
- 再发父对象 `DisappearInfo`

因此 Java 已把 C++ 里“对象进入视野时不仅要看到位置，还要看到附着运行态”的主干语义补齐了。

### 8. 离线与重连标记链

C++ 侧离线时通常会：

- `bIfLoadComplete = FALSE`
- `bIfReconnect = TRUE`
- 记录 `offLineTime`
- 立即 `RemoveISSUserToSight(...)`
- 30 秒后可能触发 AI reset 之类的离线收束逻辑

Java 侧当前主干是：

- `BattleService.handlePlayerDisconnection(...)` / `BattleEntryAppService.handlePlayerDisconnect(...)`
- 标记 `offline/reconnected/offlineTime`
- 不直接把 battle 成员移除
- 在 `onPlayerRemoved(...)` 或重连时 `rebuildWatcherVisibilityForReconnect(...)` 清理可见集

所以 Java 更偏“保留成员运行态，重连时重建观察视图”；C++ 更偏“断线即先拆 watcher，再等待重入”。

---

## 算法语义 / 技术细节

### 1. 为什么重连恢复一定要分“公共世界快照”和“私有快照”

因为这两类信息的订阅范围不同：

- **公共世界快照**：任何 watcher 在 AOI 中都应该看到，必须走 AOI/广播语义。
- **私有快照**：只有该玩家自己能看到，不能跟 `sendAppear(...)` 混在一起。

如果把两类消息混发：

- 很容易把私有信息错发给其他 watcher
- 也很容易在客户端侧产生“对象已出现，但技能栏/怒气槽还没恢复”的半初始化状态

### 2. 为什么 self hero 要先 appear 给自己

self hero 是 watcher 恢复的锚点：

- 先有自己的对象实体
- 才能继续正确解释自己的状态、技能、怒气和可见对象列表

C++ 先 `pHero->OnAppearInSight(...)`，Java 先 `sendAppear(selfHero)`，都在表达同一个工程意图：

> **先把“我自己是谁、我站在哪里”恢复出来，再谈世界其它对象。**

### 3. AOI 恢复本质是“新 watcher 全量 diff”

无论是 C++ `AddWatcherAndCheck(...)`，还是 Java `clearWatcherVisibility + tick(...)`，核心都不是“手写一份重连对象列表”，而是：

- 清理旧缓存
- 把 watcher 重新放进 sight
- 按当前世界真实状态重新计算一次可见集

这种方式的收益是：

- 重连逻辑自动继承正常 AOI 规则
- child sight / buff / passive / OB / CAMP 等规则不需要单独复制一套
- 一旦 AOI 基础逻辑升级，重连恢复也自动受益

### 4. ChildSight 是重连恢复里最容易漏的隐式副作用

如果只补父对象 `GOAppear`，但不补 child snapshot，会出现：

- Buff 已经存在，但重连 watcher 看不到 buff 表现
- 被动 start effect 已经存在，但客户端不显示
- Link/Range 等附着对象可见性缺失

C++ 通过 `childSet` 跟父对象一起 appear/disappear；Java 则通过 parent-child 绑定后的 registry-first `sendAppear/sendDisappear(...)` 分发，在父对象进出视野时经 `notifyBoundChildAppearForWatcher/notifyBoundChildDisappearForWatcher` 触发 Buff / Passive 等 child object 事件来补齐同类语义。


### 5. `BroadcastBattleHeroInfo` 为什么要放在 AOI rebuild 之后

因为榜单/统计不是 object-level snapshot，而是 battle-level snapshot。

把它放在 AOI rebuild 之后有两个好处：

- 先让客户端恢复“场景里有哪些对象”
- 再恢复“战场统计榜单是什么”

这与 C++ `PostMsgToGC_BattleHeroInfo(...)` 落在 watcher 恢复之后的顺序一致。

### 6. 死亡态补发是重连恢复里单独存在的一条补丁链

死亡英雄不能只靠 `State` 或 `GOAppear` 自然推导：

- 客户端往往还需要复活倒计时 / 可购买复活次数
- 因此 C++ / Java 都有单独的 `RebornTimes` 补发

这说明“重连恢复”并不是一次性大包，而是：

- AOI object snapshot
- battle scoreboard snapshot
- hero-private snapshot
- death-special snapshot

这几层拼起来的结果。

---

## 为什么这样设计

### 1. 复用正常 AOI 逻辑，避免维护两套可见性系统

如果专门为重连再写一套“列出所有该看到的对象”的逻辑：

- 需要重复处理距离判定、阵营视野、OB 视野、child objects、隐身/反隐等规则
- 很容易和日常 AOI 心跳逐渐分叉

所以更好的方案是：

> **把重连 watcher 视作“新 watcher 入场”，直接复用 AOI 基础设施。**

### 2. 把私有快照放在世界快照之后，保证客户端恢复顺序稳定

客户端通常先需要知道：

- battle 是否仍在进行
- 自己对象是否存在
- 周围单位和状态是否恢复

之后再恢复：

- 技能栏
- 背包
- 怒气
- 吸附槽

这是典型的“世界先行，私有后补”的分层恢复设计。

### 3. 断线状态与 watcher 状态解耦

battle 成员是否仍然存在，与 watcher 当前是否挂在 sight 上，不一定是同一件事。

- C++ 更强调断线时先拆 watcher
- Java 更强调保留 player/unit runtime，再在需要时重建 watcher 可见集

两边工程实现不同，但核心设计都是：

- **不要把玩家 runtime 直接等同于当前可见性订阅状态。**

---

## 优点 / 局限 / 坑点

### 优点

- **公共/私有快照分层清晰**：协议责任边界明确。
- **重连恢复复用 AOI 基础设施**：child sight、被动、buff、OB/CAMP 规则天然继承。
- **时序稳定**：battle 时间、self object、visible objects、榜单、私有快照的顺序比较固定。
- **易于回归测试**：可以分别测 `LoadBattleComplete` 桥接、AOI rebuild、private snapshot、assist 榜单回放。

### 局限

- **调用链跨模块很深**：battle phase、session、sight、notify、hero runtime 都有参与。
- **隐式副作用多**：`sendAppear(...)` 并不只是 `GOAppear`，还会带上 buff / passive / state。
- **容易产生“部分恢复成功”的假象**：若只看 object 已出现，可能忽略榜单或私有快照未恢复。

### 迁移时最容易踩的坑

- 只补 `NotifyReconnectInfo` / `HeroList`，**漏掉 `LoadBattleComplete` 之后的世界快照 replay**
- 只补 `GOAppear`，**漏掉 `HeroInfo/State/Buff/Passive/SummonLife/AltarIcon`**
- 只做世界快照，**漏掉 `GoodsInfo/SkillInfo/Fury/AbsorbRes` 私有快照**
- 没有清理旧 visible cache，**导致客户端残留陈旧 AOI 对象**
- 没有单独补死亡态信息，**导致重连后复活倒计时错误**

---

## Java 迁移提示

如果后续继续验收或补长尾语义，建议重点盯住下面几条：

1. **继续保住“world snapshot 在前、private snapshot 在后”的分层顺序**
2. **继续保住 self hero 先 appear，再做 watcher 全量 diff 的顺序**
3. **不要绕过 `sendAppear/sendDisappear` 直接手拼重连消息**，否则容易漏 child/buff/passive snapshot
4. **断线清理时机继续向 C++ 靠拢验收**：关注 `OnUserOffline -> RemoveISSUserToSight` 与 Java 当前 offline 标记模式的差异
5. **联调时优先验证四类特殊对象**：死亡英雄、召唤物、祭坛建筑、带 `hasStartEffect` 的被动技能
6. **继续以 AOI 新 watcher 视角写测试**，而不是只断言某个协议发过一次

---

## 源码定位

### C++ 重连入口与 battle 恢复

- `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp`
  - `OnMsgFromGC_LoadBattleComplete(...)`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `UserReconnectToBattleSS(...)`
  - `OnUserOffline(...)`
  - `OnUserOnline(...)`
  - `AddISSUserToSight(...)`
  - `RemoveISSUserToSight(...)`
- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
  - `PostMsgToGC_BattleHeroInfo(...)`
  - `PostMsgToGC_NotifyReconnectInfo(...)`

### C++ 视野/AOI 恢复基础设施

- `SceneServer/SSBattleMgr/SSightMgr.cpp`
  - `AddWatcherAndCheck(...)`
  - `CheckObjectInSight(...)`
  - `AddChildSightObject(...)`
  - `RemoveChildSightObject(...)`
- `SceneServer/SSBattleMgr/SSight.cpp`
  - `AddWatcher(...)`
  - `IsInSight(...)`
- `SceneServer/SSBattleMgr/SSHero.cpp`
  - `OnAppearInSight(...)`
  - `UserAskReconnect()`

### Java 重连恢复入口与 session facade

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/handler/VirtualThreadBattleMessageHandler.java`
  - `handleLoadBattleComplete(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/phase/BattlePhaseAppService.java`
  - `markPlayerLoadComplete(...)` 相关重连 replay 分支
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`
  - `sendReconnectWorldSnapshots(...)`
  - `sendReconnectHeroPrivateSnapshots(...)`
  - `broadcastBattleHeroInfoSnapshot()`

### Java AOI / snapshot 补发主干

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/SightSystem.java`
  - `rebuildWatcherVisibilityForReconnect(...)`
  - `clearWatcherVisibility(...)`
  - `sendAppear(...)`
  - `sendDisappear(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/sight/cssight/CssSightMgr.java`
  - `tick(...)`
  - `doSightDiff(...)`
  - `expandAppearWithChildren(...)`
  - `expandDisappearWithChildren(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/system/BattleNotifyService.java`
  - 各类 hero/private/passive snapshot helper

### 相关回归测试

- `BattleSessionReconnectWorldSnapshotsTest`
- `VirtualThreadBattleMessageHandlerPhaseBridgeTest`
- `SightNewWatcherSnapshotTest`
- `SightBuffSyncTest`
- `PassiveSkillSightSnapshotTest`
- `SightReliveStateSyncTest`

---

## 一句话记忆法

> **重连恢复不是“把战场重新打一遍”，而是“把这个玩家重新当成一个新 watcher 挂回当前 battle，然后按 AOI 规则补完公共世界快照，再补他自己的私有运行态”。**

## 补充结论（2026-12-06）：正常开局路径的四条开局同步

> 本节按只增不改追加，不覆盖上文既有结论。server token `ss`；C++ 只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`。

- 本文登记的是**重连世界快照**路径的 `SyncBattleDelayTime` / `SyncBattleSpanTime`
  （C++ `SSBattle.cpp:919-920`）；C++ 的这两条时间消息本就同时服务开局与重连。
- change `fix-battle-static-and-economy-sync` 补齐的是**正常开局路径**：
  `SSBattle.cpp:403-410` 英雄创建循环内 `ChangeCP(400*1000)` / `SyncCpToCl` / `SyncBattleDelayTime`，
  以及 `:553-562` 解锁时循环 `SyncBattleSpanTime`；Java 落点与 tick 接线见新增文档
  `details/02-Battle主循环-英雄初始CP与开局四条同步.md` 与 `08-Java迁移代码对照表.md` §36。
- 修复前 Java 只在重连路径调用 `refreshBattleRushTimingState` 与两个 send 方法，
  故 `CurCP` / `BattleDelayTime` / `BattleSpanTime` 开局均不下发；本轮不改变重连快照的分层顺序，
  仅抽出 `sendBattleDelayTimeToUser` 组包供开局（完整值）与重连（剩余值）共用。
