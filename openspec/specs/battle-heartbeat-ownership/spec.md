# battle-heartbeat-ownership Specification

## Purpose

约定单场战斗的心跳、阶段推进、超时与终态判定由该战斗自身的 owner 线程驱动，
进程内 SHALL NOT 存在遍历全部战斗并改写其状态的独立心跳调度线程。

## Requirements

### Requirement: 每场战斗的心跳 SHALL 由其 owner 线程自带定时驱动

每场战斗的阶段推进、选人 / 选符文 / 加载超时判定与终态写入 SHALL 在该战斗的 owner 线程内执行，
SHALL NOT 由进程级调度线程遍历全部战斗后代为写入。

#### Scenario: owner 线程内推进阶段
- **WHEN** 一场战斗到达其阶段推进节拍
- **THEN** 阶段判定、状态切换与对外下发 SHALL 全部在该战斗 owner 线程内完成
- **AND** SHALL NOT 出现跨线程投递后再由别的线程改写阶段状态

#### Scenario: 无全局心跳调度线程
- **WHEN** 进程运行且存在多场战斗
- **THEN** SHALL NOT 存在一条遍历全部战斗并直接改写其状态的独立调度线程
- **AND** 各场战斗的心跳节拍 SHALL 相互独立

#### Scenario: 对齐 C++ 心跳节拍
- **WHEN** owner 线程的心跳节拍触发
- **THEN** 其间隔 SHALL 与 C++ 战斗逻辑线程的 100ms 心跳一致
- **AND** 该节拍 SHALL 由 owner 线程自身的循环累计，而非外部定时器投递

### Requirement: 超时结束的注册表清理 SHALL 回到全局线程

单场战斗在 owner 线程判定超时或结束后，终态写入 SHALL 留在该线程完成，
跨战斗的注册表清理 SHALL 以回调命令交给进程全局线程执行。

#### Scenario: 超时结束
- **WHEN** owner 线程判定某场战斗超过选人 / 选符文 / 加载时限
- **THEN** 终态与该战斗内状态 SHALL 在 owner 线程写入
- **AND** 该战斗标识 SHALL 作为回调命令投递给全局线程清理注册表

#### Scenario: 终态与清理由不同线程承担
- **WHEN** 一次结束流程同时产生终态写入与注册表清理
- **THEN** 两者 SHALL 分别落在 owner 线程与全局线程
- **AND** SHALL NOT 由同一条非 owner 线程一次性就地完成

### Requirement: 战斗内状态容器 SHALL NOT 因心跳路径保留并发实现

心跳与阶段推进路径上的战斗状态容器 SHALL 使用普通集合，
SHALL NOT 因为曾存在全局调度线程而保留并发容器、锁或可见性修饰。

#### Scenario: 移除同步补丁
- **WHEN** 某战斗状态容器此前为跨线程心跳写入而采用并发实现
- **THEN** 心跳内聚后 SHALL 改为普通集合
- **AND** SHALL NOT 以「可能有并发」为由保留该并发实现
