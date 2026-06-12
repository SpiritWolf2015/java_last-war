## Context

### 当前状态

Java 的 `SightSystem.addUserToSight()` 方法在添加观察者后，仅设置 `lastSightFullUpdateMillis = 0` 强制下一帧 tick 进行全量更新。这与 C++ `CSSightMgr::AddWatcherAndCheck()` 的行为不一致。

### C++ 行为（`CSSightMgr::AddWatcherAndCheck`，SSightMgr.cpp:43-72）

1. 调用 `pSight->AddWatcher(pWatcher)` 添加观察者
2. 如果添加失败（已是观察者），直接返回
3. 创建 `pWatcherVec` 包含新观察者
4. **立即**遍历 `m_SightObjectMap` 中所有对象
5. 对每个对象，检查是否在视野中（`pSight->IsInSight(pObject)`）
6. 如果在视野中，**立即**调用 `pObject->OnAppearInSight(pWatcherVec)` 发送 Appear 消息
7. 同时检查子对象（`pSOInfo.childSet`）

### Java 当前行为

1. 获取或创建阵营视野
2. 将玩家添加到 `watcherSightOverrides`
3. 调用 `sight.addWatcher(playerGuid)`
4. 设置 `lastSightFullUpdateMillis = 0`（延迟到下一帧 tick 才执行全量更新）

### 问题

新添加的观察者在当前帧**看不到**任何对象，必须等待下一帧 tick 才能看到。这与 C++ 的立即可见行为不一致。

## Goals / Non-Goals

**Goals:**

- 对齐 C++ `AddWatcherAndCheck` 的立即检查逻辑：在 `addUserToSight` 完成后，新观察者应立即看到视野中已有的对象
- 立即发送 Appear 消息给新观察者，使其在当前帧就能看到对象
- 保持与 C++ 语义一致：`AddWatcherAndCheck` 立即检查并发送 Appear

**Non-Goals:**

- 不修改 `tick()` 方法的全量更新逻辑（`lastSightFullUpdateMillis` 仍然需要，用于后续增量更新）
- 不修改 `CssSight.addWatcher()` 方法本身（只修改 `SightSystem.addUserToSight()` 的调用逻辑）
- 不处理观察者移除时的立即 Disappear 逻辑（这是另一个问题）

## Decisions

### 决策 1：立即检查策略

**选择**：在 `addUserToSight()` 方法中，添加观察者后立即检查所有视野对象并发送 Appear 消息

**理由**：
- 对齐 C++ `AddWatcherAndCheck` 的立即检查逻辑
- 新观察者应立即看到视野中的对象（当前帧可见）

**替代方案**：
- **方案 A**：在 `addUserToSight()` 中立即检查（选择此方案）
- **方案 B**：在 `tick()` 方法中特殊处理新观察者（增加复杂度，且延迟一帧）

### 决策 2：检查范围

**选择**：检查 `CssSightMgr` 中的所有 `sightObjects`（对齐 C++ `m_SightObjectMap`）

**理由**：
- C++ 遍历 `m_SightObjectMap` 中所有对象
- Java 中对应 `CssSightMgr` 的 `sightObjects` 集合

**实现方式**：
- 在 `CssSightMgr` 中新增 `getSightObjects()` 方法，返回所有注册的视野对象
- 在 `SightSystem.addUserToSight()` 中遍历这些对象，检查是否在视野中

### 决策 3：发送 Appear 消息的方式

**选择**：复用 `SightNotifyService` 发送 Appear 消息（对齐 C++ `OnAppearInSight`）

**理由**：
- C++ 调用 `pObject->OnAppearInSight(pWatcherVec)` 发送 Appear 消息
- Java 中 `SightNotifyService` 负责发送 Appear/Disappear 消息

**实现方式**：
- 在 `SightSystem` 中注入 `SightNotifyService`
- 新增 `notifyAppearForNewWatcher(long playerGuid, CssSight sight)` 方法
- 遍历视野对象，检查是否在视野中，如果在则调用 `sightNotifyService.notifyAppear()`

## Risks / Trade-offs

### Risk 1：性能影响

**风险**：立即检查所有视野对象会增加 `addUserToSight` 的同步开销

**缓解措施**：
- 视野对象数量通常有限（战场上单位数量有限）
- 仅在添加观察者时执行一次，不是每帧执行
- 如果性能确实有问题，可以考虑异步化（但这会引入新的复杂度）

### Risk 2：与 `tick()` 方法的重复检查

**风险**：立即检查后，`tick()` 方法的全量更新可能会重复发送 Appear 消息

**缓解措施**：
- `tick()` 方法的增量 diff 逻辑会过滤掉已经发送过 Appear 的对象（通过 `playerVisibleObjGuids` 集合）
- 立即检查会将对象添加到 `playerVisibleObjGuids`，后续 `tick()` 不会重复发送

### Risk 3：线程安全

**风险**：`addUserToSight` 在战斗线程调用，`SightNotifyService` 可能在其他线程发送消息

**缓解措施**：
- `SightNotifyService` 应该是线程安全的（或者通过 `BattleSession` 的 executor 确保线程安全）
- 需要检查 `SightNotifyService` 的实现，确保线程安全

## Open Questions

### Q1：`SightNotifyService` 的线程安全性

需要检查 `SightNotifyService` 是否线程安全，或者是否需要在战斗线程中调用。

### Q2：是否需要立即检查 Child 对象

C++ 代码中会检查 `pSOInfo.childSet` 中的子对象。Java 中是否有类似的子对象机制？是否需要立即检查子对象？

### Q3：`LinkSightObject` 和 `BuffSightObject` 的处理

C++ 中会检查子对象（`pSOInfo.childSet`），包括 `Link` 和 `Buff`。Java 中 `LinkSightObject` 和 `BuffSightObject` 是否也需要立即检查？
