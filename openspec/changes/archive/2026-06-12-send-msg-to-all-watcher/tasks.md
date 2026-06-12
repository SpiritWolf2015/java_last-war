# Tasks: send-msg-to-all-watcher

> 对应 change：`send-msg-to-all-watcher`
> 创建时间：2026-06-12
> 完成时间：2026-06-12
> 目的：将 C++ `CSSBattle::SendMsgToAllWatcher` 两个重载及调用链移植到 Java，并统一消息发送入口到 `BattleSession`

---

## 任务清单

- [x] 1. 分析 C++ 源码：`CSSBattle::SendMsgToAllWatcher` 两个重载函数逻辑 ✅ 已完成
- [x] 2. 分析 C++ 源码：`SendMsgToWatchers` 底层实现（含延迟发送）✅ 已完成（延迟发送 v1 不包含）
- [x] 3. 分析 C++ 调用点：列举所有 `SendMsgToAllWatcher` 调用点及语义 ✅ 已完成（22 处调用点）
- [x] 4. 检查 Java 侧现有实现状态：`aoiSendToVisibleWatchers` / `MessageBroadcaster` / `SightNotifyService` ✅ 已完成
- [x] 5. 确认 `CssSightMgr.getWatchersForObject()` 返回完整性（是否包括 OB）✅ 已完成（不包括 OB，按设计）
- [x] 6. 新增 `BattleSession.sendMsgToAllWatcher(objGuid, msg, msgId)` 方法（对齐重载1）✅ 已完成
- [x] 7. 新增 `BattleSession.sendMsgToAllWatcher(msg, msgId)` 方法（对齐重载2）✅ 已完成
- [x] 8. 新增 `BattleSession.sendMsgToWatchers(msg, msgId, watcherGuids)` 方法（对齐底层函数）✅ 已完成
- [x] 9. 删除 `SightSystem` 中的冗余消息发送方法 ✅ 已完成
- [x] 10. 更新 `MovementSyncSystem`：删除 `sightSystem` 字段，改为直接调用 `session.sendMsgToAllWatcher()` ✅ 已完成
- [x] 11. 更新 `ActionStateSyncSystem`：删除 `sightSystem` 字段，改为直接调用 `session.sendMsgToAllWatcher()` ✅ 已完成
- [x] 12. 更新 `BattleNotifyService`：重构22个消息通知方法，全部改为直接调用 `session.sendMsgToAllWatcher()` ✅ 已完成
- [x] 13. 检查并修复调用点：确保所有 C++ 调用点在 Java 侧都有对应 ✅ 已完成
- [x] 14. 创建单元测试：`SendMsgToAllWatcherCallTest.java` ✅ 已完成（12 个测试）
- [x] 15. 运行单元测试并修复错误 ✅ 已完成（12/12 通过）
- [x] 16. 更新文档：`SceneServerAnalysis/details` 下更新 md 文档 ✅ 已完成（07.4.3、07、05、04）
- [x] 17. 代码审查：检查 lint 错误和代码质量 ✅ 已完成（0 errors, 0 warnings）

---

## 任务详情

### 任务 1：分析 C++ 源码（重载1）

**目标：** 理解 `SendMsgToAllWatcher(sMsg, n32MsgID, CSSGameUnit* pGU)` 的完整逻辑

**步骤：**
1. 读取 `SSBattle.cpp` 第 1033-1043 行
2. 记录：`GetWatcher(pGU, watcherArray, length)` 的语义
3. 记录：`PostMsgToGCLIULU` 的网络发送逻辑
4. 注意：C++ 有硬编码限制（最多 10 个 watcher）

**验收标准：**
- 完成分析笔记（可记录在 design.md 或单独 md）

---

### 任务 2：分析 C++ 源码（底层函数）

**目标：** 理解 `SendMsgToWatchers` 的立即/延迟发送逻辑

**步骤：**
1. 读取 `SSBattle.cpp` 第 1045-1076 行
2. 记录延迟发送逻辑（`dealyTime > 0` 分支）
3. 记录 `DealySendMsg` 数据结构
4. 判断是否需要在 Java 侧实现延迟发送

**验收标准：**
- 完成分析笔记
- 明确：Java 侧是否实现延迟发送（v1 可不包含）

---

### 任务 3：分析 C++ 调用点

**目标：** 列举所有调用点，明确每个调用点的语义

**步骤：**
1. 搜索全量 `SendMsgToAllWatcher(` 调用
2. 按文件分组：`SSBattle_Scene.cpp`、`SSBattle_MsgPoster.cpp`、`SSBattle_Func.cpp`、`SSSkillEffect_*.cpp`
3. 区分：哪些是重载1（有 `pGU`），哪些是重载2（无 `pGU`）

**验收标准：**
- 调用点清单（表格形式，含文件名、行号、重载类型、语义说明）

---

### 任务 4：检查 Java 侧现有实现

**目标：** 确认 Java 侧哪些已对齐，哪些缺失

**步骤：**
1. 检查 `SightSystem.aoiSendToVisibleWatchers`（第 1254 行）
2. 检查 `MessageBroadcaster.broadcast()`
3. 检查 `SightNotifyService` 的发送方法
4. 判断是否需要新增方法，还是复用现有

**验收标准：**
- Java 现状报告（含于 design.md）

---

### 任务 5：确认 `getWatchersForObject` 返回完整性

**目标：** 确认 Java 侧获取的 watcher 集合是否与 C++ 一致

