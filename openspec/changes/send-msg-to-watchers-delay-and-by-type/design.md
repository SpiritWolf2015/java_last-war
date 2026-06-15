## Context

Java 侧目前缺少 C++ `CSSBattle::SendMsgToWatchers` 的延迟发送功能（`dealyTime > 0` 分支），以及 `SendMsgToWatchersByType`、`SendMsgToSelfAndOB`、`SendMsgToOB` 等配套函数。这些函数是 C++ 视野广播系统的核心组成部分，用于支持：
1. **延迟发送**：某些消息需要在对象消失后延迟一段时间再发送（例如死亡消失消息延迟 3000ms 发送，避免客户端立即移除对象）
2. **按类型发送**：根据视野类型（`ESysSightType`）决定发送范围
3. **自身+OB 发送**：向自身玩家和 OB 观众发送消息
4. **仅 OB 发送**：仅向 OB 观众发送消息

目前 Java 侧已在 `SightSystem` 中创建了 `sendMsgToAllWatcher` 两个重载和 `sendMsgToWatchers` 基本方法，但未实现延迟发送，也缺少按类型发送等配套方法。

**重要设计约束**：`BattleSession` 是门面类（Facade），只保留线程边界 facade、系统装配和对外 API 委托，不承载任何业务实现。所有消息发送逻辑应放在 `SightSystem` 中。

## Goals / Non-Goals

**Goals:**

1. 实现延迟发送功能：在 `SightSystem` 中新增延迟消息队列，由 `SightSystem.tick` 驱动发送到期消息
2. 移植 `SendMsgToWatchersByType` 函数：新增 `SightSystem.sendMsgToWatchersByType` 方法
3. 移植 `SendMsgToSelfAndOB` 函数：新增 `SightSystem.sendMsgToSelfAndOB` 方法
4. 移植 `SendMsgToOB` 函数：新增 `SightSystem.sendMsgToOB` 方法
5. 更新 `BattleSession` 的委托方法：新增对应的委托方法
6. 更新业务系统调用点：将 C++ 调用点对齐到 Java 侧新方法

**Non-Goals:**

1. 不涉及网络层修改（`BattleUnicastOutbound`、`BattleOutbound` 无需修改）
2. 不涉及视野系统底层修改（`CssSightMgr` 需新增 `getObWatchers` 方法，但不修改现有逻辑）
3. 不修改 protobuf 消息定义
4. 延迟发送队列不考虑持久化（战斗结束即丢弃）

## Decisions

### 决策1：延迟消息数据结构

**选择**：在 `SightSystem` 中定义 `DelayedSendMsg` 内部类，存储延迟消息元数据。

**理由**：
- C++ 使用 `DealySendMsg` 结构体存储延迟消息（消息内容、目标用户、延迟时间、开始发送时间）
- Java 侧需要类似的数据结构，但使用 `byte[]` 存储序列化后的消息（而非 C++ 的 `std::string`）
- 使用 `Set<Long>` 存储目标玩家 GUID（而非 C++ 的 `std::vector<CSSUserNetInfo*>`），因为 Java 侧通过 `playerGuid` 获取 `BattleUnicastOutbound`

**数据结构**：
```java
// 在 SightSystem 中定义
private static final class DelayedSendMsg implements Comparable<DelayedSendMsg> {
    final byte[] msgBytes;          // 序列化后的消息
    final int msgId;                // 消息 ID
    final long delayTimeMs;         // 延迟时间（毫秒）
    final long submitTimeMs;        // 提交时间（System.currentTimeMillis()）
    final Set<Long> targetPlayerGuids; // 目标玩家 GUID 集合
    
    DelayedSendMsg(byte[] msgBytes, int msgId, long delayTimeMs, Set<Long> targetPlayerGuids) {
        this.msgBytes = msgBytes;
        this.msgId = msgId;
        this.delayTimeMs = delayTimeMs;
        this.submitTimeMs = System.currentTimeMillis();
        this.targetPlayerGuids = targetPlayerGuids;
    }
    
    // 按到期时间排序（早到期的排在前面）
    @Override
    public int compareTo(DelayedSendMsg other) {
        long myReadyTime = this.submitTimeMs + this.delayTimeMs;
        long otherReadyTime = other.submitTimeMs + other.delayTimeMs;
        return Long.compare(myReadyTime, otherReadyTime);
    }
    
    boolean isReady(long currentTimeMs) {
        return currentTimeMs >= submitTimeMs + delayTimeMs;
    }
}
```

### 决策2：延迟消息队列管理

**选择**：在 `SightSystem` 中使用 `PriorityQueue<DelayedSendMsg>` 存储延迟消息，由 `SightSystem.tick` 驱动发送到期消息。

**理由**：
- C++ 使用 `std::set<DealySendMsg*>` 存储延迟消息，但在 `OnHeartBeat` 中线性扫描所有消息（O(n)）
- Java 侧使用 `PriorityQueue` 可以按到期时间排序，只处理到期消息（O(k log n)，k 为到期消息数）
- `PriorityQueue` 的 `peek()` 方法可以快速查看最早到期的消息，如果没到期则后续消息都未到期
- 由于是单线程执行，不需要使用并发数据结构

