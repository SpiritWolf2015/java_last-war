# Proposal: send-msg-to-all-watcher

> 创建时间：2026-06-12
> 完成时间：2026-06-12
> 对应 C++ 源码：`SceneServer/SSBattleMgr/SSBattle.h` 第 408、413 行

---

## 目的

将 C++ `CSSBattle::SendMsgToAllWatcher` 的**两个重载函数**及其**完整调用链**移植到 Java 场景服务器，并**统一消息发送入口到 `BattleSession`**，确保：

1. **重载1**（带 `pGU` 参数）：向能看见指定单位的 watcher 发送消息（对象级定向通知）
2. **重载2**（不带 `pGU` 参数）：向战斗中所有 watcher 广播消息（战斗级广播）
3. **底层函数** `SendMsgToWatchers`：支持立即发送消息给指定 watcher 列表
4. **统一入口**：所有消息发送都通过 `BattleSession`，消除 `SightSystem` 中的冗余消息发送方法

---

## 背景

C++ `CSSBattle` 提供了多层消息发送函数：

| 函数 | 用途 |
|------|------|
| `SendMsgToAllWatcher(sMsg, id, pGU)` | 向能看见 `pGU` 的 watcher 发送（对象级） |
| `SendMsgToAllWatcher(sMsg, id)` | 向战斗中所有 watcher 广播（战斗级） |
| `SendMsgToWatchers(sMsg, id, watchers)` | 向指定 watcher 列表发送（底层实现） |
| `SendMsgToSelfAndOB(sMsg, id, user)` | 向自身 + OB 观众发送 |
| `SendMsgToOB(sMsg, id)` | 仅向 OB 观众广播 |

Java 侧重构前：
- `SightSystem.sendMsgToAllWatcher()` 等方法分散在 `SightSystem` 中
- 业务系统（`MovementSyncSystem`、`ActionStateSyncSystem`、`BattleNotifyService` 等）依赖 `SightSystem` 发送消息
- 消息发送入口不统一，耦合度较高

Java 侧重构后：
- 所有消息发送方法统一到 `BattleSession`
- 业务系统直接调用 `BattleSession.sendMsgToAllWatcher()` 等方法
- 消除 `SightSystem` 中的冗余消息发送方法，降低耦合

---

## 影响范围

### C++ 调用点（需对齐）

| 文件 | 行号 | 调用形式 | 语义 |
|------|--------|----------|------|
| `SSBattle_Scene.cpp` | 147 | `SendMsgToAllWatcher(*sMsg, msgid, pcGO)` | 对象进入战场，同步状态 |
| `SSBattle_MsgPoster.cpp` | 169 | `SendMsgToAllWatcher(sMsg, n32MsgID, pcGO)` | `SyncMsgToGC` 中按对象发送 |
| `SSBattle_MsgPoster.cpp` | 218 | `SendMsgToAllWatcher(sMsg, sMsg.msgid())` | 技能速度同步，全战斗广播 |
| `SSBattle_Func.cpp` | 269 | `SendMsgToAllWatcher(pMsg, pMsg.msgid())` | NPC 出生提示 |
| `SSBattle_Func.cpp` | 291 | `SendMsgToAllWatcher(pMsg, pMsg.msgid())` | 祭坛 BUFF 通知 |
| `SSBattle_Func.cpp` | 309 | `SendMsgToAllWatcher(pMsg, pMsg.msgid())` | 祭坛召唤兵通知 |
| `SSSkillEffect_Summon.cpp` | 79 | `SendMsgToAllWatcher(sSummonEffect, ..., m_pcMasterGO)` | 召唤效果通知 |
| `SSSkillEffect_Move.cpp` | 372, 396, 414 | `SendMsgToAllWatcher(sMove, ..., m_pMoveTarget)` | 移动开始/停止通知 |
| `SSSkillEffect_Leading.cpp` | 103 | `SendMsgToAllWatcher(sNotifySkillModelLeading, ..., m_pcMasterGO)` | 引导技能通知 |
| `SSSkillEffect_Fly.cpp` | 514, 526, 539 | `SendMsgToAllWatcher(sEmitSkill, ..., m_pcMasterGO)` | 发射物技能通知 |

### Java 修改/新增的文件

| 文件 | 修改类型 | 说明 |
|------|----------|------|
| `BattleSession.java` | 新增 | 新增 `sendMsgToAllWatcher(...)` 两个重载和 `sendMsgToWatchers(...)` 方法 |
| `SightSystem.java` | 删除冗余 | 删除 `sendMsgToAllWatcher(...)`、`sendMsgToWatchers(...)` 等冗余方法 |
| `MovementSyncSystem.java` | 修改 | 删除 `sightSystem` 字段，改为直接调用 `session.sendMsgToAllWatcher()` |
| `ActionStateSyncSystem.java` | 修改 | 删除 `sightSystem` 字段，改为直接调用 `session.sendMsgToAllWatcher()` |
| `BattleNotifyService.java` | 修改 | 重构22个消息通知方法，全部改为直接调用 `session.sendMsgToAllWatcher()` |

---

## 交付物

1. **设计文档**（`design.md`）：C++ 源码分析、Java 实现方案、C++/Java 对应表
2. **功能规格**（`specs/send-msg-to-all-watcher-spec.md`）：功能规格、数据规格、测试规格
3. **任务清单**（`tasks.md`）：分阶段实施任务
4. **单元测试**：`SendMsgToAllWatcherCallTest.java`（覆盖两个重载及边界条件）

---

## 成功标准

- [ ] `SightSystem` 提供两个 `sendMsgToAllWatcher` 重载，签名/语义对齐 C++
- [ ] 所有 C++ 调用点在 Java 侧都有对应实现
- [ ] 单元测试全部通过（目标覆盖率 > 80%）
- [ ] 文档更新完成（`SceneServerAnalysis/details` 下新增对应 md）
- [ ] 无 lint 错误，无回归

---

## 风险与依赖

| 风险 | 缓解措施 |
|------|----------|
| `GetWatcher` / `GetAllWatcher` 的 Java 等价实现可能不完整 | 先检查 `CssSightMgr.getWatchersForObject` 和战斗级 watcher 获取方法 |
| 延迟发送（`dealyTime > 0`）的 Java 实现可能缺失 | 检查 `SightSystem` 或 `BattleThread` 中是否有延迟发送机制 |
| protobuf 消息序列化方式不同（C++ `SerializeAsString` vs Java `toByteArray`） | Java 侧统一使用 `msg.toByteArray()` |

---

## 时间估算

| 阶段 | 估算时间 |
|------|----------|
| C++ 源码分析 | 1h |
| Java 现状检查 | 1h |
| 实现（两个重载 + 调用点对齐） | 3h |
| 单元测试 | 1.5h |
| 文档更新 | 0.5h |
| **合计** | **7h** |
