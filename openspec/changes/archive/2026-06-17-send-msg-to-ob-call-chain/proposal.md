## Why

C++ `CSSBattle::SendMsgToOB(...)` 用于向 OB 观众（观战者）单独发送消息，不发送给玩家本人（与 `SendMsgToSelfAndOB` 不同）。Java 侧已实现 `SightSystem.sendMsgToOB()` 和 `BattleSession.sendMsgToOB()` 方法，但**没有调用点**，导致 OB 观众可能漏收某些只应发给观战者的消息。

本变更移植 C++ `SendMsgToOB` 的调用链，确保所有只应发给 OB 观众的消息在 Java 侧正确路由。

## What Changes

- **分析 C++ 调用点**：梳理 `SendMsgToOB` 的所有调用位置、触发时机、消息类型
- **补充 Java 调用点**：在 Java 侧对应的业务逻辑中调用 `session.sendMsgToOB(msg, msgId)`
- **验证路由正确性**：确保 OB 观众能收到消息，普通观众和玩家本人不会收到
- **单元测试**：添加测试验证 `sendMsgToOB` 的调用链正确性

## Capabilities

### New Capabilities

- `send-msg-to-ob`：OB 观众单独消息路由能力，包括 `BattleSession.sendMsgToOB` 的调用链和适用场景

### Modified Capabilities

- `send-msg-to-self-and-ob`：与 `SendMsgToOB` 对比，明确哪些消息应发给"自身+OB"，哪些应只发给"OB"

## Impact

- **修改文件**：
  - `BattleSession.java`：已有 `sendMsgToOB` 方法，无需修改
  - `SightSystem.java`：已有 `sendMsgToOB` 方法，无需修改
  - 业务系统（如 `BattleRecoveryAppService`、`BattleFinishService` 等）：可能需要添加 `sendMsgToOB` 调用
- **测试文件**：
  - 添加 `BattleSessionTest.java` 或 `SightSystemTest.java` 的测试用例
- **文档更新**：
  - 更新 `07-视野与广播系统-广播分层与消息路由.md`，补充 `SendMsgToOB` 调用链说明
