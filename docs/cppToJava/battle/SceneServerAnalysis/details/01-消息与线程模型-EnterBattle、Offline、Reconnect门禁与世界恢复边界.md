## 背景与范围

这篇文档专门解释 **`EnterBattle / Offline / NetInfoChange / LoadBattleComplete` 这几类边界消息，到底各自负责到哪一层为止，什么时候只是“外层门禁/路由恢复”，什么时候才真正进入 battle 内世界恢复**。

它重点覆盖：

- C++ `OnUserOnline / OnUserOffline / PostMsgToGC_EnterBattleState / UserReconnectToBattleSS` 的职责切分
- C++ `guid/netInfo` 快表、watcher 可见性、`bIfReconnect/bIfLoadComplete/offLineTime` 运行态之间的边界
- Java `NotifyUserOnline|Offline|NetInfoChange/GSUserOffline -> BattleEntryAppService -> BattlePhaseAppService -> BattleSession` 的对应分层
- `EnterBattle` 为什么只应该发阶段快照，不应该顺手承担完整世界恢复
- Java 当前与 C++ 在“重连邀请时机 / 私有快照发放时机 / 断线即时 watcher 清理强度”上的工程化差异

本文不展开：

- `sendReconnectWorldSnapshots(...)` / `UserReconnectToBattleSS(...)` 内部 AOI rebuild、child sight、buff/passive/world snapshot 的细节（这部分已在 `02-Battle主循环-重连世界快照与AOI恢复细节.md` 细讲）
- 普通 battle tick、phase 超时推进与对象主循环顺序（详见 `02-Battle主循环-生命周期与重连恢复.md`）
- AOI 广播分层与 watcher 路由 helper（详见 `07-视野与广播系统-广播分层与消息路由.md`）

---

## 结论摘要

- **C++ 把“重连恢复”拆成了至少四段：`OnUserOffline` 摘网络与 sight、`OnUserOnline` 只发重新入场邀请、`AskEnterBattle` 只发阶段快照、`LoadBattleComplete` 才真正进入 `UserReconnectToBattleSS(...)` 世界恢复。**
- **`PostMsgToGC_EnterBattleState(...)` 不是世界恢复函数。** 它只负责 `NotifyReconnectInfo/HeroList/BattleStateChange` 以及选人阶段补发；即使 battle 已经 `Playing`，这里也只是清 `offLineTime`、必要时把 AI 切回玩家，不负责 AOI/world snapshot replay。
- **C++ 的 Offline 也是分层做的：** battle 内 `OnUserOffline(...)` 会立即 `RemoveISSUserToSight(...)`、`RemoveUserNet(...)`、把 `bIfLoadComplete=FALSE`、`bIfReconnect=TRUE`、`offLineTime` 标记好；但用户仍保留在原 battle 中，battle 归属并没有被删除。
- **C++ 的 Online / NetInfo 恢复也不等于“立刻恢复世界”。** `OnUserOnline(...)` 只是 `SetUserNet(...)` 并给该用户单播 `BattleBaseInfo(ifReconnect=true)`，作用更像“请重新进入这场 battle”。
- **真正跨过“外层门禁”和“battle 内恢复”边界的闸门是 `LoadBattleComplete`。** 只有客户端确认场景加载完成，C++ 才会在 `Playing` 态进入 `UserReconnectToBattleSS(...)`，Java 才会在 `reconnected=true && IN_PROGRESS` 时进入 `sendReconnectWorldSnapshots(...)`。
- **Java 当前主链与 C++ 同样拆成“快表恢复 / 进场快照 / load 后世界恢复”三层，但承载点更显式。** `NotifyUserOnline|Offline|NetInfoChange/GSUserOffline` 只改 `UserNetRegistry` 与 battle 内离线标记；`BattleEntryAppService.enterBattle(...)` 负责 `NotifyReconnectInfo/HeroList/BattleStateChange`；`BattlePhaseAppService.loadBattleComplete(...)` / `BattleSession.sendReconnectWorldSnapshots(...)` 才负责世界恢复。
- **Java 当前有两个工程化差异需要显式记住：** 第一，暂未看到与 C++ `OnUserOnline -> BattleBaseInfo(ifReconnect=true)` 对等的“主动重连邀请”发送点；第二，`BattleEntryAppService.enterBattle(...)` 在识别重连时会先调用 `sendReconnectHeroPrivateSnapshots(...)`，比 C++ 更早地下发私有快照，而 C++ 更偏向在 `UserReconnectToBattleSS(...)` 末尾统一补私有快照。
- **Java 断线即时 watcher 清理比 C++ 更弱。** C++ 在 `OnUserOffline(...)` 立即 `RemoveISSUserToSight(...)`；Java 当前主干主要是 `clearUserNetInfo(...) + offline/reconnected/offlineTime` 标记，再依赖 `onPlayerRemoved(...)` 或重连时 `rebuildWatcherVisibilityForReconnect(...)` 清理旧可见集。

