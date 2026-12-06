# Design（排查笔记，持续补充）

## 本局日志口径（2026-12-06 16:17:51 启动，battleId=1，真人 guid=1 / nsid=1010）

- 静态建筑：`loadMapConfigNpc success: mapId=1001 created=14 static NPCs, baseBuildings=2`；
  14 个 objIdx=1..14、objTypeId=21006/21008/21004/21007/21009/21005/21002/21014/21015，
  与 C++ `conf/CSBattleMgr/MapObjCfg.xml` 中 `un32MapID=1001` 的 14 条**完全一致**；
  `SightNotifyService.buildAppearInfo` 下发 `objType=ObjType_NPC(2)`、`obj_type_id=上述值`、
  `masterguid=0`、`objguid=objIdx`。客户端 `CTools.IfTypeNPC` 判定区间 (20000,30000) 命中，
  `NpcManager.HandleCreateEntity/CreateEntityModel` 应实例化。gate 日志本局 `Forwarded message 12` 99 次。
  ⇒ #1 服务端已创建并下发，需继续核客户端模型资源 / `AltarManager` / 特殊建筑消息（65 `NotifyAltarBSIco`、97 `NotifyAltarBSOk`）。
- 阶段广播：`Broadcast battle state change: state=1/2/3`（`BattleState` 与 Unity `e_BattleState` 对齐：
  0 selecthero / 1 selectrune / 2 loading / 3 playing / 4 finish）。
- **关键缺失消息（gate 日志全局计数均为 0）**：
  `49 NotifyCurCP`、`129 NotifyBattleSpanTime`、`235 NotifyBattleDelayTime`、
  `133 NotifyGoodsCfgInfo`、`89 NotifyHeroGoodsInfo`、`19 NotifyGoodsInf`。
- 上行：本局有 `Forwarded message 16389 to Scene`（`AskBuyGoods` 1 次，16:19:26.871），
  `handleBuyGoods` → `submitPlayerMessageByUser` → `BattleGoodsService` 链路代码存在，
  但 `BattleGoodsRuleUtils.consumeBuyGoodsCp` 要求 `hero.getPersonalCp() >= cost`。

## C++ 开局语义（`SSBattle.cpp` / `SSBattle_Scene.cpp` / `SSHero.cpp`）

- `SSBattle.cpp:404` 英雄初始化：`pcHero->ChangeCP(eCPCP_Personnal, c_n32DefaultPerCp * 1000)`，
  `c_n32DefaultPerCp = 400`（`CommonCPlus/Include/FBAll_Const.h:163`）⇒ 初始 `PersonCP=400000`；
  随后 `pcHero->SyncCpToCl()`（`SSHero.cpp:2129` 组 `CurCP.person_cp=PersonCP`，客户端 `/1000` 显示 400）、
  `BroadTipsByType(eTips_ObjAppear)`、`SyncBattleDelayTime(piUser)`。
- `SyncBattleDelayTime`（`SSBattle_Scene.cpp:147`）：`delaytime = GetSSMapFuncDelayTimeCfg(eDelay_Solder, mapId) - spanTime`，
  `spanTime = (curTime - GetBattleStateStartTime())`（仅 Playing 态），>0 才下发 `BattleDelayTime`。
- `SSBattle.cpp:550-570`：到出兵时间时 `m_bIsCanRushNpc=TRUE`、
  `m_BattleRushNpcTime = tUTCMilsec + GetUICInitSpanTime()`，循环 `SyncBattleSpanTime` 对所有玩家；
  `SyncBattleSpanTime`（`SSBattle_Scene.cpp:135`）仅在 `m_bIsCanRushNpc` 为真时下发
  `BattleSpanTime.spantime = m_BattleRushNpcTime`（绝对毫秒）。
- `SSBattle.cpp:919-920`（重连）：`SyncBattleDelayTime` + `SyncBattleSpanTime`。

## Java 侧缺口

- `BattleReconnectSnapshotService` 已实现 rush 状态机
  （`setBattleRushDelayMillis` / `initializeRushTiming` / `refreshBattleRushTimingState`）
  与 `sendBattleDelayTimeSnapshotToUser` / `sendBattleSpanTimeSnapshotToUser`，
  但**只有 `sendReconnectBattleTimingSnapshots`（重连路径）调用**它们；
  `refreshBattleRushTimingState` 也只在重连里调用 ⇒ 正常开局 `battleRushNpcUnlocked` 永不为 true、
  `battleRushNpcTimeMillis=0`，且开局不下发 `BattleDelayTime`、解锁时不下发 `BattleSpanTime`。
  `setBattleRushDelayMillis` 由 `CommonWildMonsterConfigManager.applyToSession` 注入，
  `initializeRushTiming` 由 `BattleSession.startBattle` 调用。
