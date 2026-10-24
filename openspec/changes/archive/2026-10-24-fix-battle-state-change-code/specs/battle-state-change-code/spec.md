## ADDED Requirements

### Requirement: GSToGC.BattleStateChange.state SHALL 使用 BattleState.getCode() 的 0..4 取值

战斗阶段广播（`GSToGC.BattleStateChange`，msgId 10）的 `state` SHALL 由
`BattleState.getCode()`（selecthero=0 / selectrune=1 / loading=2 / playing=3 / finish=4）导出。
SHALL NOT 使用与之不一致的字面量或内部状态码。全仓库 SHALL 只存在这一份映射。

#### Scenario: 全员加载完成后广播 playing(3)
- **WHEN** 所有非观察者玩家都上报了 16520（loadComplete）
- **THEN** 服务器 SHALL 广播 `BattleStateChange` 且 `state=3`
- **AND** 客户端 SHALL 命中 `eBS_Playing` 分支并切换到战斗场景

#### Scenario: 各阶段取值与客户端枚举一致
- **WHEN** 战斗从选人推进到结束
- **THEN** 广播序列 SHALL 为 0(selecthero) → 1(selectrune) → 2(loading) → 3(playing) → 4(finish)

#### Scenario: 映射收敛为一份
- **WHEN** 任何代码需要把 `BattleState` 转成协议值
- **THEN** SHALL 使用 `BattleState.getCode()`；SHALL NOT 另写一份 switch/字面量映射
