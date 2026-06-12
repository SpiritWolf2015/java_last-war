# Design: send-msg-to-all-watcher

> 对应 change：`send-msg-to-all-watcher`
> 创建时间：2026-06-12
> 完成时间：2026-06-12
> 目的：将 C++ `CSSBattle::SendMsgToAllWatcher` 两个重载及调用链移植到 Java，并统一消息发送入口到 `BattleSession`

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

## 3. Java 实现方案（重构后）

### 3.1 重构目标

统一消息发送入口到 `BattleSession`，消除 `SightSystem` 中的冗余消息发送方法，降低业务系统对 `SightSystem` 的依赖。

### 3.2 重构前后对比

#### 3.2.1 重构前架构

```
业务系统（MovementSyncSystem、ActionStateSyncSystem、BattleNotifyService等）
    ↓ 调用
SightSystem.sendMsgToAllWatcher(...) / sendMsgToWatchers(...)
    ↓ 委托
BattleSession.BattleOutbound.broadcast(...) / BattleUnicastOutbound.sendToUser(...)
```

#### 3.2.2 重构后架构

```
业务系统（MovementSyncSystem、ActionStateSyncSystem、BattleNotifyService等）
    ↓ 直接调用
BattleSession.sendMsgToAllWatcher(...) / sendMsgToWatchers(...)
    ↓ 内部路由
BattleSession.BattleOutbound.broadcast(...) / BattleUnicastOutbound.sendToUser(...)
```

### 3.3 Java 实现详情

#### 3.3.1 `BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId)`（重载1）

**文件位置：** `BattleSession.java`

**实现逻辑：**
1. 通过 `cssSightMgr.getWatchersForObject(objGuid)` 获取能看见指定对象的 watcher 集合
2. 如果 watcher 集合为空，则兜底使用 `BattleOutbound.broadcast()` 进行战斗级广播
3. 否则通过 `BattleUnicastOutbound.sendToUser()` 逐个发送消息

**调用点：**
- `MovementSyncSystem.syncMoveStart()`
- `MovementSyncSystem.syncMoveUpdate()`
- `MovementSyncSystem.syncMoveStop()`
- `BattleNotifyService.broadcastHpChange()`
- `BattleNotifyService.broadcastMpChange()`
- `BattleNotifyService.notifyPassiveSkillRelease()`
- 等

#### 3.3.2 `BattleSession.sendMsgToAllWatcher(msg, msgId)`（重载2）

**文件位置：** `BattleSession.java`

**实现逻辑：**
1. 直接通过 `BattleOutbound.broadcast()` 进行战斗级广播
2. 等价于 C++ `GetAllWatcher()` → `SendMsgToWatchers`

**调用点：**
- `BattleNotifyService.broadcastUnitMessage()`
- `BattleNotifyService.notifyBattleFunction()`
- 等

#### 3.3.3 `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids)`

**文件位置：** `BattleSession.java`

**实现逻辑：**
1. 遍历指定的 watcher GUIDs 集合
2. 通过 `BattleUnicastOutbound.sendToUser()` 逐个发送消息

**用途：** 向 OB 观众单独发送、向特定分组发送等场景

### 3.4 重构内容

#### 3.4.1 删除 `SightSystem` 中的冗余方法

- `sendMsgToAllWatcher(objGuid, msg, msgId)` → 改为业务系统直接调用 `session.sendMsgToAllWatcher(objGuid, msg, msgId)`
- `sendMsgToAllWatcher(msg, msgId)` → 改为业务系统直接调用 `session.sendMsgToAllWatcher(msg, msgId)`
- `sendMsgToWatchers(msg, msgId, watcherGuids)` → 改为业务系统直接调用 `session.sendMsgToWatchers(msg, msgId, watcherGuids)`
- `hasOutbound()` → 已删除，由 `session` 内部判断
- `sendToVisibleOrBroadcast()` → 已删除，由 `session.sendMsgToAllWatcher()` 替代

#### 3.4.2 更新业务系统

1. **`MovementSyncSystem`**
   - 删除 `sightSystem` 字段
   - 将移动状态同步改为 `session.sendMsgToAllWatcher()`

2. **`ActionStateSyncSystem`**
   - 删除 `sightSystem` 字段
   - 将死亡/复活/空闲状态同步改为 `session.sendMsgToAllWatcher()`

3. **`BattleNotifyService`**
   - 重构22个消息通知方法，全部改为直接调用 `session.sendMsgToAllWatcher()`
   - 删除废弃的 `hasOutbound()`、`sendToVisibleOrBroadcast()` 方法