- `BattleService.bootstrapBattleWorldIfNeeded`（`BattleService.java:900-1130`）
  只下发 GOAppear / HPInfo / MPInfo / NotifyHeroInfo，**缺 `SyncCpToCl` 等价初始 CP 下发与 `SyncBattleDelayTime`**。
- `GameUnit.personalCp` 默认 0，全库无初始赋值（`changePersonalCp` 只由购买/技能/被动调用）。
- `BattleNotifyService.notifyCurCp` 用 `sendToHeroOwnerAndObservers`；`CurCP` 消息 ID 49。
- `BattleGoodsService.syncMutation` 在购买成功时 `notifyCurCp` + `notifyGoodsInfoChanged` + `notifyHeroInfoChanged`。

## 待确认 → 实证结论（2026-12-06 复核）

- **#1 已确认为客户端资源包缺失，Java 侧无可修项**：
  - 客户端 `output_log.txt` 明确报 `can not find the resourceMonsters/Jianta_B` (2 次) /
    `Monsters/Altar_B` (2 次)，随后 `Handle Error msgid: 12` (4 次)；
    栈为 `GameObjectPool:GetGO` → `EntityManager:CreateEntityModel` (EntityManager.cs:210)
    → `OnNetMsg_NotifyGameObjectAppearCoroutine` (MsgHandler.cs:3156)。
  - `NpcManager.GetModeName(id) = ConfigReader.GetNpcInfo(id).NpcName`，
    `resPath = GameConstDefine.LoadMonsterModels + ModelName`；`resources.assets` 内
    NPC 配置表为 `21004→Jianta_A`、`21005→Jianta_B`、`21008→Altar_A`、`21009→Altar_B`，
    且 `Jianta_A/B`、`Altar_A/B` 字符串**只出现在配置表 XML 里**（各 2 处），
    `Monsters/Jianta*` / `Monsters/Altar*` 命中 0 次 ⇒ 该 output 包没有对应 prefab。
  - 真人 guid=1 在 camp=2，`[SIGHT_APPEAR]` 只给它发 B 阵营建筑
    (`21009 Altar_B` / `21007` / `21005 Jianta_B` 等)，所以用户视角「箭塔都没实例化」。
    服务端 14 个静态建筑的创建与 GOAppear 下发与 C++ `MapObjCfg.xml` 完全一致，
    且 `SightNotifyService` 每条 GOAppear `count=1`，一个失败不牵连其它 info。
  - 该资源缺失属只读 Unity output 包，按铁律 SHALL NOT 修改客户端；
    本 change 只在 design/归档说明中记录证据，不改协议、不伪造 obj_type_id 映射。
- **#4 已确认为「CurCP 从未下发」的下游表现**：
  - Unity CP 显示唯一写入口是 `OnNetMsg_NotifyCurCP`（MsgHandler.cs:2542-2572）：
    `SetCp(pMsg.person_cp / 1000)` + `BattleingData.AddPlayer(targetID, ..., BattleDataType.Cp)`；
    `GamePlayWindow.SetCp()` 用 `CpDic[guid].Cp.ToString()` 刷 `CPLabel`，
    `UIShop.labelCp` 用 `LocalPlayer.Cp.ToString()`。
  - `BattleingData.AddPlayer(..., BattleDataType.Cp)` 全库仅此 1 处调用；
    `NotifyHeroInfo` 只写 level/exp/fury，`LvInfoCoroutine` 写 Level，
    `BroadcastBattleHeroInfo` / `BattleBaseInfo` 不写 Cp。
  - gate 日志 `Forwarded message 49` 全局 0，`otherMsgId=49` 0 次 ⇒ `CurCP` 从未下发，
    客户端 CP 标签保留 UI prefab 初始文本（用户所见 9 万多）；补齐开局 `CurCP`
    （`400000 / 1000 = 400`）后 SHALL 被正确覆盖。
- **133 `NotifyGoodsCfgInfo` / 89 `NotifyHeroGoodsInfo` 不是本轮缺口**：
  C++ SceneServer 无 `GoodsBuyCfgInfo` 下发点（`NotifyGoodsCfgList` 是 CS→SS 配置同步），
  Unity `MsgHandler` 无这两个 case；商店道具列表来自客户端本地配置。
  #2 的可修部分只有「初始 CP」与「出门装倒计时」。

## C++ 开局时序与客户端消费口径（补充实证）

- `SS_DelayConfig.xml`（C++ 与 Java 两侧一致）：`MapID=1001` 的 `BatmanDelay=15000`，
  `SSCfgMgrExt.cpp:568` 的 `eDelay_Solder` 返回 `mSoldeDelay` ⇒ 出兵延迟 15 秒，
  正是用户所述「大概 10 多秒买出门装的时间」。
