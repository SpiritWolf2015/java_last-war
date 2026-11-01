# battle-default-hero-by-map Specification

## Purpose
TBD - created by archiving change align-default-hero-id-with-cpp. Update Purpose after archive.
## Requirements
### Requirement: 地图默认英雄 SHALL 按 mapId 从配置取得，SHALL NOT 使用全局常量
系统 SHALL 提供按地图配置的默认英雄，未指定英雄的真实玩家 SHALL 优先使用该地图配置的默认英雄，而不是一个全局固定的英雄 ID。

#### Scenario: 已配置地图取到默认英雄
- **WHEN** 某地图在配置中存在默认英雄
- **AND** 该英雄在单位配置表中可用
- **THEN** 未指定英雄的真实玩家 SHALL 被分配该默认英雄

#### Scenario: 未配置地图时返回无默认英雄
- **WHEN** 某地图没有配置默认英雄
- **THEN** 查询 SHALL 返回「无默认英雄」
- **AND** 分配 SHALL 回退到其它既有路径，SHALL NOT 失败

### Requirement: 地图默认英雄 SHALL 只在单位配置可用时被采用
取到地图默认英雄后，系统 SHALL 校验其单位配置是否存在；不存在时 SHALL 回退并记录告警，SHALL NOT 把建不出的英雄分配出去。

#### Scenario: 默认英雄没有单位配置时回退
- **WHEN** 地图默认英雄在单位配置表中不存在
- **THEN** SHALL 记录可用于定位的 warn 日志
- **AND** SHALL 回退到机器人英雄池随机，SHALL NOT 使用该 ID

### Requirement: 机器人座位 SHALL NOT 使用地图默认英雄
机器人（AI 补位）的英雄分配 SHALL 走机器人英雄池随机，SHALL NOT 使用按地图配置的默认英雄。

#### Scenario: 机器人不占用地图默认英雄
- **WHEN** 一个座位是机器人且该地图配置了默认英雄
- **THEN** 该机器人 SHALL 从机器人英雄池分配
- **AND** SHALL NOT 被分配地图默认英雄

### Requirement: 机器人英雄池不可用时的兜底常量 SHALL NOT 被描述为地图默认英雄
机器人英雄池不可用时的兜底英雄 ID SHALL 仅用于该兜底场景，其命名、注释与文档 SHALL NOT 把它称为「地图默认英雄」。

#### Scenario: 池空时兜底
- **WHEN** 机器人英雄池为空且没有可用的地图默认英雄
- **THEN** 分配 SHALL 使用兜底常量
- **AND** 代码与文档 SHALL 明确该常量与地图默认英雄无关

