# Spec: send-msg-to-all-watcher

> 功能模块：战斗消息发送
> 最后更新：2026-06-12
> 目的：定义 `BattleSession.sendMsgToAllWatcher` 方法的功能、数据、测试规格

---

## 1. 功能规格

### 1.1 重载1：`BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId)`

**功能描述：**
向能看见 `objGuid` 对应对象的所有 watcher 发送 protobuf 消息。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `objGuid` | `long` | 是 | 对象的 GUID（对应 C++ `pGU`） |
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID（对应 `n32MsgID`） |

**处理逻辑：**
1. 参数校验：`objGuid <= 0` 或 `msg == null` → 返回
2. 获取能看见该对象的 watcher 集合：`cssSightMgr.getWatchersForObject(objGuid)`
3. 如果 watcher 集合为空 → 兜底：通过 `BattleOutbound.broadcast()` 全战斗广播
4. 否则 → 逐个调用 `BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())`

**输出：**
- 无返回值
- 副作用：向 watcher 发送网络消息

**异常行为：**
| 场景 | 行为 |
|--------|--------|
| `objGuid <= 0` | 静默返回，不发送 |
| `msg == null` | 静默返回，不发送 |
| `unicastOutbound == null` | 静默返回，不发送 |
| watcher 集合为空 | 兜底为全战斗广播 |
| 某 watcher 已断线 | 跳过该 watcher（不发送） |

### 1.2 重载2：`BattleSession.sendMsgToAllWatcher(msg, msgId)`

**功能描述：**
向战斗中所有 watcher 广播 protobuf 消息。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |

**处理逻辑：**
1. 参数校验：`msg == null` → 返回
2. 通过 `BattleOutbound.broadcast(battleId, msg, msgId)` 广播给战斗中所有 player

**输出：**
- 无返回值
- 副作用：向战斗中所有在线 player 发送网络消息

**异常行为：**
| 场景 | 行为 |
|--------|--------|
| `msg == null` | 静默返回，不发送 |
| `outbound == null` | 静默返回，不发送 |
| 战斗中没有在线 player | 静默返回，不发送 |

### 1.3 底层方法：`BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`

**功能描述：**
向指定的 watcher 列表发送 protobuf 消息（对齐 C++ `SendMsgToWatchers`），支持延迟发送。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `watcherGuids` | `Set<Long>` | 是 | watcher GUID 集合 |
| `delayTimeMs` | `long` | 否 | 延迟发送时间（毫秒），默认 0（立即发送） |

**处理逻辑：**
1. 参数校验：`msg == null` 或 `watcherGuids == null` → 返回
2. 如果 `delayTimeMs > 0`：创建 `DelayedSendMsg` 并加入延迟发送队列
3. 否则：逐个调用 `BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())`

**输出：**
- 无返回值
- 副作用：向 watcher 发送网络消息，或加入延迟发送队列

### 1.4 按类型发送方法：`BattleSession.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs)`

**功能描述：**
按 `SightMsgType` 类型发送消息（对齐 C++ `SendMsgToWatchersByType`）。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `sightType` | `SightMsgType` | 是 | 视野类型（`ALL`、`SELF_AND_OB`、`OB_ONLY`、`DEFAULT`） |
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `watcherGuids` | `Set<Long>` | 是 | watcher GUID 集合 |
| `delayTimeMs` | `long` | 否 | 延迟发送时间（毫秒），默认 0 |

**处理逻辑：**
1. 参数校验：`sightType == null` 或 `msg == null` 或 `watcherGuids == null` → 返回
2. 如果 `sightType` 为 `ALL` 或 `SELF_AND_OB` 或 `DEFAULT`：调用 `sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)`
3. 如果 `sightType` 为 `OB_ONLY`：不发送消息（与 C++ 行为一致）

### 1.5 自身+OB 发送方法：`BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)`

**功能描述：**
向自身玩家和 OB 观众发送消息（对齐 C++ `SendMsgToSelfAndOB`）。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `selfUserGuid` | `long` | 是 | 自身用户 GUID |

