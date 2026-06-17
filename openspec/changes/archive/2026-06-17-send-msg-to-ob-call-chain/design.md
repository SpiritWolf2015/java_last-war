## Context

C++ `CSSBattle::SendMsgToOB(...)` 用于向 OB 观众单独发送消息，不发送给玩家本人。Java 侧已实现 `SightSystem.sendMsgToOB()` 和 `BattleSession.sendMsgToOB()` 方法，但**没有调用点**，导致 OB 观众可能漏收某些只应发给观战者的消息。

本设计旨在移植 C++ `SendMsgToOB` 的调用链，确保所有只应发给 OB 观众的消息在 Java 侧正确路由。

**当前状态**：
- `SightSystem.sendMsgToOB()`：已实现，直接从 `PlayerRegistry` 获取 OB 观众列表
- `BattleSession.sendMsgToOB()`：已实现，门面方法委托给 `SightSystem.sendMsgToOB()`
- **缺失**：Java 侧没有调用 `session.sendMsgToOB()` 的业务逻辑

## Goals / Non-Goals

**Goals:**

- 移植 C++ `SendMsgToOB` 的所有调用点到 Java
- 确保 OB 观众能收到只应发给观战者的消息
- 确保普通观众和玩家本人不会收到 OB-only 消息
- 添加单元测试验证 `sendMsgToOB` 调用链的正确性

**Non-Goals:**

- 不修改 `SightSystem.sendMsgToOB()` 和 `BattleSession.sendMsgToOB()` 的实现（已正确实现）
- 不添加新的消息类型，只补充现有消息的路由逻辑

## Decisions

### 决策 1：C++ 调用点分析

**决策**：分析 C++ `SendMsgToOB` 的所有调用点，确定 Java 侧对应的业务逻辑位置。

**C++ 调用点**：

1. **`BroadMsgToGC_TrySelectHero`**（SSBattle_MsgPoster.cpp:83）
   - 触发时机：英雄选择阶段
   - 条件：当 `pcUser` 为 NULL（无特定用户）时，只发给 OB
   - 消息类型：英雄选择相关消息

2. **`SyncMsgToGC` 重载版本**（SSBattle_MsgPoster.cpp:188）
   - 触发时机：向特定用户地图发送消息后
   - 行为：除了发送给地图中的用户，还单独发给 OB 观众
   - 消息类型：通用同步消息

3. **`PostMsgToGC_BattleResult`**（SSBattle_MsgPoster.cpp:188，通过 `SyncMsgToGC` 调用）
   - 触发时机：战斗结束后
   - 行为：广播给所有 watcher 后，单独发给 OB 观众

**Java 对应位置**：

- 英雄选择阶段：可能在 `HeroSelectService` 或类似服务中
- 战斗结果通知：可能在 `BattleFinishService` 或 `BattleRecoveryAppService` 中
- 通用同步消息：需要在对应的业务系统中添加调用

### 决策 2：添加调用点的策略

**决策**：在 Java 侧对应的业务逻辑中，在需要发送给 OB 观众的地方调用 `session.sendMsgToOB(msg, msgId)`。

**实施步骤**：

1. 搜索 Java 侧与 C++ 调用点对应的业务逻辑
2. 在合适的位置添加 `session.sendMsgToOB(msg, msgId)` 调用
3. 确保调用在 battle 线程内执行

### 决策 3：测试策略

**决策**：添加单元测试验证 `sendMsgToOB` 的调用链正确性。

**测试场景**：

1. 验证 `session.sendMsgToOB()` 正确调用 `SightSystem.sendMsgToOB()`
2. 验证 OB 观众收到消息，普通观众和玩家本人不收到
3. 验证无 OB 观众时不发送消息

## Risks / Trade-offs

### Risk 1：找不到 Java 侧对应的调用点

**风险**：C++ 的某些调用点可能在 Java 侧没有对应实现。

**缓解措施**：
- 详细分析 C++ 调用点的触发时机和消息类型
- 如果 Java 侧确实没有对应逻辑，可能需要先实现业务逻辑，再添加 `sendMsgToOB` 调用

### Risk 2：误将公共消息路由到 OB-only

**风险**：错误地将应该广播给所有 watcher 的消息改为只发给 OB 观众。

**缓解措施**：
- 仔细对照 C++ 代码，确保只在 C++ 调用 `SendMsgToOB` 的地方使用 `sendMsgToOB`
- 添加单元测试验证路由正确性

### Risk 3：性能影响

**风险**：`getObWatchers()` 每次调用都遍历 `PlayerRegistry`，可能有性能影响。

**缓解措施**：
- 当前 `getObWatchers()` 实现已经是 O(n)，n 为玩家数量，通常不会很大
- 如果性能成为问题，可以考虑缓存 OB 观众列表，在 `setPlayerObserver` 时更新缓存

## Open Questions

1. **Q1**：Java 侧是否有英雄选择阶段的实现？如果没有，是否需要先实现？
2. **Q2**：`SyncMsgToGC` 重载版本在 Java 侧是否有对应实现？如果没有，哪些消息需要这样发送？
3. **Q3**：是否需要修改 `BattleFinishService` 或类似服务，在战斗结束后单独通知 OB 观众？
