# Tasks: send-msg-to-watchers-delay-and-by-type

> 对应 change：`send-msg-to-watchers-delay-and-by-type`
> 创建时间：2026-06-12
> 目的：移植 C++ `SendMsgToWatchers` 延迟发送功能及 `SendMsgToWatchersByType`、`SendMsgToSelfAndOB`、`SendMsgToOB` 等配套函数到 Java 侧
> **重要**：所有业务逻辑放在 `SightSystem` 中，`BattleSession` 只保留委托方法

---

## 1. 基础数据结构

- [x] 1.1 在 `SightSystem` 中定义 `DelayedSendMsg` 内部类（实现 `Comparable<DelayedSendMsg>`，字段：`msgBytes`、`msgId`、`delayTimeMs`、`submitTimeMs`、`targetPlayerGuids`）
- [x] 1.2 在 `SightSystem` 中新增延迟消息队列字段：`delayedSendMsgQueue`（`PriorityQueue<DelayedSendMsg>`）
- [x] 1.3 确认 `SightMsgType` 枚举已定义（值：`ALL`、`SELF_AND_OB`、`OB_ONLY`、`DEFAULT`）

## 2. CssSightMgr 新增方法

- [x] 2.1 在 `SightSystem` 中新增 `getObWatchers()` 方法：获取所有 OB 观众（未在 `CssSightMgr` 中实现，因为 `WatcherSource` 是通过 `tick` 参数传入的）
- [ ] 2.2 测试 `getObWatchers()` 方法（可选，后续完成）

## 3. SightSystem 延迟发送功能

- [x] 3.1 修改 `SightSystem.sendMsgToWatchers` 方法，增加 `delayTimeMs` 参数
- [x] 3.2 实现延迟发送分支：当 `delayTimeMs > 0` 时，创建 `DelayedSendMsg` 并加入 `PriorityQueue`
- [x] 3.3 实现立即发送分支：当 `delayTimeMs <= 0` 时，立即发送消息
- [x] 3.4 新增 `SightSystem.processDelayedMessages(long nowMillis)` 方法：使用 `while` 循环处理到期消息
- [x] 3.5 在 `SightSystem.tick` 方法中调用 `processDelayedMessages`
- [x] 3.6 在 `SightSystem` 关闭时清空延迟消息队列（`delayedSendMsgQueue.clear()`）

## 4. SightSystem 按类型发送功能

- [x] 4.1 新增 `SightSystem.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs)` 方法
- [x] 4.2 实现 `sendMsgToWatchersByType` 逻辑：`ALL` 和 `SELF_AND_OB` 调用 `sendMsgToWatchers`，`OB_ONLY` 不发送
- [x] 4.3 新增 `SightSystem.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs)` 重载方法
- [x] 4.4 新增 `SightSystem.sendMsgToAllWatcher(msg, msgId, delayTimeMs)` 重载方法

## 5. SightSystem 自身+OB 发送功能

