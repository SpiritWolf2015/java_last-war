## MODIFIED Requirements

### Requirement: GM / 客户端快速结束 SHALL 从网络入口可达
系统 SHALL 处理来自客户端的快速结束请求，并 SHALL 把它路由到战斗线程中已有的快速结束处理。

#### Scenario: Gate 入口转发快速结束
- **WHEN** 收到封装了快速结束请求的 Gate 转发消息
- **THEN** SHALL 解析出发起者身份并提交到其所属战斗
- **AND** 身份不可解析时 SHALL 忽略并记 warn

#### Scenario: 战斗线程分发到快速结束处理
- **WHEN** 战斗线程收到该消息
- **THEN** SHALL 调用快速结束处理（胜方 = 发起者英雄阵营）
- **AND** SHALL NOT 落入未处理分支

#### Scenario: 未识别的消息不影响其它路由
- **WHEN** 收到其它战斗消息
- **THEN** 路由 SHALL 保持既有行为不变
