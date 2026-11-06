# battle-context-residual-refinement Specification

## Purpose

战斗上下文契约按能力域收窄后的残留治理：跨组调用方 SHALL 以多个窄接口分别声明依赖、SHALL NOT 依赖聚合契约；上下文契约 SHALL NOT 暴露零调用方法；消息入站边界 SHALL 独立为能力域窄接口。

## Requirements

### Requirement: 跨组调用方 SHALL 按所需窄接口拆分依赖，SHALL NOT 依赖聚合契约
需要多个能力域的调用方 SHALL 以多个窄接口字段或构造参数分别声明依赖，SHALL NOT 以聚合契约作为字段 / 参数类型来一次性取得全部能力。

#### Scenario: 跨组调用方声明依赖
- **WHEN** 一个调用方需要两个及以上能力域的方法
- **THEN** 它 SHALL 为每个所需能力域声明独立的窄接口字段 / 构造参数
- **AND** 各字段 SHALL 由装配层注入同一战斗根对象实例

#### Scenario: 聚合契约仅作类型视图
- **WHEN** 某处必须表达「全部能力」的类型视图（如运行时对象的 getSession 返回类型）
- **THEN** 该处 SHALL 使用聚合契约，且契约自身 SHALL NOT 声明任何方法
- **AND** 消费方 SHALL NOT 借该视图绕过窄接口依赖

### Requirement: 战斗上下文契约 SHALL NOT 暴露零调用方法
能力域窄接口 SHALL 只声明有实际调用点的方法；经全库（含测试、全限定名、反射）复核确认零调用的方法 SHALL 从契约与实现中移除。

#### Scenario: 清理零调用方法
- **WHEN** 某方法在生产代码与测试中均无调用点
- **THEN** 它 SHALL 从窄接口声明与实现类移除
- **AND** 相关测试断言 SHALL 同步调整为断言其余有效能力

#### Scenario: 有依赖时不静默删除
- **WHEN** 复核发现某方法存在测试或反射依赖
- **THEN** 它 SHALL 保留，且 SHALL 在设计文档中写明保留理由

### Requirement: 消息入站边界 SHALL 独立为能力域窄接口
入站消息提交能力 SHALL 由独立窄接口承载，SHALL NOT 与身份 / ID 能力混在同一接口；聚合契约 SHALL 经 extends 暴露该接口。

#### Scenario: 消息边界接口可用
- **WHEN** 调用方需要提交入站消息
- **THEN** 它 SHALL 依赖消息边界窄接口
- **AND** 该接口 SHALL NOT 同时声明身份 / ID / 随机 / 时间类方法

#### Scenario: 分组切换不改变战斗行为
- **WHEN** 消息提交能力由身份接口迁移到独立接口
- **THEN** 战斗行为、协议与数值 SHALL 与迁移前一致
- **AND** 契约测试 SHALL 锁定聚合契约继承的全部窄接口
