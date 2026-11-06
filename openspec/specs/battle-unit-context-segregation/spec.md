# battle-unit-context-segregation Specification

## Purpose

约定战斗上下文契约的分组方式：契约 SHALL 按能力域分组为窄接口，调用方 SHALL 只依赖其实际使用的方法组，聚合契约 SHALL NOT 重复声明已由继承契约提供的方法。

## Requirements

### Requirement: 战斗上下文契约 SHALL 按能力域分组，SHALL NOT 重复声明继承契约的方法
运行时对象与战斗级 service 依赖的战斗上下文契约 SHALL 被分组为按能力域划分的窄接口，调用方 SHALL 只依赖其实际使用的方法组；聚合契约 SHALL NOT 重复声明已由继承契约提供的方法。

#### Scenario: 调用方依赖能力域窄接口
- **WHEN** 一个运行时对象或战斗级 service 需要战斗上下文能力
- **THEN** 其字段与构造参数 SHALL 声明为对应的能力域窄接口
- **AND** SHALL NOT 声明为聚合全部能力的宽契约，除非确实需要全部能力组

#### Scenario: 聚合契约无重复声明
- **WHEN** 聚合契约继承若干能力域契约
- **THEN** 它 SHALL NOT 再次声明这些契约里已存在的方法
- **AND** SHALL NOT 暴露返回具体 registry 的句柄方法

#### Scenario: 分组切换不改变战斗行为
- **WHEN** 调用方由宽契约切换到能力域窄接口
- **THEN** 战斗行为、协议与数值 SHALL 与切换前一致
- **AND** SHALL NOT 引入新的进程级单例或全局反查表
