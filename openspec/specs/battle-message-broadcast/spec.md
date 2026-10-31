# battle-message-broadcast Specification

## Purpose
TBD - created by archiving change remove-unused-message-broadcaster. Update Purpose after archive.
## Requirements
### Requirement: 战斗消息的广播 SHALL 由持有战斗状态的线程内联送出
战斗内广播（战斗内全员、指定玩家等）SHALL 在持有该战斗状态的业务线程上直接构造并送出，SHALL NOT 先入队再由其它线程异步消费。

#### Scenario: 状态切换时同线程下发
- **WHEN** 战斗状态发生变化并需要通知战斗内玩家
- **THEN** 广播 SHALL 在改变该状态的同一线程上内联送出
- **AND** SHALL NOT 经过任何中间队列或异步转发

#### Scenario: 广播失败不影响状态写入
- **WHEN** 广播送出过程中出现发送异常
- **THEN** 异常 SHALL 被记录并继续后续逻辑，SHALL NOT 回滚已写入的战斗状态
- **AND** SHALL NOT 因为广播异常中断战斗线程

### Requirement: 系统 SHALL NOT 维护独立的广播线程、广播队列与广播侧连接注册表
系统 SHALL NOT 为广播单独建立长生命周期线程、优先级队列或以玩家为键的连接注册表；广播目标所需的网络信息 SHALL 复用既有的用户网络信息映射。

#### Scenario: 不存在广播专用线程
- **WHEN** 检查 SceneServer 的线程清单
- **THEN** SHALL NOT 存在仅用于消费广播队列的线程
- **AND** SHALL NOT 存在无任何生产者、空转轮询的广播线程

#### Scenario: 广播目标由既有网络映射解析
- **WHEN** 需要向战斗内玩家下发消息
- **THEN** 目标网络信息 SHALL 取自既有的用户网络信息映射
- **AND** SHALL NOT 依赖广播组件自行维护的连接注册表

### Requirement: 无调用点的广播设施 SHALL 被删除而不是保留为备选实现
任何广播相关的类若在整个工程内没有任何生产调用点，SHALL 被删除，SHALL NOT 以「将来可能用到」为由保留，也不得保留为未接线的备选实现。

#### Scenario: 扫描确认零调用点后删除
- **WHEN** 某广播相关类及其依赖类确认在生产代码中零调用点
- **THEN** 该类及其仅被它引用的依赖类 SHALL 一并删除
- **AND** 删除后 SHALL 通过全模块编译与测试确认无残留引用

#### Scenario: 删除后不得遗留启动入口
- **WHEN** 删除了某个广播组件
- **THEN** 其注入点、生命周期钩子与配置 SHALL 一并删除
- **AND** SHALL NOT 留下指向不存在类型的引用

