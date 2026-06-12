# Proposal: send-msg-to-all-watcher

> 创建时间：2026-06-12
> 对应 C++ 源码：`SceneServer/SSBattleMgr/SSBattle.h` 第 408、413 行

---

## 目的

将 C++ `CSSBattle::SendMsgToAllWatcher` 的**两个重载函数**及其**完整调用链**移植到 Java 场景服务器，确保：

1. **重载1**（带 `pGU` 参数）：向能看见指定单位的 watcher 发送消息（对象级定向通知）
2. **重载2**（不带 `pGU` 参数）：向战斗中所有 watcher 广播消息（战斗级广播）
3. **底层函数** `SendMsgToWatchers`：支持立即/延迟发送消息给指定 watcher 列表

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

Java 侧目前：
- `SightSystem.aoiSendToVisibleWatchers()` 部分对齐重载1
- 缺少战斗级广播方法的显式封装（依赖 `MessageBroadcaster.broadcast()`）
- 需要统一消息发送入口，对齐 C++ 调用语义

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

### Java 需修改/新增的文件

| 文件 | 修改类型 | 说明 |
|------|----------|------|
| `SightSystem.java` | 新增/完善 | 新增 `sendMsgToAllWatcher(objGuid, msg, msgId)` 方法（对齐重载1） |
| `SightSystem.java` | 新增 | 新增 `sendMsgToAllWatcher(msg, msgId)` 方法（对齐重载2） |
| `SightNotifyService.java` | 完善 | 承接消息拼装与发送，对齐 C++ `SendMsgToWatchers` |
| 各调用点文件 | 检查/修改 | 确保 Java 调用点对齐 C++ 语义 |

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
