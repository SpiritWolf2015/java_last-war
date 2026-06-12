# Design: send-msg-to-all-watcher

> 对应 change：`send-msg-to-all-watcher`
> 创建时间：2026-06-12
> 目的：将 C++ `CSSBattle::SendMsgToAllWatcher` 两个重载及调用链移植到 Java

---

## 1. C++ 源码分析

### 1.1 函数签名（SSBattle.h 第 408、413 行）

```cpp
// 重载1：向能看见 pGU 的 watcher 发送（对象级定向）
void SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID, CSSGameUnit* pGU);

// 重载2：向战斗中所有 watcher 广播（战斗级广播）
void SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID);
```

### 1.2 重载1 实现分析（SSBattle.cpp 第 1033-1043 行）

```cpp
void CSSBattle::SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID, CSSGameUnit* pGU)
{
    CSSUser* watcherArray[10] = {NULL};
    UINT16 length = 0;
    m_pSightMgr->GetWatcher(pGU, watcherArray, length);  // 获取能看见 pGU 的 watcher

    for (int i = 0; i < length; i++)
    {
        CSSWorkThreadMgr::GetInstance().PostMsgToGCLIULU(watcherArray[i]->GetUserNetInfo(), sMsg, n32MsgID);
    }
}
```

**核心逻辑：**
1. 通过 `m_pSightMgr->GetWatcher(pGU, ...)` 获取能看见 `pGU` 的 watcher 列表（最多 10 个）
2. 逐个调用 `PostMsgToGCLIULU` 发送消息

**注意：** C++ 版本有硬编码限制（最多 10 个 watcher），Java 侧应去掉此限制。

### 1.3 重载2 实现分析（SSBattle.cpp 第 1097-1102 行）

```cpp
void CSSBattle::SendMsgToAllWatcher(google::protobuf::Message& sMsg, int n32MsgID)
{
    vector<CSSUser*> pWatcherVec;
    m_pSightMgr->GetAllWatcher(pWatcherVec);  // 获取战斗中所有 watcher
    SendMsgToWatchers(sMsg, n32MsgID, pWatcherVec);
}
```

**核心逻辑：**
1. 通过 `m_pSightMgr->GetAllWatcher(...)` 获取战斗中所有 watcher
2. 调用 `SendMsgToWatchers` 发送（支持延迟发送）

### 1.4 底层函数 `SendMsgToWatchers` 分析（SSBattle.cpp 第 1045-1076 行）

```cpp
void CSSBattle::SendMsgToWatchers(google::protobuf::Message& sMsg, int n32MsgID,
                                   std::vector<CSSUser*>& cTempUserMap, TIME_MILSEC dealyTime)
{
    if (dealyTime > 0)  // 延迟发送
    {
        DealySendMsg* pDealySendMsg = new DealySendMsg;
        for (auto iter = cTempUserMap.begin(); iter != cTempUserMap.end(); ++iter)
        {
            CSSUser* piWatchUser = *iter;
            pDealySendMsg->pUsers.push_back(piWatchUser->GetUserNetInfo());
        }
        // ... 加入延迟发送队列
        m_DealySendMsgSet.insert(pDealySendMsg);
        return;
    }
    for (std::vector<CSSUser*>::iterator iter = cTempUserMap.begin(); iter != cTempUserMap.end(); ++iter)
    {
        CSSUser* piWatchUser = *iter;
        if (NULL != piWatchUser && piWatchUser->IfConnect())
        {
            CSSWorkThreadMgr::GetInstance().PostMsgToGCLIULU(piWatchUser->GetUserNetInfo(), sMsg, n32MsgID);
        }
    }
}
```

**核心逻辑：**
- 支持立即发送和延迟发送（`dealyTime > 0`）
- 延迟发送：序列化消息，加入 `m_DealySendMsgSet` 延迟队列
- 立即发送：检查 `IfConnect()`，调用 `PostMsgToGCLIULU`

---

## 2. C++ 调用链分析

### 2.1 重载1 调用链（`SendMsgToAllWatcher(sMsg, id, pGU)`）

