# cpp-match-mgr Specification

## Purpose
TBD - created by archiving change port-cpp-match-mgr. Update Purpose after archive.
## Requirements
### Requirement: 队伍生命周期 SHALL 按 C++ CCSMatchTeam 下发 222 / 223 / 224
队伍的创建、加入、移除、解散、匹配开关 SHALL 按 C++ `CCSMatchTeam` 的语义向客户端下发 `NotifyMatchTeamBaseInfo`(222) / `NotifyMatchTeamPlayerInfo`(223) / `NotifyMatchTeamSwitch`(224)。

#### Scenario: 创建队伍下发 222 与 223
- **WHEN** 玩家创建匹配队伍（8280）成功
- **THEN** SHALL 向该玩家下发 222（`teamid` 为本次队伍 id、`matchtype` 与 `mapid` 与请求一致），随后下发 223（`postion=0`、`nickname` / `headid` / `userlevel` 取自玩家数据、`isinsert=true`）

#### Scenario: 成功路径不下发 AskRet
- **WHEN** 创建队伍成功
- **THEN** SHALL NOT 下发 `AskRet`(5)；`AskRet` 仅用于失败（对齐 C++ `OnMsgFromGC_AskCreateMatchTeam` 成功时 `return eNormal`）

#### Scenario: 队伍解散时下发清空用的 222
- **WHEN** 队伍被解散
- **THEN** SHALL 向每位队员下发 222，其中 `teamid=0`、`matchtype=eMatchType_None`、`mapid=0`（对齐 C++ `CCSMatchTeam::~CCSMatchTeam`）

#### Scenario: 加入与移除队员时互播 223
- **WHEN** 新队员加入或已有队员退出
- **THEN** SHALL 按 C++ `AddOneUser` / `RemoveOneUser` 的互播规则向相关客户端下发 223

### Requirement: 队伍容量 SHALL 依据 SMapLogicCfg.PlayerModel 校验
`AddOneUser` SHALL 依据地图配置的 `PlayerModel` 容量列表校验：只要当前队员数小于其中任一项即允许加入。

#### Scenario: 人数未满时允许加入
- **WHEN** 当前队员数小于 `PlayerModel` 中任一项
- **THEN** 加入 SHALL 成功

#### Scenario: 人数已满时拒绝加入
- **WHEN** 当前队员数已不小于 `PlayerModel` 中所有项
- **THEN** 加入 SHALL 失败，且不 SHALL 下发 222 / 223

### Requirement: 匹配 SHALL 按 EBattleMatchType 分列表管理
匹配 SHALL 按 `EBattleMatchType`（`VsAI=1` / `Nomal=2` / `Tianti=3`）分别持有 `ICSMatchList`，SHALL NOT 使用「单人 / 队伍 / 自定义」等自研分类维度。

#### Scenario: 人机类型使用 VsAI 列表
- **WHEN** 玩家以 `eMatchType_VsAI` 创建队伍并开始匹配
- **THEN** SHALL 交由 `CMatchList_VsAI` 处理

#### Scenario: 普通类型使用 Nomal 列表并支持 AI 补位
- **WHEN** 玩家以 `eMatchType_Nomal` 开始匹配
- **THEN** SHALL 交由 `CMatchList_Nomal` 处理；其在匹配时 SHALL 构造 `aiRobots` 补位（对齐 C++ `CMatchList_Nomal.cpp:148-159`）

### Requirement: 匹配推进 SHALL 由 Update 周期驱动
`CCSMatchMgr::Update` 的语义 SHALL 由定时调度周期驱动，SHALL NOT 依赖调用方偶然触发。

#### Scenario: 周期性驱动匹配
- **WHEN** 有队伍处于匹配等待中
- **THEN** SHALL 由调度周期驱动 `Update`，推进匹配判定

### Requirement: 匹配成功 SHALL 触发创建战斗
匹配成功 SHALL 走 C++ `OnBattleMached` 的等价路径：向 SceneServer 发 `CSToSS::CreateBattle`(16500)。

#### Scenario: 匹配成功后创建战斗
- **WHEN** 匹配达成（含 AI 补位）
- **THEN** SHALL 向 SceneServer 发送 `CreateBattle`(16500)，并使其向参战者下发 `BattleBaseInfo`(8)

### Requirement: 匹配实现 SHALL 唯一，自研 BattleMatchManager SHALL 被移除
CentralServer SHALL 只保留与 C++ 对齐的匹配实现；Java 自研的 `BattleMatchManager` 及其 model（`MatchTeam` / `MatchType` / `MatchRequest` / `MatchResult`）SHALL 被删除。

#### Scenario: 自研匹配器不存在
- **WHEN** 检查 `central-server` 源码
- **THEN** SHALL NOT 存在 `match/BattleMatchManager.java` 与 `match/model/` 下的类

#### Scenario: 无残留引用
- **WHEN** 删除后全量编译
- **THEN** SHALL 编译通过，`BattleManager` 中 SHALL NOT 残留 `matchManager` 字段或相关 import