**实现方案**：
1. 在 `SightSystem` 中新增字段：
   ```java
   private final PriorityQueue<DelayedSendMsg> delayedSendMsgQueue = new PriorityQueue<>();
   ```
2. 在 `sendMsgToWatchers` 方法中，如果 `delayTimeMs > 0`，创建 `DelayedSendMsg` 并加入优先队列
3. 在 `SightSystem.tick` 方法中，调用 `processDelayedMessages(nowMillis)` 处理到期消息
4. 在 `SightSystem` 中新增 `processDelayedMessages(long nowMillis)` 方法：
   ```java
   private void processDelayedMessages(long nowMillis) {
       while (!delayedSendMsgQueue.isEmpty()) {
           DelayedSendMsg msg = delayedSendMsgQueue.peek();
           if (msg.isReady(nowMillis)) {
               delayedSendMsgQueue.poll();  // 移除并发送
               // 发送消息给目标玩家
               for (Long watcherGuid : msg.targetPlayerGuids) {
                   session.getBattleUnicastOutboundInternal().sendToUser(
                       watcherGuid, msg.msgId, msg.msgBytes
                   );
               }
           } else {
               break;  // 后续消息都未到期
           }
       }
   }
   ```

### 决策3：心跳集成点

**选择**：在 `SightSystem.tick` 中调用 `processDelayedMessages`。

**理由**：
- `SightSystem.tick` 已经在心跳处理链中（通过 `BattleSightTickSystem` 调用）
- 延迟消息发送应与视野更新在同一心跳中处理
- 不需要修改 `BattleSession` 或 `BattleService` 的心跳处理逻辑

**实现方案**：
1. 在 `SightSystem.tick` 方法的最后，调用 `processDelayedMessages(nowMillis)`
2. `processDelayedMessages` 遍历 `delayedSendMsgSet`，如果 `isReady(nowMillis)`，则发送消息并从集合中移除

### 决策4：`sendMsgToWatchersByType` 实现

**选择**：在 `SightSystem` 中新增 `sendMsgToWatchersByType` 方法，根据 `SightType` 参数决定调用 `sendMsgToWatchers` 还是什么都不做。

**理由**：
- C++ `CSSGameUnit::SendMsgToWatchersByType` 根据 `ESysSightType` 类型决定行为：
  - `eSightType_SelfAndOB` 和 `eSightType_All`：调用 `SendMsgToWatchers`
  - `eSightType_OB`：什么都不做（break）
- Java 侧应保持一致的行为

**实现方案**：
```java
public void sendMsgToWatchersByType(SightType sightType, Message msg, int msgId, 
                                    Set<Long> watcherGuids, long delayTimeMs) {
    switch (sightType) {
        case ALL:
        case SELF_AND_OB:
            sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs);
            break;
        case OB_ONLY:
            // C++ 中什么都不做
            break;
    }
}
```

### 决策5：`sendMsgToSelfAndOB` 和 `sendMsgToOB` 实现

**选择**：在 `SightSystem` 中新增 `sendMsgToSelfAndOB` 和 `sendMsgToOB` 方法，内部调用 `sendMsgToWatchers`。

**理由**：
- C++ `SendMsgToSelfAndOB` 获取 OB 观众列表 + 自身用户，然后调用 `SendMsgToWatchers`
- C++ `SendMsgToOB` 获取 OB 观众列表，然后调用 `SendMsgToWatchers`
- Java 侧在 `SightSystem` 中实现 `getObWatchers()` 方法（因为 `WatcherSource` 是通过 `tick` 参数传入的，`CssSightMgr` 并不持有它的引用）

**实现方案**：
1. 在 `SightSystem` 中新增 `getObWatchers()` 方法：
   ```java
   public Set<Long> getObWatchers() {
       Set<Long> obWatchers = new HashSet<>();
       if (watcherSource == null) {
           return obWatchers;
       }
       Collection<Long> allWatchers = watcherSource.getWatcherGuids();
       if (allWatchers == null) {
           return obWatchers;
       }
       for (Long watcherGuid : allWatchers) {
           if (watcherGuid != null && watcherGuid > 0 && watcherSource.isObWatcher(watcherGuid)) {
               obWatchers.add(watcherGuid);
           }
       }
       return obWatchers;
   }
   ```
2. 在 `SightSystem` 中新增：
   ```java
   public void sendMsgToSelfAndOB(Message msg, int msgId, long selfUserGuid) {
       Set<Long> watchers = getObWatchers();
       if (selfUserGuid > 0) {
           watchers.add(selfUserGuid);
       }
       sendMsgToWatchers(msg, msgId, watchers, 0);
   }
   
   public void sendMsgToOB(Message msg, int msgId) {
       Set<Long> watchers = getObWatchers();
       sendMsgToWatchers(msg, msgId, watchers, 0);
   }
   ```

