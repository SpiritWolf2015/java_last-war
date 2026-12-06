# Proposal（补齐开局英雄信息广播与击杀/死亡战绩同步）

## Why

用户最新一局实证：CP 仍显示 9 万多、击杀/被击杀数值不更新。抓包确认服务端
`CurCP` payload `083110711880b5182000` 的 `person_cp=400000` 正确，说明问题不在 CP 值本身。

根因是**缺 `BroadcastBattleHeroInfo`(55) 开局广播**：客户端
`GamePlayWindow.SetCp()` 用 `CpDic[player.GameObjGUID].Cp` 刷 `CPLabel`，
而 `BattleingData` 的英雄条目只能由 `OnNetMsg_BroadcastBattleHeroInfo` 的
`AddInitPlayer` 建立（`AddPlayer` 在字典无 key 时直接 return）。
Java 最新一局 55/47/48 全为 0 ⇒ `CpDic` 为空、CP 标签保留 UI 初始文本（9 万多），
战绩 UI 也无数据且数值不会更新。二者同源。

C++ 依据：`SSBattle.cpp:413-420` 开局循环 `PostMsgToGC_BattleHeroInfo`、
`SSBattle_MsgPoster.cpp:54-88` 组包、`SSGameUnit.cpp:530-543` 的 `HeroKills`(47)、
`SSHero.cpp:1982-1994` 的 `CurDeadTimes`(48)。

## What Changes

- `BattleService.bootstrapBattleWorldIfNeeded` 收尾调用既有的
  `broadcastBattleHeroInfoSnapshot()`，对齐 C++ 开局 55 广播。
- `BattleNotifyService` 新增 `notifyHeroKills` / `notifyCurDeadTimes`，走
  `sendMsgToAllWatcher`（C++ `BroadMsgToGC` 等价）。
- `UnitBroadcastListener` 在 `onDead` / `syncPlayerKill` 接入 48/47。
- 定向测试 + 真红 + 运行实证（gate 日志出现 55/47/48）。

## Capabilities

### New Capabilities
- `battle-hero-info-broadcast`：开局英雄信息广播与击杀/死亡战绩消息契约。

### Modified Capabilities
无。

## Impact

- `scene-server`：`BattleService` / `BattleNotifyService` / `UnitBroadcastListener` + 新增测试；
  不改协议、不改线程模型、不改 `BattleSession`、不改 Unity/C++ 只读源。
- 本轮按用户选择只修块 A；#2 泉水回血、#4 箭塔留后续批次。
