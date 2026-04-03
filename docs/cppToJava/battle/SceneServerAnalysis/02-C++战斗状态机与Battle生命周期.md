## 1. 核心类：`CSSBattle`

- **文件**：`SceneServer/SSBattleMgr/SSBattle.h`、`SSBattle.cpp`、`SSBattle_AskHandler.cpp`、`SSBattle_MsgPoster.cpp`
- **职责**：代表一场战斗，持有：
  - 战斗状态机（选人/选符文/加载/进行/结束）
  - 参战用户信息（座位、是否 AI、断线重连标记）
  - 战斗内对象（英雄/NPC/建筑等）
  - 子系统：`CSSEffectMgr`、`CSSPassiveSkillMgr`、`CSSightMgr`、`CSSMoveMgr` 等
  - 广播/同步：把状态与事件下发到 GC 或 CS

---

## 2. 状态机定义与阶段时间

### 2.1 战斗类型与状态枚举

见 `SSBattle.h`：

- `EBattleType`：`Free`、`Room`、`Match`、`Guide1/Guide2`…
- `ESSBattleState`：
  - `eSSBS_SelectHero`
  - `eSSBS_SelectRune`
  - `eSSBS_Loading`
  - `eSSBS_Playing`
  - `eSSBS_Finished`

### 2.2 阶段超时常量

`CSSBattle` 内部静态常量：

- `c_tSelectHeroTime = 60000`（60s）
- `c_tSelectRuneTime = 10000`（10s）
- `c_tLoadTime = 10000`（10s）

并在 `SetBattleState()` 时把剩余秒数下发给 GC：

- **函数**：`CSSBattle::SetBattleState(ESSBattleState state, BOOLEAN ifSendToClient)`
- **下发消息**：`GSToGC::BattleStateChange`

---

## 3. 心跳入口：`CSSBattle::OnHeartBeat`

- **文件**：`SSBattle.cpp`

### 3.1 调用链

- `CSSBattleMgr::OnBattleHeartBeat` → `CSSBattle::OnHeartBeat`

### 3.2 执行顺序（每 tick）

`CSSBattle::OnHeartBeat(tUTCMilsec, tTickSpan)` 做：

1) `CheckPlayTimeout(tUTCMilsec)`（对战斗总时长/超时做判断）
2) `CheckSelectHeroTimeout(tUTCMilsec)`
3) `CheckSelectRuneTimeout(tUTCMilsec)`
4) `CheckLoadingTimeOut(tUTCMilsec)`
5) `DoPlayHeartBeat(tUTCMilsec, tTickSpan)`（真正的战斗中逻辑 tick）

---

## 4. 选人阶段：`CheckSelectHeroTimeout`（含 AI 选人）

- **文件**：`SSBattle.cpp`

### 4.1 AI 选人模拟

逻辑要点：

- 对 `m_asBattleUserInfo[i].ifAI==TRUE` 的座位：
  - 首次生成一个随机数 `un32AIChooseRandomNum`（10001..99999）
  - 决定下一次“尝试选英雄”的时间 `tAiNextSelectHeroTime`
  - 多次 Try 之后最终 Select

### 4.2 超时收敛

当满足任一条件时进入下一阶段：

- 全部玩家 `bIfHeroChoosed==TRUE`
- 或 `tCurUTCMilsec - m_tBattleStateTime > c_tSelectHeroTime`

对于没选英雄的玩家，服务器会随机补齐：

- **函数**：`CSSBattle::RandomPickHero(...)`
- **广播**：`BroadMsgToGC_SelectHero(pos, heroType)`

最后：`SetBattleState(eSSBS_SelectRune)`。

---

## 5. 选符文与加载阶段

### 5.1 `CheckSelectRuneTimeout`

- 超过 `c_tSelectRuneTime` → `SetBattleState(eSSBS_Loading)`

### 5.2 `CheckLoadingTimeOut`

