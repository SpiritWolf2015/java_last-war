# battle-hero-intent-state Specification

## Purpose

约定玩家英雄意图状态（锁定目标、技能追击、按路径移动、自动攻击、站立攻击）的归属与线程约束：状态 SHALL 由战斗单位及其 AI 组件持有，读写 SHALL 保持在战斗 owner 线程上，SHALL NOT 由 battle 级 service 按玩家 guid 集中持有。

## Requirements

### Requirement: 玩家英雄意图状态 SHALL 归属到战斗单位与其 AI 组件，SHALL NOT 由 battle 级 service 按玩家 guid 集中持有

玩家英雄意图状态（锁定目标、技能追击、按路径移动、自动攻击、站立攻击）SHALL 作为战斗单位或其 AI 组件
的字段存在，随该单位的生命周期创建与销毁。battle 级 service SHALL NOT 再以玩家 guid 为 key 维护这类
状态的索引表。判定依据是状态归属：状态描述的是「某个单位当前想做什么」，属于单位；
只有描述「这场战斗整体」的数据才允许留在 battle 级。

#### Scenario: 单位持有的意图状态

- **WHEN** 某状态描述单个单位（英雄 / 小兵 / 野怪）当前的攻击、移动或技能意图
- **THEN** SHALL 作为该单位或其 AI 组件的字段存在
- **AND** SHALL NOT 出现在任何以玩家 guid 为 key 的 battle 级 Map 中

#### Scenario: 单位被移除

- **WHEN** 一个单位从战斗中移除
- **THEN** 该单位携带的意图状态 SHALL 随之不可达
- **AND** 其它单位中指向该单位的锁定目标 SHALL 被清理
- **AND** 清理 SHALL 在单位移除的同一时序点完成，行为与改造前一致

#### Scenario: 机器人 AI 读取意图状态

- **WHEN** 机器人 AI 行为树节点需要读取当前锁定目标 / 自动攻击 / 站立攻击 / 技能追击 / 按路径移动状态
- **THEN** SHALL 从当前单位或其 AI 组件直接读取
- **AND** SHALL NOT 经由 battle 根对象按玩家 guid 间接读取

### Requirement: 玩家意图状态的读写 SHALL 保持在战斗 owner 线程上

上述意图状态 SHALL 只被战斗 owner 线程读写；非 owner 线程的入口 SHALL 继续经由 battle 根对象的
线程门禁转发，门禁位置与转发时机 SHALL 保持不变。

#### Scenario: 非 owner 线程写入意图状态

- **WHEN** 网络线程收到改变玩家意图的消息
- **THEN** SHALL 经由 battle 根对象的门禁入队
- **AND** 实际写入 SHALL 在 owner 线程上执行
