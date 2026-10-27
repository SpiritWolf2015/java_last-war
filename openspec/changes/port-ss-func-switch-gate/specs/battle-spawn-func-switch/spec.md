## ADDED Requirements

### Requirement: 三路功能开关 SHALL gate 住各自的出生逻辑

SHALL 提供与 C++ `SSFuncSwitch`（`SSCfgMgr.h:36-57`）字段一致的进程级开关，默认**全关**（0），
由 CS 的 `SSGameFuncSwitch`(16426) 下发后打开；SHALL 分别 gate：
`solderSwitch` → 兵线/引导出兵、`altarSwitch` → 祭坛兵、`monsterSwitch` → 野怪。

#### Scenario: 默认不下发时不出兵
- **WHEN** SS 未收到 `SSGameFuncSwitch` 或三路值为 0
- **THEN** 三路出生逻辑 SHALL 均不执行
- **AND** 关闭某一路 SHALL NOT 影响其余两路

#### Scenario: 下发后按字段打开
- **WHEN** 收到三路值为 1 的 `SSGameFuncSwitch`
- **THEN** 三路出生逻辑 SHALL 正常执行

#### Scenario: 开关来源唯一
- **WHEN** 任何代码需要判断出生开关
- **THEN** SHALL 读同一个开关载体，SHALL NOT 在消息 handler 里自持一份状态

### Requirement: 出生总闸 SHALL 在首兵延迟到期后才打开

SHALL 提供与 C++ `m_bIsCanRushNpc`（`SSBattle.cpp:537-551`）等价的总闸：
进入 IN_PROGRESS 后需经过配置的首兵延迟（`eDelay_Solder` 等价配置）才允许出生；
SHALL NOT 在进入战斗的瞬间即允许出兵。

#### Scenario: 未到首兵延迟
- **WHEN** 战斗刚进入 IN_PROGRESS 且未超过首兵延迟
- **THEN** SHALL NOT 执行任何出生逻辑

#### Scenario: 超过首兵延迟
- **WHEN** 距进入 IN_PROGRESS 已超过首兵延迟
- **THEN** 总闸 SHALL 打开，三路按各自开关执行
