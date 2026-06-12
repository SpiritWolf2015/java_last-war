# Spec: send-msg-to-all-watcher

> 对应 change：`send-msg-to-all-watcher`
> 创建时间：2026-06-12
> 目的：定义 `SendMsgToAllWatcher` 两个重载的功能、数据、测试规格

---

## 1. 功能规格

### 1.1 重载1：`sendMsgToAllWatcher(objGuid, msg, msgId)`

**功能描述：**
向能看见 `objGuid` 对应对象的所有 watcher 发送 protobuf 消息。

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

### 1.2 重载2：`sendMsgToAllWatcher(msg, msgId)`

**功能描述：**
向战斗中所有 watcher 广播 protobuf 消息。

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

### 1.3 底层方法：`sendMsgToWatchers(msg, msgId, watcherGuids)`

**功能描述：**
向指定的 watcher 列表发送 protobuf 消息（对齐 C++ `SendMsgToWatchers`）。

**输入：**
| 参数 | 类型 | 必填 | 说明 |
|--------|--------|------|------|
| `msg` | `Message` | 是 | protobuf 消息对象 |
| `msgId` | `int` | 是 | 消息 ID |
| `watcherGuids` | `Set<Long>` | 是 | watcher GUID 集合 |

**处理逻辑：**
1. 参数校验：`msg == null` 或 `watcherGuids == null` → 返回
2. 逐个调用 `BattleUnicastOutbound.sendToUser(watcherGuid, msgId, msg.toByteArray())`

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

### 3.2 集成测试（可选）

| ID | 测试场景 | 预期结果 |
|----|----------|----------|
| I1 | 对象进入战场 → `SyncState` → `sendMsgToAllWatcher(objGuid, ...)` | watcher 收到 `GOAppear` 消息 |
| I2 | 技能释放 → `NotifyEmitSkillToGC` → `sendMsgToAllWatcher(objGuid, ...)` | watcher 收到 `EmitSkill` 消息 |
| I3 | 祭坛 BUFF → `PostMsgToGC_NotifyAltarBSIco` → `sendMsgToAllWatcher(msg, ...)` | 所有 player 收到通知 |

---

## 4. 验收标准

- [ ] 两个 `sendMsgToAllWatcher` 重载方法签名正确，语义对齐 C++
- [ ] `sendMsgToWatchers` 底层方法可用
- [ ] 所有 C++ 调用点在 Java 侧都有对应实现
- [ ] 单元测试全部通过（10/10）
- [ ] 无 lint 错误
- [ ] 文档更新完成

---

## 5. 依赖与假设

| 依赖 | 状态 | 说明 |
|--------|--------|------|
| `CssSightMgr.getWatchersForObject()` | ✅ 已存在 | 需验证返回完整性 |
| `BattleUnicastOutbound.sendToUser()` | ✅ 已存在 | 无需修改 |
| `BattleOutbound.broadcast()` | ✅ 已存在 | 无需修改 |
| 延迟发送队列 | ❓ 待确认 | C++ 有，Java 侧目前未见使用 |

---

## 6. 开放问题

1. **Q1：重载2 是否应该包括 OB 观众？**
   - C++ `GetAllWatcher` 包括所有 watcher（包括 OB）
   - Java 侧 `BattleOutbound.broadcast()` 是否包括 OB 观众？需确认

2. **Q2：延迟发送是否需要实现？**
   - C++ `SendMsgToWatchers` 支持 `dealyTime > 0`
   - Java 侧目前未见使用场景，可 v1 不包含，留 TODO

3. **Q3：`SendMsgToSelfAndOB` 和 `SendMsgToOB` 是否在本 change 中一起处理？**
   - 建议：本 change 只处理 `SendMsgToAllWatcher` 两个重载
   - `SendMsgToSelfAndOB` 和 `SendMsgToOB` 可后续单独处理
