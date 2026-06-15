## MODIFIED Requirements

### Requirement: 底层方法：BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)
向指定的 watcher 列表发送 protobuf 消息，支持延迟发送（对齐 C++ `SendMsgToWatchers`）。

**修改内容**：新增 `delayTime` 参数，支持延迟发送。

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `watcherGuids` | `Set<Long>` | 是 | watcher GUID 集合 |
| `delayTime` | `long` | 否 | 延迟时间（毫秒），0 表示立即发送 |

**处理逻辑：**
1. 参数校验：`msg == null` 或 `watcherGuids == null` → 返回
2. 如果 `delayTime > 0`：
   - 创建 `DelayedSendMsg` 对象（包含 `msgBytes`、`msgId`、`delayTime`、`beginSendTime`、`targetPlayerGuids`）
   - 加入延迟发送队列 `delayedSendMsgSet`
   - 返回
3. 否则（立即发送）：
   - 逐个调用 `BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())`

#### Scenario: 立即发送（delayTime <= 0）
- **WHEN** 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)`，且 `delayTime <= 0`
- **THEN** 系统立即将消息发送给所有目标 watcher

#### Scenario: 延迟发送（delayTime > 0）
- **WHEN** 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)`，且 `delayTime > 0`
- **THEN** 系统将消息封装为 `DelayedSendMsg` 对象，加入延迟发送队列，不立即发送

#### Scenario: 延迟发送队列处理
- **WHEN** 心跳处理时，延迟发送队列中有到期消息
- **THEN** 系统将到期消息发送给目标 watcher，并从队列中移除

### Requirement: BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId) 支持延迟发送
向能看见 `objGuid` 对应对象的所有 watcher 发送 protobuf 消息，支持延迟发送。

**修改内容**：新增 `delayTime` 参数，支持延迟发送。

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `objGuid` | `long` | 是 | 对象的 GUID（对应 C++ `pGU`） |
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID（对应 `n32MsgID`） |
| `delayTime` | `long` | 否 | 延迟时间（毫秒），0 表示立即发送 |

**处理逻辑：**
1. 参数校验：`objGuid <= 0` 或 `msg == null` → 返回
2. 获取能看见该对象的 watcher 集合：`cssSightMgr.getWatchersForObject(objGuid)`
3. 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)` 发送

#### Scenario: 立即发送（delayTime <= 0）
- **WHEN** 调用 `sendMsgToAllWatcher(objGuid, msg, msgId, delayTime)`，且 `delayTime <= 0`
- **THEN** 系统立即将消息发送给所有能看见该对象的 watcher

#### Scenario: 延迟发送（delayTime > 0）
- **WHEN** 调用 `sendMsgToAllWatcher(objGuid, msg, msgId, delayTime)`，且 `delayTime > 0`
- **THEN** 系统将消息封装为 `DelayedSendMsg` 对象，加入延迟发送队列，不立即发送

### Requirement: BattleSession.sendMsgToAllWatcher(msg, msgId) 支持延迟发送
向战斗中所有 watcher 广播 protobuf 消息，支持延迟发送。

**修改内容**：新增 `delayTime` 参数，支持延迟发送。

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `delayTime` | `long` | 否 | 延迟时间（毫秒），0 表示立即发送 |

**处理逻辑：**
1. 参数校验：`msg == null` → 返回
2. 获取所有 watcher 列表：`cssSightMgr.getAllWatchers()`
3. 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTime)` 发送

#### Scenario: 立即广播（delayTime <= 0）
- **WHEN** 调用 `sendMsgToAllWatcher(msg, msgId, delayTime)`，且 `delayTime <= 0`
- **THEN** 系统立即将消息广播给所有在线 player

#### Scenario: 延迟广播（delayTime > 0）
- **WHEN** 调用 `sendMsgToAllWatcher(msg, msgId, delayTime)`，且 `delayTime > 0`
- **THEN** 系统将消息封装为 `DelayedSendMsg` 对象，加入延迟发送队列，不立即发送
