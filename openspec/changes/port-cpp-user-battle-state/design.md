## Context

阶段 4 移植 `CCSMatchMgr` 时，C++ 用 `GetUserBattleInfoEx().GetBattleType() / GetBattleState()`
判断玩家是否处于「已组队待匹配」，Java 侧当时没有等价模型，于是用
`player.getMatchTeamId()` 与 `team.isInMatch()` 近似（已在 `MatchMgr.java:29-31` 注释记录）。

C++ 原件 `CentralServer/CSBattleMgr/CSUser.h:8-80` 定义完整，可直接移植：

```cpp
enum BattleType  { eBattleType_Free, eBattleType_Room, eBattleType_Match, eBattleType_Guide1, eBattleType_Guide2 };
enum BattleState { eBattleState_Free, eBattleState_Wait, eBattleState_Async, eBattleState_Play };

class CCSUserBattleInfo {
    BattleType GetBattleType();  BattleState GetBattleState();
    UINT64 GetBattleID();        UINT32 GetBattleGrpID();
    void Clear(int reason);                                   // 重置 Free/Free、清 battleId/grpId、带原因码记日志
    void ChangeTypeWithState(BattleType type, BattleState state = eBattleState_Free);  // Assert(type != Free)
    void ChangeState(BattleState state);
    void ChangeBattleID(UINT64 battleid);  void ChangeBattleGrp(UINT32 grpId);
private: BattleType mBattleType; BattleState mBattleState; UINT64 mBattleId; UINT32 mBattleGrpId;
public:  string mDebugName;
};
```

匹配链路里原件的实际调用点（逐条对应，实施时按这些位置改）：

| C++ 位置 | 行为 |
|---|---|
| `CMatchMgr.cpp:28 UserCreateTeam` | `Assert(GetBattleType() == eBattleType_Free)` |
| `CMatchMgr.cpp:38 UserAddTeam` | `Assert(GetBattleType() == eBattleType_Free)` |
| `CMatchMgr.cpp:57-58 UserRemoveTeam` | `type != Match` 或 `state != Wait` → return false |
| `CMatchTeam.cpp:80 AddOneUser` 末尾 | `ChangeTypeWithState(eBattleType_Match, eBattleState_Wait)` |
| `CMatchTeam.cpp:105 RemoveOneUser` | 队员退出 `Clear(11)` |
| `CMatchTeam.cpp:127 Dissolve` | 队长解散 `Clear(22)` |
| `CMatchTeam.cpp:34`（队伍作废/清空） | `Clear(33)` |
| `CMatchList_Nomal.cpp:58` | `state != Free` → return false（不可加入匹配列表） |
| `CSBattle.cpp:125-128` | `Assert(type != Free)`、`Assert(state == Wait)` → `ChangeState(Async)` + `ChangeBattleID` |
| `CSBattle.cpp:217 / :249`、`CSBattleMgr_AskHandler.cpp:25 / :154`、`CSBattleRoom.cpp:34` | `Clear(1) / Clear(2) / Clear(3) / Clear(5) / Clear(6)` |

Java 侧现状（需要改的地方）：

- `central-server/.../match/mgr/MatchMgr.java`：`userCreateTeam` / `userAddTeam` /
  `userRemoveTeam` / `teamStartMatch` 用 `getMatchTeamId()` + `team.isInMatch()` 判据（:110/:122-126/:135-139/:157/:180-184/:193-208）
- `central-server/.../service/MatchmakingService.java`：`handleCreateMatchTeam` 的入口校验
- `CsMatchPlayer`（match/player）只有 `userId` / `nickname` / `headId` / `level` / `nsid` / `gateCtx`，
  没有指向 `User` 的引用——而 C++ 的 `IMatchPlayer::m_pUser` 是访问 `GetUserBattleInfoEx()` 的入口
- `UserStatusService.getUserInfoObject(userId)` 可按 userId 取 `User`（:405）

## Goals / Non-Goals

**Goals：**

- 移植 `BattleType` / `BattleState` / `UserBattleInfo`（对应 `CCSUserBattleInfo`），语义与断言行为一致。
- 把 `UserBattleInfo` 挂到 CentralServer 侧用户，让匹配链路可读可写。
- 用真实判据替换 `getMatchTeamId()` / `isInMatch()` 的近似表达。
- 单测覆盖状态迁移、Clear、各入口校验的通过 / 拒绝分支。

**Non-Goals：**

