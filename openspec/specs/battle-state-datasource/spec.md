# battle-state-datasource Specification

## Purpose

约定单场战斗运行态的唯一数据源与变更入口收口行为：实体引用只由数据源持有、业务侧只持主键、写入经具名更新入口、读取只给只读视图，并保证跨战斗隔离与零额外加锁。

## Requirements

### Requirement: 每场战斗 SHALL 有唯一数据源持有全部实体引用

战斗内所有可跨 tick 存活、被多个业务模块共享的实体 SHALL 由该场战斗唯一的数据源以主键索引持有；业务侧 SHALL NOT 持有可变实体引用或可写容器视图，且 SHALL NOT 存在第二份同类状态容器。

#### Scenario: 可写容器视图不再外泄

- **WHEN** 业务模块请求全量单位集合或按主键取单位
- **THEN** 数据源 SHALL 只交出只读视图，且 SHALL NOT 交出可增删改的底层容器或实体状态写入能力

#### Scenario: 更新即时生效且无需写回

- **WHEN** 业务模块经具名更新入口修改某主键实体的状态后再次按同一主键读取
- **THEN** 读取 SHALL 立即反映新值，且 SHALL NOT 要求额外的保存或写回动作

### Requirement: 实体注册与注销 SHALL 以主键为唯一依据且战斗结束整表清空

数据源 SHALL 以主键注册与注销实体；主键已被另一实体占用时 SHALL 拒绝注册并保留既有实体；战斗结束 SHALL 清空该场全部实体，运行期 SHALL NOT 因容量或空闲时间淘汰实体。

#### Scenario: 主键撞号被拒绝

- **WHEN** 用一个已被其它实体占用的主键注册新实体
- **THEN** 注册 SHALL 失败、既有实体 SHALL 保持不变，且 SHALL NOT 被静默覆盖

#### Scenario: 长期未访问实体仍存活

- **WHEN** 某实体在整场战斗期间长时间未被访问且战斗仍在进行
- **THEN** 该实体 SHALL 仍可按原主键取回，SHALL NOT 因过期或容量策略消失

#### Scenario: 战斗结束整表清空

- **WHEN** 一场战斗结束并释放其运行态
- **THEN** 该场所有实体 SHALL 一并不可访问，且 SHALL NOT 影响其它进行中战斗的同主键实体

### Requirement: 状态变更 SHALL 经以主键定位的具名更新入口

所有实体状态变更 SHALL 经以主键定位目标、以具名更新函数表达变更的收口入口完成；业务侧 SHALL NOT 直接调用实体的状态写入方法；该入口 SHALL NOT 要求函数式参数或匿名类型。

#### Scenario: 具名更新后读取一致

- **WHEN** 业务模块以主键调用某个具名更新函数修改一组内聚字段
- **THEN** 只有该主键实体对应字段 SHALL 变化，其余字段与其它实体 SHALL 保持不变

#### Scenario: 业务侧直接写实体被阻断

- **WHEN** 业务层源码出现实体的状态写入方法调用
- **THEN** CI 静态形态门禁 SHALL 报该处违规并以非零码失败

### Requirement: 只读查询 SHALL 只暴露视图且跨战斗 SHALL 相互隔离

数据源 SHALL 只提供按主键查询与全量只读遍历；两场战斗 SHALL 允许使用相同主键值且互相不可见；SHALL NOT 提供按战斗标识反查其它战斗实例的入口。

#### Scenario: 两场战斗同主键互不干扰

- **WHEN** 两场进行中的战斗各自注册相同主键值的实体并分别更新
- **THEN** 各自读取 SHALL 只看到本场实体状态，另一场的更新 SHALL NOT 可见

#### Scenario: 无跨战斗反查入口

- **WHEN** 静态检查战斗内四层实现类
- **THEN** SHALL NOT 存在以战斗标识反查其它战斗实例或实体的方法、字段或静态结构

### Requirement: 数据源 SHALL 只在战斗 owner 线程访问且跨线程 SHALL 只传主键

数据源及其容器 SHALL 由该场战斗唯一 owner 虚拟线程串行读写，SHALL NOT 使用锁、volatile、原子类或并发容器；跨线程命令 SHALL 只携带主键，SHALL NOT 携带实体引用或容器视图。

#### Scenario: 跨线程命令只带主键

- **WHEN** 战斗外线程需要触发某个实体的状态变更
- **THEN** 它 SHALL 经命令通道投递含主键的具名命令，由 owner 线程消费后再解析实体；命令对象 SHALL NOT 持有实体引用

#### Scenario: 无额外同步原语

- **WHEN** 静态检查数据源与其实体表实现
- **THEN** SHALL NOT 出现锁、volatile、原子类或并发容器，且线程归属门禁 SHALL 保持绿灯