---

## 关键类与职责

### 1. C++ `CSSBattleMgr`

- `OnMsgFromCS_UserOnline(...)` / `OnMsgFromCS_UserOffline(...)`：承接来自 CS 的上下线通知，并把消息落到具体 battle。
- `OnMsgFromGC_AskEnterBattle(...)`：校验请求中的 `battleId` 是否与当前 `m_pMsgBattle` 一致，然后进入 `PostMsgToGC_EnterBattleState(...)`。
- `OnMsgFromGC_LoadBattleComplete(...)`：在 `Playing` 态下触发真正的 `UserReconnectToBattleSS(...)`。
- `SetUserNet(...)` / `RemoveUserNet(...)`：维护 battle-manager 内部 `SUserNetInfo -> CSSUser` 快表，是 GC 消息继续命中 battle 的必要前提。

### 2. C++ `CSSBattle`

- `OnUserOnline(...)`：把新的 `netInfo` 绑回 `CSSUser`，并下发 `BattleBaseInfo(ifReconnect=true)`。
- `OnUserOffline(...)`：立刻从 sight 与 `m_cUserNetInfoMap` 摘掉该用户，并把 battle-user 运行态改成“待重连”。
- `PostMsgToGC_EnterBattleState(...)`：向客户端发送“进场阶段快照”。
- `UserReconnectToBattleSS(...)`：真正的世界恢复主链。

### 3. C++ `CSSUser`

- 持有稳定 `GUID` 与当前 `UserNetInfo`。
- battle 运行期间玩家是否还能继续收到 Gate 回包，取决于这里的 `netInfo` 是否有效。
- 断线时 `ClearNetInfo()` 只会清连接快表，不会把用户从 battle 成员中移除。

### 4. Java `NotifyUserOnlineHandler / NotifyUserOfflineHandler / NotifyUserNetInfoChangeHandler / GSUserOfflineHandler`

- 这四个 handler 对应 C++ 的“外层路由变更通知”。
- 它们的共同职责是：
  - 更新或清理 `UserNetRegistry` 里的 `guid <-> (gsid,gcnid)`
  - 如有 battle session，则通过 `submitCommand(...)` 把 `offline/reconnected/offlineTime` 标记改回 battle 线程
- 它们**不负责**直接发送 `HeroList/BattleStateChange/world snapshot`。

### 5. Java `BattleEntryAppService`

- Java 版的“进场快照 assembler + 编排层”。
- `enterBattle(...)` 负责：
  - 确保 battle 存在
  - 必要时把 `WAITING` 推进到 `SELECTING_HERO`
  - 把用户补位进 battle（若还未加入）
  - 识别当前是否属于 reconnect
  - 组装 `NotifyReconnectInfo/HeroList/BattleStateChange`
- 它对应的是 C++ `PostMsgToGC_EnterBattleState(...)` 这一层，而不是 `UserReconnectToBattleSS(...)`。

### 6. Java `BattleReconnectAssembler`

- 只负责构造：
  - `HeroList`
  - `BattleStateChange`
  - `NotifyReconnectInfo`
- 它明确说明：**这些协议属于“进场快照层”，而不是“世界恢复层”。**

### 7. Java `BattlePhaseAppService` / `VirtualThreadBattleMessageHandler`

