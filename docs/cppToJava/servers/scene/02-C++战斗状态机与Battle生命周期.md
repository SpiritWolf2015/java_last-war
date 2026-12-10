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
  - **分层补充（2026-04-03，文档验收）**：当前又进一步确认，`EnterBattle / Offline / Reconnect` 不能只被写成“重连恢复”的一个大主题，而要拆成三层边界：`NotifyUserOnline|Offline|NetInfoChange / OnUserOnline|OnUserOffline` 只负责 `guid <-> netInfo` 与离线标记，`PostMsgToGC_EnterBattleState / BattleEntryAppService.enterBattle(...)` 只负责 `NotifyReconnectInfo/HeroList/BattleStateChange` 等 phase 快照，而 `LoadBattleComplete -> UserReconnectToBattleSS/sendReconnectWorldSnapshots(...)` 才是 world snapshot replay 真正开始的闸门。细节沉淀见 `details/01.1.1-消息与线程模型-EnterBattle、Offline、Reconnect门禁与世界恢复边界.md`。





- **Java 对齐补充（2026-03-24，AskBuyRebornHero 资源语义闭环）**：
  - `AskBuyRebornHero(16401)` 已完整打通 `ReportGCMsgHandler -> VirtualThreadBattleMessageProcessor -> VirtualThreadBattleMessageHandler` 路由链路。
  - handler 已在 battle command 内补齐 C++ 主流程：死亡校验、`GetBuyRebornCost` 阶梯成本、复活次数与可用钻石校验、成功后 `diamondUsed`/复活次数扣减，再执行“回出生点 -> `revive(100)` -> `NotifyHeroReborn/RebornSuccess` -> `FreeState/HeroInfo` 同步”。
  - `BattleUnitEventBridgeService.onDead(...)` 已补齐死亡即时 `NotifyHeroRebornTimes(53)`，并在购买成功后再次同步 `RebornTimes(53)`，保证客户端实时拿到当前购买价与剩余次数。

---
## 9. 补充（2026-10-27）：战斗结束条件与 `Finish` 结算链

> 本节是后续补充，不改动上面 1~8 节的原有内容。完整考古见
> `details/02.1.3-Battle主循环-战斗结束规则与Finish结算链.md`。

### 9.1 结束条件全集（关键结论：C++ 没有"全灭"也没有"打满 X 秒"）

`Finish(...)` 在 `SSBattleMgr` 全库只有 **7 个调用点**，按入口归并即三类：

| 类别 | C++ 位置 | 胜者 |
| --- | --- | --- |
| 基地被摧毁 | `SSBattle_Func.cpp:327`（`CheckBattleFinish`，唯一调用点 `SSNPC.cpp:391`） | 摧毁者阵营 `pcReasonGO->GetCampID()` |
| 全员离线超保护窗 | `SSBattle.cpp:485`（`CheckPlayTimeout`） | 固定 `0`（无胜者） |
| GM / 客户端 / 引导 | `SSBattleMgr_GCMsg.cpp:295`、`SSBattleMgr_CSGMMsg.cpp:108/114`、`SSGuideBattle.cpp:424/504` | 视入口 |

因此第 3 节心跳里的 `CheckPlayTimeout` 不是"战斗总时长超时"，而是**全员离线的保护判定**——
它只做两件事：10s 节流（`MaxBattleTimeout = 10 * 1000`）后判一次全员离线，超过保护窗才 `Finish(0)`。
保护时长 `m_BattleFinshProtectTimeSpan` 代码默认 60000（`SSWorkThreadMgr.cpp:24`），
但 `conf/SSKernel/SSKernelCfg.xml` 配 **6000**，线上生效值是 6000。

### 9.2 `Finish` 的四步与幂等门禁

`CSSBattle::Finish(ebe, n32WinCampID)`（`SSBattle.cpp:635-646`）：

1. `if (m_eBattleState == eSSBS_Finished) return eNormal;` —— 重复触发安全
2. `FinishCallScript()`
3. `PostMsgToCS_BattleEnd(win)` —— 先落 CS，再通知客户端
4. `m_tBattlePlayTime = GetUTCMiliSecond() - m_tBattleStateTime` → `SetBattleState(eSSBS_Finished)`
   → `PostMsgToGC_BattleResult(win)`

注意与第 7 节 MsgPoster 的衔接：`PostMsgToGC_BattleResult`（`SSBattle_MsgPoster.cpp:81-95`）
先遍历 `m_BuildingBaseSet` 按 **阵营奇偶**（`camp % 2 != winCamp % 2`）取败方基地 objGUID 填
`BattleFinish.bulidguid`，再 `BroadMsgToGC`，最后 `PostMsgToGC_BattleResultHeroInfo`
（`:283-312`）逐人下发 `BroadcastBatteleRes`（MsgId 57）。

### 9.3 Java 对齐补充（2026-10-27）

- 新增 `battle/finish/BattleFinishRulesService`（判定）+ `BattleFinishSink`（出口），
  `BattleSession` 只保留 `setBattleFinishSink/requestBattleFinish` facade，执行仍在 `BattleService`。
- `BattleService` 已删除 `IN_PROGRESS_AUTO_FINISH_MS`（30s 超时）与 `determineWinnerTeamIfAny`（全灭），
  这两条都是 Java 占位实现，C++ 无对应规则；按完整移植原则不保留兜底。
- 基地判据三段：`NPC#isBaseBuilding()`（`npcCate==3 && npcCateChild==11`）→
  `MapBaseConfigManager#findBasePathId`（对齐 `CheckObjIdIsBaseBuild`）→ `pathId > 0`。
- 静态建筑 GUID：C++ 是 `objGUID == objIdx`（`SSBattle.cpp:1428-1432`）；Java 因进程级全局反查表
  `UNIT_TO_SESSION` 改为双轨——内部 `(battleId << 32) | objIdx`，对外走 `clientVisibleObjGuid` 还原。
- `BattleFinish.bulidguid` 由原先填 `battleId` 改为**败方基地的对外 objGUID**，并补齐 `BroadcastBatteleRes`。

**遗留 / 待确认**：`AskQuickBattleEnd(16412)` 的 handler 已实现但**没有挂在消息路由上**（当前不可达）；
C++ `EBattleEndType`（`eBattleEnd_Normal/Guide/Guide_AskGoHall`）在 Java 侧尚无对应枚举，
只用字符串 reason 区分。详见 details 文档第 8.2 / 8.3 节。

## 10. 补充（2026-10-27）：`LoadMapConfigNpc` 与静态世界内容初始化

> 本轮之前，第 5.2 节只讲了「`CheckLoadingTimeOut` 之后战斗进入 Playing」，
> **没有覆盖「世界内容（静态建筑）何时被填充」**。这一节补齐该层，细节见
> `details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md`。

### 10.1 C++：静态建筑是 Loading 收敛的最后一件事

`CSSBattle::CheckLoadingTimeOut` 的尾部（`SSBattle.cpp:305-330`）是固定三段：

1. 在 `c_tLoadTime` 窗口内遍历 `m_asBattleUserInfo[]`，任一已入场玩家 `!bIfLoadComplete` 则不推进；
2. `LoadMapConfigNpc();`（`SSBattle.cpp:324`）——**静态建筑在这里建**；
3. 紧接着的 `for i in 0..c_un32MaxUserInBattle` ——**英雄创建与入场**。

含义：**世界内容就位早于任何英雄入场**。Java 侧对应的是
`BattleService:1135-1138`（全员 `getLoadComplete()`）→ `enterInProgress:829` →
`bootstrapBattleWorldIfNeeded:862`，其中 `:895` 调 `loadMapConfigNpc()`，位置同样在英雄循环之前。

### 10.2 `AddNPC` 的 objGUID 规则（与第 9.3 节双轨 GUID 同源）

`AddNPC`（`SSBattle.cpp:1418-1468`）：`un64ObjIdx >= 1` 时 `sObjGUID = un64ObjIdx`（`:1428-1432`），
只有 `< 1` 才 `GenerateObjGUID()`；`EnterBattle` 成功后按 `eNPCChild_BUILD_Base` 进 `m_BuildingBaseSet`
（`:1460-1463`），末尾 `LoadPassitiveSkill()`。

**推论**：C++ 里「配置里的 objIdx」「单位表 key」「对外下发的 objGUID」是同一个值，
因此祭坛兵上报（`ReportStrawSolder -> GetGameObjectByGUIDIdx(crsAltarIdex)`）不需要任何转换；
Java 因为 `UnitRegistry.UNIT_TO_SESSION` 是进程级全局表而改成双轨（内部 `(battleId<<32)|objIdx`、
对外 `clientVisibleObjGuid` 还原），**跨域转换的责任就落到了每一处查表代码上**——
`BattleSpawnSystem#reportAltarStrawSolder`（`:143`）就是本轮修掉的那一处。

