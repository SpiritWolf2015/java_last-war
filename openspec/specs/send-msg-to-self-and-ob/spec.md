## Purpose

定义向自身玩家和 OB 观众发送私有状态消息的调用链，对齐 C++ `CSSBattle::SendMsgToSelfAndOB` 的语义和行为。
## Requirements
### Requirement: 向自身+OB 发送消息

系统 SHALL 支持向自身玩家和 OB 观众发送消息（对齐 C++ `SendMsgToSelfAndOB`）。

**修改说明**：补充完整的调用链移植说明，明确哪些私有状态消息应该使用此方法。

#### Scenario: 发送英雄经验消息
- **WHEN** 英雄经验发生变化
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送经验消息，只发送给自身玩家和 OB 观众

#### Scenario: 发送怒气值消息
- **WHEN** 英雄怒气值发生变化
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送怒气值消息，只发送给自身玩家和 OB 观众

#### Scenario: 发送技能槽位信息
- **WHEN** 英雄技能槽位发生变化（升级、冷却等）
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送技能信息，只发送给自身玩家和 OB 观众

#### Scenario: 发送物品信息
- **WHEN** 英雄物品栏发生变化
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送物品信息，只发送给自身玩家和 OB 观众

#### Scenario: 发送复活相关消息
- **WHEN** 英雄死亡后需要通知复活时间
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送复活消息，只发送给自身玩家和 OB 观众

#### Scenario: 发送击杀NPC计数
- **WHEN** 英雄击杀NPC后需要更新计数
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送击杀计数消息，只发送给自身玩家和 OB 观众

#### Scenario: 发送个人CP变化
- **WHEN** 英雄个人CP发生变化
- **THEN** 系统调用 `sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 发送CP变化消息，只发送给自身玩家和 OB 观众

### Requirement: 获取指定类型观众列表
系统 SHALL 支持通过 `CssSightMgr.getWatchersBySightType(sightType)` 获取指定类型的观众列表。

#### Scenario: 获取 OB 观众列表
- **WHEN** 调用 `CssSightMgr.getWatchersBySightType(SightType.OB_ONLY)`
- **THEN** 系统返回 OB 观众 GUID 集合

