## Why

C++ 在清除孤儿战斗时，除了「不结算」之外还会做**玩家状态回收**：
`CCSBattle::OnFinish(NULL)`（`C:/lastWar/Server_2015021/cpp_lastwar/CentralServer/CSBattleMgr/CSBattle.cpp:236-259`）
末尾无条件调用 `ReCreateRoom()`（`:252`）与 `ReCreateMatch()`（`:253`），两者内部按战斗类型自守：

- `ReCreateMatch()`（`:451-469`，仅 `m_Type == eBattleType_Match`）：离线玩家 → `TeamStopMatch` +
  `UserRemoveTeam`（退出匹配队列）；在线玩家 → `UserStopTeam` + `ChangeTypeWithState(Match, Wait)`（回等待、可再排队）。
- `ReCreateRoom()`（`:436-449`，仅 `m_Type == eBattleType_Room`）：在线玩家重建房间。

Java 侧 `BattleManager.removeOrphanBattle(...)` 只做表内移除 + 解除玩家归属，**不回收玩家战斗状态** →
玩家会卡在「已在战斗中」的 `BattleType/BattleState`，无法再次匹配。

上一轮评估（已沉淀在 `SceneServerAnalysis` §13.8）的结论：
**补 `ReCreateMatch`，不补 `ReCreateRoom`（上游房间战链路缺失：`AskCreateRoom/AskAddRoom` 在 Java 零命中）、
不补 `FinishBattleResponse`（孤儿是 SS 自己上报的差集，多发有二次处理风险）。**

**类型来源已确定**：战斗对象自带 `battleType`，对齐 C++ `CSBattle.h:31` 的 `BattleType m_Type;`。
不用 `UserBattleInfo` 反推——它是每用户状态，会在清理过程中被 `Clear()`，而战斗对象此时才是唯一活着的真相源；
且 C++ 的门禁本身就长在战斗对象上。

## What Changes

- `Battle` 新增 `battleType` 字段（`null` = 未登记），复用既有 `centralserver.user.BattleType` 枚举。
- 建战入口写入类型：匹配流写 `BattleType.Match`（与 `MatchmakingService` 下发给 SS 的 `eBattleType_Match` 一致）。
- `BattleManager` 新增 `takeOrphanBattle(...)`（返回被移除的战斗）；`removeOrphanBattle` 在其之后
  对 `BattleType.Match` 的战斗做玩家状态回收：在线 → `Match/Wait`，离线 → `Free/Free`，
  并对仍在匹配队伍中的玩家顺带调 `MatchMgr.userStopTeam` / `teamStopMatch` + `userRemoveTeam`。
- 不做结算、不通知 SceneServer（沿用既有约束）。

## Capabilities

### New Capabilities

- `orphan-battle-player-recycle`：孤儿战斗被清除时，其玩家的战斗状态 SHALL 被回收到可再玩状态，
  且 SHALL NOT 触发结算或战绩写入。

### Modified Capabilities

- 无。

## Impact

- **架构原则 A6（完整复刻 C++ 语义）**：补上 C++ 有、Java 缺的 `ReCreateMatch()`。
- **架构原则 A1/A2**：回收逻辑收在 `BattleManager`（战斗生命周期归属方），不新增全局注册表。
- **受影响文件**：`central-server/.../battle/model/Battle.java`、`battle/BattleManager.java`、
  `service/MatchmakingService.java`；新增 `BattleManagerMatchRecyclerTest`。
- **行为变更**：孤儿战斗（当前仅在多 SS + SS 重连对账场景下可能出现）被清除时，
  玩家的 `BattleType/BattleState` 会被重置——此前保持不变（卡死）。
- **涉及 C++ 语义移植**，归档前按 `.codebuddy/rules/移植文档沉淀规则.md` 回写 `SceneServerAnalysis`。
