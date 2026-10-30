# battle-unit-registration-conflict Specification

## Purpose

约定单位注册撞号（同一场战斗中已存在相同 objguid）时的处理语义，以及对各创建路径（静态建筑 / 兵线 /
野怪 / 祭坛兵 / 引导兵 / 英雄）在注册失败时应跳过哪些后续动作。

对齐 C++：`EnterBattle` 命中已存在 GUID 返回 `eEC_GameObjectAlreadyExist`（`SSBattle_Scene.cpp:36-41`），
`AddNPC` / `AddHero` 随后释放对象并返回 NULL（`SSBattle.cpp:1440-1446`、`1508-1514`），由调用方跳过
（兵线 `SSBattle_Func.cpp:132-139`、野怪 `SSBattle_Scene.cpp:295`、祭坛兵 `SSBattle_Scene.cpp:385-392`、
静态建筑 `SSBattle_Scene.cpp:29-31`）。

## ADDED Requirements

### Requirement: 撞号时 SHALL 拒绝注册，不得覆盖已有单位

向战斗世界注册单位时，若该 objguid 已被**另一个**单位占用，注册 SHALL 失败：已有单位 SHALL 保留在注册表内，
新单位 SHALL NOT 被写入；SHALL 记录 error 级别日志（对齐 C++ 的 `ELOG`）；注册方法 SHALL 返回 `false`。
若占用的就是同一个单位对象（重复注册），SHALL 视为幂等成功并返回 `true`，SHALL NOT 重复执行初始化动作。

#### Scenario: 撞号时保留原有单位

- **WHEN** 单位 A（objguid=1000）已注册，再注册单位 B（objguid=1000）
- **THEN** 注册 SHALL 返回 `false`
- **AND** 注册表按 objguid=1000 查到的 SHALL 仍是单位 A
- **AND** SHALL 记录一条 error 级别日志

#### Scenario: 同一对象重复注册视为成功

- **WHEN** 单位 A（objguid=1000）已注册，再次用同一个对象 A 注册
- **THEN** 注册 SHALL 返回 `true`
- **AND** 注册表内容 SHALL 不变
- **AND** SHALL NOT 重复调用 `initialize()` 或重新装配技能/状态管理器

### Requirement: 注册失败时 SHALL 只执行「创建成功才应执行」的动作之外的部分

各创建路径在注册失败时 SHALL 跳过后续动作，对齐 C++ 调用方的判空分支：静态建筑不加入基地集合且不作为可用建筑返回；
野怪 / 引导兵跳过后续装配；祭坛兵 SHALL NOT 发送出兵消息、SHALL NOT 更新祭坛状态、SHALL NOT 设置巡线路径；
英雄 SHALL NOT 绑定为玩家的可控英雄。

#### Scenario: 祭坛兵注册失败时不发消息也不巡线

- **WHEN** 祭坛兵创建后注册失败
- **THEN** SHALL NOT 发送祭坛出兵消息
- **AND** SHALL NOT 更新祭坛的出兵状态
- **AND** SHALL NOT 为该单位设置巡线路径

#### Scenario: 静态建筑注册失败不入基地集合

- **WHEN** 一个基地类静态建筑注册失败
- **THEN** 该建筑 SHALL NOT 出现在基地集合中
- **AND** 该路径 SHALL NOT 把它当作可返回的有效建筑

### Requirement: 兵线注册失败 SHALL 推进出兵 CD（刻意偏离 C++）

兵线小兵注册失败时，除跳过该次出兵外，SHALL 推进该兵线的下次出兵 CD（按既有规则
`max(everyTimeSpaceMillis, 1000)`），并记录原因明确的日志（按 pathId 节流）。
理由：C++ 的 `continue` 会跳过 `SetNPCNextBornCDMisec`（`SSBattle_Func.cpp:150/159/166`），
导致下一 tick 用同一个撞号 GUID 重复重试并刷屏日志。

#### Scenario: 兵线撞号后不会每 tick 重试

- **WHEN** 某条兵线的一次出兵因撞号注册失败
- **THEN** 该兵线的下次出兵时间 SHALL 被推进
- **AND** 在 CD 到期前 SHALL NOT 再次尝试出兵