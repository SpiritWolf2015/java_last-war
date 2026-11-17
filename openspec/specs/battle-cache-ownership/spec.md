# battle-cache-ownership Specification

## Purpose

约定战斗相关缓存按数据性质归属：静态地图数据在启动期预加载为不可变集合，
运行期路径缓存归每场战斗独占，二者均 SHALL NOT 依赖锁或并发容器。

## Requirements

### Requirement: 静态地图数据 SHALL 在启动期预加载并发布为不可变集合

地图静态阻挡、网格参数等与战斗无关的数据 SHALL 在进程启动阶段一次性加载完成并发布为不可变集合，
运行期 SHALL NOT 再按需写入该集合，也 SHALL NOT 用并发容器保护它。

#### Scenario: 启动期加载完成
- **WHEN** 进程全局线程完成启动装配，第一场战斗尚未创建
- **THEN** 全部地图数据 SHALL 已加载并以不可变集合发布
- **AND** 加载日志 SHALL 集中在启动阶段

#### Scenario: 运行期只读
- **WHEN** 任一场战斗在运行期按地图标识查询静态阻挡数据
- **THEN** SHALL 得到与启动时相同的不可变数据
- **AND** SHALL NOT 触发懒加载写入或缓存淘汰

#### Scenario: 地图数据缺失
- **WHEN** 某地图文件在启动期无法加载
- **THEN** SHALL 在启动阶段记录一次告警并采用默认空地图
- **AND** SHALL NOT 在运行期按地图标识重复写入缺失记录集合

### Requirement: 运行期路径缓存 SHALL 归每场战斗独占

由寻路结果构成的运行期缓存 SHALL 随每场战斗创建与销毁、只被该战斗 owner 线程访问，
跨战斗 SHALL NOT 共享同一份可变缓存实例。

#### Scenario: 缓存命中与写入都在 owner 线程
- **WHEN** 一场战斗寻路时查询或写入其路径缓存
- **THEN** 读写 SHALL 只发生在该战斗 owner 线程上
- **AND** 该缓存 SHALL NOT 需要锁或并发容器

#### Scenario: 两场战斗缓存互相隔离
- **WHEN** 同一进程内两场战斗各自寻路
- **THEN** SHALL 各自使用本场的缓存实例
- **AND** 一场的淘汰或写入 SHALL NOT 影响另一场

#### Scenario: 战斗结束回收
- **WHEN** 一场战斗结束
- **THEN** 其路径缓存 SHALL 随该战斗对象图一同回收
- **AND** SHALL NOT 残留在进程级结构中

### Requirement: 缓存归属变更后 SHALL NOT 保留共享结构专用同步原语

缓存改造完成后，为跨战斗共享可变缓存而引入的锁、并发容器与共享范围注释 SHALL 被移除，
SHALL NOT 以「共享范围」为由继续保留。

#### Scenario: 无残留锁
- **WHEN** 检查改造后的地图数据类与路径缓存类
- **THEN** SHALL NOT 存在为共享写入而加的同步块或并发集合
- **AND** 若仍有共享可变状态 SHALL 被登记为越界写入缺口