### 10.3 Java 侧的三条口径（新增代码时先判断自己在哪个域）

| 域 | 取值 | 典型用途 |
| --- | --- | --- |
| 单位表域 | `(battleId << 32) \| objIdx`（`BattleRuntimeContext#nextStaticNpcObjGuid`） | `unitRegistry.getUnit(...)` |
| 配置域 | 裸 objIdx（`staticObjIdxOf`） | `AltarBornNpcConfigManager#getConfig`、`altarBornSoldierStates` 键、`MapBaseConfig` 的 `<BaseID>` |
| 对外域 | 裸 objIdx（`clientVisibleObjGuid`） | GOAppear / HPMP / 结算 `bulidguid` |

### 10.4 遗留 / 待确认

- `SSGameFuncSwitch(16426)` 的 `solderSwitch/monsterSwitch/altarSolderSwitch` 在 Java 侧只存字段、无消费方，
  C++ `OnAllNPCFunc`（`SSBattle.cpp:571-585`）三路门控与外门 `m_bIsCanRushNpc`（`:547-551`）未落地。
- C++ `AddNPC` 末尾的 `LoadPassitiveSkill()` 在 Java `BattleWorldLifecycleService#registerUnit` 中没有对应步骤。
- 建筑落点：C++ 对「建筑且非柱子」直接用配置点（`SSBattle_Scene.cpp:41-50`），Java 统一走 `resetPos(..., 8)`。






## 11. 补充（2026-10-30）：战斗内 ID 方案变更 —— §10.2 / §10.3 的双轨口径已作废

- **C++ 事实不变**（只是行号订正）：`AddNPC` 里 `un64ObjIdx >= 1` 时 `sObjGUID = un64ObjIdx`
  （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp:1430-1433`，
  本文 §10.2 旧写 `:1428-1432` 偏两行）；动态单位走 `GenerateObjGUID() = ++m_n64ObjectID`
  （`.../SSBattle.h:455`），起点 = 配置 `MiniBattleObjNum`（`.../SSBattle.cpp:45` ←
  `.../SSWorkThreadMgr.cpp:77` ← `C:/lastWar/Server_2015021/cpp_lastwar/conf/SSKernel/SSKernelCfg.xml:16`，现网 60）；
  效果实例 ID 是另一个独立 per-battle INT32（`.../SSBattle.cpp:866-870`，初值 0 见 `:61`）。
- **Java 已删除双轨**（openspec change `remove-unit-to-session-global-registry`，已实施未归档）：
  `UNIT_TO_SESSION` / `getSessionByUnitId` / `composeObjGuid` / `staticObjIdxOf` / `clientVisibleObjGuid`
  全部删除；单位改由构造注入 `BattleSession`（`GameUnit#getSession()`），对外下发一律 `getObjectId()`。
  于是 C++ 的「配置 objIdx = 单位表 key = 对外 objGUID」在 Java 也成立，
  §10.3 的三域表收敛为**单域**。
- **起点 112 是刻意偏离 C++ 的 60**：1000 图 objIdx 100~111 与从 61 起的动态计数段相交，
  C++ 在开战约 1~2 分钟后会持续丢兵（兵线 `AddNPC` 返回 NULL → `SSBattle_Func.cpp:132-141`
  ELOG + `continue`，且不推进 `SetNPCNextBornCDMisec` `:150/159/166`）；Java 取 112 规避。
- 完整口径见 `details/02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md`；
  `details/02.5.2-Battle主循环-静态建筑创建与祭坛兵刷新链.md` §5.1/5.1.1 同批作废。


## 12. 补充（2026-10-30）：撞号即创建失败 —— C++「硬失败」语义已在 Java 落地

> openspec change `port-cpp-object-guid-conflict-fail-fast`（已实施、未归档），commit `fcb118ea`。
> 本节只登记结论与落点，完整细节见 `details/02.4.1-Battle主循环-战斗内对象ID分配与单位所属战斗绑定.md` 第 11 节。

- **C++ 事实（三处出入口 + 四条调用方）**：
  - `EnterBattle` 命中已存在 GUID 直接 `return eEC_GameObjectAlreadyExist`
    （`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle_Scene.cpp:36/38/40`）；
  - `AddNPC` / `AddHero` 见非 eNormal 即 `ELOG` + `delete` + `return NULL`
    （`.../SSBattle.cpp:1452-1458` / `:1503-1509`）；
  - 于是「基地入 `m_BuildingBaseSet`」「`LoadPassitiveSkill`」等**成功才做的动作**天然排在 return NULL 之后；
  - 调用方一律判空跳过：静态建筑 `Assert`（`.../SSBattle_Scene.cpp:30`）、兵线 ELOG + `continue`
    （`.../SSBattle_Func.cpp:136-140`）、野怪 ELOG + `continue`（`.../SSBattle_Scene.cpp:296-299`）、
    祭坛兵 `if (NULL != pNpc)`（`:386-392`）、引导兵（`.../SSGuideBattle.cpp:378-385`）。
- **Java 已落地**：`UnitRegistry#registerUnit` 返回 `boolean`（另一对象占用则拒绝并保留原单位，
  同对象重复注册视为幂等成功）；`BattleWorldLifecycleService` / `BattleSession` 贯通返回值；
  六类创建调用点按上表判空分支收口；初始化动作只在注册成功分支执行。
  Java 原为「后注册静默顶掉前一个 + 一条 error 日志」，即 §11 所述覆盖语义，本 change 已废除。
- **两处刻意偏离 C++**：① 兵线失败也推进出兵 CD（C++ 的 `continue` 跳过 `SetNPCNextBornCDMisec`
  `.../SSBattle_Func.cpp:150/159/166`，会每 tick 重试刷屏）；② 静态建筑用 error 日志而非 `Assert` 崩溃。
- **行号勘误**：本文 §10/§11 与 change 文档沿用的 `SSBattle.cpp:1440-1446`（AddNPC 失败）实为 **:1452-1458**；
  `SSBattle.cpp:1508-1514`（AddHero 失败）实为 **:1503-1509**；野怪 ELOG 实为 `SSBattle_Scene.cpp:298`。
- **【待确认】**：召唤物 `SkillEffectFactory.java:364` 未判断注册返回值；野怪出生信息登记
  （`BattleSpawnSystem.java:846`）在注册之前、与 C++ 次序相反。均未在本轮改动，仅报告。

## 13. 补充（2026-11-02）：per-battle 业务 service 由 `BattleSession` 装配

> openspec change `2026-11-02-make-battle-services-per-session`（已实施并归档）。
> 本节只登记与 Battle 生命周期相关的部分：**实例的创建 / 销毁时机对齐 `CSSBattle` 的成员语义**，
> 判定语义本身未变。完整审计见 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 第 11 节，
> 落点状态见 `08-Java迁移代码对照表.md` 第 20 节，
> `BattleFinishRulesService` 的逐项改动见 `details/02.1.3-Battle主循环-战斗结束规则与Finish结算链.md` 第 10 节。

- **C++ 侧的事实**：`CSSBattle` 一场战斗一个实例（由 `CSSBattleMgr` 按 battleId 持有），
  战斗内运行态一律是它的**成员字段**——结束判定用的 `m_BattleFinishProtectTime`（`SSBattle.h:202`）、
  `m_tLastCheckPlayTimeout`（`SSBattle.h:201`），定向移动意图则是**单位对象**字段
  `SSMoveObject::m_askMoveDir`（`SSMoveObject.h:254` / `:258`）。
  C++ 里没有任何「按 battleId 索引的全局状态表」来承载这些量，战斗结束即随 `CSSBattle` 析构释放。
- **Java 侧此前的偏差**：三个业务 service 注册为 Spring 单例，状态只能按 battleId / 玩家 guid 建索引，
  并「不得不」用 `ConcurrentHashMap` 兜底 + `clear(battleId)` 手工清理——
  `BattleFinishRulesService`（两个 key=battleId 的 map）、`MoveRejectStateSyncService`
  （key = playerGuid + stateBucket）、`BattleMovementAppService`（key = userId 的 `directionalMoveIntents`）。
- **本轮改动**：三者改为 per-battle 实例，由 `BattleSessionRuntimeFactory:149-152` 每场 `new` 并注入
  `BattleSession`；容器退化为普通集合 / 普通 `long` 字段；`clear(battleId)` 改为无参 `reset()`。
  `BattleSession` 只新增三组 getter/setter（`:384/388`、`:399/403`、`:414/418`），不放业务逻辑，
  符合 `.codebuddy/rules/BattleSession拆分开发规则.md`。