- `loadBattleComplete(...)` / `handleLoadBattleComplete(...)` 是 Java 侧真正跨越恢复边界的桥。
- 只有在：
  - `userInfo.getReconnected()==true`
  - 当前 battle 已 `IN_PROGRESS`
  的情况下，才会调用 `session.sendReconnectWorldSnapshots(uid)`。

### 8. Java `BattleSession`

- `sendReconnectWorldSnapshots(...)`：世界恢复层主入口。
- `sendReconnectHeroPrivateSnapshots(...)`：私有快照层主入口。
- 这说明 Java 也保留了“公共世界快照”和“私有玩家快照”分层，只是工程上拆成了更显式的 facade。

---

## 核心函数与调用链

### 1. C++ 断线主链：先摘连接/视野，再保留 battle 归属

`CCentralSession`
→ `CSSWorkThreadMgr::SendCSMsgToLogicThread(...)`
→ `CSSBattleMgr::OnMsgFromCS_UserOffline(...)`
→ `CSSBattle::OnUserOffline(pos)`
→ `RemoveISSUserToSight(...)`
→ `CSSBattleMgr::RemoveUserNet(piUser)`
→ `bIfLoadComplete=FALSE`、`bIfReconnect=TRUE`
→ 若 battle 已 `Playing`，记录 `offLineTime`

说明：

- **这里做的是“断开当前连接订阅”，不是“把人踢出 battle”。**
- `RemoveUserNet(...)` 最终会把 `m_cUserNetInfoMap` 中的旧 `SUserNetInfo` 删除，并对 `CSSUser` 调 `ClearNetInfo()`。
- `RemoveISSUserToSight(...)` 说明 C++ 很明确地把“断线”视作 watcher 订阅立即失效。
- 但 `SBattleUserInfo` 和 `guid -> battle` 归属还在，所以后续仍能走重连链。

### 2. C++ 上线 / netInfo 恢复主链：只是恢复外层路由与重连邀请

`CCentralSession`
→ `CSSWorkThreadMgr::SendCSMsgToLogicThread(...)`
→ `CSSBattleMgr::OnMsgFromCS_UserOnline(...)`
→ `CSSBattle::OnUserOnline(pos, usernet)`
→ `CSSBattleMgr::SetUserNet(piUser, netInfo)`
→ 单播 `BattleBaseInfo(ifReconnect=true)`

说明：

- **这一步没有补世界快照。**
- 它只是在说：
  1. 这个 guid 现在又有有效 `(gsid,gcnid)` 了；
  2. 客户端可以重新进入当前 battle。
- 因此 `OnUserOnline(...)` 更像“恢复路由 + 发重连邀请”，而不是“完成重连”。

### 3. C++ `AskEnterBattle` 主链：进场快照，不是世界恢复

`CGateSession`
→ `CSSBattleMgr::OnMsgFromGC(...)`
→ `CSSBattleMgr::OnMsgFromGC_AskEnterBattle(...)`
→ 校验 `pEnterBattle->battleid()` 与 `m_pMsgBattle`
→ `CSSBattle::PostMsgToGC_EnterBattleState(m_pMsgUser, clientTime)`

`PostMsgToGC_EnterBattleState(...)` 的职责：

1. 若 `bIfReconnect==TRUE`，先发 `NotifyReconnectInfo`
2. 发 `HeroList(timeDiff)`
3. 发 `BattleStateChange(statetimeleft)`
4. 在 `SelectHero/SelectRune` 阶段补发别人已选/尝试选英雄信息
5. 若当前已 `Playing`：
   - 清 `offLineTime`
   - 若 hero 正在 AI 托管，则切回玩家控制

关键点：

- **这里仍然没有调用 `UserReconnectToBattleSS(...)`。**
- 所以更准确地说，`AskEnterBattle` 只是让客户端先拿到“我进的是哪场 battle、当前处于哪个 phase、当前座位/昵称/选人态是什么”。
- 世界对象、AOI、榜单、死亡态、私有技能栏这些都不在这一层补。

### 4. C++ `LoadBattleComplete` 主链：真正跨进 world replay

