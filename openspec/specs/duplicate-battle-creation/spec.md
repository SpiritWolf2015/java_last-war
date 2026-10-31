# duplicate-battle-creation Specification

## Purpose
TBD - created by archiving change align-cpp-reject-duplicate-create-battle. Update Purpose after archive.
## Requirements
### Requirement: 同一 battleId 的重复 CreateBattle SHALL 被拒绝并保留既有战斗
当建战请求中的 battleId 已存在对应战斗时，系统 SHALL 记 warn 日志并保留既有战斗不变，SHALL NOT 重装配其运行期、SHALL NOT 停掉既有战斗后重建、SHALL NOT 重复加入玩家、SHALL NOT 再次下发建战响应。

#### Scenario: 重复 CreateBattle 被拒绝
- **WHEN** 收到 `CreateBattle`，且该 battleId 已存在战斗信息与战斗会话
- **THEN** SHALL 记 warn 日志（含 battleId 与 mapId）
- **AND** SHALL 返回既有战斗信息，既有战斗的地图、导航网格与运行期依赖 SHALL 保持不变
- **AND** SHALL NOT 下发 `CreateBattleResponse`

#### Scenario: 重复 CreateBattle 不重复加玩家
- **WHEN** 重复 `CreateBattle` 携带与首次相同的玩家列表
- **THEN** 这些玩家 SHALL NOT 被再次加入战斗
- **AND** 战斗成员与截止时间 SHALL 保持首次建战时的取值

### Requirement: 运行期不得为同一 battleId 重建或替换战斗运行期
系统 SHALL NOT 提供「按战斗类型切换而停掉并重建战斗运行期」的能力；战斗运行期类型 SHALL 在首次建战时确定，此后不变。

#### Scenario: 不同战斗类型请求已存在的 battleId
- **WHEN** 已存在的 battleId 收到一个战斗类型不同的建战请求
- **THEN** SHALL 按重复建战拒绝，保持既有运行期类型
- **AND** SHALL NOT 停止既有战斗会话、SHALL NOT 注销并重建

### Requirement: 战斗缺失时 SHALL NOT 就地兜底创建占位战斗
进入战斗或接收战斗内消息时若指定 battleId 不存在，系统 SHALL 判定为无效并拒绝该请求，SHALL NOT 以默认地图或默认战斗类型创建占位战斗。

#### Scenario: EnterBattle 指向不存在的战斗
- **WHEN** 收到 `AskEnterBattle`，但其 battleId 在 SceneServer 不存在
- **THEN** SHALL 判定为无效战斗 ID 并拒绝进入
- **AND** SHALL NOT 创建任何战斗或战斗会话
- **AND** SHALL 记录可用于定位的 warn 日志

#### Scenario: 战斗内消息指向不存在的战斗
- **WHEN** 收到战斗内消息（非 EnterBattle），但其 battleId 不存在
- **THEN** SHALL 拒绝该消息
- **AND** SHALL NOT 创建占位战斗来让消息通过校验

### Requirement: 建战幂等性 SHALL 以 battleId 为唯一键，且不改变既有战斗的可运行状态
重复建战被拒绝后，既有战斗 SHALL 仍处于可运行状态：其战斗线程、地图与导航网格、玩家成员均不受影响。

#### Scenario: 拒绝重复建战后战斗继续正常 tick
- **WHEN** 一个正在进行的战斗收到重复建战请求并被拒绝
- **THEN** 该战斗的 tick 循环与玩家连接 SHALL 不受影响
- **AND** SHALL NOT 出现战斗会话重建导致的战斗线程重启