- 客户端 `OnNetMsg_NotifyBattleDelayTime` → `GamePlayCtrl.BattleDelayTimeBegin(delayTime / 1000)`
  → `eGameEvent_BattleTimeDownEnter`；`OnNetMsg_NotifyBattleSpanTime` →
  `GameTimeData.UpdatePlayTime(spanTime)`，`TimeStart = time - STCTimeDiff`，
  `GetNowTime() - TimeStart` 每秒推进 `gametTime` ⇒ 游戏时间从 0 开始计时。
  `spanTime` 是服务器绝对毫秒，Java `System.currentTimeMillis()` 与之同源。
- C++ `SSBattle.cpp:404-410` 在英雄初始化循环内依次 `ChangeCP(400*1000)`、
  `SyncCpToCl()`、`BroadTipsByType(eTips_ObjAppear)`、`SyncBattleDelayTime(piUser)`；
  `SSBattle.cpp:553-562` 在 tick 解锁 `m_bIsCanRushNpc` 时对所有玩家 `SyncBattleSpanTime`。

## 实施设计

1. `BattleServiceConsts` 增 `DEFAULT_PERSONAL_CP = 400 * 1000`（对齐 `c_n32DefaultPerCp * 1000`，
   常量按 J1 放 `*Consts` 顶层类）。
2. `BattleService.bootstrapBattleWorldIfNeeded` 创建英雄后：
   `GameUnitUtils.setPersonalCp(heroUnit, DEFAULT_PERSONAL_CP)` +
   `session.notifyCurCp(objGuid, DEFAULT_PERSONAL_CP, teamCp)`（对齐 `SyncCpToCl`）；
   收尾调用 `session.getReconnectSnapshotService().sendInitialBattleDelayTimeToAll()`
   （对齐英雄循环里的 `SyncBattleDelayTime(piUser)`，不依赖 `battleInProgressStartTimeMillis`）。
3. `BattleReconnectSnapshotService` 增 `sendInitialBattleDelayTimeToAll()` 与
   `tickBattleRushTiming(long)`（推进状态机 + 解锁瞬间对所有玩家补发 `BattleSpanTime`），
   复用既有 `sendBattleDelayTimeSnapshotToUser` / `sendBattleSpanTimeSnapshotToUser` 组包语义。
4. tick 接线：`BattleTickDispatcher` 增 `dispatchRushTimingTick`（持有
   `BattleReconnectSnapshotService`），`BattleAssembler` 传参；
   `BattleSession.processRushTimingTick` 单行 facade；
   `BattleLifecycleCoordinator.updateBattleState` 在 IN_PROGRESS tick 中调用。
5. 定向测试锁定常量、CP 初始化与 `CurCP`/`BattleDelayTime`/`BattleSpanTime` 下发，
   真红验证后跑全量门禁与运行实证（gate 日志出现 49/235/129）。

## 实施复核（2026-12-06）

- 代码：7 个生产文件 + 1 个新增测试 `BattleOpeningEconomySyncTest`（5 例）；
  `BattleSession` 只加 `processRushTimingTick` 单行 facade，未承载业务逻辑。
- 真红：临时回退 5 处（常量改 0、开局 delay 空实现、解锁广播禁用、编排调用去掉、
  bootstrap 的 `setPersonalCp` 去掉）⇒ `Tests run: 5, Failures: 5`；恢复后重绿。
- 门禁：全量 `mvn test` BUILD SUCCESS；`check_all.py` 12 步 ALL CHECKS PASSED
  （layer-hygiene scanned=1296 violations=0、java-size scanned=1296 violations=0 stale=0）；
  `openspec validate --changes --specs` 162 passed 0 failed（仅历史主 spec 的
  Purpose TBD 占位符 WARNING，与本轮无关）；`openspec validate fix-battle-static-and-economy-sync` 通过。
- 运行实证（`python scripts/lastwar.py build` + `run`，注入 `battleId=88900`，
  gate 真实客户端 `session=1051`）：
  ```text
  17:15:41.125 Forwarded message 49  to client 1051   # CurCP
  17:15:41.138 Forwarded message 235 to client 1051   # BattleDelayTime(15000)
  17:15:56.146 cannot forward message 129             # BattleSpanTime，+15s 解锁时刻到达 Gate
  ```
  `[BATTLE_BOOTSTRAP] done: battleId=88900, reason=timeout, heroes=6, players=6` 在
  17:15:41.137；三条消息修复前全局计数均为 0。129 的 `cannot forward` 是注入脚本
  保持的假客户端连接被 Gate 判定失活，不影响「SS 已在解锁时刻下发」的结论。
- #1 未改代码：客户端资源包缺 `Monsters/Jianta_B` / `Altar_B` prefab，
  按铁律不改 Unity；服务端 14 个静态建筑与 GOAppear 下发均正确。
