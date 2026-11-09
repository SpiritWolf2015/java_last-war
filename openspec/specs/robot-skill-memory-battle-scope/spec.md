# robot-skill-memory-battle-scope Specification

## Purpose
约束机器人行为树运行时状态的归属与生命周期：状态 SHALL 由本场战斗的对象图持有、随战斗创建与释放，节点经本场注入的窄接口访问，SHALL NOT 由进程级静态容器按对象标识反查，也 SHALL NOT 为兼容保留静态过渡桥接。

## Requirements
### Requirement: 机器人行为树运行时状态 SHALL 按战斗隔离
机器人行为树节点间的运行时状态 SHALL 由本场战斗的对象图持有并按构造注入访问，SHALL NOT 由进程级静态容器按对象标识反查。

#### Scenario: 状态随战斗创建与销毁
- **WHEN** 一场战斗创建或结束
- **THEN** 该场战斗的机器人行为树运行时状态 SHALL 随之创建与释放
- **AND** SHALL NOT 残留到其它战斗

#### Scenario: 不提供跨战斗反查入口
- **WHEN** 机器人行为树节点需要读写运行时状态
- **THEN** SHALL 经本场对象图注入的依赖访问，SHALL NOT 调用静态按标识反查方法
- **AND** SHALL NOT 为兼容保留静态过渡桥接

#### Scenario: 修复后登记移除
- **WHEN** 进程级静态容器被移除
- **THEN** 四层契约测试的已知缺口登记 SHALL 同步移除
- **AND** SHALL NOT 保留失效登记项

