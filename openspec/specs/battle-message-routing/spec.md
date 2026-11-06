# battle-message-routing Specification

## Purpose
每场战斗作用域内的网络消息路由契约。基于 Dagger `@BattleScope` 编译期 multibinding 注册表，按 (peer, msgId) 唯一归属分发；重复登记在编译期失败，未登记消息与归属歧义显式失败；处理器集合按战斗类型差异化，路由状态按战斗隔离。不改变既有消息处理语义与线格式。

## Requirements
### Requirement: 战斗内消息按来源命名空间与 msgId 唯一归属路由

每场战斗 SHALL 按「来源命名空间 + msgId」二元组把入站消息路由到唯一一个处理器，同一二元组不得存在多个处理器。

#### Scenario: 已登记消息被路由到唯一处理器

- **WHEN** 某场战斗收到一条已登记的客户端战斗消息
- **THEN** 该消息 SHALL 被交给该二元组唯一对应的处理器，且只交给这一个处理器

#### Scenario: 不同来源命名空间的同数值 msgId 互不覆盖

- **WHEN** 两个来源命名空间各自登记了数值相同的 msgId
- **THEN** 两者 SHALL 共存，各自按自身命名空间分发，互不覆盖

#### Scenario: 新增消息无需修改分发函数

- **WHEN** 新增一种战斗内消息并为其登记处理器
- **THEN** 该消息 SHALL 可被正常路由，且分发函数本身 SHALL NOT 因新增消息而改动

### Requirement: 未登记消息与重复登记 SHALL 显式失败

未登记的 msgId、以及同一「来源命名空间 + msgId」被重复登记时，系统 SHALL 明确报错并给出可定位信息，SHALL NOT 静默丢弃或静默覆盖。

#### Scenario: 未登记 msgId 不再被静默丢弃

- **WHEN** 某场战斗收到未登记的 msgId
- **THEN** 系统 SHALL 记录或抛出可定位的错误，信息至少包含战斗标识、来源命名空间与 msgId，且 SHALL NOT 仅以调试级日志静默忽略

#### Scenario: 同二元组重复登记在装配期失败

- **WHEN** 同一「来源命名空间 + msgId」被登记了两个处理器
- **THEN** 系统 SHALL 在装配期失败并指出冲突，SHALL NOT 在运行期静默覆盖先前登记

### Requirement: 路由状态按战斗隔离

每场战斗 SHALL 拥有独立的消息路由状态，跨战斗 SHALL NOT 共享处理器实例或其战斗级状态。

#### Scenario: 两场战斗的同一种消息互不干扰

- **WHEN** 两场不同战斗先后收到同一种已登记消息
- **THEN** 每条消息 SHALL 由各自战斗的路由状态处理，SHALL NOT 被投递到另一场战斗

#### Scenario: 战斗结束后路由状态随之回收

- **WHEN** 一场战斗结束并被回收
- **THEN** 该战斗持有的路由状态 SHALL 一并回收，SHALL NOT 被后续新建的战斗复用

### Requirement: 处理器集合 SHALL 按战斗类型差异化

不同战斗类型 SHALL 可以拥有不同的消息处理器集合；专属消息 SHALL 由该类型的处理器处理，未差异化的消息 SHALL 回落到通用处理器。

#### Scenario: 引导战专属消息命中引导战处理器

- **WHEN** 引导战收到一条已在该类型专属登记的 msgId
- **THEN** 该消息 SHALL 由引导战专属处理器处理，SHALL NOT 由通用表中同 msgId 的处理器处理

#### Scenario: 未差异化消息回落通用处理器

- **WHEN** 引导战收到一条未在其专属表中登记、但通用表已登记的 msgId
- **THEN** 该消息 SHALL 由通用表中对应 msgId 的处理器处理

### Requirement: 路由改造不改变既有消息处理行为

改造前后 SHALL 保持每一种战斗内消息的处理语义、回包内容、错误码与战斗数值一致。

#### Scenario: 已登记消息的语义回归

- **WHEN** 任一已登记消息经新路由处理
- **THEN** 其产生的战斗状态变化、对客户端的回包与错误码 SHALL 与改造前一致

#### Scenario: 协议与线格式不变

- **WHEN** 消息经新路由解析与分发
- **THEN** 客户端与服务器之间、服务器与服务器之间的线格式及 protobuf 解析方式 SHALL 保持不变
