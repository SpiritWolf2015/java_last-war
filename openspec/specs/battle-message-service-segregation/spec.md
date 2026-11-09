# battle-message-service-segregation Specification

## Purpose
约束战斗内入站消息编排的职责划分：入站消息由按委托目标能力域划分的多个 service 承接，handler 只注入承载目标方法的 service，避免重建依赖全部委托目标的单一 facade；同时规定拆分须按能力域分批、不得改变既有行为。

## Requirements
### Requirement: 入站消息编排 service SHALL 按委托目标能力域拆分
战斗内入站消息编排 SHALL 由按委托目标能力域划分的多个 service 承接，每个 service SHALL 只承载同一能力域的方法并只依赖自己需要的 AppService；入站 handler SHALL 注入其对应 service，SHALL NOT 保留依赖全部委托目标的单一 facade。

#### Scenario: 新增能力域方法
- **WHEN** 新增一个入站消息入口方法
- **THEN** SHALL 归入与其委托目标相同的 service，或新建对应能力域 service
- **AND** SHALL NOT 追加到依赖全部委托目标的单一类

#### Scenario: handler 注入对应 service
- **WHEN** 一个入站 handler 需要委托业务方法
- **THEN** SHALL 只注入承载该方法的 service，SHALL NOT 注入其它能力域的 service
- **AND** 该 service SHALL 声明 InBattleService 层次契约并登记在四层门禁清单中

#### Scenario: 拆分不改变行为
- **WHEN** 方法从原 facade 迁移到按能力域划分的 service
- **THEN** 参数校验、委托目标、协议、数值、线程模型与 C++ 对齐结论 SHALL 保持不变
- **AND** 拆分 SHALL 按能力域分批实施，每批 SHALL 独立通过回归

