# send-msg-to-watchers-delay Specification

## Purpose

约定 `sendMsgToWatchers` 的延迟发送能力：`delayTime > 0` 时封装为延迟消息入队、由心跳统一发送到期消息，`delayTime <= 0` 时立即发送；同时约定延迟消息的数据结构与队列管理。

## Requirements


### Requirement: 延迟发送消息
系统 SHALL 支持延迟发送消息：当 `delayTime > 0` 时，消息应延迟指定时间后再发送；当 `delayTime <= 0` 时，消息应立即发送。

#### Scenario: 延迟发送（delayTime > 0）
- **WHEN** 调用 `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)`，且 `delayTime > 0`
- **THEN** 系统将消息封装为 `DelayedSendMsg` 对象，加入延迟发送队列，不立即发送

#### Scenario: 立即发送（delayTime <= 0）
- **WHEN** 调用 `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)`，且 `delayTime <= 0`
- **THEN** 系统立即将消息发送给所有目标 watcher

#### Scenario: 心跳驱动延迟消息发送
- **WHEN** 心跳处理时，延迟发送队列中有到期消息（`beginSendTime + delayTime <= currentTime`）
- **THEN** 系统将到期消息发送给目标 watcher，并从队列中移除

#### Scenario: 延迟消息队列为空
- **WHEN** 心跳处理时，延迟发送队列为空
- **THEN** 系统不执行任何发送操作

#### Scenario: 延迟消息目标 watcher 已断线
- **WHEN** 延迟消息到期发送时，部分目标 watcher 已断线
- **THEN** 系统跳过已断线的 watcher，继续发送其他 watcher

### Requirement: 延迟消息数据结构
系统 SHALL 使用 `DelayedSendMsg` 数据结构存储延迟消息元数据。

#### Scenario: DelayedSendMsg 字段完整性
- **WHEN** 创建 `DelayedSendMsg` 对象
- **THEN** 对象包含以下字段：
  - `msgBytes`: `byte[]`（序列化后的消息）
  - `msgId`: `int`（消息 ID）
  - `delayTime`: `long`（延迟时间，毫秒）
  - `beginSendTime`: `long`（开始发送时间，心跳时间戳）
  - `targetPlayerGuids`: `Set<Long>`（目标玩家 GUID 集合）

### Requirement: 延迟消息队列管理
系统 SHALL 在 `BattleSession` 中维护延迟消息队列，并在战斗结束时清空队列。

#### Scenario: 战斗结束时清空延迟消息队列
- **WHEN** 战斗结束（`BattleSession` 关闭）
- **THEN** 系统清空延迟消息队列，不再发送队列中的消息

#### Scenario: 延迟消息队列大小限制
- **WHEN** 延迟消息队列大小超过最大限制（默认 1000）
- **THEN** 系统拒绝新的延迟消息，并记录警告日志