- **删除项**：`BattleMovementAppService.directionalMoveIntents` 及 `rememberDirectionalMoveIntent` /
  `clearMovementIntent` / `DirectionalMoveIntent` —— **只写不读**（全库无读取点），
  且 C++ 对应语义在单位字段上，属 Java 自造死状态，按项目规则删除；
  删除后 `scene-server/src/main` 与 `src/test` 全库 grep 零命中、单测全量通过。
- **保留项**：`BattlePathCacheService` 仍是 `@Service` 单例并保留 `ConcurrentHashMap` ——
  key 是 `GridNavMap`（由 `NavMapManager` 按 mapId 缓存、**多场战斗共享**），
  属**地图级缓存**而非 per-battle 运行态。
- **生命周期口径（后续新增代码时先过这一条）**：判断一个 service 是否该是单例，只看一件事——
  **它的状态是否会随某一场战斗的生命周期结束而失效**。是则随 `BattleSession` 装配，
  用普通字段 / 普通集合；否则才留在容器里。用 `battleId` 或玩家 guid 去索引「这是哪一场战斗的数据」，
  本身就是 per-battle 状态的信号，`ConcurrentHashMap` 只是把错误的作用域藏起来。
- **行号勘误**：§9 表中「全员离线超保护窗 `SSBattle.cpp:485`（`CheckPlayTimeout`）」实测应为
  `SSBattle.cpp:426-472`（`CheckPlayTimeout` 函数体），其中触发结束的那处 `Finish(eBattleEnd_Normal, 0)` 在
  `SSBattle.cpp:467`；常量 `MaxBattleTimeout` 在 `SSBattle.cpp:424`。仅行号偏差，语义结论不变。

## 14. 补充（2026-11-26）：AI 座位英雄类型回写与重连一致性

> openspec change `fix-ai-seat-heroid-reconnect`（已实施、活动待归档；tasks 全勾）。
> 本节只登记与 §4「选人阶段」/ §7「广播与同步（MsgPoster）」相关的一条数据同源结论；
> 上文 §1~§13 原文一律不动、不重编号。C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`。
> 细节沉淀 `details/02.3.1-Battle主循环-AI座位英雄类型回写与重连一致性.md`；对照表 `08-Java迁移代码对照表.md` §32。

- **C++ 侧的事实**：`m_asBattleUserInfo[i].un32HeroTypeID` 是**出场与重连共用的同一座位字段**——§4 选人阶段（`SSBattle.cpp:226-232` AI 到时随机挑选、`:269-278` 超时强制指派）把它写定，§7 `SSBattle_MsgPoster.cpp:235` `set_heroid(m_asBattleUserInfo[i].un32HeroTypeID)` 直接读它，`:236` `set_ifselected(bIfHeroChoosed)` 读同一结构的「已定英雄」标记（AI 座位在 `:232/278` 置 TRUE）。初值 `SSBattle.h:94` `un32HeroTypeID(0), bIfHeroChoosed(FALSE)`；hero panel 同源 `SSBattle_AskHandler.cpp:339`。⇒ C++ 不存在「出场是真实 heroTypeId、重连却是 0」的割裂。
- **Java 侧此前的偏差**：`BattleHeroTypeAssigner` 的自动分配结果只接到 `GOAppear.setObjTypeId`，没有回写 `BattleUserInfo.characterTypeId`；而重连 `BattleReconnectAssembler` 读该字段，⇒ AI 座位（未主动选英雄）断线重连时 `heroid` 恒 0、`ifselected` 恒 false。
- **本轮改动（回写数据侧，不改读取侧）**：`BattleService.bootstrapBattleWorldIfNeeded`（`:884`）在 `assign(...)`（`:943-947`）之后、GOAppear（`:1003`）之前调用新增 `applyAssignedHeroTypeIds(...)`（`:951` / 方法体 `:1164-1180`）：真人 `characterTypeId > 0` 不覆盖、分配结果 0 不写、其余 `setCharacterTypeId(heroTypeId)`。`BattleReconnectAssembler` 读取侧零改动。
- **ifselected 对抗验证**：判定式 `BattleUserInfoUtils.getHeroChoosed(info)` 或 `IN_PROGRESS && characterTypeId > 0`（`BattleReconnectAssembler.java:79-82`），回写后 AI 座位自然为 true，与 C++ AI 座位 `bIfHeroChoosed = TRUE` 一致；**SHALL NOT 额外 `setHeroChoosed(true)`**（tasks 1.5 裁定，其余 4 个读取点在 SELECTING_HERO 阶段 / 日志）。
- **连带修正**：结算路径 `BattleService.java:779-781` 由退化的 `characterId` 变为真实 heroTypeId；`BattleReconnectAssembler.java:39-44` HeroList 回退分支读到 AI 新值。两者同源、不改协议形态。
- **proto 契约**：`common/src/main/proto/GSToGC.proto:1682-1688`（`ReconnectInfo.heroid=4; ifselected=5;`），未改。
- **回归**：4 个定向测试（`BattleServiceHeroAppearNotifyTest` S1/S2、S3、S4、S5）+ 真红验证 + 全量回归。
- **【待确认】（规则 5）**：本轮未跑 Unity 真机联调（AI 座位断线重连），以定向测试 + 全量回归替代，真机复验留待人工；SHALL NOT 写成「联调已通过 / 真机 heroid 一致已验证」。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 15. 补充（2026-11-26）：SSFuncSwitch 三路开关与出生总闸门控

> openspec change `port-ss-func-switch-gate`（已实施、活动待归档）。本节销项 §10.4 登记的「`SSGameFuncSwitch(16426)` 的 `solderSwitch/monsterSwitch/altarSolderSwitch` 只存字段、无消费方，C++ `OnAllNPCFunc` 三路门控与外门 `m_bIsCanRushNpc` 未落地」遗留项；上文 §1~§14 原文一律不动、不重编号。C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，行号 2026-11-26 经 ss 专用检索脚本实测。细节沉淀 `details/09.1.1-出兵系统-SS功能开关与出生Tick门控.md`；对照表 `08-Java迁移代码对照表.md` §33。

- **C++ 两层门禁**：外门 `m_bIsCanRushNpc`（`SSBattle.cpp:553-568`，时间判据 `t - m_tBattleStateTime >= eDelay_Solder`，置位同时 `m_BattleRushNpcTime = t + GetUICInitSpanTime()`）gate 住整个 `OnAllNPCFunc(t)` 调用；内门 `OnAllNPCFunc`（`:588-604`）是 `solderSwitch/altarSwitch/monsterSwitch` 三个独立 if（无 else、无短路）。`SSFuncSwitch`（`SSCfgMgr.h:38-55`）构造 `clear()` 全 0 = 默认全关，靠 CS 16426（`CSToSS.proto:65-74`）→ SS 接收（`SSCfgMgr.cpp:1676-1693` 逐字段 `>0`）打开；CS 发送端 `CentralServer/CSBattleMgr/CSBattleMgr.cpp:688-699` 六字段取自 `conf/CSConfig/CSGlobalCfg.cfg:8-14`（线上三路=1 / log=1 / gm=1 / refresh=120000）。
- **Java 落点（本轮实证）**：新增 `SceneFunctionSwitchManager implements InBattleDao`（6 字段默认全关、`update(SSGameFuncSwitch)` 逐字段 `>0`、`isSolder/Altar/Monster/Log/GmEnabled()`、`allEnabled()` 仅供测试）走编译期 DI 图装配（`SceneRuntimeBootstrap` 显式 new → `ProcessSingletonSeed` → `ProcessSingletonModule @Provides @Singleton` → `BattleSessionModule` → `BattleAssembler` → `BattleSpawnSystem`），SHALL NOT `@Component` / `getInstance()`；`NotifySSGameSwitchHandler` 改为薄转发 `update(msg)` + 日志。`BattleSpawnSystem#tick`：① 总闸 `if (spawnWindowUnlockAtMillis > 0 && nowMillis < spawnWindowUnlockAtMillis) return;`（对齐 `m_bIsCanRushNpc`，解锁时刻由 `initSolderBorn` 复用首兵延迟写入）；② 三路独立 gate：`isMonsterEnabled()`→`WILD_BORN`、`isAltarEnabled()`→`ALTAR_BORN`、`isSolderEnabled()`→`SOLDIER_BORN`；`GUIDE_BORN` 无条件。同批补齐 `CsCfgFanoutService#sendGameLogSwitch` 六字段（常量 `SS_FUNC_SWITCH_ON=1` / `SS_LOG_REFRESH_TIME_MILLIS=120000`，SHALL NOT 新增 `ServerConfig.xml` 键）。
- **关键实证订正**：原设计把总闸放在 `BattleSession.processSpawnTick` 并直接判 `battleRushNpcUnlocked`。实测该字段仅在 `startBattle()`（`BattleSession.java:763`）与重连快照 `sendReconnectBattleTimingSnapshots`（`:1414`）刷新，正常 tick 不刷新 ⇒ 直接判定会永久关死出兵；且 `BattleSession.java` 是 DI 构造点、被 `check_di_contract_coverage.py` 登记为存量 `no-layer-contract`，改动即触发增量层次契约门禁（牵连 `BattleLayerContractTest`），超出本 change 范围 ⇒ **`BattleSession.java` 本轮零改动**，总闸落 `BattleSpawnSystem`；`battleRushNpcUnlocked` 仍只驱动 BattleDelayTime / BattleSpanTime 下行快照。`processSolderBorn` 的 `solderRushNpcArmed` + `solderNextBornCdMillis`（兵线 CD）是 `CheckBornSolder` 第二层节奏，与总闸两层语义 SHALL NOT 合并。
- **两条裁定**：2.1 `solderSwitch → SOLDIER_BORN`（`SSBattle_Func.cpp:74`=`CheckBornSolder` + `port-ss-solder-wave` 独立兵线），`GUIDE_BORN` 保持无条件；3.3 Java 全库无 `GetUICInitSpanTime()` 等价量（`SSWorkThreadMgr.h:87`），`BattleSpanTime` 已用解锁时刻替代，登记为**有意偏差 +【待确认】**，SHALL NOT 硬造配置或常量。
- **回归**：定向 spawn 20 用例 + 形态 40 用例 + 新增 10 用例（`SceneFunctionSwitchGateTest` 8 + `CsFuncSwitchFanoutTest` 2）全绿；3 个真红点（去 monster gate / 清空 CS `setSolderwitch` / 去总闸）RED=1、恢复 GREEN=0、恢复后字节校验通过；4 个历史 spawn 测试构造点同步传入开关实例。
- **【待确认】（规则 5）**：本轮未跑 Unity 真机三路开关复测（5.5），以定向测试 + 全量回归替代，留待人工复验；3.3 的 UI 补偿量有意偏差若联调发现客户端倒计时偏差另开 change 重评。SHALL NOT 写成「联调已通过 / UI 补偿量已对齐」。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
## 16. 补充（2026-12-06）：选英雄阶段 AI 参与的 Java 对齐与英雄差异化装配

