# robot-config-injection Specification

## Purpose
定义 robot.client.* 配置值从 ServerConfig.xml 精确注入的可观察契约：机器人客户端全部配置字段与缺键回退行为可验证，且配置装配由独立服务单行委托承担。

## Requirements

### Requirement: robot.client 配置值 SHALL 从 ServerConfig.xml 精确注入到 RobotClientProperties 全部字段

`RobotClientProperties` 的 enabled / maxRobots / initialCount / initialRobotId / serviceWaitTimeoutMs / heartbeatInterval / reconnectInterval / loginServer / gateServer / robotDefault（含嵌套 host、port 与默认账号 6 字段）SHALL 全部由 `ServerConfig` 快照读取并注入，SHALL NOT 沿用 Java 默认值占位；缺失键 SHALL 使用显式声明的默认值。

#### Scenario: S1 十项配置值精确注入

- **WHEN** 以完整 `ServerConfig` 快照调用 `RobotConfigApplier.apply`
- **THEN** 10 个字段及嵌套 host / port / 默认账号字段 SHALL 与快照键值一致
- **AND** SHALL NOT 触发任何网络连接或 Dagger 图构建

#### Scenario: S2 配置键齐全且缺键回退显式默认值

- **WHEN** 检查 `ServerConfig.xml` 并以缺少某键的快照调用 `apply`
- **THEN** XML SHALL 含全部 `robot.client.*` 键
- **AND** 缺键字段 SHALL 回退到 design 决策 2 表格声明的默认值，SHALL NOT 为 0 / null 而不声明默认值

### Requirement: 配置装配 SHALL 由独立 ProcessService 承担且缺口措辞清零

配置读取 SHALL 收敛到 `RobotConfigApplier`（`ProcessService`），`RobotRuntimeBootstrap.start()` SHALL 以单行委托调用，SHALL NOT 在启动壳散读配置或出现第二套配置入口；`RobotServerConfiguration` / `RobotRuntimeBootstrap` / `initialRobotConfig()` 的「决策 11 后续 change」缺口措辞 SHALL 清零。

#### Scenario: S3 单行委托且措辞清零

- **WHEN** 扫描 `RobotRuntimeBootstrap` 与 `RobotServerConfiguration` 源码
- **THEN** `start()` SHALL 含 `configApplier.apply(config, properties)` 且 SHALL NOT 残留逐键 `configXml.*Config(config, "robot.client...")` 散读
- **AND** 源码 SHALL NOT 残留「决策 11」「登记后续 change」等缺口措辞