**步骤：**
1. 读取 `CssSightMgr.getWatchersForObject()` 实现
2. 确认：是否返回 OB 观众？
3. 确认：是否返回自身玩家？
4. 如果不完整，记录差异

**验收标准：**
- 确认报告
- 如不完整，提出修复方案

---

### 任务 6：新增重载1方法

**目标：** 在 `SightSystem.java` 中新增 `sendMsgToAllWatcher(objGuid, msg, msgId)`

**实现步骤：**
1. 方法签名：
   ```java
   public void sendMsgToAllWatcher(long objGuid, Message msg, int msgId)
   ```
2. 实现逻辑：
   - 参数校验
   - 获取 watcher 集合
   - 逐个发送（或委托给 `aoiSendToVisibleWatchers`）
   - 兜底逻辑
3. 添加 JavaDoc 注释（对齐 C++ 函数说明）

**验收标准：**
- 方法签名正确
- 参数校验正确
- 消息发送正确

---

### 任务 7：新增重载2方法

**目标：** 在 `SightSystem.java` 中新增 `sendMsgToAllWatcher(msg, msgId)`

**实现步骤：**
1. 方法签名：
   ```java
   public void sendMsgToAllWatcher(Message msg, int msgId)
   ```
2. 实现逻辑：
   - 参数校验
   - 通过 `BattleOutbound.broadcast()` 广播
   - 或逐个获取 player 并发送
3. 添加 JavaDoc 注释

**验收标准：**
- 方法签名正确
- 广播逻辑正确
- 包括 OB 观众（需确认）

---

### 任务 8：新增底层方法

**目标：** 在 `SightSystem.java` 中新增 `sendMsgToWatchers`

**实现步骤：**
1. 方法签名：
   ```java
   public void sendMsgToWatchers(Message msg, int msgId, Set<Long> watcherGuids)
   ```
2. 实现逻辑：
   - 参数校验
   - 逐个发送
   - （可选）v2 实现延迟发送

**验收标准：**
- 方法可用
- 单元测试覆盖

---

### 任务 9-11：检查并修复调用点

**目标：** 确保所有 C++ 调用点在 Java 侧都有对应

**步骤：**
1. 对照任务 3 的调用点清单
2. 逐个检查 Java 侧是否有对应调用
3. 如果没有，补全调用
4. 如果语义不对齐，修改调用

**验收标准：**
- C++/Java 调用点对应表（更新到 design.md）

---

### 任务 12-13：创建并运行单元测试

**目标：** 验证两个重载及底层方法的正确性

**测试场景：**
1. 正常发送（重载1、重载2）
2. 边界条件：`objGuid <= 0`、`msg == null`、watcher 集合为空
3. 多次发送的幂等性

**验收标准：**
- 单元测试全部通过
- 覆盖率 > 80%

---

### 任务 14：更新文档

**目标：** 在 `SceneServerAnalysis/details` 下新增文档

**步骤：**
1. 创建 `07.4.3-视野系统-SendMsgToAllWatcher函数分析与Java实现.md`
2. 内容：C++ 分析、Java 实现、对应表、迁移提示
3. 更新 `07.4.2` 文档的参考资料章节（添加新文档链接）

**验收标准：**
- 文档创建完成
- 内容准确、完整

---

### 任务 15：代码审查

**目标：** 检查 lint 错误和代码质量

**步骤：**
1. 运行 `mvn clean compile` 检查编译错误
2. 检查 lint 警告
3. 修复发现的问题

**验收标准：**
- 无编译错误
- 无 lint 警告

---

### 任务 16：归档变更

**目标：** 将变更移动到 `openspec/changes/archive/`

**步骤：**
1. 确认所有任务已完成
2. 确认单元测试全部通过
3. 确认文档已更新
4. 移动到 `openspec/changes/archive/2026-06-12-send-msg-to-all-watcher/`

**验收标准：**
- 变更已归档
- 归档目录结构正确

---

## 进度跟踪

| 任务 | 状态 | 完成时间 |
|------|--------|----------|
| 1 | ✅ 已完成 | 2026-06-12 |
| 2 | ✅ 已完成 | 2026-06-12 |
| 3 | ✅ 已完成 | 2026-06-12 |
| 4 | ✅ 已完成 | 2026-06-12 |
| 5 | ✅ 已完成 | 2026-06-12 |
| 6 | ✅ 已完成 | 2026-06-12 |
| 7 | ✅ 已完成 | 2026-06-12 |
| 8 | ✅ 已完成 | 2026-06-12 |
| 9 | ✅ 已完成 | 2026-06-12 |
| 10 | ✅ 已完成 | 2026-06-12 |
| 11 | ✅ 已完成 | 2026-06-12 |
| 12 | ✅ 已完成 | 2026-06-12 |
| 13 | ✅ 已完成 | 2026-06-12 |
| 14 | ✅ 已完成 | 2026-06-12 |
| 15 | ✅ 已完成 | 2026-06-12 |
| 16 | ✅ 已完成 | 2026-06-12 |

---

## 笔记

- C++ 中 `SendMsgToAllWatcher` 有两个重载，Java 侧应保持一致
- C++ 的 `GetWatcher` 最多返回 10 个 watcher（硬编码），Java 侧应去掉此限制
- 延迟发送（`dealyTime > 0`）在 C++ 中有实现，Java 侧 v1 可不包含（需确认使用场景）
- `PostMsgToGCLIULU` 对应 Java 的 `BattleUnicastOutbound.sendToUser()`
- 归档时间：2026-06-12
- 归档路径：`java_last-war/openspec/changes/archive/2026-06-12-send-msg-to-all-watcher/`
