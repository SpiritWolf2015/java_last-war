# battle-pojo-primitive-liveness Specification

## Purpose
约束 pojo 放行登记项的活跃性：登记项 SHALL 在目标类确有声明、SHALL NOT 登记全库零调用点的死方法；死方法删除时登记 SHALL 同步移除，活跃方法（含仅测试调用）SHALL 保留，失效登记 SHALL 被静态断言拦截，收敛 SHALL NOT 改变运行行为。

## Requirements
### Requirement: pojo 放行登记项 SHALL 为活跃方法
pojo 允许保留方法的放行登记项 SHALL 在目标类确有声明，且 SHALL NOT 登记全库零调用点的死方法。

#### Scenario: 死方法删除时同步移除登记
- **WHEN** 一个被登记放行的方法在全库（生产与测试）无任何调用点
- **THEN** 它 SHALL 被删除，且对应登记项 SHALL 同步移除
- **AND** 登记项在目标类确有声明的校验 SHALL 继续通过

#### Scenario: 不误删活跃方法
- **WHEN** 一个方法由生产路径调用或仅被测试调用
- **THEN** 它 SHALL NOT 因收敛被删除
- **AND** 其放行登记项 SHALL 保留

#### Scenario: 登记腐化被拦截
- **WHEN** 某登记项指向的方法已被删除或改名
- **THEN** 契约静态断言 SHALL 报出失效登记，SHALL NOT 静默放过

#### Scenario: 收敛不改变运行行为
- **WHEN** 一批死方法与其登记项被移除
- **THEN** 战斗语义、协议、数值与既有断言结论 SHALL 与该批次前一致