`CGateSession`
→ `CSSBattleMgr::OnMsgFromGC_LoadBattleComplete(...)`
→ `SBattleUserInfo.bIfLoadComplete = TRUE`
→ 若当前 `battleState == eSSBS_Playing`
→ `CSSBattle::UserReconnectToBattleSS(m_pMsgUser)`

说明：

- **这才是 battle 内恢复的真实边界。**
- 客户端如果只走到 `AskEnterBattle` 而没有 `LoadBattleComplete`，就还停留在“拿到进场 phase 快照”这层。
- 这也是为什么现有另一篇文档把 `LoadBattleComplete -> UserReconnectToBattleSS` 单独拆成“世界快照恢复细节”。

### 5. Java 断线主链：先清 `UserNetRegistry`，再回 battle 线程改运行态

两条入口都存在：

- `NotifyUserOfflineHandler`：CS 侧通知某个 guid 下线
- `GSUserOfflineHandler`：Gate 侧先用 `(gsid,nsid)` 反查 guid，再通知该用户断线

随后共同进入：

`clearUserNetInfo(guid)`
→ `session.submitCommand(...)`
→ battle 线程内把 `offline=true`、`reconnected=false`、`offlineTime=now`

说明：

- Java 把“清理连接快表”和“修改 battle 内用户运行态”拆成了两个显式动作。
- 这和 C++ 的设计意图是一致的，只是 C++ 更多把两者收口在 `CSSBattleMgr/CSSBattle` 里完成。

### 6. Java `NetInfoChange / Online` 主链：快表恢复，不直接做世界恢复

`NotifyUserOnlineHandler` 或 `NotifyUserNetInfoChangeHandler`
→ `EnhancedBattleSessionManager.updateUserNetInfo(guid, gsid, gcnid)`
→ `UserNetRegistry.updateUserNetInfo(...)`

说明：

- 这一步只修复 `guid -> netInfo` 与 `(gsid,gcnid) -> guid` 双向索引。
- **它本身不发送 `NotifyReconnectInfo/HeroList/BattleStateChange`，也不触发 `sendReconnectWorldSnapshots(...)`。**
- 和 C++ `OnUserOnline(...)` 相比，Java 当前少了一层显式的 `BattleBaseInfo(ifReconnect=true)` 主动邀请语义；现阶段更偏向由客户端继续发 `AskEnterBattle` 来进入下一层。

### 7. Java `AskEnterBattle` 主链：进场快照层

`ReportGCMsgHandler.handleAskEnterBattle(...)`
→ 先用 `ctx.channel -> gsid -> (gsid,nsid) -> guid`
→ `EnhancedBattleSessionManager.submitBattleMessage(...)`
→ battle 线程内 `VirtualThreadBattleMessageProcessor.handleAskEnterBattle(...)`
→ `BattleEntryAppService.enterBattle(...)`
→ `BattleReconnectAssembler.buildReconnectInfo/buildHeroList/buildBattleStateChange`
→ processor 侧按顺序下发：
  1. `NotifyReconnectInfo`（仅重连）
  2. `HeroList`
  3. `BattleStateChange`

说明：

- Java 在这层与 C++ 的定位一致：**发的是阶段快照，不是 world replay。**
- 这里最重要的动作是：
  - `isReconnect = userInfo.getOffline()`
  - `userInfo.setOffline(false)`
  - `userInfo.setReconnected(isReconnect)`
- 也就是说，Java 用 `reconnected` 标记把“这次 EnterBattle 后续还需要走 LoadBattleComplete 世界恢复”这个状态显式保留下来了。

### 8. Java `LoadBattleComplete` 主链：真正进入世界恢复层

`ReportGCMsgHandler.handleLoadComplete(...)`
→ `EnhancedBattleSessionManager.submitPlayerMessageByUser(...)`
→ battle 线程内 `VirtualThreadBattleMessageHandler.handleLoadBattleComplete(...)`
或 `BattlePhaseAppService.loadBattleComplete(...)`
→ `battleService.markPlayerLoadComplete(uid)`
→ 若 `userInfo.getReconnected()==true && battleAlreadyPlaying`
→ `session.sendReconnectWorldSnapshots(uid)`
→ `userInfo.setReconnected(false)`

说明：

