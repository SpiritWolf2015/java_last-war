## Why

Java 侧目前缺少 `SendMsgToWatchers` 的延迟发送功能，以及 `SendMsgToWatchersByType`、`SendMsgToSelfAndOB`、`SendMsgToOB` 等配套函数。这些函数是 C++ 视野广播系统的核心组成部分，用于支持按类型发送消息、延迟发送消息、向自身+OB发送消息、仅向OB发送消息等场景。为了实现 C++ 到 Java 的完整迁移，需要移植这些函数及调用链。

## What Changes

- **新增**：`BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)` 重载方法，支持延迟发送（对齐 C++ `SendMsgToWatchers` 的 `dealyTime > 0` 分支）
- **新增**：`BattleSession.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTime)` 方法（对齐 C++ `CSSGameUnit::SendMsgToWatchersByType`）
- **新增**：`BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 方法（对齐 C++ `SendMsgToSelfAndOB`）
- **新增**：`BattleSession.sendMsgToOB(msg, msgId)` 方法（对齐 C++ `SendMsgToOB`）
- **修改**：更新 `BattleNotifyService`、`MovementSyncSystem`、`ActionStateSyncSystem` 等业务系统，使用新的消息发送方法
- **新增**：延迟发送队列管理，在 `BattleSession` 中维护延迟消息集合，由心跳统一发送到期消息

## Capabilities

### New Capabilities
- `send-msg-to-watchers-delay`: 延迟发送功能，支持 `delayTime > 0` 的消息延迟发送
- `send-msg-to-watchers-by-type`: 按视野类型发送消息的功能
- `send-msg-to-self-and-ob`: 向自身+OB发送消息的功能
- `send-msg-to-ob`: 仅向OB发送消息的功能

### Modified Capabilities
- `send-msg-to-all-watcher`: 修改需求，增加延迟发送支持和按类型发送支持

## Impact

- **核心系统**：`BattleSession`（新增方法、延迟发送队列）
- **业务系统**：`BattleNotifyService`、`MovementSyncSystem`、`ActionStateSyncSystem`、`SightSystem`
- **视野系统**：`CssSightMgr`（可能需要新增 `getWatchersBySightType` 方法）
- **网络层**：`BattleUnicastOutbound`、`BattleOutbound`
- **单元测试**：需要新增延迟发送、按类型发送等测试场景