> openspec change `fix-battle-hero-phase-and-movement`（已完成 A/B/C 三批、活动待归档）。
> 本节只登记与 §4「选人阶段：`CheckSelectHeroTimeout`」/ §3「心跳入口」相关的 Java 对齐结论；
> 上文 §1~§15 原文一律不动、不重编号。C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，
> 行号经 ss 专用检索脚本实测（SCANNED FILES 非空）。细节沉淀
> `details/02.3.2-Battle主循环-AI选英雄阶段随机延时与广播.md`、
> `details/02.3.3-Battle主循环-地图默认英雄按mapId配置.md` §12；对照表 `08-Java迁移代码对照表.md` §35。

- **§4 的 C++ 语义已完整复刻到 Java**：`CheckSelectHeroTimeout`
  （`SSBattle.cpp:206-285`，由 `OnHeartBeat:172` 每 tick 调用）的三段语义——首轮随机延时
  （`:217-224`）、到点试选 / 最终选定（`:226-242`）、全选或超时强制收敛并
  `SetBattleState(eSSBS_SelectRune)`（`:245-285`）——由 `AiHeroSelectTickSystem` /
  `AiHeroSelectState` / `AiHeroSelectConsts` 承接，挂在 `BattleService.advanceBattlePhase`
  的既有 100ms 心跳（`:402`/`:483-484`），复用 `selectHeroDeadline` 与 `allChosen`，
  SHALL NOT 另起阶段时钟；状态随 `BattleInfo` 走（`BattleInfo.java:57`/`:60`）。
- **建战座位初始化偏差已修**：`BattleMessageService.handleCreateBattle` 不再把 AI 建战时
  直接标 `heroChoosed=true`（AI 仍 `loadComplete=true`，`:141-142`；OB 仍已选 + 已加载，
  `:145-147`），广播 `NotifyTryToChooseHero`(28) / `NotifyBattleHeroInfo`(21) 复用既有 proto，
  等价 C++ `BroadMsgToGC_TrySelectHero` / `BroadMsgToGC_SelectHero`（`SSBattle_MsgPoster.cpp:34/43`）。
- **随机参数**：`RANDOM_MIN=10001` / `RANDOM_RANGE=89999` / `FIRST_DELAY_BOUND=9000` /
  `CHOOSE_TIMES_DIVISOR=5` / `RETRY_MIN_DELAY=1000` / `RETRY_RANGE=4001`，逐项对应
  `dis(10001,99999)`、`num % 9000`、`tAiNextSelectHeroTime % 5`、`dis(1000,5000)`。
- **英雄差异化装配（批次 A）**：`BattleHeroTypeAssigner` 算法早已实现，但工厂未接线，
  `BattleService.heroTypeAssigner` 恒 null ⇒ 5 个 AI 全 10001。本轮由
  `SceneRuntimeBootstrap`（`:180-184`）显式构造并注入 `SceneServiceConfiguration.battleService`
  → `BattleService`，真人 `characterTypeId>0` 占坑、机器人从 `getRobotChooseHeroList()` 池
  随机不重复取、池空/不足回退 10001；6 座最终互异由出场 bootstrap 保证。
- **回归 / 实证**：`AiHeroSelectPhaseTest`（3 例）、`BattleHeroTypeAssignerWiringTest`（3 例）、
  `SceneConstructorInjectionTest` + 真红；`battleId=7777` 局广播 21 ×2 / 28 ×1；
  `battleId=12345` 局英雄移动与伤害效果（批次 C 见 `06-C++AI系统.md` §10）。
- **【待确认】（规则 5）**：Unity 真机选英雄 UI 未验证（仅服务端广播日志实证）；
  `pickHero` 与 C++ `RandomPickHero` 排除判据（C++ 按座位 `un32HeroTypeID` 且限同 `grpID`）
  未做对抗验证，SHALL NOT 写成「逐句等价复刻」。SHALL NOT 写成「联调已通过」。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 17. 补充（2026-12-06）：英雄初始 CP 与正常开局的四条开局同步

> openspec change `fix-battle-static-and-economy-sync`（已实施、活动待归档）。
> 本节只登记与 §3「心跳入口」/ §15「出兵总闸」相关的开局路径 Java 对齐结论；
> 上文 §1~§16 原文一律不动、不重编号。C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，
> 行号经 ss 专用检索脚本实测（SCANNED FILES 非空）。细节沉淀
> `details/02.3.4-Battle主循环-英雄初始CP与开局四条同步.md`；对照表 `08-Java迁移代码对照表.md` §36。

- **四条开局同步**：正常开局路径 SHALL 复刻 C++ `SSBattle.cpp:403-410` 英雄创建循环
  （`ChangeCP(400*1000)` → `SyncCpToCl` → `BroadTipsByType` → `SyncBattleDelayTime`）与 `:553-562`
  解锁时循环 `SyncBattleSpanTime`：初始 `PersonCP=400000` → `CurCP`(49) → `BattleDelayTime`(235, 15000ms)
  → 解锁时 `BattleSpanTime`(129, 服务器绝对毫秒)；SHALL NOT 只在重连快照路径下发时间快照。
- **修复前缺口**：`BattleReconnectSnapshotService` 的 rush 状态机与两个组包只在重连快照路径被调用，
  `bootstrapBattleWorldIfNeeded` 只下发 GOAppear / HPInfo / MPInfo / NotifyHeroInfo ⇒
  `personalCp` 恒 0（购买被 `consumeBuyGoodsCp` 拒绝）、`CurCP` 从未下发（`CPLabel` 保留 UI prefab
  初始文本）、开局无 15s 出门装倒计时、解锁不下发时间起点（游戏时间恒 `00:00`）。
- **Java 落点**：`BattleServiceConsts.DEFAULT_PERSONAL_CP`；`BattleService` 英雄入场后
  `setPersonalCp` + `notifyCurCp`、收尾 `sendInitialBattleDelayTimeToAll`；
  `BattleReconnectSnapshotService` 增开局广播与 `tickBattleRushTiming`（抽出 `sendBattleDelayTimeToUser`
  复用组包）；tick 接线 `BattleLifecycleCoordinator.updateBattleState` → `BattleSession` 薄 facade →
  `BattleTickDispatcher.dispatchRushTimingTick` → 承载者，`BattleAssembler` 传参；解锁瞬间只广播一次。
- **客户端消费口径**：`OnNetMsg_NotifyCurCP` 按 `/1000` 显示；`GamePlayCtrl.BattleDelayTimeBegin(15)`；
  `GameTimeData.UpdatePlayTime` 的 `TimeStart = time - STCTimeDiff` 从 0 起计时。