```
调用点                           → 最终接收者
─────────────────────────────────────────────────────
SyncState(pcGO)                 → 能看见 pcGO 的 watcher（对象状态同步）
NotifyStartMoveToGC             → 能看见移动单位的 watcher
NotifyStopMoveToGC              → 能看见移动单位的 watcher
NotifySkillModelLeading         → 能看见引导单位的 watcher
NotifyEmitSkillToGC            → 能看见释放技能单位的 watcher
NotifyDestoryEmitObjectToGC     → 能看见发射物的 watcher
SummonEffect::Begin             → 能看见召唤者的 watcher
```

### 2.2 重载2 调用链（`SendMsgToAllWatcher(sMsg, id)`）

```
调用点                           → 最终接收者
─────────────────────────────────────────────────────
SyncMsgToGC (速度同步)          → 战斗中所有 watcher
PostMsgToGC_NotifyAltarBSIco   → 战斗中所有 watcher（祭坛 BUFF 通知）
SendMsgWhenAltarBornSolder     → 战斗中所有 watcher（祭坛召兵通知）
PostMsgToGC_NotifyReconnectInfo → 战斗中所有 watcher（重连信息）
```

---

## 3. Java 现状检查

### 3.1 重载1 对应（`aoiSendToVisibleWatchers`）

**文件：** `SightSystem.java` 第 1254 行

```java
public void aoiSendToVisibleWatchers(long objGuid, int otherMsgId, Message msg) {
    // 获取能看见 objGuid 的 watcher
    Set<Long> watchers = cssSightMgr.getWatchersForObject(objGuid);
    // 通过 unicast 发送
    for (long watcherGuid : dst) {
        session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, otherMsgId, msg.toByteArray());
    }
}
```

**状态：** ✅ 已实现，基本对齐 C++ 重载1

**待确认：**
- [ ] `getWatchersForObject` 返回的 watcher 集合是否完整（是否包括 OB 观众）
- [ ] 是否需要 SPECIAL 分组过滤（已有，第 1271 行）
- [ ] 兜底逻辑（全战斗广播）是否符合预期

### 3.2 重载2 对应（战斗级广播）

**当前实现：** 分散在各处，直接使用 `MessageBroadcaster.broadcast()` 或 `BattleOutbound.broadcast()`

**问题：** 没有统一的"获取所有 watcher 并发送"的封装方法

**需要新增：** `SightSystem.sendMsgToAllWatcher(msg, msgId)` 方法

### 3.3 `SendMsgToWatchers` 对应

**Java 等价：** `SightNotifyService` 中的发送逻辑 + `BattleUnicastOutbound.sendToUser()`

**延迟发送：** Java 侧目前未见显式延迟发送队列，需确认是否必需

---

## 4. Java 实现方案

### 4.1 重载1：`sendMsgToAllWatcher(objGuid, msg, msgId)`

**签名设计：**

```java
/**
 * 向能看见指定对象的 watcher 发送消息（对齐 C++ SendMsgToAllWatcher 重载1）。
 *
 * @param objGuid  对象的 GUID（对应 C++ pGU）
 * @param msg      protobuf 消息
 * @param msgId   消息 ID
 */
public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId) {
    if (objGuid <= 0 || msg == null || session.getBattleUnicastOutboundInternal() == null) {
        return;
    }

    Set<Long> watchers = cssSightMgr.getWatchersForObject(objGuid);
    if (watchers == null || watchers.isEmpty()) {
        // 兜底：全战斗广播
        if (session.getBattleOutboundInternal() != null) {
            session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, msgId);
        }
        return;
    }

    for (long watcherGuid : watchers) {
        session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, msgId, msg.toByteArray());
    }
}
```

**与现有 `aoiSendToVisibleWatchers` 的关系：**
- `aoiSendToVisibleWatchers` 是 AOI 内部调用，附加了 SPECIAL 分组过滤
- `sendMsgToAllWatcher` 是对外 API，语义对齐 C++，内部可复用 `aoiSendToVisibleWatchers`

### 4.2 重载2：`sendMsgToAllWatcher(msg, msgId)`

**签名设计：**