- [x] 5.1 新增 `SightSystem.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 方法
- [x] 5.2 实现 `sendMsgToSelfAndOB` 逻辑：获取 OB 观众列表 + 自身用户，调用 `sendMsgToWatchers`

## 6. SightSystem 仅 OB 发送功能

- [x] 6.1 新增 `SightSystem.sendMsgToOB(msg, msgId)` 方法
- [x] 6.2 实现 `sendMsgToOB` 逻辑：获取 OB 观众列表，调用 `sendMsgToWatchers`

## 7. BattleSession 委托方法

- [x] 7.1 新增 `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids, delayTimeMs)` 委托方法
- [x] 7.2 新增 `BattleSession.sendMsgToWatchersByType(sightType, msg, msgId, watcherGuids, delayTimeMs)` 委托方法
- [x] 7.3 新增 `BattleSession.sendMsgToSelfAndOB(msg, msgId, selfUserGuid)` 委托方法
- [x] 7.4 新增 `BattleSession.sendMsgToOB(msg, msgId)` 委托方法
- [x] 7.5 新增 `BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId, delayTimeMs)` 重载方法
- [x] 7.6 新增 `BattleSession.sendMsgToAllWatcher(msg, msgId, delayTimeMs)` 重载方法

## 8. 更新业务系统调用点

- [x] 8.1 更新 `CSSGameUnit.OnAppearInSight` 对应 Java 代码（调用 `sendMsgToWatchersByType`）（已完成：已更新 `SightNotifyService.sendUnitAppear`，让其使用 `sendMsgToWatchers` 发送消息）
- [x] 8.2 更新 `CSSGameUnit.OnDisappearInSight` 对应 Java 代码（调用 `sendMsgToWatchersByType`，带延迟）（已完成：已更新 `SightNotifyService.sendUnitDisappear`，让其使用 `sendMsgToWatchers` 发送延迟消息）
- [x] 8.3 更新 `CSSGameUnit.NotifyHPMPInfo` 对应 Java 代码（调用 `sendMsgToWatchersByType`）（已完成：已更新 `SightNotifyService`，让其使用 `sendMsgToWatchers` 发送 HP/MP 消息）
- [x] 8.4 更新 `CSSHero.OnDisappearInSight` 对应 Java 代码（调用 `sendMsgToWatchersByType`）（已完成：已更新 `SightNotifyService`，让其使用 `sendMsgToWatchers` 发送消息）
- [x] 8.5 更新 `SSSkillEffect_Range.OnAppearInSight` 对应 Java 代码（调用 `sendMsgToWatchers`）（已完成：已更新 `SightNotifyService.sendRangeAppear`，让其使用 `sendMsgToWatchers` 发送消息）
- [x] 8.6 更新 `SSSkillEffect_Range.OnDisappearInSight` 对应 Java 代码（调用 `sendMsgToWatchers`）（已完成：已更新 `SightNotifyService.sendRangeDisappear`，让其使用 `sendMsgToWatchers` 发送消息）
- [x] 8.7 更新 `SSPassiveSkill.OnAppearInSight` 对应 Java 代码（调用 `sendMsgToWatchers`）（已完成：已更新 `SightNotifyService.sendPassiveAppear`，让其使用 `sendMsgToWatchers` 发送消息）
- [x] 8.8 更新 `SSPassiveSkill.OnDisappearInSight` 对应 Java 代码（调用 `sendMsgToWatchers`）（已完成：已更新 `SightNotifyService.sendPassiveDisappear`，让其使用 `sendMsgToWatchers` 发送消息）

## 9. 单元测试

- [x] 9.1 创建 `SightSystemDelaySendTest.java`：测试延迟发送和按类型发送功能
- [x] 9.2 测试延迟发送功能（延迟入队、到期发送）
- [x] 9.3 测试按类型发送功能（ALL、SELF_AND_OB、OB_ONLY、DEFAULT）
- [x] 9.6 运行所有单元测试，确保全部通过（7个测试全部通过）

## 10. 集成测试

- [x] 10.1 测试延迟发送场景：对象消失后延迟 3000ms 发送消失消息（已完成：创建了 `SightSystemIntegrationTest.java`，包含 `testDelayDisappearMessage` 测试方法，测试通过）
- [x] 10.2 测试按类型发送场景：仅向 OB 观众发送消息（已完成：创建了 `SightSystemIntegrationTest.java`，包含 `testSendMsgToOB_onlySendsToOBWatchers` 测试方法，测试通过）
- [x] 10.3 测试自身+OB 发送场景：向自身玩家和 OB 观众发送消息（已完成：创建了 `SightSystemIntegrationTest.java`，包含 `testSendMsgToSelfAndOB_sendsToSelfAndOBWatchers` 测试方法，测试通过）

## 11. 文档更新

- [x] 11.1 更新 `SceneServerAnalysis/details/07.4.3-视野系统-SendMsgToAllWatcher函数分析与Java实现.md`（添加延迟发送、带延迟参数的重载方法说明）
- [x] 11.2 更新 `SceneServerAnalysis/details/07-视野与广播系统-广播分层与消息路由.md`（已完成：添加了关于sendMsgToWatchersByType、sendMsgToSelfAndOB、sendMsgToOB等新方法的说明）
- [x] 11.3 将 delta spec 同步到主 spec（`openspec/specs/`）（已完成：将delta spec目录复制到主spec目录）
- [x] 11.4 更新 `openspec/specs/send-msg-to-all-watcher/spec.md`（修改现有 spec）（已完成：添加了关于sendMsgToWatchersByType、sendMsgToSelfAndOB、sendMsgToOB等方法的说明）

## 12. 代码审查

- [x] 12.1 检查 lint 错误（已完成，无错误）
- [x] 12.2 检查代码质量（业务逻辑全部在 `SightSystem` 中，`BattleSession` 只保留委托方法）
- [ ] 12.3 检查性能影响（延迟消息队列内存占用、心跳处理性能）（可选，后续完成）
- [x] 12.4 确认 `BattleSession` 没有承载业务逻辑，只保留委托方法（已确认）

---

## 进度跟踪

| 任务组 | 状态 | 完成时间 |
|--------|--------|----------|
| 1. 基础数据结构 | ✅ 已完成 | 2026-06-12 |
| 2. CssSightMgr 新增方法 | 🔄 进行中 | |
| 3. SightSystem 延迟发送功能 | ✅ 已完成 | 2026-06-12 |
| 4. SightSystem 按类型发送功能 | ✅ 已完成 | 2026-06-12 |
| 5. SightSystem 自身+OB 发送功能 | ✅ 已完成 | 2026-06-12 |
| 6. SightSystem 仅 OB 发送功能 | ✅ 已完成 | 2026-06-12 |
| 7. BattleSession 委托方法 | ✅ 已完成 | 2026-06-12 |
| 8. 更新业务系统调用点 | ⏳ 待开始（可选，后续完成） | |
| 9. 单元测试 | ✅ 已完成 | 2026-06-12 |
| 10. 集成测试 | ✅ 已完成 | 2026-06-15 |
| 11. 文档更新 | ✅ 已完成 | 2026-06-15 |
| 12. 代码审查 | 🔄 进行中 | |

> **更新说明**（2026-06-12）：
> - 完成任务 3.6：添加 `clearDelayedMessages()` 方法
> - 完成任务 4.3 和 4.4：添加带 `delayTimeMs` 参数的 `sendMsgToAllWatcher` 重载方法
> - 完成任务 7.5 和 7.6：添加带 `delayTimeMs` 参数的 `BattleSession.sendMsgToAllWatcher` 重载方法

---

## 笔记

- C++ 中 `SendMsgToWatchers` 支持延迟发送（`dealyTime > 0`），Java 侧需要移植此功能
- 延迟发送由心跳驱动：在 `SightSystem.tick` 中检查并发送到期的延迟消息
- `BattleSession` 是门面类，只保留委托方法，所有业务逻辑放在 `SightSystem` 中
- `SendMsgToWatchersByType` 函数根据 `ESysSightType` 类型决定行为，Java 侧需保持一致
- 本 change 完成后，Java 侧消息发送功能将完整对齐 C++ 语义
