## Why

C++ 在把玩家送进战斗的过程中有一套三态推进，Java 侧完全没有：

| 阶段 | C++ | 行号 |
|---|---|---|
| 下发建战**前** | `Assert(BattleType != Free && BattleState == Wait)` → `ChangeState(Async)` + `ChangeBattleID(BattleID)` + `SynUser_IsOnSS()` | `CentralServer/CSBattleMgr/CSBattle.cpp:120-127` |
| SS 确认成功 | `OnCreate()` → 逐玩家 `Assert(BattleState == Async)` → `ChangeState(Play)` | `CSBattle.cpp:223-232`（调用点 `CSBattleMgr_SSMsg.cpp:64`） |
| SS 确认失败 | `Abort()` + 从 `m_cAllBattleMap` 删除 + `delete` | `CSBattleMgr_SSMsg.cpp:62-65` |

Java 现状：主源码**零 `Async` / `Play` 写入点**——唯一的生产写入点是
`MatchTeam.java:158` 的 `changeTypeWithState(Match, Wait)`，玩家被送进战斗后状态**停在 `Wait`**。

这带来两个已实证的问题：

1. 上一轮验证发现：`MatchMgr.userRemoveTeam` 要求 `Match + Wait`（`MatchMgr.java:155`，
   C++ `CMatchMgr.cpp:57-58`）。C++ 因为进战斗时已推进到 `Async/Play`，该门禁自然不通过；
   **Java 因为停在 `Wait`，门禁反而会通过**并真的解散队伍，还会给全队 `clear(33)`（`MatchTeam.java:231`）
   —— 上一轮只能靠「不调用」规避，根因是状态机缺失。
2. `CSBattleRoom.cpp:32`、`CSUser.cpp:1207/1235` 都用 `GetBattleState() < Async` 判断「是否还能退出/重入」，
   Java 缺失该判据的输入。

## What Changes

- **下发建战前**：对战斗内玩家置 `Async` 并写入 battleId（对齐 `CSBattle.cpp:126-127`）；
  前置状态不是 `Wait` 时记 warn（C++ 用 Assert，Java 不中断流程）。
- **下发失败**：回滚到 `Match/Wait` 并清 battleId（避免玩家卡在「异步中」）。
- **收到 `CreateBattleResponse`**：`rst=true` → 置 `Play`；`rst=false` → 回滚玩家到 `Match/Wait` 并销毁 CS 侧战斗
  （对齐 `CSBattleMgr_SSMsg.cpp:60-65` 的 `Abort` + erase）。
- 状态推进与回滚收在 `BattleManager`（战斗生命周期归属方），handler 与匹配服务只做单行委托。

## Capabilities

### New Capabilities

- `battle-state-progression`：玩家从「匹配等待」到「异步中」到「战斗中」的状态推进，
  以及建战失败时的回滚口径。

### Modified Capabilities

- 无。

## Impact

- **架构原则 A6（完整复刻 C++ 语义）**：补上 C++ 有、Java 缺的三态推进与失败回滚。
- **架构原则 A1/A2**：状态推进收在 `BattleManager`，handler 只做委托。
- **受影响文件**：`central-server/.../battle/BattleManager.java`（新增 3 个推进/回滚方法）、
  `service/MatchmakingService.java`（下发前后调用）、`handler/CreateBattleResponseHandler.java`（按回包推进）；
  新增 `BattleManagerBattleStateProgressionTest`。
- **行为变更**：玩家战斗状态会在建战期间变为「异步中」，成功后变「战斗中」（此前恒为「等待」）。
  依赖 `BattleState` 的其它校验（如 `MatchMgr.userRemoveTeam`）行为随之改变——这正是修复目标。
- **涉及 C++ 语义移植**，归档前按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。