- 不移植 SceneServer 侧 `SSBattle.h` 的同名 `eBattleType_*`（那是 SS 战斗状态，另一条线）。
- 不实现房间系统（`eBattleType_Room`）与新手引导（`Guide1` / `Guide2`）的业务逻辑本身。
- 不移植 `CSBattle` 侧的 Async / Play 迁移与 `Clear(1)/Clear(2)`（属战斗生命周期，超出本 change）。
  但枚举与方法要预留，使后续可直接接入。
- 不改 proto、不改客户端。

## Decisions

**决策 1：`UserBattleInfo` 放在 `central-server/.../centralserver/user/` 下，不进 common。**

理由：`CCSUserBattleInfo` 是 CentralServer 侧用户模型的一部分（`CSUser.h`），
SceneServer 有自己独立的 `SSBattle` 状态机；放进 common 会让两套同名概念互相污染。

**决策 2：C++ 的 `Assert` 改为抛 `IllegalStateException`，`Clear(reason)` 保留原因码日志。**

理由：Java 没有 Assert 的既有约定；但 `ChangeTypeWithState(Free)` 这类调用是明确的使用错误，
应当在测试与联调期立即暴露而不是静默。原因码（11/22/33…）是 C++ 排障的关键线索，
`Clear` 的日志里必须原样带出（理由见 design「Clear 原因码表」）。

**决策 3（修订）：以 C++ 为准——`CsMatchPlayer` 持有 `User`（对应 `IMatchPlayer::m_pUser`），
`MatchPlayer.getBattleInfo()` 即 `m_pUser->GetUserBattleInfoEx()`；`MatchMgr` 不注入 `UserStatusService`。**

理由：C++ 的读法就是 `pPlayer->m_pUser->GetUserBattleInfoEx()`（`CMatchMgr.cpp:28/38/57-58`、
`CMatchTeam.cpp:80/105/127`），状态经过 player → user 取得，不存在「按 userId 现查」的动作。
`MatchMgr` 注入 `UserStatusService` 会带来循环依赖风险，且 `StatusCache` 走 Redis 时 `User` 会被重建，
现取现用会丢状态；持有 `User` 引用则与 C++ 的 `m_pUser` 语义一致。

**决策 4：`User` 上新增 `UserBattleInfo` 字段（默认 Free/Free），不做持久化。**

理由：匹配状态是运行时状态，重连 / 重启后本应回到 Free；持久化反而会留下脏状态。

**决策 5：`Clear` 的原因码沿用 C++ 取值（11 队员退出 / 22 队长解散 / 33 队伍作废），并预留 1/2/3/5/6 给后续战斗生命周期。**

理由：原因码在日志里是定位依据，自造一套会让后续对照 C++ 排障时无法对齐。

**决策 6：不移植「匹配列表准入」判据（`CCSMatchList_Nomal::AddInvitePlayer` 首行
`GetBattleState() != Free → return false`）。**

理由：该判据所在的 `AddInvitePlayer` 由邀请补位链驱动，而 C++ 里推送 `NotifyOneMatchNeedOne`(230) 的分支被
`if (false && ...)` 屏蔽（`CMatchList_Nomal.cpp:175`），`mInvitePlayer` 永不被赋值，
`AddInvitePlayer` 首行即 return false；Java 侧也没有 `NotifyOneMatchNeedOneRet`(8288) 入口。
照抄等于新增两端都不可达的死代码，与「禁止照抄 C++ 无调用点的死代码」冲突。
待邀请补位链（8288 handler + `TeamAddInvitePlayer` + 房间侧 `mInvitePlayer` / `mIgorePlayerMap`）
整体移植时再接入该判据。

## Risks / Trade-offs

- **风险**：判据变严格后，原先被放行的请求会被拒绝（例如已组队玩家再次建队）。
  **缓解**：这正是贴合原件的行为；单测逐条覆盖通过 / 拒绝分支，并在回归里跑一次完整匹配流程。
- **风险**：`CsMatchPlayer` 引入对 `UserStatusService` 的依赖可能形成循环依赖。
  **缓解**：只在 `MatchMgr` 里注入 `UserStatusService`，`CsMatchPlayer` 不直接持有；
  由 `MatchMgr` 取 `UserBattleInfo` 后传给判据（若后续需要 player 自持，再评估构造注入）。
- **风险**：`User` 对象若被重建（重连），`UserBattleInfo` 会丢失、状态回退 Free。
  **缓解**：与决策 4 一致——重连本就应回到 Free；但要确认重连路径不会误判为「可再次建队」而产生脏队伍。

## Migration / Rollback

无数据迁移（`UserBattleInfo` 不持久化）。回滚即恢复 `getMatchTeamId()` / `isInMatch()` 判据，
新增的三个类可整体删除。
