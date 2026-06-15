## ADDED Requirements

### Requirement: 仅向 OB 发送消息
系统 SHALL 支持仅向 OB 观众发送消息：获取 OB 观众列表，然后调用 `sendMsgToWatchers` 发送。

#### Scenario: 发送消息到 OB
- **WHEN** 调用 `BattleSession.sendMsgToOB(msg, msgId)`
- **THEN** 系统获取 OB 观众列表，调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)` 发送消息

#### Scenario: 获取 OB 观众列表失败
- **WHEN** 调用 `BattleSession.sendMsgToOB(msg, msgId)`，且 `CssSightMgr.getWatchersBySightType(SightType.OB_ONLY)` 返回空列表
- **THEN** 系统不发送消息（或发送到空列表，由 `sendMsgToWatchers` 处理）

### Requirement: 向所有 watcher 广播消息（对齐 C++ SendMsgToAllWatcher 重载2）
系统 SHALL 支持向战斗中所有 watcher 广播消息（对齐 C++ `SendMsgToAllWatcher(sMsg, n32MsgID)` 重载2）。

#### Scenario: 广播消息到所有 watcher
- **WHEN** 调用 `BattleSession.sendMsgToAllWatcher(msg, msgId)`（重载2）
- **THEN** 系统获取所有 watcher 列表，调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)` 发送消息
