# battle-entity-view-contract Specification

## Purpose

约定能进入战斗数据源的实体身份契约与按能力域分组的只读视图边界：实体以主键标识、视图只暴露读取、视图不是拷贝、实体之间只以主键互相引用。

## Requirements

### Requirement: 进入数据源的实体 SHALL 声明身份契约且由 Lombok 生成主键访问器

可进入数据源的类 SHALL 声明实体身份角色接口并提供由 Lombok 生成的主键访问器，SHALL NOT 因此新增任何手写方法；值对象、枚举与一次性结果载体 SHALL NOT 进入数据源。

#### Scenario: 实体以 Lombok 访问器满足身份契约

- **WHEN** 一个实体类声明实体身份角色接口且主键字段由 Lombok 生成访问器
- **THEN** POJO 零手写方法门禁 SHALL 放行，且数据源 SHALL 可按其主键注册与查询

#### Scenario: 值载体被排除

- **WHEN** 坐标、向量、枚举或一次性结果类型尝试作为实体注册
- **THEN** 类型检查 SHALL 拒绝，且它们 SHALL NOT 出现在任何实体表中

### Requirement: 只读视图 SHALL 按能力域拆分为多个窄接口

业务侧可见的读取能力 SHALL 按内聚能力域拆分为多个只读视图接口；单个视图 SHALL NOT 承载实体的全部字段访问器，且 SHALL NOT 暴露任何状态写入方法。

#### Scenario: 单一万能视图被阻断

- **WHEN** 试图用一个接口暴露实体全部字段访问器
- **THEN** 接口精简约束 SHALL 判其不合规并要求按能力域拆分

#### Scenario: 视图无写入能力

- **WHEN** 业务侧持有一个只读视图接口
- **THEN** 编译期 SHALL NOT 可见该实体的状态写入方法，写入 SHALL 只能经以主键定位的具名更新入口

### Requirement: 只读视图 SHALL 是接口视图而非快照拷贝

从数据源取回的视图 SHALL 与底层实体为同一实例的不同接口视图，SHALL NOT 为序列化或字段拷贝；已持有的视图在实体更新后 SHALL 立即反映新值。

#### Scenario: 视图不是拷贝

- **WHEN** 同一主键先后两次取回只读视图
- **THEN** 两次取回 SHALL 指向同一底层实体，SHALL NOT 产生两份独立状态

#### Scenario: 更新后旧视图立即可见

- **WHEN** 业务侧先取回只读视图，随后另一处经具名更新入口修改该实体
- **THEN** 先前取回的视图读取 SHALL 立即得到新值，SHALL NOT 需要重新取回

### Requirement: 实体之间 SHALL NOT 以对象类型互相引用

实体类的字段 SHALL NOT 以其它实体类为类型；跨实体引用 SHALL 只存主键，取值时经数据源按主键解析；实体被注销后 SHALL NOT 残留可被业务侧持有的悬垂对象引用。

#### Scenario: 实体对象引用字段被拦截

- **WHEN** 一个实体类声明以另一实体类型为类型的字段
- **THEN** 卫生门禁 SHALL 报该字段违规并以非零码失败

#### Scenario: 改为主键后恢复合规

- **WHEN** 该字段改为基本类型主键并由业务侧经数据源解析
- **THEN** 门禁 SHALL 恢复绿灯，且被注销实体 SHALL NOT 再被业务侧直接持有
