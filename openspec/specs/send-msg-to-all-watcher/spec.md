# send-msg-to-all-watcher Specification

> 本规范由 2026-06-12 的自定义格式文档（`# Spec: send-msg-to-all-watcher` + 功能规格表格）转写而来，
> 转写只改结构，行为约定以原表格为准。

## Purpose

约定 `BattleSession` 上战斗消息发送系列方法的行为契约：`sendMsgToAllWatcher` 的两个重载
（按对象可见关系单播 / 全战斗广播）、底层的 `sendMsgToWatchers`（含延迟发送）、
`sendMsgToWatchersByType`、`sendMsgToSelfAndOB`、`sendMsgToOB`，以及它们共用的序列化与 outbound 接口，
对齐 C++ `SendMsgToAllWatcher` / `SendMsgToWatchers` 系列函数。

## Requirements

### Requirement: 重载1 SHALL 向能看见 objGuid 的所有 watcher 单播消息

`sendMsgToAllWatcher(long objGuid, Message msg, int msgId)` SHALL 取
`cssSightMgr.getWatchersForObject(objGuid)` 得到的 watcher 集合，逐个调用
`BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())` 发送消息
（对齐 C++ `SendMsgToAllWatcher(pGU, msg, n32MsgID)`）。

#### Scenario: watcher 集合非空时逐个单播
- **WHEN** 调用 `sendMsgToAllWatcher(objGuid, msg, msgId)` 且 `objGuid > 0`、`msg != null`，watcher 集合非空
- **THEN** 系统 SHALL 向集合中每个 watcher 单播该消息
- **AND** SHALL NOT 走全战斗广播

#### Scenario: objGuid 非正时静默返回
- **WHEN** `objGuid <= 0`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: msg 为空时静默返回
- **WHEN** `msg == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: unicastOutbound 为空时静默返回
- **WHEN** `unicastOutbound == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: watcher 集合为空时兜底为全战斗广播
- **WHEN** 参数校验通过但 `getWatchersForObject(objGuid)` 返回空集合
- **THEN** 系统 SHALL 通过 `BattleOutbound.broadcast()` 改为全战斗广播
- **AND** SHALL NOT 因为没有 watcher 而丢弃该消息

#### Scenario: watcher 已断线时跳过
- **WHEN** watcher 集合中某个 watcher 已断线
- **THEN** 系统 SHALL 跳过该 watcher（不发送）
- **AND** SHALL 继续发送给其余 watcher

### Requirement: 重载2 SHALL 向战斗中所有 watcher 广播消息

`sendMsgToAllWatcher(Message msg, int msgId)` SHALL 通过
`BattleOutbound.broadcast(battleId, msg, msgId)` 向战斗中所有在线 player 广播该 protobuf 消息。

#### Scenario: 正常广播
- **WHEN** 调用 `sendMsgToAllWatcher(msg, msgId)` 且 `msg != null`、`outbound != null`
- **THEN** 系统 SHALL 向战斗中所有在线 player 广播该消息

#### Scenario: msg 为空时静默返回
- **WHEN** `msg == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: outbound 为空时静默返回
- **WHEN** `outbound == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: 战斗中没有在线 player 时静默返回
- **WHEN** 战斗中没有在线 player
- **THEN** 系统 SHALL 静默返回，不发送任何消息

### Requirement: sendMsgToWatchers SHALL 按 watcher 集合发送并支持延迟发送

`sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs)` SHALL 在
`delayTimeMs > 0` 时把消息封装为 `DelayedSendMsg` 加入延迟发送队列（不立即发送），
否则立即逐个调用 `BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())`
（对齐 C++ `SendMsgToWatchers`）。

#### Scenario: delayTimeMs 为 0 时立即逐个单播
- **WHEN** 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)` 且 `msg != null`、`watcherGuids != null`
- **THEN** 系统 SHALL 立即向每个 watcher 单播该消息

#### Scenario: delayTimeMs 大于 0 时入延迟队列
- **WHEN** `delayTimeMs > 0`
- **THEN** 系统 SHALL 创建 `DelayedSendMsg` 并加入延迟发送队列
- **AND** SHALL NOT 立即发送该消息

#### Scenario: msg 或 watcherGuids 为空时静默返回
- **WHEN** `msg == null` 或 `watcherGuids == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

### Requirement: sendMsgToWatchersByType SHALL 按视野消息类型决定是否发送

