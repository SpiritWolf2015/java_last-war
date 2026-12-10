# battle-entry-state-order Specification

## Purpose

约束战斗入场时下行消息的先后顺序：英雄 GOAppear SHALL 先于 eBS_Playing(state=3) 广播，对齐 C++ CSSBattle::CheckLoadingTimeOut 的逐座位入场后 SetBattleState 顺序，保证客户端关闭 loading 遮罩使摇杆可拖时 LocalPlayer 已建立。

## Requirements

### Requirement: 进入 IN_PROGRESS 时 SHALL 先下发英雄 GOAppear 再广播 eBS_Playing 状态（对齐 C++ CheckLoadingTimeOut）

`BattleService.enterInProgress` SHALL 在 `bootstrapBattleWorldIfNeeded`（含 `GSToGC.GOAppear` 下发）完成之后才调用 `broadcastBattleStateChange(IN_PROGRESS)`，与 C++ `SSBattle.cpp:428-438` 的逐座位 `OnAppearInSight` → `SetBattleState(eSSBS_Playing)` 顺序一致。

#### Scenario: 下行顺序保证 LocalPlayer 先于摇杆可用（D1）
- **WHEN** 全员 loadComplete 后 `enterInProgress` 被触发
- **THEN** `GSToGC.NotifyGameObjectAppear`(12) SHALL 先于 `GSToGC.NotifyBattleStateChange`(10, state=3) 发往客户端
- **AND THEN** 客户端 `LoadScene.CloseLoading()` 使摇杆可拖时 `PlayerManager.Instance.LocalPlayer` SHALL 已由 GOAppear 建立，`VirtualStickUI.SendMove` SHALL NOT 抛 NullReferenceException

#### Scenario: 状态与 tick 启动不受顺序调整影响（D1）
- **WHEN** `enterInProgress` 调整广播顺序后执行
- **THEN** `BattleInfo` 的 IN_PROGRESS 状态与 `startTime` SHALL 仍在 bootstrap 之前写入
- **AND THEN** `session.startBattle()` SHALL 仍在 bootstrap 之后调用，GOAppear 组包内容与 `masterguid` SHALL NOT 改变

#### Scenario: bootstrap 耗时可观测（D1）
- **WHEN** `bootstrapBattleWorldIfNeeded` 执行完毕
- **THEN** SHALL 记录 `[BATTLE_BOOTSTRAP] enterInProgress bootstrap cost` 日志携带 battleId 与 costMs，用于真机复测定位剩余入场延迟
