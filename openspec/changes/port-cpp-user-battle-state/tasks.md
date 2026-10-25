## 1. 移植状态模型

- [x] 1.1 新增 `BattleType` 枚举：Free / Room / Match / Guide1 / Guide2
      （对应 C++ `CSUser.h` 的 `enum BattleType`）
- [x] 1.2 新增 `BattleState` 枚举：Free / Wait / Async / Play
- [x] 1.3 新增 `UserBattleInfo`（对应 `CCSUserBattleInfo`）：字段 `type` / `state` / `battleId` /
      `battleGrpId`；方法 `getBattleType` / `getBattleState` / `getBattleId` / `getBattleGrpId` /
      `clear(reason)` / `changeTypeWithState(type, state=Free)` / `changeState` /
      `changeBattleId` / `changeBattleGrp`；`changeTypeWithState(Free)` SHALL 抛 `IllegalStateException`

## 2. 挂载到用户

- [x] 2.1 `User` 新增 `UserBattleInfo` 字段（默认 Free/Free），不持久化
- [x] 2.2 `MatchMgr` 注入 `UserStatusService`，按 userId 取 `User` → `UserBattleInfo`
      （替代 C++ 的 `IMatchPlayer::m_pUser->GetUserBattleInfoEx()`）
      —— 按 C++ 原件改为：`CsMatchPlayer` 持有 `User`（`m_pUser`），`MatchPlayer.getBattleInfo()`
      即 `m_pUser->GetUserBattleInfoEx()`；`MatchMgr` 不注入 `UserStatusService`（见 design 决策 3 修订）

## 3. 匹配链路替换临时语义

- [x] 3.1 `userCreateTeam`：入队前校验 `type == Free`（C++ `CMatchMgr.cpp:28`）
- [x] 3.2 `userAddTeam`：入队前校验 `type == Free`（C++ `CMatchMgr.cpp:38`）
- [x] 3.3 建队/入队成功后 `changeTypeWithState(Match, Wait)`（C++ `CMatchTeam.cpp:80`）
- [x] 3.4 `userRemoveTeam`：`type != Match` 或 `state != Wait` → 拒绝（C++ `CMatchMgr.cpp:57-58`）
- [x] 3.5 队员退出 `clear(11)`（`CMatchTeam.cpp:105`）、队长解散 `clear(22)`（:127）、
      队伍作废 `clear(33)`（:34）
- [x] 3.6 匹配列表准入：`state != Free` → 不加入（C++ `CMatchList_Nomal.cpp:58`）
      —— 不移植：该判据位于 `CCSMatchList_Nomal::AddInvitePlayer`，其上游邀请推送(230)在 C++ 中被
      `if (false && ...)` 屏蔽、Java 无 8288 入口，两端均不可达（见 design 决策 6）
- [x] 3.7 `MatchmakingService.handleCreateMatchTeam` 入口校验改读 `UserBattleInfo`
- [x] 3.8 移除 `MatchMgr` 中基于 `getMatchTeamId()` / `isInMatch()` 的近似判据与对应注释

## 4. 单测

- [x] 4.1 `UserBattleInfo` 状态迁移：`changeTypeWithState` / `changeState` / `changeBattleId` / `changeBattleGrp`
- [x] 4.2 `clear(reason)` 重置为 Free/Free、清 battleId/grpId，日志带原因码
- [x] 4.3 `changeTypeWithState(Free)` SHALL 抛异常
- [x] 4.4 入口校验分支：建队（Free 放行 / 非 Free 拒绝）、退出（Match+Wait 放行 / 其它拒绝）、
      队长解散与队员退出的原因码分别为 22 / 11
- [x] 4.5 匹配列表准入：state != Free 时不加入
      —— 随 3.6 一并不做：准入路径未移植，无被测对象（见 design 决策 6）

## 5. 回归

- [x] 5.1 `mvn -pl central-server -am test` 通过，阶段 1~5 移植单测与 `MatchmakingServiceIdentityTest` 保持通过
- [x] 5.2 全量 `mvn test` BUILD SUCCESS
- [x] 5.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 5.4 重启 all-in-one + 端到端探针：建队 → 开始匹配 → 匹配达成 → 建战；
      —— 已人工复测通过：Unity 客户端正常进入 SceneServer 战斗场景
      重复建队 SHALL 被拒绝；退出队伍后状态回到 Free 并可再次建队
- [x] 5.5 Unity 客户端复测：登录 → 匹配 → 选英雄 → 加载 → 进战斗
