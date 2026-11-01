## Context

C++ `CCSBattle::OnFinish(NULL)`（`CentralServer/CSBattleMgr/CSBattle.cpp:236-259`）在孤儿清除时：

1. `:237-240` 回 SS 一条 `FinishBattleResponse`（本 change 不补，见评估）；
2. `:241 CaculateResult(NULL)` → `:263` 首行 return，**不结算**；
3. `:243-250` 从 `gAllUserInSS` 移除玩家、`Clear(2)`、`SynUser_IsOnSS()`；
4. `:252 ReCreateRoom()`（`:436-449`）：仅 `m_Type == Room`，在线玩家重建房间；
5. `:253 ReCreateMatch()`（`:451-469`）：仅 `m_Type == Match`，离线玩家 `TeamStopMatch`+`UserRemoveTeam`，
   在线玩家 `UserStopTeam`+`ChangeTypeWithState(Match, Wait)`；
6. `:255-257 CheckIfCanRemoveUser`。

类型门禁长在战斗对象上：`CSBattle.h:31 BattleType m_Type;`（与 `m_MatctType` 区分，后者是匹配类型）。

Java 现状：`BattleManager.removeOrphanBattle`（`:309-322`）只做 `battleMap.remove` + 解除 `userToBattleId` + 回收实例计数，
不动玩家状态。`Battle` 模型**没有类型字段**；但 `centralserver.user.BattleType`（Free/Room/Match/Guide1/Guide2，
移植自 C++ `CSUser.h:8-14`）已存在，`UserBattleInfo.changeTypeWithState(type, state)` 与
`MatchMgr.{userStopTeam,teamStopMatch,userRemoveTeam}`、`UserStatusService.isUserOnline` 都可直接复用。

## Goals / Non-Goals

**Goals:**

- 给战斗加类型，并让匹配战在建战时写入 `Match`。
- 孤儿清除时按类型回收玩家状态（在线 → Match/Wait，离线 → Free/Free）。

**Non-Goals:**

- 不补 `ReCreateRoom()`：Java 侧 `AskCreateRoom/AskAddRoom` 零命中，房间战下发链路本身缺失。
- 不补 `FinishBattleResponse`：孤儿是 SS 自己上报的差集，多发有二次处理风险。
- 不做结算、不做战绩写入、不通知 SS。
- 不为房间战/引导战预设类型（当前无对应建战入口，将来接入时在建战入口写入即可）。

## Decisions

**决策 1（已与用户确认）：类型来源 = 战斗对象自带 `battleType`。**
备选「从 `UserBattleInfo` 反推」被否决：它是每用户状态，会在清理过程中被 `Clear()`，
而战斗对象此时是唯一活着的真相源；且 C++ 的门禁 `m_Type` 本就长在战斗对象上，照此建模才能让
房间/引导战将来接入时只在建战入口写一个值即可。

**决策 2：类型用既有 `BattleType` 枚举，字段可空。**
`null` 表示未登记（历史战斗、非匹配流建战），回收时跳过——避免误伤，也避免给每个历史对象编造类型。

**决策 3：回收逻辑放在 `BattleManager`，不新增服务类。**
`BattleManager` 已经持有 `userService`（`UserStatusService`）与战斗生命周期，是归属方；
`MatchMgr` 走 `required=false` 可选依赖，缺失时只做状态重置、跳过队伍操作。
新增独立服务类只会把「战斗生命周期」切成两半。

**决策 4：依赖缺失时跳过对应玩家，不让清除失败。**
孤儿清除是修复动作，本身不应因个别玩家信息缺失而回滚；逐玩家 try/continue 的效果由判空实现。

## Risks / Trade-offs

- **[风险] 玩家仍留在匹配队伍里但队伍已被消耗**：建战后 Java 是否解散队伍未核实，
  `userStopTeam` / `userRemoveTeam` 在队伍不存在时会返回 false/no-op。
  → 缓解：这两个调用是「尽力而为」，真正保证可再玩的是 `changeTypeWithState`；已写成【待确认】。
- **[风险] 在线判定口径**：`UserStatusService.isUserOnline` 与 C++ `eUserPlayingStatus_OffLine` 是否等价未核实。
  → 缓解：登记为【待确认】，行为差异只影响「回 Wait」还是「回 Free」两种都可再玩的状态。
- **[权衡] 为匹配流写死 `BattleType.Match`**：当前只有匹配流有建战入口；将来房间/引导入口接入时补写对应类型即可。

## Architecture Principles Compliance

| # | 检查项 | 是否触及 | 说明 |
|---|---|---|---|
| 1 | 只做一件事（SRP） | 触及 | 只做「孤儿战斗的玩家状态回收」 |
| 2 | 扩展而非修改（OCP） | 触及 | 新增 spec 与字段，不改既有结算/通知语义 |
| 3 | 子类可替换（LSP） | 不触及 | — |
| 4 | 依赖接口/抽象（DIP） | 不触及 | 依赖既有 `UserStatusService` / `MatchMgr` |
| 5 | 接口精简（ISP） | 不触及 | — |
| 6 | 跨层访问（LoD） | 触及 | 回收逻辑收在战斗生命周期归属方 `BattleManager` |
| 7 | 组合优于继承（CARP） | 不触及 | — |
| 8 | `BattleSession` 只加门禁与单行委托（A1） | 不触及 | 本 change 在 central-server |
| 9 | 无 `static INSTANCE`（A2） | 不触及 | — |
| 10 | 虚拟线程走 `VirtualExecutors`（A3） | 不触及 | — |
| 11 | 服务发现无静态兜底（A4） | 不触及 | — |
| 12 | 路由唯一归属（A5） | 不触及 | — |
| 13 | 完整复刻 C++ 语义（A6） | 触及 | 对齐 `ReCreateMatch()`（`CSBattle.cpp:451-469`）；归档前回写 `SceneServerAnalysis` |
| 14 | battle 内 ID 对齐 C++（A7） | 不触及 | — |
| 15 | 序列化/线格式一致（A8） | 不触及 | 协议不变 |
| 16 | 只读外部源码（A9） | 不触及 | 只读取 `cpp_lastwar` |

## Migration Plan

1. `Battle` 加 `battleType`；`BattleManager` 加 `setBattleType` 与 `takeOrphanBattle`。
2. `MatchmakingService` 建战后写入 `BattleType.Match`。
3. `removeOrphanBattle` 之后按类型回收玩家状态。
4. 新增测试；全模块回归。
5. 回写 `SceneServerAnalysis`；归档。
6. 回滚：纯逻辑变更，回退 commit 即可（`battleType` 可空，旧战斗按「未登记」跳过）。

## Open Questions

- 建战后 Java 的 `MatchTeam` 是否仍存在？决定 `userStopTeam` / `userRemoveTeam` 是否真的生效（当前按「尽力而为」处理）。
- `UserStatusService.isUserOnline` 与 C++ `eUserPlayingStatus_OffLine` 的等价性。
- 房间战 / 引导战若将来接入，是否同步补 `ReCreateRoom()`（取决于房间战主链是否移植）。