#### 3.4.3 对齐 C++ 调用点

| C++ 调用点 | Java 调用点 | 状态 |
|---|---|---|
| `SSSkillEffect_Move.cpp:372` | `MovementSyncSystem.syncMoveStart` | ✅ 已对齐 |
| `SSSkillEffect_Move.cpp:396` | `MovementSyncSystem.syncMoveUpdate` | ✅ 已对齐 |
| `SSSkillEffect_Move.cpp:414` | `MovementSyncSystem.syncMoveStop` | ✅ 已对齐 |
| `SSPassiveSkill.cpp:273` | `BattleNotifyService.notifyPassiveSkillCoolDown` | ✅ 已对齐 |
| `SSGUParameterMgr.cpp:153` | `BattleNotifyService.broadcastFpChange` | ✅ 已对齐 |
| `SSGUParameterMgr.cpp:173` | `BattleNotifyService.broadcastHpChange` | ✅ 已对齐 |
| `SSGUParameterMgr.cpp:181` | `BattleNotifyService.broadcastMpChange` | ✅ 已对齐 |
| `SSSkillEffect_Summon.cpp:79` | `BattleNotifyService.notifySummonEffect` | ✅ 已对齐 |
| `SSSkillEffect_Leading.cpp:103` | `BattleNotifyService.notifySkillModelLeading` | ✅ 已对齐 |
| `SSSkillEffect_Fly.cpp:514` | `BattleNotifyService.notifyEmitSkill` | ✅ 已对齐 |
| `SSBattle_MsgPoster.cpp:218` | `BattleNotifyService.broadcastUnitMessage` | ✅ 已对齐 |
| `SSBattle_Func.cpp:269` | `BattleNotifyService.notifyBattleFunction` | ✅ 已对齐 |

---

## 4. C++ 与 Java 对应表

| C++ 函数 | Java 方法 | 文件位置 | 状态 |
|---|---|---|---|
| `SendMsgToAllWatcher(sMsg, id, pGU)` | `BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId)` | `BattleSession.java` | ✅ 已实现 |
| `SendMsgToAllWatcher(sMsg, id)` | `BattleSession.sendMsgToAllWatcher(msg, msgId)` | `BattleSession.java` | ✅ 已实现 |
| `SendMsgToWatchers(sMsg, id, watchers)` | `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids)` | `BattleSession.java` | ✅ 已实现 |

---

## 5. 设计原因

1. **为什么统一到 `BattleSession`？**
   - C++ 中 `CSSBattle` 是统一的消息网关，所有消息最终都通过 `CSSBattle` 的 helper 方法发送
   - Java 侧将消息发送方法集中到 `BattleSession`，对齐 C++ 的架构语义
   - 便于统一管理和监控消息发送，降低业务系统对 `SightSystem` 的依赖

2. **为什么删除 `SightSystem` 中的消息发送方法？**
   - `SightSystem` 的主要职责是维护可见性系统和驱动可见性 diff
   - 消息发送不是 `SightSystem` 的核心职责，放在 `BattleSession` 更合适
   - 消除冗余依赖，降低耦合

3. **延迟发送是否需要实现？**
   - C++ 中 `SendMsgToWatchers` 支持 `dealyTime > 0` 的延迟发送
   - Java 侧目前未见使用场景，可暂不实现，留作 TODO

---

## 6. 迁移提示

- `CSSWorkThreadMgr::PostMsgToGCLIULU` 对应 Java 的 `BattleUnicastOutbound.sendToUser(netInfo, msg, msgId)`
- `GetWatcher(pGU, ...)` 对应 Java 的 `CssSightMgr.getWatchersForObject(objGuid)`
- `GetAllWatcher(...)` 对应 Java 的 `BattleOutbound.broadcast()`
- protobuf 消息序列化：C++ 用 `SerializeAsString()`，Java 用 `toByteArray()`
- 调用 `sendMsgToAllWatcher` 前，确保 `session.getBattleUnicastOutboundInternal()` 或 `session.getBattleOutboundInternal()` 已注入

---

## 7. 重构收益

1. **统一消息发送入口**：所有消息发送都通过 `BattleSession`，便于统一管理和监控
2. **消除冗余依赖**：业务系统不再依赖 `SightSystem` 的消息发送方法，降低耦合
3. **对齐 C++ 语义**：Java 侧消息发送架构更接近 C++ `CSSBattle` 的统一消息网关模式
4. **提高代码可维护性**：消息发送逻辑集中在 `BattleSession`，便于后续优化和调试