- 逻辑：在 `c_tLoadTime` 内检查所有玩家连接/加载完成；若满足则进入 `Playing`。
- 玩家汇报加载完成：
  - **消息**：`GCToSS::ReportLoadBattleComplete`
  - **处理**：`CSSBattleMgr::OnMsgFromGC_LoadBattleComplete`
  - 写入 `SBattleUserInfo.bIfLoadComplete = TRUE`
  - 若 battle 已是 `Playing`，会走 `UserReconnectToBattleSS`（重连流程）。
- **Java 对齐补充（2026-03-23）**：
  - `AskSelectRunePage(16507)` 已正式打通 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler -> BattleService.selectRunePage(...)`。
  - `ReportLoadBattleComplete(16520)` 的 handler -> service 桥接已由 `VirtualThreadBattleMessageHandlerPhaseBridgeTest` 锁定。
  - `LOADING` 阶段的 `allLoaded` 判定现显式排除 `observer/OB`，避免旁观者阻塞战斗进入 `IN_PROGRESS`（回归：`BattleServiceSelectRunePhaseTest`）。


---

## 6. 请求入口（AskHandler）

- **文件**：`SSBattle_AskHandler.cpp`

典型 API：

- `AskTrySelectHero / AskSelectHero / AskSelectRunePage`
- `AskMoveDir / AskMoveTar / AskStopMove`
- `AskLockTar / AskUseSkill / AskAttack`
- `AskRebornHero`（复活，包含 ResetPos + FullHP/MP + SyncState）

这些接口大多数是“从 GC 进来的命令”，会转交给 Hero/AI 或移动/技能系统。

---

## 7. 广播与同步（MsgPoster）

- **文件**：`SSBattle_MsgPoster.cpp`

关键接口：

- `BroadMsgToGC(Message&, msgId)`：向所有 `m_asBattleUserInfo[i].piUser` 发消息
- `SyncMsgToGC(...)`：支持“指定对象的 watchers”或“指定 user 集合”的同步
- `PostMsgToGC_EnterBattleState(...)`：玩家进入战斗时的状态快照：
  - 发送 `HeroList`（含 timeDiff）
  - 发送 `BattleStateChange`（含剩余时间）
  - 在 Select 阶段补发所有已选/尝试选英雄信息
  - 在 Playing 阶段处理重连：AI->玩家切换、清离线时间等

---

## 8. Java 对照（概念级）

- **C++ `CSSBattle`** → Java `BattleInfo`（状态/玩家信息） + `BattleService`（推进状态机与广播） + `BattleSession`（运行时容器）
- **C++ `PostMsgToGC_EnterBattleState`** → Java `VirtualThreadBattleMessageHandler.handleAskEnterBattle`：
  - 生成 `HeroList` 与 `BattleStateChange`
  - 处理重连标记（`offline/reconnected/offlineTime`）

差异提示：

- C++ 的 battle 状态机很完整（含多类战斗、引导、旁观、日志、OB、胜负判定等）；Java 当前为“robot 最小闭环”，部分消息与状态推进是占位/简化实现。
- 截至 2026-02-09 的 Java 现状补充：
  - tick 间隔为 50ms（见 `application.yml` 的 `lastwar.battle.tick-interval`）。
  - `handleAskEnterBattle` 会在 battle 处于 `WAITING` 时自动切到 `SELECTING_HERO` 并补齐阶段 deadline，避免后续 `TrySelectHero` 被拒绝卡死。
- **Java 对齐补充（2026-03-24，AskEnterBattle / 重连最小闭环）**：
  - `BattleService.joinBattle(...)` 已放宽为允许 `SELECTING_HERO` 阶段补位加入，修复“`handleAskEnterBattle` 先把 `WAITING` 切到 `SELECTING_HERO`，随后 `joinBattle` 又因非 `WAITING` 拒绝”的阶段语义冲突。
  - `BattleService.handlePlayerDisconnection(...)` 不再直接把玩家从 battle/session 映射移除，而是保留 battle 成员关系并写入 `offline/reconnected/offlineTime` 运行态，供后续 `handleAskEnterBattle` 复用最小重连语义。
  - **补充收口（2026-03-26，重连私有快照）**：`handleAskEnterBattle` 在识别为 `isReconnect` 后，会调用 `BattleSession.sendReconnectHeroPrivateSnapshots(userId)`；当前已按 C++ `UserAskReconnect()` 的固定顺序补齐玩家自己英雄的 `NotifyGoodsInfo(89)` -> `NotifySkillInfo(39)` -> `FuryValue(51)` -> `FuryState(52)` -> `AbsorbRes(67)` 单播快照，其中 `NotifySkillInfo` 已补齐 Fury 运行态下 `NormalSkill1/2 -> GasSkill1/2` 的槽位 remap，`BattleNotifyServiceTest` 已覆盖 payload 回归。
  - **已补齐（2026-03-27，AskEnterBattle + LoadBattleComplete 重连恢复）**：Java 已把 C++ `PostMsgToGC_EnterBattleState + UserReconnectToBattleSS` 的剩余协议骨架补齐到两段链路：
    - `handleAskEnterBattle(...)` 在识别为 `isReconnect` 后，会额外构造 `NotifyReconnectInfo`，并由 `VirtualThreadBattleMessageProcessor` 先于 `HeroList/BattleStateChange` 下发；结合共享 proto 默认值、C++ 生成代码与客户端实际分发表，当前运行时口径已确认统一为 `eMsgToGCFromCS_NotifyReconnectInfo(115)`。
    - `handleLoadBattleComplete(...)` 在 battle command 内若发现玩家仍带 `reconnected` 标记且 battle 已处于 `IN_PROGRESS`，则进入 `BattleSession.sendReconnectWorldSnapshots(uid)`：先补 `BattleDelayTime(235)` 或 `BattleSpanTime(129)`，再重建 watcher AOI、显式回放 self `GOAppear`，复用现有 sight tick / `sendAppear(...)` 链补发当前可见对象的 `GOAppear -> HeroInfo -> SummonLife -> State -> AltarIcon`，随后广播 `BroadcastBattleHeroInfo(55)`，若自己英雄处于死亡/回生中则额外单播 `NotifyHeroRebornTimes(53)`，最后再接 `sendReconnectHeroPrivateSnapshots(...)` 补齐私有快照。
    - `BroadcastBattleHeroInfo.assist` 现已按 C++ 主干补齐：重连榜单优先读取 `BattleUserInfo.assists`，击杀时通过 10 秒最近受伤窗口归因 assist，排除 killer，召唤物回溯主人英雄，并单播 `HeroAssist(131)` 做实时增量；回归由 `BattleUnitEventBridgeServiceTest` 与 `BattleSessionReconnectWorldSnapshotsTest` 锁定。
  - **分层补充（2026-04-03，文档验收）**：当前又进一步确认，`EnterBattle / Offline / Reconnect` 不能只被写成“重连恢复”的一个大主题，而要拆成三层边界：`NotifyUserOnline|Offline|NetInfoChange / OnUserOnline|OnUserOffline` 只负责 `guid <-> netInfo` 与离线标记，`PostMsgToGC_EnterBattleState / BattleEntryAppService.enterBattle(...)` 只负责 `NotifyReconnectInfo/HeroList/BattleStateChange` 等 phase 快照，而 `LoadBattleComplete -> UserReconnectToBattleSS/sendReconnectWorldSnapshots(...)` 才是 world snapshot replay 真正开始的闸门。细节沉淀见 `details/01-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md`。





- **Java 对齐补充（2026-03-24，AskBuyRebornHero 资源语义闭环）**：
  - `AskBuyRebornHero(16401)` 已完整打通 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler` 路由链路。
  - handler 已在 battle command 内补齐 C++ 主流程：死亡校验、`GetBuyRebornCost` 阶梯成本、复活次数与可用钻石校验、成功后 `diamondUsed`/复活次数扣减，再执行“回出生点 -> `revive(100)` -> `NotifyHeroReborn/RebornSuccess` -> `FreeState/HeroInfo` 同步”。
  - `BattleUnitEventBridgeService.onDead(...)` 已补齐死亡即时 `NotifyHeroRebornTimes(53)`，并在购买成功后再次同步 `RebornTimes(53)`，保证客户端实时拿到当前购买价与剩余次数。




