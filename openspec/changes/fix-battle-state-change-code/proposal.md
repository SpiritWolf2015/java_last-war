## Why

Unity 客户端选完英雄、进入加载进度条 UI，**进度条走完后停住，不跳转到战斗场景**。

服务器日志（本次用户会话）：

```
23:12:27.369 Player nsid 1004 reported load complete            (16520 已到达)
23:12:27.386 Broadcast battle state change: battleId=1792854254176, state=5, timeLeftSec=0
23:12:27.391 [BATTLE_BOOTSTRAP] done: reason=loadComplete, heroes=6, players=6
23:12:27.391 Battle 1792854254176 started with 6 players
23:12:57.418 Broadcast battle state change: battleId=1792854254176, state=7   (30s 后 autoTimeout 结束)
```

服务端一切正常（战斗真的开始了），但广播出去的 `state` 是 **5 / 7**。

客户端 `GameDefine.cs:145-151`：

```csharp
public enum e_BattleState { eBS_SelectHero = 0, eBS_SelectRune, eBS_Loading, eBS_Playing, eBS_Finished }  // 0..4
```

`OnNetMsg_NotifyBattleStateChange` 只对 0..4 五个 case 分支处理（`eBS_Playing` 分支才是"切到战斗场景"）。
收到 5 没有任何 case 命中 → **客户端什么都不做 → 停在加载界面**。

对照 C++ 原件：`SSBattle.h:136-140` 的 `eSSBS_SelectHero=0 .. eSSBS_Finished=4`，
`SSBattle.cpp:152 / 875`、`SSBattle_MsgPoster.cpp:227` 均为 `sMsg.set_state(m_eBattleState)`——
**线上值就是 0..4**，与客户端枚举一一对应。

Java 侧 `BattleService` 用了错的字面量（4 处）：

| 阶段 | 现广播值 | 应为 | 位置 |
|---|---|---|---|
| 进入选符文 SELECTING_RUNE | 4 | **1** | `BattleService.java:314`、`:441` |
| 进入加载 LOADING | 3 | **2** | `BattleService.java:426`、`:459` |
| 进入开打 IN_PROGRESS | 5 | **3** | `BattleService.java:730` |
| 战斗结束 FINISHED | 7 | **4** | `BattleService.java:556`（注释写的"客户端使用 7 表示结束"是错的） |

正确映射在本仓库已经存在一份：`BattleReconnectAssembler.mapBattleState()`（:94）是 0/1/2/3/4，
与 `BattleState.getCode()` 一致——只是 `broadcastBattleStateChange` 没用它，而是各自写死字面量。

副作用（与现象吻合）：LOADING 被广播成 3，客户端把 3 当成 `eBS_Playing`，于是在加载界面就走了
"battle play" 分支（`Debug.LogWarning("battle play")` / 反复 `AskLoadComplete`），
日志里 `PlayState:Enter()` 反复出现正是这个原因。

## What Changes

- `scene-server/.../battle/service/BattleService.java`
  - `broadcastBattleStateChange(BattleInfo, int state, int timeLeftSec)` 的 `state` 参数改为
    `BattleState`，内部统一用 `BattleState.getCode()` 填 `GSToGC.BattleStateChange.state`，
    杜绝再次写错字面量。
  - 4 处调用改为对应枚举：`SELECTING_RUNE` / `LOADING` / `IN_PROGRESS` / `FINISHED`。
- `scene-server/.../battle/entry/BattleReconnectAssembler.java`
  - `mapBattleState()` 改为委托 `BattleState.getCode()`，消除仓库内第二份映射，防止再次分叉。
- 单测：新增 `BattleStateProtoCodeTest`，锁定 `BattleState` → 协议值的 0..4 映射，
  并断言 `mapBattleState` 与之一致。

## Capabilities

### New Capabilities

- `battle-state-change-code`：`GSToGC.BattleStateChange.state` 的取值约束——SHALL 使用
  `BattleState.getCode()`（selecthero=0 / selectrune=1 / loading=2 / playing=3 / finish=4），
  SHALL NOT 使用任何与之不一致的字面量或内部状态码。

### Modified Capabilities

（无。）