- **这和 C++ 的恢复闸门完全同构：真正的世界恢复被放在 `LoadBattleComplete` 之后。**
- `markPlayerLoadComplete(...)` 同时还承担 battle phase 推进：若当前仍在 `LOADING`，并且全员都 `loadComplete=true`，还会推进到 `IN_PROGRESS`。
- 所以 `LoadBattleComplete` 既是 phase 收敛信号，也是 reconnect world replay 的边界闸门。

---

## 算法语义 / 技术细节

### 1. 为什么 `AskEnterBattle` 只能补“阶段快照”

因为这时候客户端只是表达：

- 我知道自己要进入哪场 battle 了
- 我需要拿到当前 phase 和选人/符文/加载上下文

但此时客户端未必已经完成战场资源加载、AOI 初始化和本地对象容器准备。

如果把完整 world replay 提前到 `AskEnterBattle`：

- 客户端可能还没准备好消费 `GOAppear/State/HeroInfo/Buff/Passive` 等对象级快照
- 服务器也很难区分“这是初次进场的 phase 快照请求”还是“battle 已进行中的世界恢复请求”

所以两边源码都选择：

- **`AskEnterBattle` 只发 phase/seat/hero list 级快照**
- **`LoadBattleComplete` 再发 world/private snapshot**

### 2. Offline 清的是“连接快表”，不是 battle 成员归属

无论 C++ 还是 Java，Offline 后都保留：

- 用户仍属于原 battle
- 玩家 seat / hero / battle-user runtime 仍然存在

真正被清掉的是：

- 当前 `guid -> (gsid,gcnid)`
- 当前 watcher 对 sight 的订阅关系（C++ 更彻底）

这样设计的直接收益是：

- 重连时不需要重新把用户插回 battle 成员表
- 只要恢复 netInfo，再重新走 `AskEnterBattle -> LoadBattleComplete`，就能接回原运行态

### 3. `reconnected` / `bIfReconnect` 本质是一个“待执行 world replay”的延迟标记

- C++：`OnUserOffline(...)` 把 `bIfReconnect=TRUE`
- Java：`enterBattle(...)` 里把 `userInfo.setReconnected(isReconnect)`

这个标记不是单纯给客户端看的，它更像服务端的一个延迟闸门：

- **告诉系统：这名玩家虽然已经重新拿到 phase 快照，但后续在 `LoadBattleComplete` 时还要走一次 world replay。**

### 4. 为什么 `OnUserOnline` / `NotifyUserOnline` 不能直接等价成“恢复完成”

因为恢复完成至少还缺三件事：

1. 客户端确认 battle 资源已加载
2. AOI/world object snapshot 已重建
3. 私有英雄快照已重新补发

所以 Online / NetInfoChange 最多只能算：

- **恢复了外层路由命中条件**

而不是：

- **恢复了 battle 可玩态**

### 5. Java 现在把一部分私有快照提前到了 `EnterBattle`，这是一个明确工程化差异

从 `BattleEntryAppService.enterBattle(...)` 可以看到：

- 一旦识别为 reconnect
- 会立刻 `session.sendReconnectHeroPrivateSnapshots(userId)`

而 C++ 更偏向：

- `PostMsgToGC_EnterBattleState(...)` 只发 `NotifyReconnectInfo/HeroList/BattleStateChange`
- 到 `UserReconnectToBattleSS(...)` 最后再 `pHero->UserAskReconnect()`

这意味着 Java 当前的恢复边界比 C++ 稍“前移”了一点：

- **私有快照一部分提前在 EnterBattle 阶段补了**
- **world snapshot 仍然坚持在 LoadBattleComplete 之后补**

迁移时必须把这点当成**已知工程差异**，不能误记成“两边完全同序”。

### 6. Java 当前缺少显式 `BattleBaseInfo(ifReconnect=true)` 邀请层

C++ `OnUserOnline(...)` 很明确会给玩家单播：

- `BattleBaseInfo`
- `ifReconnect=true`

它表达的是“你现在可以重新进入 battle 了”。

而 Java 当前可见主链里：

- `CreateBattle` 时会发送 `BattleBaseInfo(ifReconnect=false)`
- `NotifyUserOnline/NetInfoChange` 主要只改 `UserNetRegistry`