```java
/**
 * 向战斗中所有 watcher 广播消息（对齐 C++ SendMsgToAllWatcher 重载2）。
 *
 * @param msg    protobuf 消息
 * @param msgId  消息 ID
 */
public void sendMsgToAllWatcher(Message msg, int msgId) {
    if (msg == null || session.getBattleOutboundInternal() == null) {
        return;
    }

    // 通过 BattleOutbound.broadcast 实现战斗级广播
    session.getBattleOutboundInternal().broadcast(session.getBattleId(), msg, msgId);
}
```

**备选方案：** 如果不想依赖 `BattleOutbound`，可以通过 `PlayerRegistry` 获取所有 player 并逐个发送：

```java
public void sendMsgToAllWatcher(Message msg, int msgId) {
    if (msg == null || session.getBattleUnicastOutboundInternal() == null) {
        return;
    }

    var playerRegistry = session.getPlayerRegistry();
    if (playerRegistry == null) {
        return;
    }

    for (long playerGuid : playerRegistry.getAllPlayerGuids()) {
        session.getBattleUnicastOutboundInternal().sendToUser(playerGuid, msgId, msg.toByteArray());
    }
}
```

### 4.3 底层封装：`sendMsgToWatchers(msg, msgId, watcherGuids)`

**签名设计：**

```java
/**
 * 向指定 watcher 列表发送消息（对齐 C++ SendMsgToWatchers）。
 *
 * @param msg            protobuf 消息
 * @param msgId         消息 ID
 * @param watcherGuids  watcher GUID 集合
 */
public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids) {
    if (msg == null || watcherGuids == null || session.getBattleUnicastOutboundInternal() == null) {
        return;
    }

    for (long watcherGuid : watcherGuids) {
        session.getBattleUnicastOutboundInternal().sendToUser(watcherGuid, msgId, msg.toByteArray());
    }
}
```

---

## 5. C++ 与 Java 对应表

| C++ 函数 | Java 方法 | 文件位置 | 状态 |
|---|---|---|---|
| `SendMsgToAllWatcher(sMsg, id, pGU)` | `SightSystem.sendMsgToAllWatcher(objGuid, msg, msgId)` | `SightSystem.java` | ⏳ 待新增 |
| `SendMsgToAllWatcher(sMsg, id)` | `SightSystem.sendMsgToAllWatcher(msg, msgId)` | `SightSystem.java` | ⏳ 待新增 |
| `SendMsgToWatchers(sMsg, id, watchers)` | `SightSystem.sendMsgToWatchers(msg, msgId, watcherGuids)` | `SightSystem.java` | ⏳ 待新增 |
| `SendMsgToSelfAndOB(sMsg, id, user)` | `SightNotifyService.sendToSelfAndOB(msg, msgId, playerGuid)` | `SightNotifyService.java` | ⏳ 待检查 |
| `SendMsgToOB(sMsg, id)` | `SightNotifyService.sendToOB(msg, msgId)` | `SightNotifyService.java` | ⏳ 待检查 |

---

## 6. 设计原因

1. **为什么两个重载分开？**
   - C++ 中两个重载语义不同：重载1是对象级定向，重载2是战斗级广播
   - Java 侧保持相同区分，便于调用点对齐和语义理解

2. **为什么复用 `aoiSendToVisibleWatchers`？**
   - 该方法已实现了 SPECIAL 分组过滤、兜底逻辑等细节
   - 新增 `sendMsgToAllWatcher(objGuid, ...)` 内部可委托给 `aoiSendToVisibleWatchers`

3. **延迟发送是否需要实现？**
   - C++ 中 `SendMsgToWatchers` 支持 `dealyTime > 0` 的延迟发送
   - Java 侧目前未见使用场景，可暂不实现，留作 TODO

---

## 7. 迁移提示

- `CSSWorkThreadMgr::PostMsgToGCLIULU` 对应 Java 的 `BattleUnicastOutbound.sendToUser(netInfo, msg, msgId)`
- `GetWatcher(pGU, ...)` 对应 Java 的 `CssSightMgr.getWatchersForObject(objGuid)`
- `GetAllWatcher(...)` 对应 Java 的 `PlayerRegistry.getAllPlayerGuids()` 或 `BattleOutbound.broadcast()`
- protobuf 消息序列化：C++ 用 `SerializeAsString()`，Java 用 `toByteArray()`