- **与 §15 的分工**：出兵总闸仍在 `BattleSpawnSystem#tick`，解锁广播在
  `BattleReconnectSnapshotService`，同一时刻触发但三层节奏 SHALL NOT 合并。
- **回归 / 实证**：`BattleOpeningEconomySyncTest`（5 例）+ 真红 5 处；修复前 gate 49/235/129 全局 0，
  修复后注入 `battleId=88900`（`session=1051`）17:15:41.125 发 49、17:15:41.138 发 235、
  17:15:56.146 `cannot forward message 129`（+15s 解锁时刻到达 Gate、假客户端已失活）。
- **【待确认】（规则 5）**：#1 箭塔未实例化为客户端 output 包缺 `Monsters/Jianta_B` / `Altar_B` prefab，
  服务端 14 条静态建筑与 GOAppear 正确、Java 侧无可修项，SHALL NOT 写成服务端已修复；
  Unity 真机联调未闭环；`GetUICInitSpanTime()` 有意偏差沿用 `08` §33.3 登记。
  SHALL NOT 写成「联调已通过」。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 18. 订正（2026-12-06，change `fix-battle-building-sight-sync`）：建筑类 NPC 视野同步抑制

> openspec change `fix-battle-building-sight-sync`（已实施、活动待归档）。
> 本节按只增不改追加，指向并订正 §17 的【待确认】里 #1 箭塔未实例化的定性；
> 上文 §1~§17 原文一律不动、不重编号，§17 的【待确认】段落原文保留。
> C++ 只读绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，行号经 Read 逐段复核。

- **上一轮定性错误，根因订正**：#1「箭塔未实例化」被记为「客户端 output 包缺
  `Monsters/Jianta_B` / `Altar_B` prefab、Java 侧无可修项」；用户实证（同一 Unity exe 连 C++ 正常、
  连 Java 才不显示）推翻之。真正根因是 Java 侧缺少 C++ `IfNotNeedSynSight` 门禁、错误下发建筑 GOAppear。
- **C++ 语义**：`SSNPC.cpp:478-493` `OnAppearInSight` 仅在 `FALSE == IfNotNeedSynSight()` 时
  `SendAppearMsg`；`SSNPC.cpp:505-509` 定义门禁为 `IfNPC_Building() && eNPCCateChild != 20 && != 30`，
  `SSNPC.h:50-54` 的 `IfNPC_Building()` 即 `eNPCCate == 3`；`SSNPC.cpp:495-503`
  `OnDisappearInSight` 对建筑直接 return；但 `SendHPMPMsg` / `SyncState` / `CheckGUnitNPCICO`
  无条件调用。
- **配置实证**：`conf/CSBattleMgr/MapObjCfg.xml` 每条带 `ReplaceID` ⇒ 客户端建筑由地图场景预置；
  `central-server/src/main/resources/CSBattleMgr/NPCCfg.xml` 14 个静态建筑 type 全 `eNpcType=3`、
  `eNpcChildType` ∈ {0,10,11,12,13} ⇒ C++ 门禁全部命中。
- **Java 落点**：`UnitCfgConsts` 增 `NPC_CATE_CHILD_SUMMON=20` / `NPC_CATE_CHILD_SUMMON_END=30`；
  `NpcUtils.isNotNeedSynSight(NPC)`；`SightNotifyService.isSightSyncSuppressed` 的
  GOAppear / DisappearInfo 组包跳过抑制单位，保留 HPMP / HeroInfo / SummonLife / State / AltarIcon 快照。
- 交叉引用：完整语义链 `details/07.5.2-视野系统-建筑NPC视野同步抑制与IfNotNeedSynSight门禁.md`；
  对照表 `08-Java迁移代码对照表.md` §37；
  `details/02.3.4-Battle主循环-英雄初始CP与开局四条同步.md` 订正小节。
- 【待确认】（规则 5）：Unity 真机全流程联调由用户实证给出，SHALL NOT 写成「联调已通过」；
  change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 19. 补充（2026-12-06）：开局英雄信息广播与击杀死亡战绩同步

> openspec change `fix-battle-hero-info-broadcast`（已实施、已归档）。
> 本节只登记与 §17「四条开局同步」/ §3「心跳入口」相关的开局路径 Java 对齐结论；
> 上文 §1~§18 原文一律不动、不重编号。C++ 只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用检索脚本实测（SCANNED FILES 非空）
> 并逐段 Read 复核。细节沉淀
> `details/02.4.2-Battle主循环-开局英雄信息广播与击杀死亡战绩同步.md`；
> 对照表 `08-Java迁移代码对照表.md` §38。

- **三条 C++ 语义源**：`SSBattle.cpp:413-420` 英雄创建循环后逐座位
  `PostMsgToGC_BattleHeroInfo(piUser)`（`:940` 重连再发一次），组包在
  `SSBattle_MsgPoster.cpp:54-88` 得到 `BroadcastBattleHeroInfo`(55) 并 `BroadMsgToGC`
  （OB 时 `SendMsgToOB`）；`SSGameUnit.cpp:530-543` `NotifyKillHeroMsgToGC` 组 `HeroKills`(47)；
  `SSHero.cpp:1982-1994` 死亡组 `CurDeadTimes`(48)，`ifAced` 来自 `CheckIfAced`（`SSBattle.cpp:873`）。
  55 放在循环之后是因为它组的是全体英雄榜单快照，与循环内私有态的 `CurCP` /
  `BattleDelayTime` 分层不同（§17）。
- **根因与客户端消费口径**：用户局 `battleId=1` gate `49` 2 次 / `235` 1 次 / `129` 1 次，
  `55`/`47`/`48` 全 0；临时抓包 `CurCP` payload `083110711880b5182000` 解出
  `person_cp=400000` ⇒ 服务端 CP 值正确。`GamePlayWindow.SetCp()` 读
  `CpDic[player.GameObjGUID].Cp`，而 `BattleingData.AddPlayer` 在 `CpDic` 无 key 时直接 return，
  条目只能由 `OnNetMsg_BroadcastBattleHeroInfo` → `AddInitPlayer` 建立 ⇒ 缺 55 时
  `CPLabel` 保留 UI prefab 初始文本（9 万多）、战绩 UI 无数据；47/48 也都以 `AddPlayer` 写入，
  依赖 55 先建条目。
- **Java 落点**：`BattleService.bootstrapBattleWorldIfNeeded` 收尾（紧邻
  `sendInitialBattleDelayTimeToAll()`）调既有 `BattleReconnectSnapshotService.broadcastBattleHeroInfoSnapshot()`
  （原只在 `BattleCommandAccessImpl.java:76` 重连路径调用）；`BattleNotifyService` 新增
  `notifyHeroKills`/`notifyCurDeadTimes`，经 `outbound.sendMsgToAllWatcher(msg, msgId)`
  等价 C++ `BroadMsgToGC`；`UnitBroadcastListener.onDead` 英雄分支 `notifyHeroDeadTimes`、
  `syncPlayerKill` 在 `recordKill` 后下发 47，`resolveAssistHeroObjGuid` 按 `getMasterGuid()`
  回溯到父英雄对齐 C++ `pReasonHero`。`BattleSession` 保持薄 facade。
- **回归 / 实证**：`BattleHeroInfoBroadcastTest`（4 例）+ `BattleUnitEventBridgeServiceTest` 补
  2 个 verify，真红 5 例后恢复重绿；全量 `mvn test` 1788 例 0 失败、`check_all.py` 12 步全绿、
  `openspec validate --changes --specs` 164 passed。修复后注入 `battleId=89200`（`session=1026`）
  22:10:59.275 `Forwarded message 55`、22:10:15~22:11:28 共 5 次 48、22:11:28.522 一次 47。
- **【待确认】（规则 5）**：`ifAced`/`herostate`/`herotitle`（`CheckIfAced`/`HeroKillState`/
  `GetCurTitel`）本轮不下发、proto2 可选字段保持缺省，SHALL NOT 写成已对齐；
  Unity 真机全流程联调由用户实证给出，本轮以定向测试 + 生产落点 + 运行实证替代，
  SHALL NOT 写成「真机全流程联调已通过」；C++ 逐座位 N 次广播 vs Java 一次、
  6 秒 killer fallback、55 的 `pos`/`goodsinfo` 均未对抗验证。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 20. 补充（2026-12-06）：泉水范围生命法力恢复（change `fix-battle-spring-recovery`）

