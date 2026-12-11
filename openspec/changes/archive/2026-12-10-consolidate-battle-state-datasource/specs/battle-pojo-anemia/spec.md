# Spec Delta

## MODIFIED Requirements

### Requirement: 业务逻辑 SHALL 迁入 service 层且行为不变

从 pojo 层迁出的业务逻辑 SHALL 由 service 层承接，调用方 SHALL 经 dao 层以主键定位的具名更新入口访问状态变更，且迁移前后运行期行为 SHALL 保持一致。

#### Scenario: 调用方经 service 访问状态变更

- **WHEN** 一个调用方需要变更 pojo 层对象持有的状态
- **THEN** 它 SHALL 经 service 调用以主键定位的 dao 具名更新入口，且 SHALL NOT 直接调用 pojo 上的业务方法或状态写入方法

#### Scenario: 迁移前后计数与联动结果一致

- **WHEN** 一组状态统计逻辑由 pojo 迁入 service、状态写入改经 dao 收口入口
- **THEN** 相同输入下统计结果与相关对象联动 SHALL 与迁移前一致

#### Scenario: service 经访问器操作状态

- **WHEN** service 承接原本长在 pojo 上的状态变更并经 dao 具名更新入口落状态
- **THEN** 该入口 SHALL 经对象的公开访问器读写状态，且 SHALL NOT 因此新增跨战斗的全局反查入口