因此 Java 当前更依赖客户端已知 battle 上下文 + 后续主动 `AskEnterBattle`，而不是显式的 reconnect invite。这个差异值得在联调时单独关注。

### 7. C++ 的断线即时 watcher 清理更强，Java 当前更偏延迟清理

- C++：`OnUserOffline(...)` 立即 `RemoveISSUserToSight(...)`
- Java：offline handler 当前主要是 `clearUserNetInfo(...)` + battle 线程内改 `offline/reconnected/offlineTime`

所以 Java 更像：

- **先保住 runtime 和 battle membership**
- **等重连恢复或玩家移除时再集中清理可见集**

这并不等于语义错误，但在“断线瞬间客户端是否仍残留旧 visible cache”这一点上，边界比 C++ 更松。

---

## 为什么这样设计

### 1. 把“路由恢复”和“世界恢复”拆开，才能容忍客户端重载时间

重连时最不稳定的因素不是服务器 battle，而是客户端场景资源与表现层是否准备好。

因此最稳的方案是：

- 先恢复路由命中条件（netInfo）
- 再恢复进场上下文（phase snapshot）
- 最后等客户端明确 `LoadBattleComplete` 后再恢复世界快照

这就是为什么两边都把 `LoadBattleComplete` 当成真正的恢复闸门。

### 2. 让 Offline 不破坏 battle 归属，才能支持“断线继续打”

如果 Offline 时立即把用户从 battle/session/seat 中移除：

- 机器人托管
- 复活计时
- 世界中英雄位置保留
- 断线后重连接回原状态

这些都会被做坏。

所以源码里保留了一个核心原则：

> **断线只影响连接和 watcher，不立即影响 battle 成员归属。**

### 3. `EnterBattle` 和 `LoadBattleComplete` 拆两段，本质上是在做协议级阶段门禁

`EnterBattle` 解决的是：

- battleId 对不对
- 你当前是不是这场 battle 的成员
- 当前阶段、时间、选人状态是什么

`LoadBattleComplete` 解决的是：

- 客户端是否已经能承接完整世界快照

把这两个问题拆开，才不会让协议责任混乱。

### 4. Java 把边界做得更显式，是为了避免 battle 外线程误改运行态

C++ 里很多边界都藏在 `CSSBattleMgr/CSSBattle` 内部成员变量和 helper 里。

Java 则显式拆成：

- handler 层改快表
- `enterBattle(...)` 组 phase 快照
- `loadBattleComplete(...)` 进 world replay
- battle 内写操作统一回 `submitCommand(...)`

这种拆法虽然类更多，但“哪一层负责什么”更容易稳定沉淀下来。

---

## 优点 / 局限 / 坑点

### 优点

- **边界清晰**：路由恢复、进场快照、世界恢复、私有快照四层可以明确区分。
- **重连鲁棒**：客户端加载慢时，不会过早收到不该消费的 world snapshot。
- **battle 归属稳定**：Offline 不会破坏 seat/hero/runtime。
- **测试切面明确**：可以分别测 `Offline`、`Online/NetInfoChange`、`AskEnterBattle`、`LoadBattleComplete` 四段。

### 局限

- **链路跨层多**：一次重连往往要跨 handler、registry、battle entry、phase、session、sight、notify 多层。
- **很容易误把“拿到 HeroList/StateChange”当作“重连完成”**。
- **工程化差异容易被忽略**：尤其是 Java 当前私有快照提前发放、主动 reconnect invite 不显式这两点。

### 迁移时最容易踩的坑

- 把 `NotifyUserOnline/NetInfoChange` 误写成“直接恢复世界”
- 把 `AskEnterBattle` 误写成“顺手做 AOI/world replay”
- 忽略 `LoadBattleComplete` 才是恢复闸门，导致客户端未加载完就收到大量对象快照
- 断线时直接把 battle 成员删掉，破坏托管/重连语义
- Java 侧在 battle 外线程直接改 `BattleUserInfo.offline/reconnected/loadComplete`，绕过 `submitCommand(...)`
- 忽略 Java 当前“私有快照提前发送”的既有行为，误判为顺序完全与 C++ 一致

