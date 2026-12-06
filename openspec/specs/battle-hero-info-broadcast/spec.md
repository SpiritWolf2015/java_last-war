# battle-hero-info-broadcast Specification

## Purpose

对齐 C++ `PostMsgToGC_BattleHeroInfo` / `NotifyKillHeroMsgToGC` / `CurDeadTimes`：开局广播英雄信息(55)建立客户端 `BattleingData` 条目，击杀(47)与死亡(48)实时同步战绩，使 CP 标签与战绩 UI 正确初始化并更新。

## Requirements

### Requirement: 战斗开局 SHALL 广播英雄信息，且击杀/死亡 SHALL 同步战绩消息
服务端 SHALL 对齐 C++ `PostMsgToGC_BattleHeroInfo` / `NotifyKillHeroMsgToGC` / `CurDeadTimes`，使客户端 `BattleingData` 的英雄条目与 CP/战绩 UI 能正确初始化与更新。

#### Scenario: 开局广播 BroadcastBattleHeroInfo（D1）

- **WHEN** `bootstrapBattleWorldIfNeeded` 完成英雄入场（对齐 `SSBattle.cpp:413-420`）
- **THEN** SHALL 调用 `broadcastBattleHeroInfoSnapshot()` 下发 `BroadcastBattleHeroInfo`(55)，含 6 个英雄的 guid/masterguid/nickname/level/campid/kills/deadtimes/hp/mp/heroid/headid/assist
- **AND THEN** 客户端 `AddInitPlayer` 建立 `CpDic` 条目，`CPLabel` SHALL 由 `NotifyCurCP` 的 `person_cp/1000=400` 刷新，不再保留 UI 初始文本

#### Scenario: 击杀英雄广播 HeroKills（D2）

- **WHEN** `UnitBroadcastListener.syncPlayerKill` 判定 victim 为 Hero 且 `recordKill` 累加 kills
- **THEN** SHALL 广播 `HeroKills`(47)，`guid` 为击杀者英雄 objguid、`kills` 为累加后的击杀数
- **AND THEN** 客户端战绩 UI 的击杀数 SHALL 同步更新

#### Scenario: 英雄死亡广播 CurDeadTimes（D3）

- **WHEN** `UnitBroadcastListener.onDead` 的英雄分支完成 `syncPlayerDeath`
- **THEN** SHALL 广播 `CurDeadTimes`(48)，含 `objguid`、`deadtimes`、`killer_camp`、`camp`、`reasonheroguid` 等字段
- **AND THEN** 客户端战绩 UI 的死亡数 SHALL 同步更新

#### Scenario: 广播出口对齐 C++ BroadMsgToGC（D4）

- **WHEN** 组包 47/48
- **THEN** SHALL 经 `sendMsgToAllWatcher(Message,int)` 走 `SightSystem` 的 `getBattleOutboundInternal().broadcast(battleId, ...)`
- **AND THEN** SHALL NOT 引入额外 battleId 参数或改 `BattleSession` 承载业务