> openspec change `fix-battle-spring-recovery`（已实施、活动待归档）。
> 本节按只增不改追加，登记与 §3「心跳入口」恢复分支相关的 Java 对齐结论；
> 上文 §1~§19 原文一律不动、不重编号。C++ 只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用检索脚本实测
> （SCANNED FILES 349 / 199 / 129，非空）并逐段 Read 复核。细节沉淀
> `details/02.2.3-Battle主循环-泉水范围生命法力恢复与CheckRecover.md`；
> 对照表 `08-Java迁移代码对照表.md` §39。

- **C++ 语义**：`SSGameUnit.cpp:98` `OnHeartBeat` 调
  `CSSGameUnit::CheckRecover(TIME_TICK)`（`:107-175`；另有 `SSNPC.cpp:66` 调用点）。
  `IsDead()` 短路（`:109-112`）后 `m_tRecoverTickCounter += tTickSpan`，
  与 `m_tLastRecoverTime` 差 <1000 直接 return（**每秒一次**）；
  HP 分支 `0 < HPRecoverRate && MaxHP > CurHP` 用 `n32WouldRec` +
  `m_n32LastShouldRecHP`/`m_n32LastRecHP` 小数补偿；若 `IfHero()` 且
  `!GetHeroBornPos().IsZero()` 且 `GetCurPos().CanWatch(500, GetHeroBornPos())`，
  `n32RealRecover += MaxHP * 20 / 100.0f`（每秒 20% MaxHP）；
  `ChangeCurHP(this, RecoverHurt, n32RealRecover)`；MP 分支同构
  （`MaxMP * 20 / 100.0f`、`ChangeCurMP`）；收尾
  `m_tLastRecoverTime = m_tRecoverTickCounter`。**泉水加成在 `HPRecoverRate > 0` 分支内部**。
- **泉水 = 出生点 500 半径**：`Vector3D.h:49-57` `CanWatch` 为
  `(dx*dx+dz*dz) < fSight*fSight`（XZ 平面、严格小于、忽略 Y）；
  `SSBTreeCon_HeroInSpring.cpp:13`、`SSBTreeAct_MoveByPath.cpp:21` 同款判定
  （条件节点由 `SSAI_HeroRobot.cpp:229` 实例化），佐证 500 是「在家/泉水」统一口径。
- **根因与差异**：修复前 `logs/scene-server.log` 大量
  `DEBUG BattleUnitCombatService - Unit 116 restored 1 HP, current HP 447` ⇒
  基础恢复在跑但每秒仅 1 点（`GameUnit.java:327-328` 默认 `healthRecoverRate=1.0`/
  `manaRecoverRate=1.0`），且 `GameUnit.java:221-229` 有 Java 自造
  `healthRecoverDelay=5000`/`manaRecoverDelay=3000`（C++ 无此门禁），
  对上千 MaxHP 英雄肉眼不可见、且缺 20%/秒泉水加成。
- **Java 落点**：`BattleSystemConsts` 新增 `SPRING_RECOVER_RADIUS = 500.0` /
  `SPRING_RECOVER_RATIO = 0.20`（`Consts` 顶层类，J1 豁免）；
  `BattleUnitCombatService` 新增私有 `isHeroInSpring(GameUnit)`（`:955`）：
  `instanceof Hero hero && hero.isBornPosInitialized()` 且
  `(posX-bornX)^2+(posZ-bornZ)^2 < radius^2`；`recoverHealth`(`:797`) /
  `recoverMana`(`:826`) 先算 `inSpring`，delay 门禁改为仅 `!inSpring` 生效，
  `recoverRate` 在泉水内追加 `MaxHP*0.20`/`MaxMP*0.20`，其余 accumulator、
  `restoreHealth`/`restoreMana`、下行链逐字不变。既有链
  `BattleUnitTickSystem.processUnitHeartbeat:137-147` → `heartbeatCommon:967-978` →
  `recoverHealth`/`recoverMana` → `restoreHealth:533`/`restoreMana:576` →
  `UnitBroadcastListener` → `HPChange`(26)/`MPChange`(27) reason `RecoverHurt`
  （`GSToGC.proto:35-36`）。出生点由 `HeroUtils.setBornPos:23-29` 在
  `BattleService.bootstrapBattleWorldIfNeeded:1097` 入场写入，
  `BattleRecoveryAppUtils:55` 复活复位已用该字段。`BattleSession` 保持薄 facade。
- **回归 / 实证**：`BattleSpringRecoveryTest`（6 例：泉水内 HP 400→601、MP 100→201、
  泉水外 delay 与 1 点/秒、bornPos 未初始化不触发、非英雄不触发、常量与源码锁），
  真红 3 例后恢复重绿；全量 `mvn test` 1794 例 0 失败、`check_all.py` 12 步全绿、
  `openspec validate --changes --specs` 165 passed。运行实证（`python scripts/lastwar.py
  build` + `run`，注入 `CreateBattle battleId=89300`）预期 scene 日志 `restored`
  不再恒为 1、gate `Forwarded message 26/27` 显著增长；最终数值由主 agent 补进
  归档 `design.md`，本节以【待确认】留档、不编造。
- **【待确认】（规则 5）**：C++ 每秒一次批量恢复 vs Java 每 tick accumulator 平滑累加
  （总量等价但节拍不同）；真机全流程联调由用户实证给出，本轮以定向测试 + 生产落点 +
  运行实证替代，SHALL NOT 写成「真机全流程联调已通过」；泉水加成在 C++ 依赖
  `HPRecoverRate > 0`，Java 保留该门禁；Java 自造 delay 未整体删除；
  `ifAced` 等战绩状态字段属上一轮 change 的后续批次。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 21. 补充（2026-12-07）：建筑 AI 索敌/攻击半径与 SNPCCfg 普攻技能配置链（change `fix-battle-building-ai-range`）