---

## Java 迁移提示

1. **必须保住的边界**
   - `Offline/Online/NetInfoChange` 只负责连接快表与离线标记
   - `AskEnterBattle` 只负责 phase/seat/hero-list 级快照
   - `LoadBattleComplete` 才负责世界恢复

2. **建议继续显式保留的状态位**
   - `offline`
   - `reconnected`
   - `loadComplete`
   - `offlineTime`

3. **允许保留的工程化差异**
   - Java 不必复刻 C++ 的 `CSSBattleMgr/CSSBattle` 混合式实现；显式拆 `entry/phase/session` 是更可维护的。
   - 每 battle 一个虚拟线程也可继续保留，只要 `submitCommand(...)` 的门禁不被绕开。

4. **建议继续验收的长尾**
   - 是否需要补一个与 C++ `BattleBaseInfo(ifReconnect=true)` 对等的 Java reconnect invite 层
   - 断线瞬间 watcher 清理强度是否要继续向 C++ 靠拢
   - `EnterBattle` 提前发送私有快照是否会在某些客户端场景下形成“私有栏位先于世界对象恢复”的表现差异

5. **测试建议**
   - 单测/联调分别覆盖：
     - 断线后 `guid -> netInfo` 是否清空
     - `AskEnterBattle` 是否只发 `NotifyReconnectInfo/HeroList/BattleStateChange`
     - `LoadBattleComplete` 前是否不会触发 world replay
     - `LoadBattleComplete` 后是否确实触发 `sendReconnectWorldSnapshots(...)`

---

## 源码定位

### C++ 外层边界与 battle 入口

- `SceneServer/SSBattleMgr/SSBattleMgr_GCMsg.cpp`
  - `OnMsgFromGC_AskEnterBattle(...)`
  - `OnMsgFromGC_LoadBattleComplete(...)`
- `SceneServer/SSBattleMgr/SSBattleMgr_CSMsg.cpp`
  - `OnMsgFromCS_UserOnline(...)`
  - `OnMsgFromCS_UserOffline(...)`
- `SceneServer/SSBattleMgr/SSBattle.cpp`
  - `OnUserOnline(...)`
  - `OnUserOffline(...)`
  - `UserReconnectToBattleSS(...)`
- `SceneServer/SSBattleMgr/SSBattle_MsgPoster.cpp`
  - `PostMsgToGC_EnterBattleState(...)`
  - `PostMsgToGC_NotifyReconnectInfo(...)`
- `SceneServer/SSBattleMgr/SSUserMgr.cpp`
  - `SetUserNet(...)`
  - `RemoveUserNet(...)`

### Java 外层 handler / 进场编排 / 恢复闸门

- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/ReportGCMsgHandler.java`
  - `handleAskEnterBattle(...)`
  - `handleLoadComplete(...)`
  - `resolveGuidFromGateForward(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/NotifyUserOnlineHandler.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/NotifyUserOfflineHandler.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/NotifyUserNetInfoChangeHandler.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/handler/GSUserOfflineHandler.java`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/entry/BattleEntryAppService.java`
  - `enterBattle(...)`
  - `handlePlayerDisconnect(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/entry/BattleReconnectAssembler.java`
  - `buildReconnectInfo(...)`
  - `buildHeroList(...)`
  - `buildBattleStateChange(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/phase/BattlePhaseAppService.java`
  - `loadBattleComplete(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/BattleSession.java`
  - `sendReconnectWorldSnapshots(...)`
  - `sendReconnectHeroPrivateSnapshots(...)`
- `java_last-war/scene-server/src/main/java/com/gzc/just/play/last/war/sceneserver/battle/manager/UserNetRegistry.java`
  - `updateUserNetInfo(...)`
  - `clearUserNetInfo(...)`

---

## 一句话记忆法

> **`Offline/Online/NetInfoChange` 解决的是“这名玩家现在还能不能被路由到原 battle”，`AskEnterBattle` 解决的是“客户端先拿到当前 phase 与进场上下文”，而 `LoadBattleComplete` 才是“现在可以把世界真正重新挂回他眼前”的恢复闸门。**