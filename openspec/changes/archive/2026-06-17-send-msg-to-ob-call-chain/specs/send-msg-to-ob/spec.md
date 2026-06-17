## Purpose

定义仅向 OB 观众（观战者）发送消息的路由能力，对齐 C++ `CSSBattle::SendMsgToOB` 的语义和行为。

## ADDED Requirements

### Requirement: 仅向 OB 观众发送消息

系统 SHALL 支持仅向 OB 观众发送消息（不发送给玩家本人或普通观众），对齐 C++ `SendMsgToOB`。

**与 `SendMsgToSelfAndOB` 的区别**：
- `SendMsgToSelfAndOB`：发送给"玩家本人 + OB 观众"
- `SendMsgToOB`：只发送给"OB 观众"

#### Scenario: 发送消息到 OB 观众

- **WHEN** 调用 `BattleSession.sendMsgToOB(msg, msgId)`
- **THEN** 系统获取 OB 观众列表，调用 `sendMsgToWatchers(msg, msgId, obWatchers, 0)` 发送消息
- **AND** 消息不会发送给普通观众或玩家本人

#### Scenario: 获取 OB 观众列表

- **WHEN** 调用 `SightSystem.getObWatchers()`
- **THEN** 系统从 `PlayerRegistry` 获取所有 OB 观众列表
- **AND** 返回 OB 观众 GUID 集合

#### Scenario: 无 OB 观众时发送消息

- **WHEN** 调用 `BattleSession.sendMsgToOB(msg, msgId)`，且 OB 观众列表为空
- **THEN** 系统不发送消息（或发送到空列表，由 `sendMsgToWatchers` 处理）

### Requirement: SendMsgToOB 调用链移植

系统 SHALL 在以下 C++ 调用点对应的 Java 业务逻辑中调用 `session.sendMsgToOB(msg, msgId)`：

1. **战斗结果通知**（C++ `PostMsgToGC_BattleResult` + `SyncMsgToGC` 重载版本）
   - 场景：战斗结束后，除了广播给所有 watcher，还需要单独通知 OB 观众
   - Java 实现：`BattleService.finishBattle()` 中调用 `session.sendMsgToOB(finish, msgId)`
2. **英雄选择阶段**（C++ `BroadMsgToGC_TrySelectHero`，当 `pcUser` 为 NULL 时）
   - 场景：英雄选择阶段，只通知 OB 观众
   - Java 实现：`BattleService.trySelectHero()` 中调用 `session.sendMsgToOB(msg, msgId)`
3. **通用同步消息**（C++ `SyncMsgToGC` 重载版本，带 `rcUserSightMap` 参数）
   - 场景：向指定用户集（视野内用户）发送消息后，额外通知 OB 观众
   - Java 实现：暂未实现（Java 侧无 `SyncMsgToGC` 对应实现）

#### Scenario: 战斗结果通知 OB 观众

- **GIVEN** 战斗结束，需要通知所有参与者
- **WHEN** `BattleService.finishBattle()` 被调用
- **THEN** 系统先通过 `broadcastToBattle()` 广播给所有战斗参与者
- **AND** 然后调用 `session.sendMsgToOB(msg, msgId)` 单独通知 OB 观众

#### Scenario: 英雄选择阶段通知 OB 观众

- **GIVEN** 英雄选择阶段
- **WHEN** `BattleService.trySelectHero()` 被调用
- **THEN** 系统先通过 `broadcastToBattle()` 广播给所有战斗参与者
- **AND** 然后调用 `session.sendMsgToOB(msg, msgId)` 只通知 OB 观众

#### Scenario: 无 OB 观众时不发送消息

- **GIVEN** 当前没有 OB 观众
- **WHEN** 调用 `session.sendMsgToOB(msg, msgId)`
- **THEN** 系统不发送任何消息（或发送到空列表）

#### Scenario: OB 观众收到消息，普通观众不收到

- **GIVEN** 有 OB 观众和普通观众
- **WHEN** 调用 `session.sendMsgToOB(msg, msgId)`
- **THEN** OB 观众收到消息
- **AND** 普通观众不收到消息
