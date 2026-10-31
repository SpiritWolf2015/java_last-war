# scene-server-instance-routing Specification

## Purpose
TBD - created by archiving change align-cpp-ss-instance-routing. Update Purpose after archive.
## Requirements
### Requirement: 建战 SHALL 发到选定的那一台 SceneServer，且战斗归属与该选择一致
当存在多台 SceneServer 时，系统 SHALL 先选定一台承载战斗的 SceneServer，再把建战请求只发给该实例，并把该实例 ID 记为该战斗的归属。

#### Scenario: 按负载选择并定向下发
- **WHEN** 需要为一场新战斗下发建战请求，且有多台 SceneServer 已注册
- **THEN** SHALL 选定当前承载战斗数最少且连接可用的那一台
- **AND** 建战请求 SHALL 只发给该实例的连接
- **AND** 该战斗的归属 SHALL 记为被选中的实例

#### Scenario: 承载数相同时取先注册者
- **WHEN** 多台 SceneServer 的承载战斗数相同
- **THEN** 选择 SHALL 是确定的（取先注册者），SHALL NOT 依赖连接池顺序等偶然因素

### Requirement: 无可用 SceneServer 时建战 SHALL 显式失败
没有可用实例（未注册、连接不可用）时，系统 SHALL 判定建战失败并记录告警，SHALL NOT 把请求投给任意一台实例而掩盖归属错误。

#### Scenario: 无已注册实例时失败
- **WHEN** 没有任何 SceneServer 完成注册
- **THEN** 建战 SHALL 返回失败
- **AND** SHALL 记录可用于定位的 warn 日志

#### Scenario: 实例连接不可用时跳过该实例
- **WHEN** 某台 SceneServer 已注册但其连接不可用
- **THEN** 该实例 SHALL 被排除在候选之外
- **AND** 若因此无候选，建战 SHALL 返回失败

### Requirement: 实例承载战斗数 SHALL 随战斗创建与结束双向变化
实例上承载的战斗数 SHALL 在建战成功时增加，在战斗销毁或被判为孤儿清除时减少。

#### Scenario: 建战成功时计数增加
- **WHEN** 建战请求成功发给某台 SceneServer
- **THEN** 该实例的承载战斗数 SHALL 加一

#### Scenario: 战斗结束时计数减少
- **WHEN** 某场战斗被销毁或被对账判为孤儿清除
- **THEN** 其归属实例的承载战斗数 SHALL 减一
- **AND** 计数 SHALL NOT 变为负数

#### Scenario: 归属未知的战斗不影响计数
- **WHEN** 被销毁的战斗没有登记归属实例
- **THEN** SHALL NOT 修改任何实例的承载战斗数

### Requirement: 同一服务类型下的多实例 SHALL 可被枚举与定位
连接管理 SHALL 支持枚举同一服务类型的全部当前连接，并支持按实例标识定位到具体连接。

#### Scenario: 枚举同类连接
- **WHEN** 需要按实例选路
- **THEN** SHALL 能取得该服务类型下的全部当前连接
- **AND** 该枚举 SHALL NOT 影响现有的「取一条连接」行为

