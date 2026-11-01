# async-state-timeout-guard Specification

## Purpose
TBD - created by archiving change add-async-state-timeout-guard. Update Purpose after archive.
## Requirements
### Requirement: 玩家停留在「异步中」超过阈值时 SHALL 自动回滚并清理战斗
系统 SHALL 定期检查仍停留在「异步中」的战斗；超过阈值的，SHALL 把其玩家回滚到大厅并移除该战斗。

#### Scenario: 超过阈值被自动回滚
- **WHEN** 一场战斗的玩家停留在「异步中」的时间超过阈值
- **THEN** 该战斗内玩家的战斗类型与状态 SHALL 回到「空闲 / 空闲」且战斗 ID 被清零
- **AND** 该战斗 SHALL 从本进程战斗表中移除
- **AND** SHALL 记录可用于定位的 warn 日志（含战斗 ID 与停留时长）

#### Scenario: 未超过阈值时不动
- **WHEN** 一场战斗停留在「异步中」但未超过阈值
- **THEN** SHALL NOT 修改任何玩家状态
- **AND** SHALL NOT 移除该战斗

#### Scenario: 不处于异步态的战斗不受影响
- **WHEN** 一场战斗没有记录进入异步态的时刻
- **THEN** SHALL NOT 被超时兜底处理

### Requirement: 进入异步态 SHALL 记录时刻，且阈值 SHALL 可配置
系统 SHALL 在把玩家推进为「异步中」时记录该时刻，并 SHALL 支持通过配置项调整超时阈值。

#### Scenario: 推进时记录时刻
- **WHEN** 玩家被推进为「异步中」
- **THEN** 其所属战斗 SHALL 记录进入异步态的时刻

#### Scenario: 使用默认阈值
- **WHEN** 未配置超时阈值或配置值无效
- **THEN** SHALL 使用内置默认阈值

### Requirement: 定时兜底 SHALL 通过统一虚拟线程调度器执行
超时兜底的周期任务 SHALL 通过统一的虚拟线程调度器创建并带业务语义名称，SHALL NOT 直接创建线程。

#### Scenario: 复用既有调度器并随容器销毁
- **WHEN** 容器初始化战斗管理组件
- **THEN** 超时兜底任务 SHALL 注册到既有调度器
- **AND** 容器销毁时 SHALL 一并取消

