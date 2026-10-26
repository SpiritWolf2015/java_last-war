# send-msg-to-watchers-by-type Specification

## Purpose

约定按视野类型（`SightType`）发送消息的规则：ALL / SELF_AND_OB 调用 `sendMsgToWatchers` 发送，OB_ONLY 不发送（与 C++ 行为一致），并约束 `SightType` 枚举的取值。

## Requirements


### Requirement: 按视野类型发送消息
系统 SHALL 支持按视野类型（`SightType`）发送消息：当类型为 `ALL` 或 `SELF_AND_OB` 时，调用 `sendMsgToWatchers` 发送消息；当类型为 `OB_ONLY` 时，不发送消息（与 C++ 行为一致）。

#### Scenario: 按类型发送（ALL 类型）
- **WHEN** 调用 `BattleSession.sendMsgToWatchersByType(SightType.ALL, msg, msgId, watcherGuids, delayTime)`
- **THEN** 系统调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)` 发送消息

#### Scenario: 按类型发送（SELF_AND_OB 类型）
- **WHEN** 调用 `BattleSession.sendMsgToWatchersByType(SightType.SELF_AND_OB, msg, msgId, watcherGuids, delayTime)`
- **THEN** 系统调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)` 发送消息

#### Scenario: 按类型发送（OB_ONLY 类型）
- **WHEN** 调用 `BattleSession.sendMsgToWatchersByType(SightType.OB_ONLY, msg, msgId, watcherGuids, delayTime)`
- **THEN** 系统不发送消息（与 C++ `break` 行为一致）

#### Scenario: 按类型发送（无效类型）
- **WHEN** 调用 `BattleSession.sendMsgToWatchersByType` 时，类型为 `null` 或未知类型
- **THEN** 系统抛出 `IllegalArgumentException` 或不发送消息（需明确行为）

### Requirement: 视野类型枚举
系统 SHALL 定义 `SightType` 枚举，对齐 C++ `ESysSightType`。

#### Scenario: SightType 枚举值完整性
- **WHEN** 使用 `SightType` 枚举
- **THEN** 枚举包含以下值：
  - `ALL`（对应 C++ `eSightType_All`）
  - `SELF_AND_OB`（对应 C++ `eSightType_SelfAndOB`）
  - `OB_ONLY`（对应 C++ `eSightType_OB`）
