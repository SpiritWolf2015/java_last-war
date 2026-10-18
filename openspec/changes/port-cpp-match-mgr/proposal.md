## Why

Java 侧匹配链路是半成品：`MatchmakingService` 收到 `AskCreateMatchTeam`(8280) 后只把玩家塞进 `waitingPlayers` 并回一个 C++ 从不发送的 `AskRet`(5)，既不下发队伍信息，也没有任何匹配推进。客户端点了「人机对战」毫无反应。

C++ 原件的实现分四层：`CCSMatchMgr`（按 `EBattleMatchType` 管理三种 `ICSMatchList`）→ `CMatchList_VsAI` / `CMatchList_Nomal` / `CMatchList_Tianti` → `CCSMatchTeam`（队伍，负责 `NotifyMatchTeamBaseInfo`(222) / `NotifyMatchTeamPlayerInfo`(223) / `NotifyMatchTeamSwitch`(224)）→ 匹配成功 `OnBattleMached` → `CSToSS::CreateBattle`(16500)。

另有一个必须先决的问题：仓库里已存在 Java **自研**的 `BattleMatchManager`，但它的分类维度是 `matchSolo` / `matchTeam` / `matchCustom`，与 C++ 的 `VsAI` / `Nomal` / `Tianti` 完全不同，也没有 `Update()` 驱动和 AI 补位。把它接进主链路等于先固化自研语义、将来对齐时推翻重做，与本项目「移植 C++ 原始服务器」的目标相悖。

## What Changes

按 C++ 原件分六个阶段移植与清理：

1. **移植 `CCSMatchTeam`**：队伍模型（`mTeamId` 静态自增、`PlayerModel` 容量校验、队长 `bIfMaster`、`mInMatch`），以及 `AddOneUser` / `RemoveOneUser` / `Dissolve` / `Switch` / `PushDataOnlinePlayer` 的 222 / 223 / 224 下发。**并入了 change `send-notify-match-team-info` 的范围**（其 222/223 正是 `AddOneUser` 的一部分）。
2. **移植 `ICSMatchList` + `CMatchList_VsAI`**（97 行，最简单的匹配类型），先让人机能跑通。
3. **移植 `CMatchList_Nomal`**（212 行，含 `aiRobots` AI 补位）。
4. **移植 `CCSMatchMgr`**（`UserCreateTeam` / `UserAddTeam` / `UserRemoveTeam` / `TeamStartMatch` / `TeamStopMatch` / `Update`），`Update` 由虚拟线程定时调度驱动。
5. **接线 `OnBattleMached` → `CSToSS::CreateBattle`(16500) → SS → 客户端 `AskEnterBattle`(16386)**。
6. **删除 Java 自研的 `BattleMatchManager`** 及其 model（`MatchTeam` / `MatchType` / `MatchRequest` / `MatchResult`），并清理 `BattleManager` 中的引用。

前置缺口：C++ 匹配依赖 `SMapLogicCfg`（含 `PlayerModel` 队伍容量），Java 侧完全没有，需在阶段 1 前先建立最小配置映射。

## Capabilities

### New Capabilities

- `cpp-match-mgr`: CentralServer 匹配子系统与 C++ `CCSMatchMgr` / `ICSMatchList` / `CCSMatchTeam` 对齐的契约——匹配类型分列表、队伍生命周期的 222/223/224 下发、Update 驱动、匹配成功后 CreateBattle 的接线，以及移除 Java 自研 BattleMatchManager。

### Modified Capabilities

（无。并入的 `send-notify-match-team-info` 其 capability `match-team-info-notify` 的 requirement 已被本 capability 覆盖，该 change 将归档。）

## Impact

- `central-server`：新增 `match/team/`、`match/list/`、`match/mgr/` 等包（移植代码）；改造 `MatchmakingService` 转为调用移植后的 `CCSMatchMgr`。
- `central-server`：删除 `match/BattleMatchManager.java` 与 `match/model/` 下 4 个文件；清理 `BattleManager` 的 `matchManager` 字段与 import。
- 完整移植 `SMapLogicCfg` + `LoadMapLogicCfg()`：新增配置结构与 XML 加载器，并把 C++ `conf/CSBattleMgr/MapLoadCfg.xml`（3 个地图，均 `PlayerNum=6` / `PlayerMode=3V3`）纳入 Java 资源；不使用最小映射。
- proto 无改动；客户端无改动。
- `MatchmakingService` 现有的 `waitingPlayers` / `nsidToPlayerMap` 将被移植版取代，需逐步下线。
- 验证方式：阶段 1~4 可单测覆盖；阶段 5 需实连（客户端点人机对战应能进战斗）。
- 影响面大，建议严格按阶段推进，每阶段独立编译与测试。
