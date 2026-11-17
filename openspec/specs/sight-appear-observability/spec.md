# sight-appear-observability Specification

## Purpose

让单位进入视野时的出现消息下发可被结构化观测，并保证野怪类单位注册进战斗后进入观察者的出现消息，使客户端野怪不可见类问题可在服务端侧定位与回归。

## Requirements

### Requirement: 单位进入视野的下发 SHALL 可被观测
单位进入视野并下发出现消息时，系统 SHALL 记录结构化的调试日志，足以判断服务端是否真的发出了该消息以及发出了什么内容。

#### Scenario: 下发出现消息时记录关键字段
- **WHEN** 向某观察者下发单位出现消息
- **THEN** SHALL 记录观察者标识与每个单位的 objguid / 对象类型 / 类型 ID / 阵营 / 所属者标识
- **AND** 该日志 SHALL 为调试级别，SHALL NOT 在生产默认级别下刷屏

### Requirement: 野怪注册后 SHALL 进入出现消息下发
野怪类单位注册进战斗后，进入其视野的观察者 SHALL 收到包含该野怪的出现消息，且对象类型为 NPC、类型 ID 取自野怪配置。

#### Scenario: 野怪出现在观察者的出现消息中
- **WHEN** 一个野怪单位注册进战斗且某观察者能看到它
- **THEN** 该观察者 SHALL 收到包含该野怪 objguid 的出现消息
- **AND** 消息中该单位的对象类型 SHALL 为 NPC，类型 ID SHALL 等于野怪的类型 ID

#### Scenario: 野怪所属者标识的已知缺口被显式锁定
- **WHEN** 下发野怪的出现消息
- **THEN** 其所属者标识 SHALL 为 0（野怪未设置所属者）
- **AND** 该取值 SHALL 由测试显式锁定：一旦将来为野怪设置所属者，测试 SHALL 失败以提醒同步核对 C++ 报文
