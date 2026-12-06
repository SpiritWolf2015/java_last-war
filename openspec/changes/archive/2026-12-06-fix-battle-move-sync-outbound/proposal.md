# Proposal（修复战斗移动同步回推丢失）

## Why
上一轮修复（`2026-12-06-fix-battle-hero-phase-and-movement`）后，服务端英雄已能被驱动：
本次联调日志实证客户端旋转摇杆时英雄会旋转但原地不移动、AI 队友也不动。

- 客户端日志 `unity_lastwar/output/.../output_log.txt`：`Set local player guid!1`，
  已进入 `PlayState`，无移动相关报错。
- gate 日志 14:47:51–54 共有 125 条 `Forwarded message 16387`（`AskMoveDir`）到 SS，
  说明客户端确实持续上报了方向。
- SS 日志对应时段有 125 条 `Unit 113 started moving (DIR), dir=..., speed: 720.0`，
  方向随摇杆变化；AI 也有 `Unit 118 started moving (TARGET)` 等记录。
- 但 gate 的 `OrderPostToGCFromSSHandler - Forwarded message ... to client 1156`
  最后一条停在 14:47:12.601（bootstrap 的 `GOAppear` 12/HP 34/MP 35/`NotifyHeroInfo` 36），
  战斗开始后**再无任何消息下发给客户端**，既无 `NotifyGameObjectRunState`(15)
  也无 `NotifyGameObjectFreeState`(14)；`BATTLE_MOVE_SYNC` 日志 0 条。
- Unity `OnNetMsg_NotifyGameObjectRunState` 用 `pMsg.movespeed / 100.0f` 设置
  `GOSSI.fServerSpeed`，`Ientity.OnExecuteMove` 用 `fServerSpeed * fThisFrameTimeSpan`
  推进位置。收不到 `RunningState` ⇒ `fServerSpeed=0` ⇒ 只更新方向不推进位置，
  表现为"旋转摇杆英雄会旋转但原地转圈"，AI 队友同理。

**根因**：`EnhancedBattleSessionManager.gateServerManager` 字段从未被赋值
（去 Spring Boot 后遗留的字段注入未接线），`sendToUser` 在
`if (gateServerManager == null) return false;` 静默失败；
`MovementSyncSystem.syncIfNeeded` → `SightSystem.aoiSendToVisibleWatchers` →
`BattleSessionUnicastOutbound.sendToUser` 链路上的所有 `RunningState`/`FreeState`
单播都被丢弃。`BattleService.broadcastToBattle` 自带注入的 `gateServerManager`，
所以选英雄/GOAppear 等全广播正常，掩盖了这一缺口。

诊断实证（`battleId=66666` 临时日志）：`send RunState` 1527 次、
`aoi send ... dst=[...,1,...]` 1958 次，而
`sentToUser ... impl=BattleSessionUnicastOutbound ok=false` 全部失败，
`sendToUser no manager` 5848 次。

## What Changes
- `EnhancedBattleSessionManager` 构造器增 `GateServerManager` 参数并赋值；
  `SceneRuntimeConfiguration.enhancedBattleSessionManager` 工厂签名同步；
  `SceneRuntimeBootstrap` 把 `gateServerManager` 的构造提前并显式传入。
- 新增门禁测试锁定装配接线与单播真实下发，真红验证：移除注入后 SHALL FAIL。
- 运行实证：注入 `CreateBattle`（带 `usernetinfo`）后，gate 日志 SHALL 出现
  `Forwarded message 15`/`14` 到 client。

## Capabilities
### New Capabilities
- `battle-move-sync-outbound`：战斗内移动同步回推的装配契约。

### Modified Capabilities
无。

## Impact
- `scene-server` 装配链与 2 个既有测试；不改协议、不改线程模型、不改 `BattleSession`。
