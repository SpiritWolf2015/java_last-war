# battle-layer-dao-service-declaration Specification

## Purpose
dao / service 两层实现类的层次声明与层间依赖单向契约：实现类可判定所属层次、依赖不反向穿透、补齐声明不改变战斗行为。

## Requirements
### Requirement: dao 层与 service 层的实现类 SHALL 显式声明其所属层次

战斗内 dao 层与 service 层的实现类 SHALL 各自声明唯一对应的层次契约，SHALL NOT 声明其它层次的契约，且该声明 SHALL 可由静态检查判定。

#### Scenario: 状态仓储声明 dao 层

- **WHEN** 一个战斗内类承担战斗状态访问与内存仓储职责
- **THEN** 该类 SHALL 声明为 dao 层，且 SHALL NOT 同时声明为 controller / service / pojo 层

#### Scenario: 业务编排类声明 service 层

- **WHEN** 一个战斗内类承担非 tick 的业务编排或 tick 阶段分发职责
- **THEN** 该类 SHALL 声明为 service 层，且 SHALL NOT 同时声明为 controller / dao / pojo 层

#### Scenario: 已实现其它接口的类仍可声明层次

- **WHEN** 一个 dao 层或 service 层类已经实现其它非层次用途的接口
- **THEN** 它 SHALL 仍能补齐所属层次声明，且层次契约数量 SHALL 恰好为一

### Requirement: dao / service 层的层间依赖 SHALL 单向且不穿透

dao 层与 service 层实现类的字段、构造参数、方法参数与返回类型 SHALL NOT 引用上层契约的实现类型，依赖 SHALL 沿 controller → service → dao → pojo 单向。

#### Scenario: service 层不反向依赖 controller 层

- **WHEN** 一个 service 层类声明字段、构造参数或方法签名
- **THEN** 其类型 SHALL NOT 是 controller 层契约的实现类型

#### Scenario: dao 层不反向依赖上层

- **WHEN** 一个 dao 层类声明字段、构造参数或方法签名
- **THEN** 其类型 SHALL NOT 是 controller 层或 service 层契约的实现类型

#### Scenario: 依赖单向可被静态检查固化

- **WHEN** 四层契约静态检查运行
- **THEN** 它 SHALL 覆盖全部已纳入的 dao / service 实现类，并 SHALL 对任一反向依赖判为失败

### Requirement: 补齐层次声明 SHALL NOT 改变战斗行为

为 dao / service 层补齐层次声明 SHALL NOT 改变任何战斗语义、协议、数值、线程模型与类作用域，四个层次契约接口 SHALL 保持为空标记。

#### Scenario: 纯声明改动不改变行为

- **WHEN** 仅给一个 dao 层或 service 层类追加所属层次的声明
- **THEN** 该类的字段、方法签名、注解、作用域与运行期行为 SHALL 与改动前一致

#### Scenario: 契约接口仍为空标记

- **WHEN** 补齐声明后检查四个层次契约接口
- **THEN** 它们 SHALL 仍无任何方法声明与字段，且 SHALL NOT 提供跨战斗的全局实例查找能力