`sendMsgToWatchersByType(SightMsgType sightType, Message msg, int msgId, Set<Long> watcherGuids, long delayTimeMs)` SHALL 在 `sightType` 为 `ALL`、`SELF_AND_OB` 或 `DEFAULT` 时调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`，在 `sightType` 为 `OB_ONLY` 时不发送（对齐 C++ `SendMsgToWatchersByType`）。

#### Scenario: ALL 类型发送
- **WHEN** `sightType == ALL`
- **THEN** 系统 SHALL 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`

#### Scenario: SELF_AND_OB 类型发送
- **WHEN** `sightType == SELF_AND_OB`
- **THEN** 系统 SHALL 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`

#### Scenario: DEFAULT 类型发送
- **WHEN** `sightType == DEFAULT`
- **THEN** 系统 SHALL 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`

#### Scenario: OB_ONLY 类型不发送
- **WHEN** `sightType == OB_ONLY`
- **THEN** 系统 SHALL 不发送任何消息（与 C++ 行为一致）

#### Scenario: 必填参数为空时静默返回
- **WHEN** `sightType == null` 或 `msg == null` 或 `watcherGuids == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

### Requirement: sendMsgToSelfAndOB SHALL 向自身玩家与 OB 观众发送

`sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid)` SHALL 取
`cssSightMgr.getObWatchers()` 的 OB 观众列表，加入 `selfUserGuid` 后调用
`sendMsgToWatchers(msg, msgId, watcherGuids, 0)`（对齐 C++ `SendMsgToSelfAndOB`）。

#### Scenario: 正常发送给自身与 OB
- **WHEN** `msg != null` 且 `selfUserGuid > 0`
- **THEN** 系统 SHALL 把 `selfUserGuid` 加入 OB 观众列表
- **AND** SHALL 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)`

#### Scenario: msg 为空时静默返回
- **WHEN** `msg == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

#### Scenario: selfUserGuid 非正时静默返回
- **WHEN** `selfUserGuid <= 0`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

### Requirement: sendMsgToOB SHALL 仅向 OB 观众发送

`sendMsgToOB(Message msg, int msgId)` SHALL 取 `cssSightMgr.getObWatchers()` 的 OB 观众列表，
调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)`（对齐 C++ `SendMsgToOB`）。

#### Scenario: 正常发送给 OB 观众
- **WHEN** 调用 `sendMsgToOB(msg, msgId)` 且 `msg != null`
- **THEN** 系统 SHALL 向 OB 观众列表中的每个 watcher 发送消息

#### Scenario: msg 为空时静默返回
- **WHEN** `msg == null`
- **THEN** 系统 SHALL 静默返回，不发送任何消息

### Requirement: 消息发送 SHALL 使用统一的序列化与 outbound 接口

消息发送 SHALL 用 `msg.toByteArray()` 序列化 protobuf 消息，`msgId` SHALL 取 `GSToGC.MsgID` 枚举值，
watcher 集合 SHALL 来自 `cssSightMgr.getWatchersForObject()`；单播 SHALL 走
`BattleUnicastOutbound.sendToUser(long playerGuid, int msgId, byte[] payload)`，
广播 SHALL 走 `BattleOutbound.broadcast(long battleId, Message msg, int msgId)`。

#### Scenario: 单播走 BattleUnicastOutbound
- **WHEN** 需要向指定 watcher 发送消息
- **THEN** 系统 SHALL 调用 `BattleUnicastOutbound.sendToUser(playerGuid, msgId, payload)`

#### Scenario: 广播走 BattleOutbound
- **WHEN** 需要向整场战斗发送消息
- **THEN** 系统 SHALL 调用 `BattleOutbound.broadcast(battleId, msg, msgId)`

## 开放问题（原文档遗留，非规范性）

1. **重载2 是否包含 OB 观众**：C++ `GetAllWatcher` 包含 OB，Java `BattleOutbound.broadcast()` 是否包含 OB 待确认。
2. **延迟发送是否有实际使用场景**：C++ `SendMsgToWatchers` 支持 `dealyTime > 0`，Java 侧原文档记为「未见使用」。
3. **`sendMsgToSelfAndOB` / `sendMsgToOB` 的归属**：原文档建议本 spec 只管 `SendMsgToAllWatcher` 两个重载，
   另两个后续单独处理；本次转写按原表格内容一并保留在本 spec 中。
