# Proposal（入场状态广播顺序对齐 C++，消除摇杆 NRE 窗口）

## Why

用户实证：**同一个 Unity exe 连 C++ 服务器玩不报 89 个摇杆 NullReferenceException，连 Java 服务器才报**，推翻上一轮"客户端固有缺陷"的定性。只读取证（`cpp_lastwar` / `unity_lastwar` 均未写入）：

- 客户端 `OnNetMsg_NotifyGameObjectAppearCoroutine`（`CGLCtrl_GameLogic_MsgHandler.cs:3116`）只在 `GS_Play` 处理 GOAppear，按 `masterguid` 命中 `IsLocalPlayer` 后才写 `PlayerManager.Instance.LocalPlayer`（`:3180`）；`VirtualStickUI.SendMove`（`VirtualStickUI.cs:130`）不判空直接取 `LocalPlayer.RealEntity`。
- `OnNetMsg_NotifyBattleStateChange`（同文件 `:3281`）的 `eBS_Playing` 分支在 `curState >= GS_Play` 时 `LoadScene.CloseLoading()`（`:3396-3401`），loading 遮罩关闭后摇杆可接收 OnDrag。
- C++ `CSSBattle::CheckLoadingTimeOut`（`SSBattle.cpp:302-442`）循环内逐座位 `OnAppearInSight`（`:428-436`，`cTempUserMap` 只含该玩家）下发英雄 GOAppear，**最后**才 `SetBattleState(eSSBS_Playing)`（`:438`）广播状态。
- Java `BattleService.enterInProgress` 顺序相反：先 `broadcastBattleStateChange(IN_PROGRESS)` 再 `bootstrapBattleWorldIfNeeded`，GOAppear 在 bootstrap 末尾（`:1117`）才广播。日志实证 `gate-server.log`：state=3 于 `18:59:40.829` 到客户端，首个 GOAppear(12) 于 `18:59:48.188`，形成 **7.36 秒窗口**；`scene-server.log` 全程无 ERROR，仅上一轮已处理的 6 条 WARN ⇒ 不是"有报错"，是"通知消息晚发/顺序颠倒"。

## What Changes

- `enterInProgress` 把 `broadcastBattleStateChange(IN_PROGRESS)` 移到 `bootstrapBattleWorldIfNeeded` 之后，对齐 C++ `SetBattleState(eSSBS_Playing)` 在入场循环之后。
- 增加 `[BATTLE_BOOTSTRAP] enterInProgress bootstrap cost` 耗时日志，供下一局实证 bootstrap 内部 7 秒的剩余延迟。
- 不改客户端 / C++ 只读源，不改协议、不改 GOAppear 组包内容与 `masterguid`。

## Capabilities

### New Capabilities
- `battle-entry-state-order`：入场状态广播与英雄 GOAppear 的先后顺序契约。

### Modified Capabilities
（无）

## Impact

- `scene-server` 的 `BattleService` + 定向测试；不改线程模型、不改 `BattleSession`。
- 触及 A1（线程边界不变）、A6（完整复刻 C++ 语义）、A10（结构变更识别）；逐条核对见 design.md。
- 用户需重启 Java 服务再测一局验证 NRE 收敛；`git push` 仍由用户手动执行。
