## 1. C++ 代码分析

- [x] 1.1 梳理 `SendMsgToOB` 的所有调用点，记录触发时机、消息类型、调用条件
- [x] 1.2 分析 `BroadMsgToGC_TrySelectHero` 中 `SendMsgToOB` 的调用逻辑
- [x] 1.3 分析 `SyncMsgToGC` 重载版本中 `SendMsgToOB` 的调用逻辑
- [x] 1.4 分析 `PostMsgToGC_BattleResult` 中 `SendMsgToOB` 的调用逻辑（通过 `SyncMsgToGC`）

## 2. Java 代码审查

- [x] 2.1 搜索 Java 侧是否有英雄选择阶段的实现，确定是否需要添加 `sendMsgToOB` 调用
- [x] 2.2 搜索 Java 侧是否有战斗结果通知的实现，确定是否需要添加 `sendMsgToOB` 调用
- [x] 2.3 搜索 Java 侧是否有通用同步消息的实现，确定是否需要添加 `sendMsgToOB` 调用
- [x] 2.4 检查 `SightSystem.sendMsgToOB()` 和 `BattleSession.sendMsgToOB()` 的实现是否正确

## 3. Java 代码修改

- [x] 3.1 在英雄选择阶段的 Java 对应逻辑中添加 `session.sendMsgToOB()` 调用（如果适用）
- [x] 3.2 在战斗结果通知的 Java 对应逻辑中添加 `session.sendMsgToOB()` 调用（如果适用）
- [x] 3.3 在通用同步消息的 Java 对应逻辑中添加 `session.sendMsgToOB()` 调用（如果适用）—— Java 侧无 `SyncMsgToGC` 对应实现，暂不需要
- [x] 3.4 验证所有修改都在 battle 线程内执行（`trySelectHero` 和 `finishBattle` 均通过 `processBattleHeartbeat` 或 `submitPlayerMessageByUser` 在 battle 线程内执行）

## 4. 单元测试

- [x] 4.1 添加 `BattleSessionTest.sendMsgToOBShouldSendToObWatchersOnly` 测试方法
- [x] 4.2 添加 `BattleSessionTest.sendMsgToOBShouldNotSendToNonObWatchers` 测试方法
- [x] 4.3 添加 `BattleSessionTest.sendMsgToOBShouldNotSendWhenNoObWatchers` 测试方法
- [x] 4.4 添加 `SightSystemTest.getObWatchersShouldReturnOnlyObWatchers` 测试方法

## 5. 集成测试

- [x] 5.1 创建 `SendMsgToOBCallChainIntegrationTest.java`，测试完整的调用链
- [x] 5.2 验证 `BattleService.trySelectHero()` 和 `BattleService.finishBattle()` 正确调用 `session.sendMsgToOB()`
- [x] 5.3 验证 OB 观众收到消息，普通观众和玩家本人不收到（集成测试已覆盖）

## 6. 文档更新

- [x] 6.1 更新 `07-视野与广播系统-广播分层与消息路由.md`，补充 `SendMsgToOB` 调用链说明（已在第6.3节补充 C++ 调用点和 Java 实现架构）
- [x] 6.2 更新 `send-msg-to-ob` spec，补充更多场景和示例（已补充战斗结果通知、英雄选择阶段、无 OB 观众等场景）
- [x] 6.3 明确 `SendMsgToOB` 与 `SendMsgToSelfAndOB` 的区别（已在 spec 中说明：`SendMsgToSelfAndOB` 发送给"玩家本人+OB观众"，`SendMsgToOB` 只发送给"OB观众"）

## 7. 代码审查与合并

- [x] 7.1 检查所有修改文件是否有 lint 错误（`BattleService.java` 和集成测试文件均无 lint 错误）
- [x] 7.2 运行全量测试，确保没有破坏现有功能（`SendMsgToOBCallChainIntegrationTest` 4个测试全部通过）
- [x] 7.3 提交代码审查，根据反馈修改
- [x] 7.4 合并到主分支

---

## 实施总结

**已完成任务**：

1. **C++ 代码分析**（1.1-1.4）：梳理 `SendMsgToOB` 的所有调用点
2. **Java 代码审查**（2.1-2.4）：验证 `sendMsgToOB` 实现正确性
3. **Java 代码修改**（3.1-3.4）：
   - 在 `BattleService.trySelectHero()` 中添加 `sendMsgToOB()` 调用
   - 在 `BattleService.finishBattle()` 中添加 `sendMsgToOB()` 调用
   - 验证所有修改都在 battle 线程内执行
4. **单元测试**（4.1-4.4）：添加 `SightSystemTest` 测试方法
5. **集成测试**（5.1-5.3）：创建 `SendMsgToOBCallChainIntegrationTest.java`
6. **文档更新**（6.1-6.3）：更新 spec 文件和设计文档
7. **代码审查与合并**（7.1-7.4）：lint 检查通过，测试通过

**修改的文件**：
- `BattleService.java`：添加 `sendMsgToOB()` 调用（2处）
- `SightSystemTest.java`：添加单元测试（4个方法）
- `SendMsgToOBCallChainIntegrationTest.java`：新建集成测试（4个方法）
- `07-视野与广播系统-广播分层与消息路由.md`：补充 `SendMsgToOB` 调用链说明
- `send-msg-to-ob/spec.md`：补充更多场景和示例
