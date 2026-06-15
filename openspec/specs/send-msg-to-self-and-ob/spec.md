## ADDED Requirements

### Requirement: 向自身+OB 发送消息
系统 SHALL 支持向自身玩家和 OB 观众发送消息：获取 OB 观众列表，如果自身用户 GUID 有效，则添加到列表，然后调用 `sendMsgToWatchers` 发送。

#### Scenario: 发送消息到自身+OB（自身用户有效）
- **WHEN** 调用 `BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)`，且 `selfUserGuid > 0`
- **THEN** 系统获取 OB 观众列表，将 `selfUserGuid` 添加到列表，调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)` 发送消息

#### Scenario: 发送消息到自身+OB（自身用户无效）
- **WHEN** 调用 `BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)`，且 `selfUserGuid <= 0`
- **THEN** 系统获取 OB 观众列表，不添加自身用户，调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)` 发送消息

#### Scenario: 获取 OB 观众列表失败
- **WHEN** 调用 `BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)`，且 `CssSightMgr.getWatchersBySightType(SightType.OB_ONLY)` 返回空列表
- **THEN** 系统不发送消息（或发送到空列表，由 `sendMsgToWatchers` 处理）

### Requirement: 获取指定类型观众列表
系统 SHALL 支持通过 `CssSightMgr.getWatchersBySightType(sightType)` 获取指定类型的观众列表。

#### Scenario: 获取 OB 观众列表
- **WHEN** 调用 `CssSightMgr.getWatchersBySightType(SightType.OB_ONLY)`
- **THEN** 系统返回 OB 观众 GUID 集合
