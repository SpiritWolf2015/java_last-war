## Context

Java 战斗服务器的 AI 架构当前存在不一致性：
- C++ 使用 `CSSGameUnit::OnHeartBeat()` → `CSSNPC::OnHeartBeat()` → `m_pAI->HeartBeat()` 的调用链
- Java 保留了 `NPC.processAI()` 抽象方法，但所有实现都是空实现（因为 AI 逻辑已统一到 `AIController`）
- `GameUnit.processHeartbeat()` 中包含 AI 调用逻辑，但 `Hero` 类不需要 AI 逻辑

这导致：
1. 代码冗余（所有 NPC 匿名内部类都要写 `processAI()` 空实现）
2. 架构不清晰（无法直观看到对齐 C++ 的调用链）
3. 维护困难（新增 NPC 类型时容易遗漏）

## Goals / Non-Goals

**Goals:**
- 完全对齐 C++ 的 `CSSGameUnit::OnHeartBeat()` 架构
- 删除冗余的 `processAI()` 抽象方法和所有空实现
- 使 Java 代码更清晰地反映 C++ 的设计意图
- 保持功能等价，不影响现有业务逻辑

**Non-Goals:**
- 不修改 `AIController` 的内部逻辑（策略模式、状态机等）
- 不修改 C++ 代码
- 不重构 `Hero` 类的其他逻辑（只调整心跳相关部分）

## Decisions

### Decision 1: 将 `GameUnit.processHeartbeat()` 重命名为 `onHeartBeat()`

**选择**: 将 `GameUnit.processHeartbeat(long, long)` **重命名**为 `onHeartBeat(long, long)`（完全对齐 C++ `CSSGameUnit::OnHeartBeat()`）

**理由**:
- C++ 中 `OnHeartBeat()` 是纯虚函数，所有单位必须实现
- Java 中应该将 `processHeartbeat()` 直接重命名为 `onHeartBeat()`，而不是新增一个方法
- 这样才是真正的对齐：Java 的 `GameUnit.onHeartBeat()` 对应 C++ 的 `CSSGameUnit::OnHeartBeat()`
- 虽然会影响很多调用方，但这是一次性的重构，长期来看代码更清晰

**影响范围**:
- 所有调用 `processHeartbeat()` 的地方都需要改为调用 `onHeartBeat()`
- `NPC` 类需要覆写 `onHeartBeat()`（而不是 `processHeartbeat()`）
- `Hero` 类需要覆写 `onHeartBeat()`（而不是 `processHeartbeat()`）

### Decision 2: 在 `NPC` 中覆写 `onHeartBeat()`，调用 `aiController.heartBeat()`

**选择**: `NPC.onHeartBeat()` 覆写父类方法，在其中调用 `aiController.heartBeat()`（对应 C++ 的 `m_pAI->HeartBeat()`）

**理由**:
- 完全对齐 C++ 的调用链：`CSSNPC::OnHeartBeat()` → `m_pAI->HeartBeat()`
- Java 的 `AIController` 对应 C++ 的 `CSSAI` 基类
- `aiController.heartBeat()` 对应 C++ 的 `m_pAI->HeartBeat()`

**替代方案**:
- 在 `GameUnit.processHeartbeat()` 中统一调用 `aiController.heartBeat()` → 拒绝，因为 `Hero` 类不需要 AI 逻辑

### Decision 3: 从 `NPC` 中删除 `processAI()` 抽象方法

**选择**: 删除 `protected abstract void processAI(long, long)` 抽象方法，以及所有实现

**理由**:
- 所有实现都是空实现（AI 逻辑已统一到 `AIController`）
- 保留抽象方法只会导致代码冗余
- 删除后，NPC 子类不需要再实现 `processAI()`

**影响范围**:
- `BattleMapNpcManager.java`: 删除 `createStaticNpc()` 中的 `processAI()` 实现
- `BattleSpawnSystem.java`: 删除 `createMonsterNpc()` 等方法中的 `processAI()` 实现
- `SkillEffectFactory.java`: 删除 `createSummonNpc()` 中的 `processAI()` 实现
- 所有测试文件中的 NPC 匿名内部类：删除 `processAI()` 实现

### Decision 4: 调整 `Hero` 类的 `processHeartbeat()` 逻辑

**选择**: `Hero.processHeartbeat()` 继续覆写父类方法，但不调用 AI 逻辑

**理由**:
- `Hero` 类不需要 AI 逻辑（玩家控制）
- C++ 中 `CSSHero` 可能也不调用 `m_pAI->HeartBeat()`（需要确认）
- 保持 `Hero` 类的现有行为不变

**替代方案**:
- 让 `Hero` 也覆写 `onHeartBeat()` → 可选，但当前不需要

## Risks / Trade-offs

### Risk 1: 删除抽象方法导致编译错误
- **风险**: 删除 `processAI()` 抽象方法后，现有代码可能会有编译错误
- **缓解**: 批量删除所有 `processAI()` 的实现（使用 IDE 的重构工具或手动搜索替换）

### Risk 2: 心跳调用链变更导致行为变化
- **风险**: 调整心跳调用链后，可能导致 AI 逻辑执行时机变化
- **缓解**: 
  - 添加单元测试验证 `NPC.onHeartBeat()` 正确调用 `AIController.heartBeat()`
  - 手动测试验证静态 NPC（基地、炮塔）的 AI 行为不变

### Risk 3: `Hero` 类的行为变化
- **风险**: 调整 `GameUnit.processHeartbeat()` 后，可能影响 `Hero` 类的行为
- **缓解**: 
  - `Hero.processHeartbeat()` 继续覆写父类方法
  - 确保 `Hero` 类不调用 AI 逻辑（其 `aiController` 字段为 `null`）

### Trade-off: 修改范围广
- **权衡**: 需要修改多个文件（`GameUnit`, `NPC`, `Hero`, `BattleMapNpcManager`, `BattleSpawnSystem`, `SkillEffectFactory` 等）
- **收益**: 代码更清晰，完全对齐 C++ 架构，消除冗余代码

## Open Questions

1. **Q1**: C++ 中 `CSSHero` 是否调用 `m_pAI->HeartBeat()`？
   - **A1**: 需要检查 C++ 代码确认（当前假设：`CSSHero` 不调用 AI 逻辑）

2. **Q2**: 是否需要为 `Hero` 类也覆写 `onHeartBeat()` 方法？
   - **A2**: 当前不需要，`Hero.processHeartbeat()` 已足够

3. **Q3**: 删除 `processAI()` 后，如果未来需要自定义 NPC AI 逻辑，应该怎么做？
   - **A3**: 继承 `AIController` 或实现自定义策略（与 C++ 中继承 `CSSAI` 并实现 `HeartBeat()` 类似）