**处理逻辑：**
1. 参数校验：`msg == null` 或 `selfUserGuid <= 0` → 返回
2. 获取 OB 观众列表：`cssSightMgr.getObWatchers()`
3. 将 `selfUserGuid` 添加到观众列表
4. 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)`

### 1.6 OB-only 发送方法：`BattleSession.sendMsgToOB(msg, msgId)`

**功能描述：**
仅向 OB 观众发送消息（对齐 C++ `SendMsgToOB`）。

**所在文件：** `BattleSession.java`

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |

**处理逻辑：**
1. 参数校验：`msg == null` → 返回
2. 获取 OB 观众列表：`cssSightMgr.getObWatchers()`
3. 调用 `sendMsgToWatchers(msg, msgId, watcherGuids, 0)`

---

## 2. 数据规格

### 2.1 消息发送数据结构

| 字段 | 类型 | 说明 |
|--------|--------|------|
| `objGuid` | `long` | 对象 GUID，用于获取 watcher 集合 |
| `msg` | `com.google.protobuf.Message` | protobuf 消息，调用 `toByteArray()` 序列化 |
| `msgId` | `int` | 消息 ID，对应 `GSToGC.MsgID` 枚举值 |
| `watcherGuids` | `Set<Long>` | watcher GUID 集合，来自 `cssSightMgr.getWatchersForObject()` |

### 2.2 网络发送接口

| 接口 | 方法 | 说明 |
|--------|--------|------|
| `BattleUnicastOutbound` | `sendToUser(long playerGuid, int msgId, byte[] payload)` | 单播发送 |
| `BattleOutbound` | `broadcast(long battleId, Message msg, int msgId)` | 广播发送 |

---

## 3. 测试规格

### 3.1 单元测试：`SendMsgToAllWatcherCallTest.java`

**测试场景：**

| ID | 测试场景 | 预期结果 |
|----|----------|----------|
| 1 | 重载1：正常发送（objGuid 有效，watcher 集合非空） | 消息发送给所有 watcher |
| 2 | 重载1：`objGuid <= 0` | 静默返回，不发送 |
| 3 | 重载1：`msg == null` | 静默返回，不发送 |
| 4 | 重载1：watcher 集合为空 | 兜底为全战斗广播 |
| 5 | 重载1：unicastOutbound == null | 静默返回，不发送 |
| 6 | 重载2：正常广播 | 消息广播给所有在线 player |
| 7 | 重载2：`msg == null` | 静默返回，不发送 |
| 8 | 重载2：`outbound == null` | 静默返回，不发送 |
| 9 | `sendMsgToWatchers`：正常发送 | 消息发送给指定 watcher 列表 |
| 10 | `sendMsgToWatchers`：`watcherGuids == null` | 静默返回，不发送 |

**覆盖率目标：** > 80%

---

## 4. 依赖与假设

| 依赖 | 状态 | 说明 |
|--------|--------|------|
| `CssSightMgr.getWatchersForObject()` | ✅ 已存在 | 需验证返回完整性 |
| `BattleUnicastOutbound.sendToUser()` | ✅ 已存在 | 无需修改 |
| `BattleOutbound.broadcast()` | ✅ 已存在 | 无需修改 |
| 延迟发送队列 | ❓ 待确认 | C++ 有，Java 侧目前未见使用 |

---

## 5. 开放问题

1. **Q1：重载2 是否应该包括 OB 观众？**
   - C++ `GetAllWatcher` 包括所有 watcher（包括 OB）
   - Java 侧 `BattleOutbound.broadcast()` 是否包括 OB 观众？需确认

2. **Q2：延迟发送是否需要实现？**
   - C++ `SendMsgToWatchers` 支持 `dealyTime > 0`
   - Java 侧目前未见使用场景，可 v1 不包含，留 TODO

3. **Q3：`SendMsgToSelfAndOB` 和 `SendMsgToOB` 是否在本 spec 中一起处理？**
   - 建议：本 spec 只处理 `SendMsgToAllWatcher` 两个重载
   - `SendMsgToSelfAndOB` 和 `SendMsgToOB` 可后续单独处理
