# battle-player-lookup-injection Specification

## Purpose

约定图内 service 与视野对象获取玩家查找能力的方式：SHALL 由构造参数声明所需的玩家查找能力窄接口，SHALL NOT 经战斗上下文的 getter 取得具体 registry 句柄后再调用其方法。

## Requirements

### Requirement: 图内 service SHALL 显式注入玩家查找能力，SHALL NOT 从战斗上下文取 registry 句柄
战斗级 service 与视野对象 SHALL 由构造参数声明所需的玩家查找能力窄接口，SHALL NOT 经战斗上下文的 getter 取得具体 registry 句柄后再调用其方法。

#### Scenario: service 构造时声明依赖
- **WHEN** 图内 service 需要「玩家到英雄映射」或旁观者判定
- **THEN** SHALL 使用构造注入的玩家查找能力窄接口
- **AND** SHALL NOT 在构造或方法体内调用战斗上下文的 registry getter

#### Scenario: 战斗上下文不暴露句柄
- **WHEN** 运行时对象经战斗上下文取用战斗能力
- **THEN** 该上下文 SHALL NOT 暴露返回具体 registry 的句柄方法
- **AND** 玩家查询 SHALL 经窄接口方法完成

#### Scenario: 视野对象解析观察者
- **WHEN** 视野对象需要解析观察者对应的英雄
- **THEN** SHALL 经注入的玩家查找能力完成
- **AND** SHALL NOT 依赖返回具体 registry 的 getter
