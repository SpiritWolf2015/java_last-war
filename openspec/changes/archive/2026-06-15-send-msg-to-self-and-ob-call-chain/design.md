## Context

C++ SceneServer 中的 `CSSBattle::SendMsgToSelfAndOB` 函数用于向"自身玩家 + OB观众"发送私有状态消息。这些消息包括：
- 英雄经验 (`SyncExpInfoToGC`)
- 怒气值 (`SyncFuryValueToGC`)
- 技能槽位信息 (`SyncSkillStateToGC`)
- 物品信息 (`SyncGoodsInfoToGC`)
- 复活时间 (`PostMsgToGC_NotifyHeroReborn`)
- 击杀NPC计数 (`NotifyKillNPC`)

目前Java侧已经实现了`sendMsgToSelfAndOB`方法（在之前的变更中完成），但缺少对这些调用链的完整移植，导致部分私有状态消息可能使用了错误的发送范围。

## Goals / Non-Goals

**Goals:**
- 识别C++中所有调用`SendMsgToSelfAndOB`的代码位置
- 确保Java侧对应的私有状态消息使用`sendMsgToSelfAndOB`而不是`sendMsgToWatchers`
- 保持与C++相同的消息路由语义：私有状态只发送给自身玩家和OB观众

**Non-Goals:**
- 不修改`sendMsgToSelfAndOB`的实现（已在之前变更中完成）
- 不处理公共状态消息（那些应该使用`sendMsgToWatchers`或`sendMsgToAllWatcher`）

## Decisions

### 1. 私有状态消息识别

**决策**：明确区分私有状态消息和公共状态消息。

**依据**：
- C++中，以下消息使用`SendMsgToSelfAndOB`：
  - `PersonCPChange`（个人CP变化）
  - `NotifySkillEntityInfo`（技能实体信息）
  - `NotifySkillUpLv`（技能升级）
  - `Exp`（经验）
  - `FuryVal`（怒气值）
  - `NotifyGoodsInfo`（物品信息）
  - `RebornTimes`/`RebornSuccess`（复活相关）
  - `CurCP`（当前CP）
  - `NotifyKillNPC`（击杀NPC计数）

- Java侧需要检查对应的类和方法，确保它们使用`sendMsgToSelfAndOB`

### 2. Java侧修改策略

**决策**：在Java侧的`Hero.java`或相关系统中，将私有状态消息的发送方式从`sendMsgToWatchers`改为`sendMsgToSelfAndOB`。

**替代方案**：
- 在`SightNotifyService`中新增专门的方法处理私有状态消息（ rejected：会增加不必要的抽象层）

### 3. 测试方法

**决策**：新增单元测试，验证私有状态消息只发送给自身玩家和OB观众，不发送给普通观察者。

## Risks / Trade-offs

**[Risk 1] 误将公共状态消息改为私有路由**
→ **Mitigation**：仔细对照C++代码，只修改明确使用`SendMsgToSelfAndOB`的消息类型

**[Risk 2] 性能影响**
→ **Mitigation**：`sendMsgToSelfAndOB`的实现与`sendMsgToWatchers`类似，只是接收者集合不同，性能影响可忽略

**[Risk 3] OB观众列表获取正确性**
→ **Mitigation**：复用已有的`getObWatchers()`方法，该方法已在之前的变更中测试通过
