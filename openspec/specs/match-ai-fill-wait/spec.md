# match-ai-fill-wait Specification

## Purpose

定义 Nomal 匹配房间「等待多久后必定用 AI 补足开局」的时间区间如何配置：该区间可通过
central.match.ai-fill-wait-seconds-min / -max 指定，缺省保持 C++ 原件 RandInt(10,30) 的行为，
非法配置回退默认而不是让服务启动失败。

## Requirements

### Requirement: 匹配房间 AI 补位等待区间 SHALL 可配置

Nomal 匹配房间「等待多久后必定用 AI 补足开局」的时间区间（秒）SHALL 通过配置项
central.match.ai-fill-wait-seconds-min 与 central.match.ai-fill-wait-seconds-max 指定；
未配置时 SHALL 使用 10 / 30，与 C++ 原件 RandInt(10,30) 行为一致。

#### Scenario: 配置为 1 秒时快速补 AI 开局

- **WHEN** 配置 min=1、max=1，一名玩家开始 Nomal 匹配
- **THEN** 房间在约 1 秒后抵达 Finish 档，用 AI 补足剩余座位并回调 onBattleMatched

#### Scenario: 未配置时保持原件行为

- **WHEN** 未配置该项，一名玩家开始 Nomal 匹配
- **THEN** Finish 时刻取 10~30 秒之间的随机值，行为与 C++ 原件一致

### Requirement: 非法等待区间 SHALL 回退默认并记录告警

配置值不满足 min >= 1 或 max >= min 时，系统 SHALL 回退为 10 / 30，记录 warn 日志，
且 SHALL NOT 因配置错误导致启动失败。

#### Scenario: max 小于 min 时回退

- **WHEN** 配置 min=30、max=5
- **THEN** 使用默认 10 / 30，并记录一条 warn 说明回退原因

#### Scenario: min 为 0 或负数时回退

- **WHEN** 配置 min=0、max=10
- **THEN** 使用默认 10 / 30，并记录一条 warn 说明回退原因
