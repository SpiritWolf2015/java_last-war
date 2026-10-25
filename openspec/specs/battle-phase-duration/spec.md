# battle-phase-duration Specification

## Purpose
scene-server 战前阶段（选英雄 / 选符文 / 加载）时长可配置，缺省值与 C++ `CSSBattle` 的阶段时长常量一致
（60 / 10 / 10 秒），dev 联调 profile 可整体压到 1 秒以便快速进入 SceneServer 战斗场景。

## Requirements

### Requirement: 战前阶段时长 SHALL 可配置，且缺省值与 C++ 一致

scene-server SHALL 提供一份战前阶段时长配置（`lastwar.battle.phase.select-hero-seconds` /
`select-rune-seconds` / `loading-seconds`），缺省值 SHALL 为 60 / 10 / 10 秒，对应 C++
`c_tSelectHeroTime = 60000` / `c_tSelectRuneTime = 10000` / `c_tLoadTime = 10000`
（`SceneServer/SSBattleMgr/SSBattle.h:145-147`）。所有写入阶段 deadline 的代码
SHALL 读这一份配置，SHALL NOT 再使用硬编码的时长常量。

#### Scenario: 未配置时使用 C++ 默认值
- **WHEN** 未显式配置 `lastwar.battle.phase.*`
- **THEN** 选英雄 / 选符文 / 加载的 deadline SHALL 分别为进入该阶段时刻 + 60000 / +10000 / +10000 毫秒

#### Scenario: 配置覆盖选符文倒计时
- **WHEN** 配置 `lastwar.battle.phase.select-rune-seconds=1` 且战斗进入 `SELECTING_RUNE`
- **THEN** `selectRuneDeadline` SHALL 为该时刻 + 1000 毫秒
- **AND** 下发给客户端的阶段剩余时间 SHALL 按配置值计算

#### Scenario: 各 deadline 计算点取值一致
- **WHEN** 战斗创建（`BattleMessageService`）与阶段推进（`BattleService` / `BattleEntryAppService`）
- **THEN** 三者使用的时长 SHALL 来自同一份配置，`BattleMessageService` 预写的符文 deadline
  SHALL 等于「选英雄时长 + 选符文时长」的配置值之和

#### Scenario: 非法配置回退默认值
- **WHEN** 任一档被配置为 0 或负数
- **THEN** 该档 SHALL 回退到 C++ 默认值并记录告警日志
- **AND** SHALL NOT 使用非法值计算 deadline

### Requirement: dev 联调 profile SHALL 把三档缩短为 1 秒

`all-in-one` 的 dev 联调 profile（`application-dev-all-in-one.yml`）SHALL 配置
`lastwar.battle.phase.select-hero-seconds=1`、`select-rune-seconds=1`、`loading-seconds=1`；
其它 profile SHALL 保持 C++ 默认值。

#### Scenario: dev 环境秒进战斗场景
- **WHEN** 以 `dev-all-in-one` profile 启动并走完一次匹配
- **THEN** 选英雄 / 选符文 / 加载三个阶段 SHALL 各约 1 秒后自动推进
- **AND** 玩家 SHALL 在数秒内进入 SceneServer 战斗场景

#### Scenario: 独立部署保持默认
- **WHEN** 以 scene-server 默认 profile 启动且未配置 `lastwar.battle.phase.*`
- **THEN** 三档 SHALL 为 60 / 10 / 10 秒
