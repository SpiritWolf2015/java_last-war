# Proposal（补齐战斗开局经济与时间同步）

## Why

用户反馈移动修复成功后，战斗场景仍有 4 个现象：箭塔未实例化、无法购买道具且没有
约 10 多秒的出门装时间、游戏时间恒 `00:00`、英雄初始 CP 约 9 万多。

日志与只读参考源实证（2026-12-06 16:19 本局，`battleId=1`，真人 `guid=1` / `nsid=1010`）：

- **#1 箭塔**：服务端 `loadMapConfigNpc success: mapId=1001 created=14 static NPCs,
  baseBuildings=2`，14 条与 C++ `conf/CSBattleMgr/MapObjCfg.xml` 完全一致；
  `[SIGHT_APPEAR]` 逐条下发 `objTypeId=21006/21008/21007/21009/21002/21014` 等，
  gate `Forwarded message 12` 99 次。客户端 `output_log.txt` 报
  `can not find the resourceMonsters/Jianta_B` / `Monsters/Altar_B` 共 4 次，
  随后 `Handle Error msgid: 12` 4 次；`resources.assets` 中 `Jianta_A/B`、
  `Altar_A/B` 只存在于 NPC 配置表 XML，无对应 prefab。
  ⇒ **客户端 output 资源包缺失**，按铁律不可修改 Unity，Java 侧无可修项。
- **#2/#3/#4 共同根因**：正常开局路径缺 C++ `CSSBattle` 的三条开局同步。
  gate 全局计数 `49 NotifyCurCP` / `235 NotifyBattleDelayTime` /
  `129 NotifyBattleSpanTime` 均为 0：
  - `GameUnit.personalCp` 默认 0，无初始赋值，`BattleGoodsRuleUtils.consumeBuyGoodsCp`
    要求 `hero.getPersonalCp() >= cost` ⇒ 购买被拒；C++ `SSBattle.cpp:404` 为
    `ChangeCP(eCPCP_Personnal, c_n32DefaultPerCp * 1000)`（`c_n32DefaultPerCp=400`）。
  - `BattleReconnectSnapshotService` 已实现 rush timing 状态机与两个快照组包，
    但 `refreshBattleRushTimingState` / `sendBattleDelayTimeSnapshotToUser` /
    `sendBattleSpanTimeSnapshotToUser` 只在**重连快照**路径被调用 ⇒ 开局不下发
    `BattleDelayTime`（客户端 `BattleDelayTimeBegin(15)` 的出门装倒计时不启动），
    解锁时不下发 `BattleSpanTime`（客户端 `GameTimeData` 不 `starCount`，恒 `00:00`）。
  - `CurCP` 从未下发，客户端 CP 标签唯一写入口 `OnNetMsg_NotifyCurCP` 未触发，
    `CPLabel` 保留 UI prefab 初始文本（用户所见 9 万多）。
- `SS_DelayConfig.xml` 的 `BatmanDelay=15000` 对应 C++ `eDelay_Solder`，
  即用户所述「大概 10 多秒」；C++ `SSBattle.cpp:553-562` 在 tick 解锁时对所有玩家
  `SyncBattleSpanTime`，Java 缺等价 tick 驱动。

## What Changes

- `BattleService.bootstrapBattleWorldIfNeeded` 对齐 C++ `SSBattle.cpp:404-410`：
  给每个入场英雄初始化 `PersonCP=400000`、下发 `CurCP`(49)、开局下发
  `BattleDelayTime`(235)。
- `BattleReconnectSnapshotService` 增开局 delay 广播与 tick 驱动的 rush 解锁广播
  `BattleSpanTime`(129)；经 `BattleTickDispatcher` → `BattleSession` 薄 facade →
  `BattleLifecycleCoordinator` 接入 battle tick。
- 新增定向测试锁定常量、CP 初始化与三条下行消息，真红验证；运行实证 gate 日志
  SHALL 出现 49/235/129。
- #1 不改代码，只在 `design.md` 与归档说明中记录客户端资源包缺失证据。

## Capabilities

### New Capabilities
- `battle-static-and-economy-sync`：战斗开局经济与时间同步契约（初始 CP、出门装
  倒计时、游戏计时起点）及静态建筑实例化的责任边界。

### Modified Capabilities
无。

## Impact

- `scene-server`：`BattleService` / `BattleServiceConsts` /
  `BattleReconnectSnapshotService` / `BattleTickDispatcher` / `BattleAssembler` /
  `BattleSession`（仅单行 facade）/ `BattleLifecycleCoordinator`，新增测试。
- 不改协议、不改线程模型、不给 `BattleSession` 加业务逻辑；不改 Unity 与 C++ 只读源。
