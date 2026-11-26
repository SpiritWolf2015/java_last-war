# battle-spawn-func-switch Specification

## Purpose
定义 SS 侧出生逻辑的三路功能开关与总闸契约：进程级开关载体 SHALL 默认全关并由 CS 的 SSGameFuncSwitch(16426) 下发打开，三路独立 gate 住各自出生逻辑，总闸在首兵延迟到期前 SHALL NOT 允许任何出生；CS 发送端 SHALL 同批下发完整六字段，避免只改 SS 导致线上出兵全关死。

## Requirements

### Requirement: 三路功能开关 SHALL gate 住各自的出生逻辑

SHALL 提供与 C++ `SSFuncSwitch`（`SSCfgMgr.h:38-57`）字段一致的进程级开关，默认**全关**（0），由 CS 的 `SSGameFuncSwitch`(16426) 下发后打开；SHALL 分别 gate：`solderSwitch → SOLDIER_BORN`（常规兵线，C++ `OnBornNPCFunc`=`CheckBornSolder`）、`altarSwitch → ALTAR_BORN`、`monsterSwitch → WILD_BORN`；`GUIDE_BORN`（引导战按 step 出兵）SHALL 保持无条件。开关载体 SHALL 由编译期 DI 图装配，SHALL NOT 用 Spring 容器注解或手写单例。

#### Scenario: 默认不下发时不出兵

- **WHEN** SS 未收到 `SSGameFuncSwitch` 或三路值为 0
- **THEN** 三路出生逻辑 SHALL 均不执行
- **AND** 关闭某一路 SHALL NOT 影响其余两路

#### Scenario: 下发后按字段打开

- **WHEN** 收到三路值为 1 的 `SSGameFuncSwitch`
- **THEN** 三路出生逻辑 SHALL 正常执行

#### Scenario: 开关来源唯一

- **WHEN** 任何代码需要判断出生开关
- **THEN** SHALL 读同一个由 DI 图提供的进程级开关载体，SHALL NOT 在消息 handler 里自持一份状态

### Requirement: 出生总闸 SHALL 在首兵延迟到期后才打开

SHALL 提供与 C++ `m_bIsCanRushNpc`（`SSBattle.cpp:548-562`）等价的总闸：进入 IN_PROGRESS 后需经过配置的首兵延迟（`eDelay_Solder` 等价配置，Java 为 `WildMonsterDelayCfg.batmanDelayMillis`）才允许出生；SHALL NOT 在进入战斗的瞬间即允许出兵。Java 无 `GetUICInitSpanTime()` 等价量，`BattleSpanTime` SHALL 继续下发解锁时刻并登记为【待确认】有意偏差。

#### Scenario: 未到首兵延迟

- **WHEN** 战斗刚进入 IN_PROGRESS 且未超过首兵延迟
- **THEN** SHALL NOT 执行任何出生逻辑

#### Scenario: 超过首兵延迟

- **WHEN** 距进入 IN_PROGRESS 已超过首兵延迟
- **THEN** 总闸 SHALL 打开，三路按各自开关执行

### Requirement: CS 发送端 SHALL 同批下发完整六字段

`CsCfgFanoutService#sendGameLogSwitch` SHALL 补齐 `log_witch` / `gm_witch` / `solderwitch` / `monsterwitch` / `altarsolderwitch` / `logrefshtime` 六个字段，值对齐 `conf/CSConfig/CSGlobalCfg.cfg` 线上实测（三路=1、log=1、gm=1、refreshTime=120000）；SHALL NOT 只 setMsgid，否则按 `SSFuncSwitch::clear()` 默认全关语义线上出兵全关死。

#### Scenario: 六字段齐备

- **WHEN** CS 向 SS 下发 `SSGameFuncSwitch`
- **THEN** 六个字段 SHALL 全部显式赋值，三路 born switch SHALL 为 1