> openspec change `fix-battle-building-ai-range`（已实施）。
> 本节按只增不改追加，登记与 §3「心跳入口」AI 分支相关的 Java 对齐结论；
> 上文 §1~§20 原文一律不动、不重编号。C++ 只读绝对路径根
> `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用检索脚本与通用
> `--server ss --regex` 脚本实测（SCANNED FILES 272 / 199 / 120 / 261 / 432，均非空）
> 并逐段 Read 复核，排除 `CommonCPlus/` 与 `ThirdFunc/`。细节沉淀
> `details/06.4.1-AI-箭塔索敌攻击半径与SNPCCfg普攻技能配置链.md`；
> 对照表 `08-Java迁移代码对照表.md` §40。

- **C++ 语义**：`SSGameUnit.cpp:83-105` `OnGameUnitHeartBeat` 在 `:99-100` 调
  `m_pAI->HeartBeat`；`CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-41`）
  无普攻技能直接 return，`IfSkillUsable() == eNormal` 后
  `LookForEnemy(NULL, 0, FatherHeroGUID>0)` 取目标，`pcTarGU = pEnemy`
  并 `Start()`（失败返回 `rst` 等下一次心跳）。索敌半径来自
  `CSSNPC::GetSight()`（`SSNPC.cpp:148-161`，`:160` 返回
  `m_cpsNPCCfg->n32GuardDist`，`m_n32BelongPoint > 0` 时返回 `GetPursueDist()`），
  `CSSNPC::LookForEnemy`（`:225-316`）在 `:233` 取 `fGOSight`、`:241` 用
  `FindAroundEmemy(this, GetCurPos(), fGOSight, ...)` 收集候选
  （`SSBattle.cpp:1244`），`:252-313` 按仇恨等级/最近距离挑目标。
  `SSNPC.cpp:113-145` `LoadNPCCfg` 的 `IfNPC_Building()` →
  `new CSSAI_Building(this)` + `SetNormalAttackSkill` + `SetAI`。
- **配置口径**：`NPCCfg.xml:1246-1299` 的 21004（箭塔A）为
  `n32AttackDist=1450` / `n32GuardDist=1450` / `n32MaxHP=2000` /
  `un32SkillType1=1150501`；`:1300-1350` 的 21005（箭塔B）为
  1450 / 1450 / `un32SkillType1=1150601`；
  `SkillCfg_manager.xml:950-984` 的 1150501 是「箭塔A攻击」且
  `<bIfNormalAttack>1</bIfNormalAttack>`；`MapObjCfg.xml` 的
  `un32MapID=1001` 共 14 条静态对象、`un32ObjIdx=1..14`
  （21004 在 4/5、21005 在 9/10），Java 同名资源逐条一致。
- **G2 不是根因**（2026-12-07 10:34 决定性实证，临时日志已还原）：
  `[DIAG_NPCCFG] eOT=21004, skillList=[1150501, 0, 0, 0, 0], guardDist=1450,
  attackDist=1450, maxHP=2000`，21005 同构为 1150601；
  `[DIAG_SKILLCFG] skill=1150501 present=true, normalAttack=true`；
  `Load NPCCfg: ok=52 bad=0 total=52` / `Load NewSkillCfg: ok=268 bad=0 total=268`。
  全链 `CsCfgManager.loadNpcCfg:162-214` → `CsCfgFanoutService.sendNpcCfg:80-85`
  （`codec.encode(SNPCCfg)` → `NotifyNPCCfgList`, msgId=16393）→
  `NotifyNPCCfgListHandler` → `UnitConfigManager.loadNpcCfgList:358-386` →
  `toNpcConfig:504-531`（`cfg.guardDist`、`cfg.baseFp`、
  `cfg.npcSkillList = src.skillList.clone()`）；
  `SkillConfigManager.toSkillConfig:397-421` 用 `src.ifNomalAttack` 设置
  `normalAttack`，故 `HeroAutoAttackUtils.resolveNormalAttackSkillId:52` 对 21004
  返回 1150501。本轮只把该链做成源码锁回归门禁。
- **根因与差异**：修复前运行日志 `AI xxx normalAttack(skill=...)` 473 条 /
  60 个单位，**静态建筑 objGuid 1..14 命中 0 次**。
  `AIConfigUtils.createBuildingDefault():84-93` 只设巡逻/追击开关，
  `detectionRange=300` / `attackRange=150` 沿用 `AIConfigUtils:11-15` 默认值；
  `AiBehaviorService` 三处门禁 `updateEnemiesInRange:180`、
  `selectTarget:284`（`maxLockRange=attackRange`，因 `canChase=false`）、
  `executeCombat:714` 都吃这两个值 ⇒ Java 建筑只在 300 内收集敌人、
  150 内才攻击，对 1450 射程箭塔等于永不攻击。
- **Java 落点**：唯一生产改动 `BattleAiFactory`：
  `buildNpcConfig:37-54` 的 `BUILDING` 分支改为构造
  `AIConfigUtils.createBuildingDefault()` 后调新增私有
  `applyBuildingRanges(config, npc):60-77` 再返回；经
  `GameUnitUtils.getConfigLookup(npc).getUnitConfig().getConfig(npc)` 取
  `UnitConfig`（与 `HeroAutoAttackUtils.resolveNormalAttackSkillId:56-68` 同一入口），
  `guardDist>0` → `setDetectionRange`，`getBaseAttackDist()>0` →
  `setAttackRange`，配置缺失/为 0 回退默认。
  非建筑（SOLDIER/WILD/DEFAULT）分支逐字不变，未改 `AIConfigUtils` 默认值、
  未改 DI 装配、未新增 `static final` 常量（`BattleAiFactory` 声明
  `InBattleService` 契约，J1）。既有装配链
  `BattleWorldLifecycleService:99-101` → `BattleAiFactory.createForUnit:30-35`
  → `AiBehaviorService`，由 `BattleUnitCombatService.heartBeat:855` 的 NPC 分支
  `:936-941` 驱动；攻击表现落 `SkillStateSyncSystem.syncIfNeeded:50`、
  `:183-218` 的 `UsingSkillState`(240) / `LastingSkillState`(241)。
  `BattleSession` 保持薄 facade。
- **回归 / 实证**：`BattleBuildingAiRangeTest`（5 例：建筑半径 1450、
  非建筑不受影响、配置缺失/为 0 回退、工厂接线源码锁、G2 配置链源码锁；
  专用 typeId 91021/91022 隔离共享 `UnitConfigManager` 单例），
  真红 2 例后恢复重绿；全量 `mvn test` 1799 例 0 失败、
  `check_all.py` 12 步全绿、`openspec validate --changes --specs` 166 passed。
  运行实证（数值取自归档 `design.md`「实施与验证（2026-12-07 收尾）」）：
  注入 `CreateBattle battleId=89400`，修复后 `AI 4 normalAttack(skill=1150501)`
  5 次、`AI 9 normalAttack(skill=1150601)` 10 次，gate 出现
  `UsingSkillState`(240) 1 次 / `LastingSkillState`(241) 8 次；
  最终数值由主 agent 补进归档 `design.md`，本节不自行推断。
- **【待确认】（规则 5）**：C++ 每秒一次 AI 心跳 vs Java 每 tick AI tick
  的节拍差异（未逐帧对抗验证）；客户端「我方箭塔未实例化」是否按
  `n32Camp` / `ReplaceID` 过滤（G4，本轮不动）；真机全流程联调由用户实证给出，
  本轮以定向测试 + 生产落点 + 运行实证替代，SHALL NOT 写成
  「真机全流程联调已通过」；`SkillStateSyncSystem` 攻击表现下发需 AI 真进入
  技能状态；`GetSight` 的 `GetPursueDist()` 分支与 `n32AttackDist` →
  `attackRange` 映射等价性未逐句验证。越界发现：归档 `design.md` 的 C++ 行号为
  近似值，实测口径见新增 details 文档，归档文字按只增不改留档不动手改。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。

## 22. 补充（2026-12-07）：建筑 AI 开火节流与普攻释放距离边界对齐（change `align-battle-building-ai-parity`）

> openspec change `align-battle-building-ai-parity`（活动、已实施完毕，主 agent 随后归档）。
> 本节按只增不改追加，登记与 §3「心跳入口」AI 分支及 §21 建筑 AI 半径相关的 Java 对齐结论；
> 上文 §1~§21 原文一律不动、不重编号（特别不改 §21【待确认】）。C++ / 配置只读
> 绝对路径根 `C:/lastWar/Server_2015021/cpp_lastwar/`，Unity 只读
> `C:/lastWar/Server_2015021/unity_lastwar/`；行号经 ss 专用检索脚本
> （SCANNED FILES 26，非空）与通用 `--server ss --regex --include-docs`
> （SCANNED FILES 433，非空）实测并逐段 Read 复核，排除 `CommonCPlus/`
> 与 `ThirdFunc/`（`Vector3D.h` 仅作 `CanWatch` 契约核对例外）。
> 细节沉淀 `details/06.4.2-AI-建筑AI开火节流与普攻释放距离边界对齐.md`；
> 对照表 `08-Java迁移代码对照表.md` §41。本轮属 P2 逐句对抗验证收尾。

- **C++ 语义（节拍）**：`SSGameUnit.cpp:83-105` `OnGameUnitHeartBeat` 在 `:98`
  调 `CheckRecover(tTickSpan)`、`:99-100` `if (m_pAI != NULL) m_pAI->HeartBeat(...)`
  ⇒ AI 心跳**每 tick**；1 秒节拍属于 `CheckRecover`（`:107-175`）。
  Java `BattleUnitTickSystem` 每 tick → `AiBehaviorService.heartBeat` 与之同节拍。
- **C++ 语义（节流与距离）**：`CSSAI_Building::HeartBeat`（`SSAI_Building.cpp:16-41`，
  `:23` `IfSkillUsable()`）无独立节流；CD 由 `CSSSkill::DoCoolDown`
  （`SSSkill.cpp:240-275`，普攻 `:250`）写入 `tCooldownMilsec`、
  `IfInCD()`（`:277-304`，`:288`）判定，1150501/1150601 `n32CoolDown=1300`。
  距离准入在 `CSSSkill::IfSkillUsableWithNowTarget`（`:206-238`，`:232`）→
  `CSSGameUnit::IfInReleaseSkillRange`（`SSGameUnit.cpp:1197-1219`，
  `:1209-1210` 生效式）用
  `GetFPData(eEffectCAte_AttackDist) + sTarget->GetObjCollideRadius() + addedDist`
  做 `CanWatch`；`Vector3D.h:49-53` 为 XZ 平方距离严格小于。
  `SSGUParameterMgr.cpp:68` 把 `n32AttackDist` 装入属性组，
  `SSGameObject.h:125` / `SSNPC.cpp:114` 提供 `GetObjCollideRadius()`。
- **配置口径**：`NPCCfg.xml:1246-1299` 的 21004 为 1450/1450/150/1150501
  （`:1257`/`:1261`/`:1282`/`:1289`），`:1300-1350` 的 21005 同构为 1150601；
  `SkillCfg_manager.xml:950`/`:985` 的 1150501/1150601 均
  `<bIfNormalAttack>1</bIfNormalAttack>`、`<n32CoolDown>1300</n32CoolDown>`
  （`:955`/`:971`/`:990`/`:1006`）⇒ 有效射程 1600、开火间隔 1300ms。
- **订正 / 销项（只增不改，不改写 §21【待确认】与 §40 原文）**：
  ① 上一节「C++ 每秒一次 AI 心跳 vs Java 每 tick」是误述——两侧都是每 tick
  调 AI 心跳，1 秒门禁属于 `CheckRecover`；
  ② `n32AttackDist` → `attackRange` 映射等价性已逐句验证：数值同源 1450，
  但 C++ 额外加 `GetObjCollideRadius()`（21004=150）并 `CanWatch` 严格小于；
  Java 此前仅 1450、`<=` 准入、技能层无第二层距离校验，边界保守，本轮已对齐。
- **Java 落点**（`git status --short` + 全库 grep 实证生产调用点齐全，4 个生产文件）：
  `UnitConfig.java:15` 新增 `public int rawCollisionRadius`，
  `UnitConfigManager.toNpcConfig:512` 赋 `Math.max(0, src.collideRadius)`
  （`toWorldRadius:723-728` 除 100 的世界半径不改，150→1.50）；
  `BattleAiFactory.applyBuildingRanges:61-79` 追加 `applyAttackIntervalFromSkill`
  （`:78` 调用 / `:85-97` 方法体）：遍历 `npcSkillList` 取第一个
  `isNormalAttack() && getCooldownTime() > 0` 的技能设 `attackInterval`，
  配置缺失 / 为 0 保留 1000ms、非建筑不受影响；
  `AiBehaviorService.isInAttackRange:1070-1081` + `resolveUnitConfig:1083-1093`，
  BUILDING 用 `attackRange + target.rawCollisionRadius` 且 `distance < range`
  （对齐 `CanWatch`），非 BUILDING 逐字保持 `distance <= config.getAttackRange()`；
  `selectTarget:297`/`:307`、`executeCombat:718` 改经单点判定，
  `canChase=true` 的 chaseRange 分支不变。未改协议、线程模型、
  `BattleSession`（保持薄 facade），未新增 `static final` 常量（`BattleAiFactory`
  声明 `InBattleService` 契约，J1）。
- **回归 / 实证**：`BattleBuildingAiParityTest`（7 例，专用 typeId 91041~91046 /
  skillId 91505xx 隔离共享 `UnitConfigManager` 单例）；真红组合注释 4 处得
  4 FAILURES、单独把 `distance < range` 改 `<=` 得 2 FAILURES（精确命中
  「SHALL 严格小于」断言）、恢复后 7 例重绿；全量 `mvn test` 1806 例
  0 failures / 0 errors、`check_all.py` 12 步 ALL CHECKS PASSED、
  `check_docs.py violations=0`、`openspec validate --changes --specs`
  167 passed 0 failed。运行实证（`python scripts/lastwar.py build` + `run`）：
  启动 `Load NPCCfg: ok=52` / `Load NewSkillCfg: ok=268`；注入
  `CreateBattle battleId=89300` 后 `[BattleSession-89300]` 建筑
  `AI 5 normalAttack(skill=1150501)` 4 次、`AI 8/10 normalAttack(skill=1150601)`
  13 次（共 17 次），同塔相邻开火间隔约 1.30~1.34s（对齐 1300ms CD），
  gate `Forwarded message 240/241 to client 1009` 共 3 条。
- **【待确认】（规则 5）**：`addedDist` 本轮按 0 处理（`SSSkill.cpp:538` 有传 1000
  的调用点）；`GetPursueDist()` 的 `GetSight` 分支属上一轮 change；
  C++ `DoCoolDown:250` 攻速/前摇复合未逐帧对抗验证；真机全流程联调由用户实证给出，
  本轮以定向测试 + 生产落点 + 运行实证替代，SHALL NOT 写成
  「真机全流程联调已通过」；G4「我方箭塔未实例化」属 Unity 场景资源事实
  （`pvp_001.prefab` 缺 1001 图 objIdx 8/10），Java 侧无修项。
  越界发现：`SSSkill.cpp:538` 的 `addedDist=1000`、既有技能层 CD 口径差、
  change `design.md` Java 行号为实施前快照（实测漂移），均仅登记不改码。
- change 归档与 delta spec 同步主 spec 由主 agent 单点执行，本节不涉。
## 23. 订正追加：入场状态广播顺序（2026-12-10，change `fix-battle-enter-state-broadcast-order`）

> 本节按「只增不改、文末追加」登记上一轮结论的订正；上文 §1~§22 原文不动、不重编号。
> 归档 change `2026-12-09-fix-battle-client-downlink-errors/design.md` D4
> 「客户端固有缺陷、Unity 只读不可改」的历史文字按只增不改留档冻结，
> SHALL NOT 改写或删除。本轮 change 已实施、commit `b83b9b14`；归档与
> delta spec 同步主 spec 由主 agent 单点执行，doc-syncer 不涉。

- **定性纠错**：用户实证「同一个 Unity exe 连 C++ 服务器玩不报 89 个摇杆
  `NullReferenceException`、连 Java 服务器才报」推翻上一轮定性：
  **89 个 `VirtualStickUI.cs:130` NRE 属 Java 侧入场通知顺序偏差，
  非客户端固有缺陷；Unity 仍只读**。`logs/scene-server.log` 全程
  ERROR 0 条（WARN 6 条为上一轮已处理噪音）⇒ 不是「有报错」，
  是「通知消息晚发 / 顺序颠倒」。
- **C++ 状态机侧顺序**（`C:/lastWar/Server_2015021/cpp_lastwar/SceneServer/SSBattleMgr/SSBattle.cpp`）：
  `CheckLoadingTimeOut`（`:302-442`，由 `:174` `OnHeartBeat` 驱动）
  在 `:327` `LoadMapConfigNpc()`、`:329-412` 创建英雄、
  `:413-420` `PostMsgToGC_BattleHeroInfo` 之后，
  `:421-437` 逐座位 `:431-432` 构造只含该玩家的 `cTempUserMap`、
  `:433` `pcHero->OnAppearInSight(cTempUserMap)` 下发 GOAppear、
  `:435` `AddISSUserToSight`，**最后** `:438` `SetBattleState(eSSBS_Playing)`；
  `SetBattleState`（`:144-162`）`:150` 组 `BattleStateChange`、
  `:160` `BroadMsgToGC` 广播全体。即「GOAppear 先、Playing 广播后」
  与本文档 §5.2「`CheckLoadingTimeOut` 之后进入 Playing」不矛盾，
  但本节补上了此前未登记的**入场广播内部时序**。
  `SSBattle_MsgPoster.cpp:243-304` `PostMsgToGC_EnterBattleState`
  （`:260-269` / `:304` `case eSSBS_Playing`）是单用户进场状态回执口径，
  与 `:438` 广播不是同一条链。
- **Java 落点（本轮 change 名 / commit / 关键落点登记）**：change
  `fix-battle-enter-state-broadcast-order`、commit `b83b9b14`、
  `BattleService.enterInProgress`（`BattleService.java:864`，修复后
  `:888-892`）：把 `broadcastBattleStateChange(IN_PROGRESS, 0)` 移到
  `bootstrapBattleWorldIfNeeded` 之后，并加
  `[BATTLE_BOOTSTRAP] enterInProgress bootstrap cost` 耗时日志；
  `setStatus(IN_PROGRESS)`（`:880`）与 `session.startBattle()` 时机不变。
  定向测试 `BattleServiceHeroAppearNotifyTest#goAppearShouldBeSentBeforePlayingStateBroadcast`
  断言 GOAppear(12) 早于 state=3(10)，旧顺序真红。
