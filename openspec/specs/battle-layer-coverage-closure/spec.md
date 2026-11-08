# battle-layer-coverage-closure Specification

## Purpose
战斗内四层契约的覆盖面闭环：全部战斗内实现类 SHALL 按职责归入 controller / service / dao / pojo 唯一一层并可被静态检查判定，接口与聚合契约提供方 SHALL 显式定稿而非静默排除，分批补齐声明 SHALL NOT 改变战斗行为。

## Requirements
### Requirement: 战斗内实现类的层次声明 SHALL 覆盖全部能力域

战斗内 controller / service / dao / pojo 四层契约的落地范围 SHALL 覆盖全部战斗内实现类，SHALL NOT 因类所属包不在初始消息链路或初始声明清单内而被排除，且每个实现类 SHALL 恰好声明一个层次契约。

#### Scenario: 既有实现类补齐层次声明

- **WHEN** 一次改动纳入某个尚未声明层次契约的战斗内实现类
- **THEN** 该类 SHALL 按其职责归入 controller / service / dao / pojo 之一，并声明且仅声明对应的层次契约

#### Scenario: 层次声明可被静态检查判定

- **WHEN** 四层契约静态检查运行
- **THEN** 它 SHALL 覆盖本轮纳入的全部实现类，并 SHALL 对多声明、零声明或层间反向依赖判为失败

### Requirement: 接口与聚合契约提供方 SHALL 显式定稿而非静默排除

不属于四层实现类的接口、装配元数据与聚合契约提供方 SHALL 在批次内显式登记归属结论，SHALL NOT 被静默排除，且该结论 SHALL 可被后续批次复核。

#### Scenario: 接口类不误纳入实现类清单

- **WHEN** 一个战斗内类型是接口而非实现类
- **THEN** 它 SHALL NOT 被当作实现类补声明，其层次归属 SHALL 在边界个案清单中登记并留待统一处理

#### Scenario: 边界个案有据可查

- **WHEN** 查阅本轮改动的边界个案记录
- **THEN** 每个未纳入类型 SHALL 有明确的排除理由与后续处理批次

### Requirement: 分批补齐层次声明 SHALL NOT 改变战斗行为

为战斗内实现类补齐层次声明 SHALL NOT 改变任何战斗语义、协议、数值、线程模型、类作用域与方法签名，四个层次契约接口 SHALL 保持为空标记，且每批 SHALL 独立通过定向与模块回归。

#### Scenario: 纯声明改动不改变行为

- **WHEN** 仅给一个战斗内实现类追加所属层次的声明
- **THEN** 该类的字段、方法签名、注解、作用域与运行期行为 SHALL 与改动前一致

#### Scenario: 逐批回归通过

- **WHEN** 一个批次完成
- **THEN** 该批次触达的定向测试与模块全量测试 SHALL 全部通过，且 SHALL 单独提交、change SHALL 保持活动

