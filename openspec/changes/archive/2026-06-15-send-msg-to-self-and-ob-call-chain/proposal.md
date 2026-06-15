## Why

C++ SceneServer 中的 `SendMsgToSelfAndOB` 函数用于向"自身玩家 + OB观众"发送私有状态消息（如经验、怒气、技能槽位、物品信息等）。这些消息不应该发送给所有观察者，只应该发送给玩家本人和观战者。目前Java侧缺少对这个调用链的完整移植，导致部分私有状态消息可能发送给了错误的接收者。

## What Changes

- **新增**：识别并移植 C++ 中所有调用 `SendMsgToSelfAndOB` 的代码位置到 Java 侧
- **新增**：确保 Java 侧私有状态消息（经验、怒气、技能冷却、物品信息等）使用 `sendMsgToSelfAndOB` 而不是 `sendMsgToWatchers`
- **修改**：更新 `CSSHero` 相关的 Java 类（`Hero.java` 或相关系统），对齐 C++ 的私有状态发送逻辑
- **新增**：单元测试验证私有状态消息只发送给自身玩家和 OB 观众

## Capabilities

### New Capabilities

（无新增能力，这是对现有功能的调用链补充）

### Modified Capabilities

- `send-msg-to-self-and-ob`: 修改需求，补充完整的调用链移植说明，确保 Java 侧所有私有状态消息都正确使用此函数

## Impact

- **核心系统**：`Hero.java`、`SkillStateSyncSystem.java`、`SightSystem.java`、`BattleSession.java`
- **消息路由**：私有状态消息的发送范围（自身 + OB，而不是所有观察者）
- **视野系统**：`CssSightMgr`（获取 OB 观众列表）
- **单元测试**：需要新增私有状态消息路由测试