### 决策6：`sendMsgToAllWatcher` 重载方法（带延迟参数）

**选择**：在 `SightSystem` 和 `BattleSession` 中新增带 `delayTimeMs` 参数的 `sendMsgToAllWatcher` 重载方法。

**理由**：
- C++ `SendMsgToAllWatcher` 支持延迟发送（`dealyTime > 0` 分支）
- Java 侧需要对齐此功能，为两个重载版本都添加延迟发送支持
- 保持向后兼容：现有调用代码无需修改，新的延迟发送需求使用新重载

**实现方案**：
1. 在 `SightSystem` 中新增两个重载方法：
   ```java
   // 重载1：向能看见指定对象的 watcher 发送消息（带延迟）
   public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId, long delayTimeMs) {
       if (delayTimeMs > 0) {
           Set<Long> visibleWatchers = getWatchersForObject(objGuid);
           sendMsgToWatchers(msg, msgId, visibleWatchers, delayTimeMs);
       } else {
           aoiSendToVisibleWatchers(objGuid, msgId, msg);
       }
   }
   
   // 重载2：向战斗中所有 watcher 广播消息（带延迟）
   public void sendMsgToAllWatcher(Message msg, int msgId, long delayTimeMs) {
       if (delayTimeMs > 0) {
           Set<Long> allWatchers = getAllWatcherGuids();
           sendMsgToWatchers(msg, msgId, allWatchers, delayTimeMs);
       } else {
           if (session.getBattleOutboundInternal() != null) {
               session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, msgId);
           }
       }
   }
   ```

2. 在 `SightSystem` 中新增 `getAllWatcherGuids()` 辅助方法：
   ```java
   public Set<Long> getAllWatcherGuids() {
       Set<Long> allWatchers = new HashSet<>();
       if (watcherSource == null) {
           return allWatchers;
       }
       Collection<Long> watcherGuids = watcherSource.getWatcherGuids();
       if (watcherGuids == null) {
           return allWatchers;
       }
       for (Long watcherGuid : watcherGuids) {
           if (watcherGuid != null && watcherGuid > 0) {
               allWatchers.add(watcherGuid);
           }
       }
       return allWatchers;
   }
   ```

3. 在 `BattleSession` 中新增对应的委托方法

### 决策7：延迟消息队列清理

**选择**：在 `SightSystem` 中新增 `clearDelayedMessages()` 方法，用于战斗结束或系统关闭时清理延迟消息队列。

**理由**：
- C++ 在释放 `CSSBattle` 时会清理延迟消息
- Java 侧需要在战斗结束时清理资源，避免内存泄漏
- 提供显式的清理方法，由 `BattleSession` 在适当时机调用

**实现方案**：
```java
public void clearDelayedMessages() {
    delayedSendMsgQueue.clear();
}
```

## Risks / Trade-offs

### 风险1：延迟消息队列内存占用
- **风险**：如果延迟消息过多，可能占用大量内存
- **缓解措施**：
  - 限制延迟消息队列的最大大小（例如 1000 条）
  - 在战斗结束时清空延迟消息队列
  - 使用弱引用或定时清理过期消息

### 风险2：心跳处理性能
- **风险**：如果延迟消息过多，心跳处理可能变慢
- **缓解措施**：
  - 使用 `PriorityQueue` 按到期时间排序，只处理到期消息（O(k log n)）
  - 如果队列头部消息未到期，后续消息都未到期，可以提前退出
  - 由于是单线程执行，不需要考虑线程安全问题

### 风险3：`CssSightMgr.getObWatchers` 实现复杂度
- **风险**：每次调用 `getObWatchers` 都需要遍历所有 watcher，可能性能较差
- **缓解措施**：
  - 在 `CssSightMgr` 中缓存 OB 观众列表，在 watcher 加入/离开时更新缓存
  - 或者在 `WatcherSource` 中新增 `getObWatcherGuids()` 方法，由调用者提供高效实现

### 风险4：调用点对齐不完整
- **风险**：C++ 有大量 `SendMsgToWatchersByType` 和 `SendMsgToWatchers` 调用点，可能遗漏
- **缓解措施**：
  - 先列举所有 C++ 调用点，形成调用点清单
  - 逐个检查 Java 侧是否有对应实现
  - 补充缺失的调用点

## Open Questions

1. **Q1：`CssSightMgr.getObWatchers` 是否应该缓存结果？**
   - 需要权衡实时性和性能

2. **Q2：延迟发送的 `delayTime` 单位是什么？**
   - C++ 使用 `TIME_MILSEC`（毫秒），Java 侧应保持一致

3. **Q3：`DelayedSendMsg` 是否支持消息更新（相同消息 ID 和目标用户，更新延迟时间）？**
   - C++ 可能不支持，Java 侧是否需要支持？

4. **Q4：延迟消息发送失败时如何处理？**
   - C++ 可能直接丢弃，Java 侧是否需要重试机制？