- **运行实证（修复前）**：`logs/gate-server.log:323-324` state=3 于
  `18:59:40.829` 到客户端、`:337` 首个 GOAppear(12) 于 `18:59:48.188`
  才到 ⇒ 7.36 秒窗口；`logs/scene-server.log:648-702` bootstrap 7 秒构成
  （`18:59:40.827` → `18:59:42.120` 首个静态建筑 1.29s →
  `18:59:42.597` 建筑完成 → `18:59:48.047` 首个英雄 5.45s 静默 →
  `18:59:48.073` done → `18:59:48.188` GOAppear）；bootstrap 全为纯内存操作，
  剩余延迟属 JVM 层、靠新增耗时日志下一局实证。
- **【待确认】（规则 5）**：修复后真机复测一局由用户重启服务后给出，
  SHALL NOT 写成「真机复测已通过 / 报错已全部消除」；
  bootstrap 5.45s 静默的 JVM 层归因未实证；C++ `cTempUserMap` 只发本玩家
  vs Java `broadcastToBattle` 广播全体的收件人集合 / 视野建立时机等价性
  未逐帧对抗验证，本轮未改该出口。
- 交叉引用：`details/07.3.3-视野与广播系统-RangeEffect唯一性与BuffEffect模型边界.md`
  文末「入场状态广播顺序订正（2026-12-10）」、`07-C++视野与广播系统.md` §8、
  `08-Java迁移代码对照表.md` §43、`details/02.2.1-Battle主循环-生命周期与重连恢复.md`。
  C++ / Unity 原件只读、引用一律绝对路径；本轮未改 Java 代码、未 commit、
  未 push、未归档 change。
