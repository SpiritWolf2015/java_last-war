# battle-id-watermark Specification

## Purpose
TBD - created by archiving change remove-dead-battle-id-generator. Update Purpose after archive.
## Requirements
### Requirement: battleId 的分配与水位抬升 SHALL 只由 CentralServer 负责
battleId SHALL 由 CentralServer 的全局发号器分配并下发给 SceneServer；SceneServer SHALL NOT 生成 battleId，也 SHALL NOT 维护任何 battleId 水位字段或计数器。

#### Scenario: SceneServer 不持有发号器
- **WHEN** 检查 SceneServer 的战斗管理类
- **THEN** SHALL NOT 存在 battleId 生成器、水位字段或自增计数器
- **AND** 收到的 battleId SHALL 视为由上游下发的权威值

#### Scenario: 建战不产生水位副作用
- **WHEN** SceneServer 收到建战请求
- **THEN** SHALL NOT 因为该请求修改任何 battleId 水位
- **AND** 重复建战被拒绝时 SHALL NOT 产生任何全局副作用

### Requirement: SceneServer 上报的最大 battleId SHALL 由现存战斗现算，不得来自缓存水位
SceneServer 向 CentralServer 上报当前最大 battleId 时，SHALL 基于现存战斗集合现算，SHALL NOT 读取任何缓存的水位字段。

#### Scenario: 上报时遍历现存战斗
- **WHEN** SceneServer 组装包含最大 battleId 的对账消息
- **THEN** 该值 SHALL 取自当前存在的战斗集合的最大值
- **AND** 没有战斗时 SHALL 使用约定的缺省值，SHALL NOT 依赖历史累计水位

### Requirement: 无读取点的静态字段 SHALL 被删除而不是保留
任何只被写入、从不被读取的静态字段 SHALL 被删除，SHALL NOT 以「将来可能用到」为由保留。

#### Scenario: 只写不读的字段被删除
- **WHEN** 某静态字段在 `src/main` 与 `src/test` 中均无任何读取点
- **THEN** 该字段及其写入语句 SHALL 一并删除
- **AND** 删除后 SHALL 通过全模块编译与测试确认无残留引用

